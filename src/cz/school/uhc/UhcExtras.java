package cz.school.uhc;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.RenderType;

/**
 * Běžná UHC pravidla nad původním pluginem. V UhcPlugin se volají takto:
 *  - onEnable():     první řádek -> UhcExtras.enable(this);
 *  - onCommand():    první řádek -> if (UhcExtras.command(this, sender, args)) return true;
 *  - onTabComplete():výsledek    -> return UhcExtras.tab(list, sender, args);
 *  - setSpawn():     první řádek -> UhcExtras.clearPlants(player);
 *  - enablePvp():    první řádek -> UhcExtras.pvpStarted(this);
 * Z MatchFixes: reset() volá started(), clear() volá stopped().
 */
final class UhcExtras implements Listener {
    private static final String TAG = "§6[UHC] §r";
    private static final Set<Material> GROUND = Set.of(Material.GRASS_BLOCK, Material.DIRT, Material.COARSE_DIRT,
            Material.PODZOL, Material.MYCELIUM, Material.SAND, Material.RED_SAND, Material.STONE, Material.SNOW_BLOCK,
            Material.TERRACOTTA, Material.SANDSTONE, Material.GRAVEL);

    private static UhcPlugin plugin;
    private static NamespacedKey headKey;
    private static BossBar bar;
    private static boolean running;
    private static int graceTotal;
    private static long shrinkEnds;
    private static boolean preparing;

    private UhcExtras() {}

    // ---------------------------------------------------------------- napojení

    static void enable(UhcPlugin owner) {
        plugin = owner;
        headKey = new NamespacedKey(owner, "golden_head");
        Bukkit.getPluginManager().registerEvents(new UhcExtras(), owner);
        Bukkit.removeRecipe(headKey);
        if (on("golden-heads")) {
            ShapedRecipe recipe = new ShapedRecipe(headKey, goldenHead());
            recipe.shape("GGG", "GHG", "GGG");
            recipe.setIngredient('G', Material.GOLD_INGOT);
            recipe.setIngredient('H', Material.PLAYER_HEAD);
            Bukkit.addRecipe(recipe);
        }
    }

    /** Volá se pro každého hráče při startu, po přesunu na spawn. */
    static void started(Player player) {
        int food = Math.max(0, Math.min(64, plugin.getConfig().getInt("starter-food", 10)));
        if (food > 0) player.getInventory().addItem(new ItemStack(Material.COOKED_BEEF, food));
        if (running) return;
        running = true;
        graceTotal = Math.max(1, plugin.grace);
        shrinkEnds = 0;
        if (on("show-health")) {
            var list = plugin.matchBoard.registerNewObjective("uhc_tab", Criteria.HEALTH, "HP", RenderType.HEARTS);
            list.setDisplaySlot(DisplaySlot.PLAYER_LIST);
            var below = plugin.matchBoard.registerNewObjective("uhc_name", Criteria.HEALTH, "§c❤", RenderType.INTEGER);
            below.setDisplaySlot(DisplaySlot.BELOW_NAME);
            // Klient dostane zdraví až při změně, proto ho po startu jednou nepatrně pohneme.
            Bukkit.getScheduler().runTaskLater(plugin, () -> nudge(-0.1), 5L);
            Bukkit.getScheduler().runTaskLater(plugin, () -> nudge(0), 10L);
        }
        bar = Bukkit.createBossBar("UHC", BarColor.GREEN, BarStyle.SOLID);
        Bukkit.getScheduler().runTaskTimer(plugin, UhcExtras::second, 1L, 20L);
    }

    static void stopped() {
        running = false;
        if (bar != null) bar.removeAll();
        bar = null;
    }

    static void pvpStarted(UhcPlugin owner) {
        shrinkEnds = System.nanoTime() / 1_000_000 + owner.shrink * 1000L;
        if (!on("final-heal")) return;
        for (Player player : living()) {
            player.setHealth(player.getMaxHealth());
            player.setFoodLevel(20);
        }
        owner.announce("Poslední léčení: všichni mají plné životy. Dál už jen zlatá jablka a hlavy.");
    }

    private static boolean on(String key) {
        return plugin.getConfig().getBoolean(key, true);
    }

    private static List<Player> living() {
        List<Player> result = new ArrayList<>();
        for (UUID id : plugin.roster.members()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && !player.isDead() && plugin.roster.alive(id)) result.add(player);
        }
        return result;
    }

    private static void nudge(double change) {
        for (Player player : living()) {
            if (player.getHealth() >= player.getMaxHealth() - 0.2) player.setHealth(player.getMaxHealth() + change);
        }
    }

    private static void second() {
        if (!plugin.roster.active() || bar == null) return;
        for (Player player : MatchFixes.recipients(plugin.arena, plugin.roster)) bar.addPlayer(player);
        String score = "§c" + plugin.roster.alive(Roster.Team.RED) + " §f: §9" + plugin.roster.alive(Roster.Team.BLUE);
        int size = (int) Math.round(plugin.arena.getWorldBorder().getSize());
        long left = shrinkEnds - System.nanoTime() / 1_000_000;
        if (plugin.grace > 0) {
            show(BarColor.GREEN, plugin.grace / (double) graceTotal, "PvP za " + time(plugin.grace) + "   " + score);
        } else if (left > 0) {
            show(BarColor.YELLOW, left / (plugin.shrink * 1000.0),
                    "Hranice " + size + " → " + plugin.finalSize + " (" + time(left / 1000) + ")   " + score);
        } else {
            show(BarColor.RED, 1, "Finále, hranice " + size + "   " + score);
            if (on("final-glow")) {
                for (Player player : living()) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 40, 0, true, false));
                }
            }
        }
    }

    private static void show(BarColor color, double progress, String title) {
        bar.setColor(color);
        bar.setProgress(Math.max(0, Math.min(1, progress)));
        bar.setTitle(title);
    }

    private static String time(long seconds) {
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    // ---------------------------------------------------------------- příkazy

    static boolean command(UhcPlugin owner, CommandSender sender, String[] args) {
        if (args.length == 0) return false;
        String action = args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "rules" -> rules(sender);
            case "team", "t" -> teamChat(sender, args);
            case "prepare", "clean" -> {
                if (!sender.hasPermission("uhc.admin")) sender.sendMessage(TAG + "Pouze pro pořadatele.");
                else if (owner.roster.active()) sender.sendMessage(TAG + "Zápas už běží.");
                else if (action.equals("clean")) clean(sender);
                else prepare(sender);
            }
            default -> { return false; }
        }
        return true;
    }

    static List<String> tab(List<String> list, CommandSender sender, String[] args) {
        if (args.length != 1) return list;
        List<String> result = new ArrayList<>(list);
        List<String> mine = sender.hasPermission("uhc.admin") ? List.of("rules", "team", "prepare", "clean") : List.of("rules", "team");
        for (String name : mine) if (name.startsWith(args[0].toLowerCase(Locale.ROOT))) result.add(name);
        return result;
    }

    private static void rules(CommandSender sender) {
        var config = plugin.getConfig();
        sender.sendMessage(TAG + "§ePravidla");
        sender.sendMessage("• Jeden život. Vyhrává tým, který zůstane poslední.");
        sender.sendMessage("• Životy se samy neléčí. Léčí zlaté jablko" + (on("golden-heads") ? " a zlatá hlava (8 zlata kolem hlavy zabitého hráče)." : "."));
        sender.sendMessage("• PvP začne po " + time(config.getInt("grace-seconds")) + ". Do té doby ani láva a oheň na soupeře.");
        sender.sendMessage("• Hranice se pak zmenší z " + config.getInt("border-start") + " na " + config.getInt("border-end") + " bloků.");
        sender.sendMessage("• Odpojený smíš být celkem " + config.getInt("reconnect-seconds", 120) + " s za zápas.");
        sender.sendMessage("• Nether je vypnutý. Zakázané jsou cheaty, x-ray a koukání soupeři na monitor.");
        sender.sendMessage("• Netěž naslepo pod y=32, jeskyně jsou v pořádku. Mrtví neradí živým.");
    }

    private static void teamChat(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return;
        Roster.Team team = plugin.roster.team(player.getUniqueId());
        if (team == null || args.length < 2) {
            player.sendMessage(TAG + (team == null ? "Nejsi v týmu." : "Použití: /uhc team <zpráva>"));
            return;
        }
        boolean dead = plugin.roster.active() && !plugin.roster.alive(player.getUniqueId());
        String text = "§7[" + UhcPlugin.label(team) + "§7] §f" + player.getName() + ": " + String.join(" ", List.of(args).subList(1, args.length));
        for (UUID id : plugin.roster.members()) {
            Player target = Bukkit.getPlayer(id);
            if (target == null || plugin.roster.team(id) != team) continue;
            if (dead && plugin.roster.alive(id)) continue;
            target.sendMessage(text);
        }
    }

    private static void clean(CommandSender sender) {
        int count = 0;
        for (UUID id : plugin.roster.members()) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || player.isDead()) continue;
            player.closeInventory();
            player.leaveVehicle();
            player.getInventory().clear();
            player.setItemOnCursor(null);
            for (PotionEffect effect : player.getActivePotionEffects()) player.removePotionEffect(effect.getType());
            player.setLevel(0);
            player.setExp(0f);
            player.setGameMode(GameMode.SURVIVAL);
            player.setFlying(false);
            count++;
        }
        sender.sendMessage(TAG + "Vyčištěno přihlášených hráčů: " + count + ". Můžeš dát /uhc start.");
    }

    // ---------------------------------------------------------------- příprava světa

    /** Tráva a květiny pod nohama by jinak bránily uložení spawnu. */
    static void clearPlants(Player player) {
        if (player.getWorld() == plugin.configuredWorld() && !plugin.roster.active()) clearPlants(player.getLocation().getBlock());
    }

    private static void clearPlants(Block feet) {
        for (Block block : List.of(feet.getRelative(0, 1, 0), feet)) {
            if (!block.getType().isAir() && block.isPassable() && !block.isLiquid()) block.setType(Material.AIR, false);
        }
    }

    private static void prepare(CommandSender sender) {
        World world = plugin.configuredWorld();
        if (world == null || preparing) {
            sender.sendMessage(TAG + (preparing ? "Příprava už běží." : "Svět z config.yml není načtený."));
            return;
        }
        int size = Math.max(50, Math.min(100_000, plugin.getConfig().getInt("border-start", 1000)));
        int apart = Math.max(6, Math.min(150, size * 3 / 20));
        sender.sendMessage(TAG + "Hledám pevninu pro oba týmy…");
        Location origin = world.getSpawnLocation();
        for (int ring = 0; ring <= 60; ring++) {
            for (int[] step : ring(ring)) {
                int x = origin.getBlockX() + step[0] * 64;
                int z = origin.getBlockZ() + step[1] * 64;
                if (!landAround(world, x, z, size, apart)) continue;
                Location red = spot(world, x - apart, z);
                Location blue = red == null ? null : spot(world, x + apart, z);
                if (blue == null) continue;
                red.setYaw(-90f);
                blue.setYaw(90f);
                save(Roster.Team.RED, red, world);
                save(Roster.Team.BLUE, blue, world);
                plugin.saveConfig();
                int centerX = (red.getBlockX() + blue.getBlockX()) / 2;
                int centerZ = (red.getBlockZ() + blue.getBlockZ()) / 2;
                Location lobby = spot(world, centerX, centerZ);
                if (lobby != null) world.setSpawnLocation(lobby);
                sender.sendMessage(TAG + "Spawny uloženy: červení " + at(red) + ", modří " + at(blue) + ". Střed " + centerX + " " + centerZ + ".");
                new Pregen(sender, world, centerX, centerZ, size / 2 + 96).start();
                return;
            }
        }
        sender.sendMessage(TAG + "Vhodná pevnina poblízku není. Zkus jiný seed.");
    }

    private static String at(Location l) {
        return l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ();
    }

    private static void save(Roster.Team team, Location place, World world) {
        plugin.getConfig().set(UhcPlugin.key(team), place);
        plugin.getConfig().set(UhcPlugin.key(team) + "-world-id", world.getUID().toString());
    }

    private static List<int[]> ring(int r) {
        List<int[]> result = new ArrayList<>();
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) if (Math.max(Math.abs(x), Math.abs(z)) == r) result.add(new int[] {x, z});
        }
        return result;
    }

    /** Biomy se počítají ze seedu, takže se tu negeneruje žádný chunk. */
    private static boolean landAround(World world, int x, int z, int size, int apart) {
        for (int dx = -40; dx <= 40; dx += 20) {
            for (int dz = -40; dz <= 40; dz += 20) if (wet(world, x + dx, z + dz)) return false;
        }
        if (wet(world, x - apart, z) || wet(world, x + apart, z)) return false;
        int water = 0;
        for (int i = 0; i < 10; i++) {
            for (int j = 0; j < 10; j++) {
                if (wet(world, x - size / 2 + size * i / 9, z - size / 2 + size * j / 9)) water++;
            }
        }
        return water <= 25;
    }

    private static boolean wet(World world, int x, int z) {
        String biome = world.getComputedBiome(x, 64, z).getKey().getKey();
        return biome.contains("ocean") || biome.contains("river") || biome.contains("swamp");
    }

    private static Location spot(World world, int x, int z) {
        for (int r = 0; r <= 12; r++) {
            for (int[] step : ring(r)) {
                Block ground = world.getHighestBlockAt(x + step[0] * 4, z + step[1] * 4, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                if (!GROUND.contains(ground.getType()) || !flat(ground)) continue;
                Block feet = ground.getRelative(0, 1, 0);
                clearPlants(feet);
                Location place = feet.getLocation().add(0.5, 0, 0.5);
                if (plugin.safe(place, world)) return place;
            }
        }
        return null;
    }

    private static boolean flat(Block ground) {
        for (int[] d : new int[][] {{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
            Block near = ground.getWorld().getHighestBlockAt(ground.getX() + d[0], ground.getZ() + d[1], HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if (near.isLiquid() || Math.abs(near.getY() - ground.getY()) > 3) return false;
        }
        return true;
    }

    /** Vygeneruje celou arénu dopředu, ať se server neseká při rozběhnutí 30 hráčů. */
    private static final class Pregen {
        private final CommandSender sender;
        private final World world;
        private final int minX, minZ, width, total;
        private int next, done, reported;

        Pregen(CommandSender sender, World world, int x, int z, int radius) {
            this.sender = sender;
            this.world = world;
            minX = (x - radius) >> 4;
            minZ = (z - radius) >> 4;
            width = ((x + radius) >> 4) - minX + 1;
            total = width * width;
        }

        void start() {
            preparing = true;
            say("Generuju arénu: " + total + " chunků. Počkej na hlášku Hotovo.");
            for (int i = 0; i < 24; i++) more();
        }

        private void more() {
            if (next >= total || !plugin.isEnabled()) return;
            int index = next++;
            world.getChunkAtAsync(minX + index % width, minZ + index / width, true).whenComplete((chunk, error) -> {
                done++;
                int percent = done * 100 / total;
                if (done == total) {
                    preparing = false;
                    say("Hotovo, svět je připravený. Přihlaste se: /uhc join red | blue");
                } else if (percent >= reported + 10) {
                    reported = percent - percent % 10;
                    say("Generování " + reported + " %");
                }
                more();
            });
        }

        private void say(String text) {
            sender.sendMessage(TAG + text);
            if (sender != Bukkit.getConsoleSender()) plugin.getLogger().info(text);
        }
    }

    // ---------------------------------------------------------------- pravidla za hry

    private static ItemStack goldenHead() {
        ItemStack item = new ItemStack(Material.GOLDEN_APPLE);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§6Zlatá hlava");
        meta.setLore(List.of("§7Vyléčí 4 srdce"));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(headKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void head(PlayerDeathEvent event) {
        Player player = event.getEntity();
        Player killer = player.getKiller();
        if (!on("golden-heads") || killer == null || killer == player || !plugin.participant(player)) return;
        if (!plugin.roster.alive(player.getUniqueId())) return;
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(player);
        head.setItemMeta(meta);
        event.getDrops().add(head);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void eat(PlayerItemConsumeEvent event) {
        ItemMeta meta = event.getItem().getItemMeta();
        if (meta == null || !meta.getPersistentDataContainer().has(headKey, PersistentDataType.BYTE)) return;
        Player player = event.getPlayer();
        // Regenerace II na 10 s = 8 HP; obyčejné jablko má 5 s.
        Bukkit.getScheduler().runTask(plugin, () -> player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 200, 1)));
    }

    /** Během ochrany nejde soupeře upálit lávou, ohněm ani TNT. Dál než 10 bloků je vše povolené. */
    private static boolean trap(Player player, Block block) {
        if (player == null || plugin.grace <= 0 || !plugin.participant(player) || block.getWorld() != plugin.arena) return false;
        Roster.Team team = plugin.roster.team(player.getUniqueId());
        for (Player other : living()) {
            if (plugin.roster.team(other.getUniqueId()) == team || other.getWorld() != block.getWorld()) continue;
            if (other.getLocation().distanceSquared(block.getLocation()) <= 100) {
                player.sendMessage(TAG + "Do začátku PvP tohle u soupeře nejde.");
                return true;
            }
        }
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void lava(PlayerBucketEmptyEvent event) {
        if (event.getBucket() == Material.LAVA_BUCKET && trap(event.getPlayer(), event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void fire(BlockIgniteEvent event) {
        if (trap(event.getPlayer(), event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void tnt(BlockPlaceEvent event) {
        if (event.getBlock().getType() == Material.TNT && trap(event.getPlayer(), event.getBlock())) event.setCancelled(true);
    }

    /** Vyřazení si píšou jen mezi sebou, aby neprozrazovali polohu živých. */
    @EventHandler(ignoreCancelled = true)
    public void chat(AsyncChatEvent event) {
        Player sender = event.getPlayer();
        if (!plugin.participant(sender) || plugin.roster.alive(sender.getUniqueId())) return;
        event.viewers().removeIf(viewer -> viewer instanceof Player player && plugin.participant(player) && plugin.roster.alive(player.getUniqueId()));
        sender.sendActionBar(net.kyori.adventure.text.Component.text("Píšeš jen vyřazeným."));
    }
}
