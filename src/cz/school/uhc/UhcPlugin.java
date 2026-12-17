package cz.school.uhc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;

/** Příkazy, přihlášky a nastavení. Průběh zápasu je v Match, pravidla v MatchListener. */
public final class UhcPlugin extends JavaPlugin {
    static final String ADMIN = "uhc.admin";
    static final String TAG = "§6[UHC] §r";

    /** Přihlášení hráči, platí i pro další kola. Hodnota null = tým se přidělí při startu. */
    final Map<UUID, TeamColor> signed = new LinkedHashMap<>();
    final Arena arena = new Arena(this);
    final Match match = new Match(this);
    private final SettingsMenu menu = new SettingsMenu(this);

    @Override
    public void onEnable() {
        saveDefaultConfig();
        match.restoreWorld();
        MatchListener listener = new MatchListener(this);
        listener.addRecipe();
        Bukkit.getPluginManager().registerEvents(listener, this);
        Bukkit.getPluginManager().registerEvents(menu, this);
    }

    @Override
    public void onDisable() {
        match.finish();
    }

    // ---------------------------------------------------------------- nastavení

    int value(Setting setting) {
        return setting.get(getConfig());
    }

    boolean on(Setting setting) {
        return value(setting) == 1;
    }

    boolean ffa() {
        return value(Setting.MODE) == 1;
    }

    /** Uloží hodnotu. Vrátí důvod, proč to nejde, nebo null. */
    String change(Setting setting, int value) {
        String error = locked();
        if (error != null) return error;
        if (setting == Setting.BORDER_START && value < value(Setting.BORDER_END)) return "Začátek hranice nemůže být menší než konec.";
        if (setting == Setting.BORDER_END && value > value(Setting.BORDER_START)) return "Konec hranice nemůže být větší než začátek.";
        setting.put(getConfig(), value);
        saveConfig();
        return null;
    }

    String reset() {
        String error = locked();
        if (error != null) return error;
        for (Setting setting : Setting.values()) setting.put(getConfig(), setting.standard);
        saveConfig();
        return null;
    }

    private String locked() {
        if (match.active()) return "Během zápasu se nastavení nemění.";
        return arena.preparing() ? "Počkej, až se vygeneruje aréna." : null;
    }

    // ---------------------------------------------------------------- pomůcky

    World world() {
        String name = getConfig().getString("world", "").trim();
        return name.isEmpty() ? null : Bukkit.getWorld(name);
    }

    void tell(CommandSender target, String text) {
        target.sendMessage(TAG + text);
    }

    // ---------------------------------------------------------------- příkazy

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "join" -> join(sender, args);
            case "leave" -> leave(sender);
            case "status" -> status(sender);
            case "rules" -> rules(sender);
            case "team", "t" -> teamChat(sender, args);
            case "settings", "set", "prepare", "clean", "start", "stop" -> {
                if (sender.hasPermission(ADMIN)) admin(sender, action, args);
                else tell(sender, "Pouze pro pořadatele.");
            }
            default -> { return false; }
        }
        return true;
    }

    private void admin(CommandSender sender, String action, String[] args) {
        if (action.equals("stop")) {
            if (match.active()) match.announce("Pořadatel ukončil zápas.");
            match.finish();
            signed.clear();
            tell(sender, "Zápas i přihlášky byly zrušeny.");
            return;
        }
        if (match.active()) {
            tell(sender, "Zápas už běží.");
            return;
        }
        switch (action) {
            case "settings" -> {
                if (sender instanceof Player player) menu.open(player);
                else listSettings(sender);
            }
            case "set" -> set(sender, args);
            case "prepare" -> prepare(sender, args);
            case "clean" -> clean(sender);
            case "start" -> tell(sender, match.start());
            default -> { }
        }
    }

    private void join(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return;
        if (match.active()) {
            tell(player, "Zápas běží, přihlásit se půjde až po něm.");
            return;
        }
        if (player.getWorld() != world()) {
            tell(player, "Přihlas se ve světě UHC.");
            return;
        }
        if (ffa()) {
            signed.put(player.getUniqueId(), null);
            tell(player, "Jsi přihlášený, hraje každý sám za sebe. Přihlášených: " + signed.size());
            return;
        }
        if (args.length < 2) {
            signed.put(player.getUniqueId(), null);
            tell(player, "Jsi přihlášený, tým dostaneš při startu.");
            return;
        }
        TeamColor team = TeamColor.find(args[1], value(Setting.TEAMS));
        if (team == null) {
            tell(player, "Takový tým není. Vyber: " + String.join(", ", teamNames()));
            return;
        }
        long others = signed.entrySet().stream().filter(e -> e.getValue() == team && !e.getKey().equals(player.getUniqueId())).count();
        if (others >= value(Setting.TEAM_SIZE)) {
            tell(player, "Tým je plný.");
            return;
        }
        signed.put(player.getUniqueId(), team);
        tell(player, "Tvůj tým: " + team.label());
    }

    private void leave(CommandSender sender) {
        if (!(sender instanceof Player player)) return;
        if (match.active()) {
            tell(player, "Zápas běží, odhlásit se nejde.");
            return;
        }
        boolean was = signed.containsKey(player.getUniqueId());
        signed.remove(player.getUniqueId());
        tell(player, was ? "Odhlášeno." : "Nejsi přihlášený.");
    }

    private void status(CommandSender sender) {
        if (match.active()) {
            tell(sender, match.status());
            return;
        }
        tell(sender, "Režim: " + Setting.MODE.show(value(Setting.MODE)) + "§r. Přihlášených: " + signed.size());
        if (!ffa()) {
            int teams = value(Setting.TEAMS);
            for (int i = 0; i < teams; i++) {
                TeamColor team = TeamColor.values()[i];
                List<String> names = names(team);
                if (!names.isEmpty()) sender.sendMessage("  " + team.label() + ": " + String.join(", ", names));
            }
            long free = signed.values().stream().filter(t -> t == null || t.ordinal() >= teams).count();
            if (free > 0) sender.sendMessage("  Bez týmu (přidělí se při startu): " + free);
        }
        sender.sendMessage(ffa() ? "  /uhc join, /uhc leave" : "  /uhc join, /uhc join <" + String.join("|", teamNames()) + ">, /uhc leave");
    }

    private List<String> names(TeamColor team) {
        List<String> names = new ArrayList<>();
        signed.forEach((id, value) -> {
            String name = value == team ? Bukkit.getOfflinePlayer(id).getName() : null;
            if (name != null) names.add(name);
        });
        return names;
    }

    private List<String> teamNames() {
        return Arrays.stream(TeamColor.values()).limit(value(Setting.TEAMS)).map(TeamColor::id).toList();
    }

    private void rules(CommandSender sender) {
        tell(sender, "§ePravidla");
        sender.sendMessage(ffa() ? "• Každý sám za sebe. Jeden život, vyhrává poslední živý. Domlouvat se s ostatními je zakázané."
                : "• Jeden život. Vyhrává tým, který zůstane poslední.");
        sender.sendMessage("• Životy se samy neléčí. Léčí zlaté jablko" + (on(Setting.GOLDEN_HEADS) ? " a zlatá hlava (8 zlata kolem hlavy zabitého hráče)." : "."));
        int grace = value(Setting.GRACE);
        sender.sendMessage(grace == 0 ? "• Bojuje se hned od začátku."
                : "• PvP začne po " + Setting.time(grace) + ". Do té doby ani láva a oheň na soupeře.");
        sender.sendMessage("• Hranice se pak zmenší z " + value(Setting.BORDER_START) + " na " + value(Setting.BORDER_END) + " bloků.");
        sender.sendMessage("• Odpojený smíš být celkem " + value(Setting.RECONNECT) + " s za zápas.");
        sender.sendMessage("• Nether je vypnutý. Zakázané jsou cheaty, x-ray a koukání soupeři na monitor.");
        sender.sendMessage("• Netěž naslepo pod y=32, jeskyně jsou v pořádku. Mrtví neradí živým.");
    }

    private void teamChat(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return;
        if (args.length < 2) tell(player, "Použití: /uhc team <zpráva>");
        else if (!match.teamChat(player, String.join(" ", Arrays.copyOfRange(args, 1, args.length)))) {
            tell(player, "Týmový chat funguje jen v zápase týmů.");
        }
    }

    private void listSettings(CommandSender sender) {
        tell(sender, "Nastavení. Změna: /uhc set <název> <hodnota>");
        for (Setting setting : Setting.values()) {
            sender.sendMessage("  §7" + setting.key + "§r  " + setting.title + ": " + setting.show(value(setting)));
        }
    }

    private void set(CommandSender sender, String[] args) {
        if (args.length < 2) {
            listSettings(sender);
            return;
        }
        Setting setting = Setting.find(args[1]);
        if (setting == null) {
            tell(sender, "Takové nastavení není. Seznam vypíše /uhc set.");
            return;
        }
        if (args.length < 3) {
            tell(sender, setting.title + ": " + setting.show(value(setting)) + "§r (" + setting.range() + ")");
            return;
        }
        Integer value = setting.parse(args[2]);
        String error = value == null ? "Neplatná hodnota, zadej " + setting.range() + "." : change(setting, value);
        tell(sender, error != null ? error : setting.title + ": " + setting.show(value));
    }

    private void prepare(CommandSender sender, String[] args) {
        World world = world();
        if (world == null || arena.preparing()) {
            tell(sender, world == null ? "Svět z config.yml není načtený." : "Příprava už běží.");
            return;
        }
        String how = args.length < 2 ? null : args[1].toLowerCase(Locale.ROOT);
        if (how != null && !how.equals("new") && !how.equals("here")) {
            tell(sender, "Použití: /uhc prepare, /uhc prepare new, /uhc prepare here");
            return;
        }
        boolean here = "here".equals(how);
        if (here && (!(sender instanceof Player player) || player.getWorld() != world)) {
            tell(sender, "Pro prepare here stůj ve světě UHC.");
            return;
        }
        arena.prepare(sender, world, how, here ? ((Player) sender).getLocation() : null);
    }

    private void clean(CommandSender sender) {
        int count = 0;
        for (UUID id : signed.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || player.isDead()) continue;
            player.closeInventory();
            player.getInventory().clear();
            player.setItemOnCursor(null);
            for (PotionEffect effect : player.getActivePotionEffects()) player.removePotionEffect(effect.getType());
            player.setLevel(0);
            player.setExp(0f);
            player.setGameMode(GameMode.SURVIVAL);
            count++;
        }
        tell(sender, "Vyčištěno přihlášených hráčů: " + count + ". Můžeš dát /uhc start.");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        boolean admin = sender.hasPermission(ADMIN);
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(List.of("join", "leave", "status", "rules", "team"));
            if (admin) options.addAll(List.of("settings", "set", "prepare", "clean", "start", "stop"));
        } else if (args.length == 2) {
            String action = args[0].toLowerCase(Locale.ROOT);
            if (action.equals("join") && !ffa()) options.addAll(teamNames());
            if (action.equals("prepare") && admin) options.addAll(List.of("new", "here"));
            if (action.equals("set") && admin) for (Setting setting : Setting.values()) options.add(setting.key);
        } else if (args.length == 3 && admin && args[0].equalsIgnoreCase("set")) {
            Setting setting = Setting.find(args[1]);
            if (setting != null) options.addAll(switch (setting.kind) {
                case SWITCH -> List.of("ano", "ne");
                case MODE -> List.of("teams", "ffa");
                default -> List.of(String.valueOf(value(setting)));
            });
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.startsWith(typed));
        return options;
    }
}
