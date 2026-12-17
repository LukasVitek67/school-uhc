package cz.school.uhc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.RenderType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/** Jeden zápas od startu po vítěze. */
final class Match {
    /** Strana v zápase: tým, nebo v režimu ffa jediný hráč (team je null). */
    private record Side(TeamColor team, String label, List<UUID> members) {}

    private record Away(long since, BukkitTask timeout) {}

    private final UhcPlugin plugin;
    // Chat běží mimo hlavní vlákno a ptá se, kdo žije, proto souběžné kolekce.
    private final Map<UUID, Side> sideOf = new ConcurrentHashMap<>();
    private final Set<UUID> alive = ConcurrentHashMap.newKeySet();
    private final List<Side> sides = new ArrayList<>();

    /** Kdo je právě odpojený a ještě se může vrátit. */
    private final Map<UUID, Away> away = new HashMap<>();
    /** Kolik ms už hráč v tomto zápase strávil odpojený. */
    private final Map<UUID, Long> used = new HashMap<>();
    /** Komu odpojenému uteklo poslední léčení, dostane ho po návratu. */
    private final Set<UUID> missedHeal = new HashSet<>();
    /** Komu věci vypadly na zem; při dalším připojení se mu smažou. Přežívá konec zápasu. */
    private final Set<UUID> dropped = new HashSet<>();

    private volatile boolean active;
    private World world;
    private Scoreboard board;
    private BossBar bar;
    private boolean ffa;
    private boolean pvp;
    private int grace;
    private int graceTotal;
    private int shrink;
    private int finalSize;
    private long shrinkEnds;

    Match(UhcPlugin plugin) {
        this.plugin = plugin;
    }

    boolean active() {
        return active;
    }

    World world() {
        return world;
    }

    /** Běží úvodní ochrana před PvP. */
    boolean grace() {
        return active && !pvp;
    }

    boolean participant(Player player) {
        return active && sideOf.containsKey(player.getUniqueId());
    }

    boolean alive(Player player) {
        return active && alive.contains(player.getUniqueId());
    }

    boolean sameSide(Player one, Player two) {
        Side side = sideOf.get(one.getUniqueId());
        return side != null && side == sideOf.get(two.getUniqueId());
    }

    // ---------------------------------------------------------------- start

    /** Spustí zápas a vrátí zprávu pro pořadatele. */
    String start() {
        World target = plugin.world();
        if (target == null || !target.getPVP() || target.isHardcore() || target.getDifficulty() == Difficulty.PEACEFUL) {
            return "Ověř svět v config.yml, zapnuté PvP, vypnutý hardcore a obtížnost mimo Peaceful.";
        }
        if (plugin.arena.preparing()) return "Počkej, až se vygeneruje aréna.";
        Arena.Center center = plugin.arena.center(target);
        if (center == null) return "Nejdřív připrav arénu: /uhc prepare";
        int size = plugin.value(Setting.BORDER_START);
        if (size > center.size()) return "Aréna je připravená jen pro hranici " + center.size() + ". Spusť znovu /uhc prepare.";

        List<Player> players = new ArrayList<>();
        List<String> unready = new ArrayList<>();
        for (UUID id : plugin.signed.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) continue; // odpojený se prostě nezúčastní
            players.add(player);
            String reason = unready(player, target);
            if (reason != null) unready.add(player.getName() + " (" + reason + ")");
        }
        if (players.size() < 2) return "Na start musí být přihlášení alespoň dva přítomní hráči.";
        if (!unready.isEmpty()) return "Není připraven: " + String.join(", ", unready) + ". Věci, XP a efekty smaže /uhc clean.";

        ffa = plugin.ffa();
        List<Side> planned = new ArrayList<>();
        if (ffa) {
            for (Player player : players) planned.add(new Side(null, "§e" + player.getName() + "§r", List.of(player.getUniqueId())));
        } else {
            String error = makeTeams(players, planned);
            if (error != null) return error;
        }
        List<Location> spawns = plugin.arena.scatter(target, center, size, planned.size());
        if (spawns == null) return "V aréně není dost pevné země pro všechny spawny. Zkus /uhc prepare new.";
        Collections.shuffle(spawns);

        world = target;
        sides.addAll(planned);
        for (Side side : sides) {
            for (UUID id : side.members) sideOf.put(id, side);
            alive.addAll(side.members);
        }
        pvp = false;
        graceTotal = grace = plugin.value(Setting.GRACE);
        shrink = plugin.value(Setting.SHRINK);
        finalSize = plugin.value(Setting.BORDER_END);
        active = true;
        try {
            takeBorder(center, size);
            takeLocator();
            board = createBoard();
            world.setTime(1000L);
            world.setStorm(false);
            world.setThundering(false);
            for (int i = 0; i < sides.size(); i++) {
                List<UUID> members = sides.get(i).members;
                for (int k = 0; k < members.size(); k++) place(Bukkit.getPlayer(members.get(k)), Arena.beside(spawns.get(i), k));
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Start selhal", e);
            finish();
            return "Start selhal: " + e.getMessage();
        }
        for (Player player : world.getPlayers()) if (!participant(player)) watch(player);

        bar = Bukkit.createBossBar("UHC", BarColor.GREEN, BarStyle.SOLID);
        announce("UHC začíná" + (ffa ? ", každý sám za sebe! Hráčů: " + sides.size() : "! " + score())
                + ". Jeden život, bez přirozeného léčení. Dlouhé odpojení = vyřazení." + (grace > 0 ? " PvP za " + Setting.time(grace) + "." : ""));
        if (!ffa) tellTeams();
        if (plugin.on(Setting.SHOW_HEALTH)) {
            // Klient dostane zdraví až při změně, proto ho po startu jednou nepatrně pohneme.
            Bukkit.getScheduler().runTaskLater(plugin, () -> nudge(-0.1), 5L);
            Bukkit.getScheduler().runTaskLater(plugin, () -> nudge(0), 10L);
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 1L, 20L);
        return "Zápas spuštěn.";
    }

    private static String unready(Player player, World target) {
        if (player.isDead()) return "je mrtvý";
        if (player.getWorld() != target) return "není ve světě UHC";
        if (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE) return "herní režim";
        if (!player.getInventory().isEmpty() || !player.getItemOnCursor().getType().isAir()) return "má věci";
        if (player.getLevel() != 0 || player.getExp() != 0f) return "má XP";
        return player.getActivePotionEffects().isEmpty() ? null : "má efekt";
    }

    private String makeTeams(List<Player> players, List<Side> result) {
        int count = plugin.value(Setting.TEAMS);
        int limit = plugin.value(Setting.TEAM_SIZE);
        if (players.size() > count * limit) {
            return "Hráčů je " + players.size() + ", ale do týmů se vejde " + count * limit + ". Zvyš počet týmů nebo jejich velikost v /uhc settings.";
        }
        Map<TeamColor, List<UUID>> teams = new EnumMap<>(TeamColor.class);
        for (int i = 0; i < count; i++) teams.put(TeamColor.values()[i], new ArrayList<>());
        List<UUID> free = new ArrayList<>();
        for (Player player : players) {
            TeamColor wanted = plugin.signed.get(player.getUniqueId());
            (teams.containsKey(wanted) ? teams.get(wanted) : free).add(player.getUniqueId());
        }
        Collections.shuffle(free);
        for (UUID id : free) smallest(teams.values()).add(id);
        if (plugin.on(Setting.AUTO_BALANCE)) {
            while (largest(teams.values()).size() - smallest(teams.values()).size() > 1) {
                List<UUID> from = largest(teams.values());
                smallest(teams.values()).add(from.remove(from.size() - 1));
            }
        }
        if (largest(teams.values()).size() > limit) return "Některý tým má víc než " + limit + " hráčů. Zapni vyrovnání týmů nebo zvyš jejich velikost.";
        teams.forEach((team, members) -> {
            if (!members.isEmpty()) result.add(new Side(team, team.label(), members));
        });
        return result.size() < 2 ? "Hráči musí být aspoň ve dvou týmech." : null;
    }

    private static List<UUID> smallest(Collection<List<UUID>> teams) {
        return Collections.min(teams, Comparator.comparingInt(List::size));
    }

    private static List<UUID> largest(Collection<List<UUID>> teams) {
        return Collections.max(teams, Comparator.comparingInt(List::size));
    }

    private Scoreboard createBoard() {
        Scoreboard created = Bukkit.getScoreboardManager().getNewScoreboard();
        for (Side side : sides) {
            if (side.team == null) continue;
            Team team = created.registerNewTeam(side.team.id());
            team.setColor(side.team.color);
            team.setAllowFriendlyFire(plugin.on(Setting.FRIENDLY_FIRE));
            for (UUID id : side.members) team.addEntry(Bukkit.getPlayer(id).getName());
        }
        if (plugin.on(Setting.SHOW_HEALTH)) {
            created.registerNewObjective("uhc_tab", Criteria.HEALTH, "HP", RenderType.HEARTS).setDisplaySlot(DisplaySlot.PLAYER_LIST);
            created.registerNewObjective("uhc_name", Criteria.HEALTH, "§c❤", RenderType.INTEGER).setDisplaySlot(DisplaySlot.BELOW_NAME);
        }
        return created;
    }

    /** Přesune hráče na spawn a dá mu stejné podmínky jako ostatním. */
    private void place(Player player, Location spawn) {
        player.closeInventory();
        player.leaveVehicle();
        if (!player.teleport(spawn)) throw new IllegalStateException("přesun hráče " + player.getName() + " selhal");
        player.setGameMode(GameMode.SURVIVAL);
        player.setFallDistance(0);
        player.setFoodLevel(20);
        player.setHealth(player.getMaxHealth());
        player.setSaturation(5f);
        player.setExhaustion(0f);
        player.setFireTicks(0);
        player.setFreezeTicks(0);
        player.setRemainingAir(player.getMaximumAir());
        player.setScoreboard(board);
        int food = plugin.value(Setting.FOOD);
        if (food > 0) player.getInventory().addItem(new ItemStack(Material.COOKED_BEEF, food));
    }

    private void tellTeams() {
        for (Side side : sides) {
            for (UUID id : side.members) {
                Player player = Bukkit.getPlayer(id);
                if (player == null) continue;
                TeamColor wanted = plugin.signed.get(id);
                plugin.tell(player, (wanted == null || wanted == side.team ? "Tvůj tým: " : "Pro vyrovnání hraješ za tým: ") + side.label);
            }
        }
    }

    // ---------------------------------------------------------------- průběh

    private void second() {
        if (!active) return;
        for (Player player : recipients()) {
            bar.addPlayer(player);
            if (player.getScoreboard() != board) player.setScoreboard(board);
        }
        if (!pvp) {
            if (grace > 0) {
                if (grace < graceTotal && (grace == 60 || grace == 30 || grace == 10 || grace <= 3)) announce("PvP začne za " + grace + " s.");
                show(BarColor.GREEN, grace / (double) graceTotal, "PvP za " + Setting.time(grace) + "   " + score());
                grace--;
                return;
            }
            enablePvp();
        }
        int size = (int) Math.round(world.getWorldBorder().getSize());
        long left = shrinkEnds - System.nanoTime() / 1_000_000;
        if (left > 0) {
            show(BarColor.YELLOW, left / (shrink * 1000.0), "Hranice " + size + " → " + finalSize + " (" + Setting.time(left / 1000) + ")   " + score());
            return;
        }
        show(BarColor.RED, 1, "Finále, hranice " + size + "   " + score());
        if (plugin.on(Setting.FINAL_GLOW)) {
            for (Player player : living()) player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 40, 0, true, false));
        }
    }

    private void show(BarColor color, double progress, String title) {
        bar.setColor(color);
        bar.setProgress(Math.max(0, Math.min(1, progress)));
        bar.setTitle(title);
    }

    private void enablePvp() {
        pvp = true;
        shrinkEnds = System.nanoTime() / 1_000_000 + shrink * 1000L;
        world.getWorldBorder().setSize(finalSize, shrink);
        announce("PvP je aktivní! Hranice se zmenší na " + finalSize + " bloků za " + Setting.time(shrink) + ".");
        if (!plugin.on(Setting.FINAL_HEAL)) return;
        missedHeal.addAll(away.keySet());
        for (Player player : living()) heal(player);
        announce("Poslední léčení: všichni mají plné životy. Dál už jen zlatá jablka" + (plugin.on(Setting.GOLDEN_HEADS) ? " a hlavy." : "."));
    }

    private static void heal(Player player) {
        player.setHealth(player.getMaxHealth());
        player.setFoodLevel(20);
    }

    private void nudge(double change) {
        for (Player player : living()) {
            if (player.getHealth() >= player.getMaxHealth() - 0.2) player.setHealth(player.getMaxHealth() + change);
        }
    }

    List<Player> living() {
        List<Player> result = new ArrayList<>();
        for (UUID id : alive) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && !player.isDead()) result.add(player);
        }
        return result;
    }

    private long count(Side side) {
        return side.members.stream().filter(alive::contains).count();
    }

    private String score() {
        if (ffa) return "Živých: " + alive.size();
        List<String> parts = new ArrayList<>();
        for (Side side : sides) parts.add(side.team.color + "" + count(side));
        return String.join(" §f: ", parts) + "§r";
    }

    String status() {
        if (ffa) return "Zápas běží, každý sám za sebe. Živých " + alive.size() + " z " + sides.size() + ".";
        List<String> parts = new ArrayList<>();
        for (Side side : sides) parts.add(side.label + " " + count(side) + "/" + side.members.size());
        return "Zápas běží. Živí: " + String.join(", ", parts);
    }

    /** World.getPlayers() vynechá hráče na obrazovce smrti, proto přidáme i účastníky. */
    private Set<Player> recipients() {
        Set<Player> all = new LinkedHashSet<>(world.getPlayers());
        for (UUID id : sideOf.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) all.add(player);
        }
        return all;
    }

    void announce(String text) {
        for (Player player : recipients()) plugin.tell(player, text);
        plugin.getLogger().info(text.replaceAll("§.", ""));
    }

    boolean teamChat(Player sender, String text) {
        Side side = active && !ffa ? sideOf.get(sender.getUniqueId()) : null;
        if (side == null) return false;
        boolean dead = !alive(sender);
        for (UUID id : side.members) {
            Player target = Bukkit.getPlayer(id);
            if (target != null && !(dead && alive.contains(id))) target.sendMessage("§7[" + side.label + "§7] §f" + sender.getName() + ": " + text);
        }
        return true;
    }

    // ---------------------------------------------------------------- vyřazení a odpojení

    void out(Player player) {
        if (!active || !alive.remove(player.getUniqueId())) return;
        announce(player.getName() + " vypadl. " + (ffa ? "Zbývá hráčů: " + alive.size() : "Zbývá " + score()) + ".");
        // O tick později, aby dva zabití zároveň skončili remízou.
        Bukkit.getScheduler().runTask(plugin, this::checkWinner);
    }

    private void checkWinner() {
        if (!active) return;
        List<Side> left = sides.stream().filter(side -> count(side) > 0).toList();
        if (left.size() > 1) return;
        if (left.isEmpty()) announce("Remíza!");
        else announce((ffa ? "Vítězí " : "Vítězí tým ") + left.get(0).label + "!");
        finish();
    }

    /** Účastník se odpojil. Živému běží čas na návrat, součet za celý zápas je omezený. */
    void left(Player player) {
        if (!alive(player)) return;
        UUID id = player.getUniqueId();
        player.closeInventory(); // vrátí věci z kurzoru a craftění do inventáře
        Location place = player.getLocation();
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && !item.getType().isAir()) items.add(item.clone());
        }
        long rest = plugin.value(Setting.RECONNECT) * 1000L - used.getOrDefault(id, 0L);
        if (rest < 1000) {
            expire(player, place, items);
            return;
        }
        BukkitTask timeout = Bukkit.getScheduler().runTaskLater(plugin, () -> expire(player, place, items), rest / 50);
        away.put(id, new Away(System.nanoTime(), timeout));
        announce(player.getName() + " se odpojil. Na návrat zbývá " + rest / 1000 + " s, pak vypadne.");
    }

    private void expire(Player player, Location place, List<ItemStack> items) {
        UUID id = player.getUniqueId();
        away.remove(id);
        if (!active || !alive.contains(id)) return;
        dropped.add(id);
        for (ItemStack item : items) {
            if (!item.containsEnchantment(Enchantment.VANISHING_CURSE)) place.getWorld().dropItemNaturally(place, item);
        }
        out(player);
    }

    void joined(Player player) {
        UUID id = player.getUniqueId();
        if (dropped.remove(id)) {
            player.getInventory().clear();
            player.setItemOnCursor(null);
            player.setLevel(0);
            player.setExp(0f);
            // Po konci zápasu patří do lobby jako ostatní, ne k věcem, které mu vypadly.
            if (!active && plugin.world() != null) player.teleport(Arena.lobby(plugin.world()));
        }
        if (!active) {
            release(player);
            return;
        }
        Away gone = away.remove(id);
        if (gone != null) {
            gone.timeout.cancel();
            used.merge(id, (System.nanoTime() - gone.since) / 1_000_000, Long::sum);
            if (missedHeal.remove(id)) heal(player);
            announce(player.getName() + " je zpět ve hře.");
        } else if (participant(player) || player.getWorld() == world) {
            watch(player);
        }
    }

    // ---------------------------------------------------------------- diváci

    private NamespacedKey watcherKey() {
        return new NamespacedKey(plugin, "watcher");
    }

    /** Vyřazený nebo příchozí hráč jen kouká. Kdo už je v creative nebo spectatoru a nehraje, zůstane, jak je. */
    void watch(Player player) {
        if (!active || !player.isOnline() || player.isDead() || alive(player)) return;
        boolean played = participant(player);
        if (!played && (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR)) return;
        // Značka je uložená u hráče, takže se režim vrátí i po pádu serveru.
        player.getPersistentDataContainer().set(watcherKey(), PersistentDataType.BYTE, (byte) 1);
        if (player.getWorld() != world) player.teleport(Arena.lobby(world));
        player.setGameMode(GameMode.SPECTATOR);
        plugin.tell(player, played ? "Jsi vyřazený, do konce zápasu jen sleduješ." : "Zápas běží, do konce jsi divák.");
    }

    /** Vrátí diváka po zápase do hry v lobby. */
    void release(Player player) {
        if (active || player.isDead() || !player.getPersistentDataContainer().has(watcherKey(), PersistentDataType.BYTE)) return;
        player.getPersistentDataContainer().remove(watcherKey());
        World target = plugin.world();
        if (target != null) player.teleport(Arena.lobby(target));
        player.setFallDistance(0);
        player.setGameMode(GameMode.SURVIVAL);
    }

    // ---------------------------------------------------------------- konec

    void finish() {
        if (!active) return;
        Set<Player> everyone = recipients();
        Set<UUID> survivors = new HashSet<>(alive);
        active = false;
        Bukkit.getScheduler().cancelTasks(plugin);
        restoreWorld();
        if (bar != null) bar.removeAll();
        for (Player player : everyone) {
            player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            if (!player.isDead() && survivors.contains(player.getUniqueId())) {
                player.leaveVehicle();
                player.removePotionEffect(PotionEffectType.GLOWING);
                player.setFallDistance(0);
                player.teleport(Arena.lobby(world));
            } else release(player);
        }
        away.clear();
        used.clear();
        missedHeal.clear();
        sides.clear();
        sideOf.clear();
        alive.clear();
        bar = null;
        board = null;
        world = null;
    }

    /** Původní hranice světa se uloží na disk, aby se vrátila i po pádu serveru. */
    private void takeBorder(Arena.Center center, int size) {
        var border = world.getWorldBorder();
        plugin.getConfig().set("old-border", List.of(border.getCenter().getX(), border.getCenter().getZ(), border.getSize()));
        plugin.saveConfig();
        border.setCenter(center.x(), center.z());
        border.setSize(size);
    }

    /** Od 1.21.6 ukazuje lišta zkušeností směr ke všem hráčům. Jméno pravidla se mezi verzemi liší. */
    @SuppressWarnings("deprecation")
    private void takeLocator() {
        for (String rule : world.getGameRules()) {
            if (!rule.replace("_", "").toLowerCase(Locale.ROOT).endsWith("locatorbar")) continue;
            plugin.getConfig().set("old-locator", rule + " " + world.getGameRuleValue(rule));
            plugin.saveConfig();
            world.setGameRuleValue(rule, String.valueOf(plugin.on(Setting.LOCATOR)));
        }
    }

    @SuppressWarnings("deprecation")
    private void restoreLocator(World target) {
        String[] old = plugin.getConfig().getString("old-locator", "").split(" ");
        if (old.length != 2) return;
        target.setGameRuleValue(old[0], old[1]);
        plugin.getConfig().set("old-locator", null);
    }

    void restoreWorld() {
        List<Double> old = plugin.getConfig().getDoubleList("old-border");
        World target = world != null ? world : plugin.world();
        if (old.size() != 3 || target == null) return;
        restoreLocator(target);
        target.getWorldBorder().setCenter(old.get(0), old.get(1));
        target.getWorldBorder().setSize(old.get(2));
        plugin.getConfig().set("old-border", null);
        plugin.saveConfig();
    }
}
