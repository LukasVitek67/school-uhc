package cz.school.uhc;

import java.util.Locale;
import org.bukkit.ChatColor;

enum TeamColor {
    RED("Červení", "cervena", ChatColor.RED),
    BLUE("Modří", "modra", ChatColor.BLUE),
    GREEN("Zelení", "zelena", ChatColor.GREEN),
    YELLOW("Žlutí", "zluta", ChatColor.YELLOW),
    PURPLE("Fialoví", "fialova", ChatColor.LIGHT_PURPLE),
    ORANGE("Oranžoví", "oranzova", ChatColor.GOLD),
    AQUA("Tyrkysoví", "tyrkysova", ChatColor.AQUA),
    WHITE("Bílí", "bila", ChatColor.WHITE);

    final String title;
    final String czech;
    final ChatColor color;

    TeamColor(String title, String czech, ChatColor color) {
        this.title = title;
        this.czech = czech;
        this.color = color;
    }

    String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    String label() {
        return color + title + "§r";
    }

    /** Najde tým podle anglického nebo českého názvu, jen mezi prvními count týmy. */
    static TeamColor find(String text, int count) {
        for (int i = 0; i < count; i++) {
            TeamColor team = values()[i];
            if (team.id().equalsIgnoreCase(text) || team.czech.equalsIgnoreCase(text)) return team;
        }
        return null;
    }
}
