package cz.school.uhc;

import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

/** Všechny parametry zápasu na jednom místě. Nový parametr = nový řádek zde a v config.yml. */
enum Setting {
    MODE("mode", Kind.MODE, "Režim", "Týmy, nebo každý sám za sebe", Material.IRON_SWORD, 0, 1, 1, 0),
    TEAMS("teams", Kind.NUMBER, "Počet týmů", "Platí jen pro režim týmů", Material.WHITE_BANNER, 2, 8, 1, 2),
    TEAM_SIZE("team-size", Kind.NUMBER, "Hráčů v týmu nejvíc", "Platí jen pro režim týmů", Material.PLAYER_HEAD, 1, 100, 1, 15),
    AUTO_BALANCE("auto-balance", Kind.SWITCH, "Vyrovnat týmy", "Při startu přesune hráče do menších týmů", Material.COMPARATOR, 0, 1, 1, 1),
    FRIENDLY_FIRE("friendly-fire", Kind.SWITCH, "Zranění spoluhráčů", "Jestli se tým může zranit navzájem", Material.TNT, 0, 1, 1, 0),
    GRACE("grace-seconds", Kind.TIME, "Ochrana před PvP", "Jak dlouho se na začátku nebojuje", Material.SHIELD, 0, 86_400, 60, 600),
    BORDER_START("border-start", Kind.NUMBER, "Hranice na začátku", "Strana čtverce v blocích", Material.MAP, 100, 10_000, 100, 1000),
    BORDER_END("border-end", Kind.NUMBER, "Hranice na konci", "Strana čtverce v blocích", Material.BARRIER, 10, 10_000, 10, 50),
    SHRINK("shrink-seconds", Kind.TIME, "Zmenšování hranice", "Jak dlouho trvá po začátku PvP", Material.CLOCK, 1, 86_400, 60, 1800),
    RECONNECT("reconnect-seconds", Kind.TIME, "Čas na návrat", "Kolik smí být hráč celkem odpojený", Material.ENDER_PEARL, 0, 3600, 30, 120),
    FOOD("starter-food", Kind.NUMBER, "Steaky na start", "Kolik dostane každý hráč", Material.COOKED_BEEF, 0, 64, 1, 10),
    FINAL_HEAL("final-heal", Kind.SWITCH, "Poslední léčení", "Při začátku PvP doplní všem životy", Material.GLISTERING_MELON_SLICE, 0, 1, 1, 1),
    GOLDEN_HEADS("golden-heads", Kind.SWITCH, "Zlaté hlavy", "Hlava zabitého a 8 zlata vyléčí 4 srdce", Material.GOLDEN_APPLE, 0, 1, 1, 1),
    SHOW_HEALTH("show-health", Kind.SWITCH, "Ukazovat životy", "V TAB seznamu a pod jménem", Material.RED_DYE, 0, 1, 1, 1),
    FINAL_GLOW("final-glow", Kind.SWITCH, "Svícení ve finále", "Po zastavení hranice jsou živí vidět skrz zdi", Material.GLOWSTONE_DUST, 0, 1, 1, 1),
    LOCATOR("locator-bar", Kind.SWITCH, "Ukazatel hráčů", "Tečky na liště zkušeností prozrazují směr k ostatním", Material.COMPASS, 0, 1, 1, 0);

    enum Kind { NUMBER, TIME, SWITCH, MODE }

    final String key;
    final Kind kind;
    final String title;
    final String help;
    final Material icon;
    final int min;
    final int max;
    final int step;
    final int standard;

    Setting(String key, Kind kind, String title, String help, Material icon, int min, int max, int step, int standard) {
        this.key = key;
        this.kind = kind;
        this.title = title;
        this.help = help;
        this.icon = icon;
        this.min = min;
        this.max = max;
        this.step = step;
        this.standard = standard;
    }

    int get(FileConfiguration config) {
        if (kind == Kind.SWITCH) return config.getBoolean(key, standard == 1) ? 1 : 0;
        if (kind == Kind.MODE) return "ffa".equalsIgnoreCase(config.getString(key, "teams")) ? 1 : 0;
        return clamp(config.getInt(key, standard));
    }

    void put(FileConfiguration config, int value) {
        if (kind == Kind.SWITCH) config.set(key, value == 1);
        else if (kind == Kind.MODE) config.set(key, value == 1 ? "ffa" : "teams");
        else config.set(key, clamp(value));
    }

    int clamp(int value) {
        return Math.max(min, Math.min(max, value));
    }

    /** Hodnota po kliknutí v menu. Čísla drží na násobcích kroku, přepínače se přehodí. */
    int clicked(int value, boolean up, int times) {
        if (kind == Kind.SWITCH || kind == Kind.MODE) return 1 - value;
        int size = step * times;
        int base = Math.floorDiv(value, step) * step;
        return clamp(up ? base + size : (base == value ? value : base + step) - size);
    }

    String show(int value) {
        return switch (kind) {
            case SWITCH -> value == 1 ? "§aano" : "§cne";
            case MODE -> value == 1 ? "§ekaždý sám za sebe" : "§etýmy";
            case TIME -> "§e" + time(value);
            case NUMBER -> "§e" + value;
        };
    }

    /** Přečte hodnotu z příkazu, třeba 600, 10m, 90s, ano, ffa. Při chybě vrátí null. */
    Integer parse(String text) {
        String value = text.toLowerCase(Locale.ROOT);
        if (kind == Kind.SWITCH) {
            if (value.matches("ano|true|on|yes|1")) return 1;
            return value.matches("ne|false|off|no|0") ? 0 : null;
        }
        if (kind == Kind.MODE) {
            if (value.equals("ffa")) return 1;
            return value.matches("teams|tymy|týmy") ? 0 : null;
        }
        int unit = 1;
        if (kind == Kind.TIME && value.matches("\\d+[smh]")) {
            char last = value.charAt(value.length() - 1);
            unit = last == 'h' ? 3600 : last == 'm' ? 60 : 1;
            value = value.substring(0, value.length() - 1);
        }
        if (!value.matches("\\d{1,6}")) return null;
        long number = Long.parseLong(value) * unit;
        return number < min || number > max ? null : (int) number;
    }

    String range() {
        return switch (kind) {
            case SWITCH -> "ano nebo ne";
            case MODE -> "teams nebo ffa";
            case TIME -> min + " až " + max + " sekund, jde psát i 10m";
            case NUMBER -> min + " až " + max;
        };
    }

    static Setting find(String key) {
        for (Setting setting : values()) if (setting.key.equalsIgnoreCase(key)) return setting;
        return null;
    }

    static String time(long seconds) {
        if (seconds >= 3600) return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
