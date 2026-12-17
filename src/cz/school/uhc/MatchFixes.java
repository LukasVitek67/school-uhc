package cz.school.uhc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/**
 * Rovný start, návrat po odpojení a zprávy mrtvým. V UhcPlugin se volají takto:
 *  - begin():    hned po player.setFallDistance(0) -> MatchFixes.reset(player);
 *  - announce(): místo arena.getPlayers()          -> MatchFixes.recipients(arena, roster)
 *  - quit():     místo out(player)                 -> MatchFixes.left(this, player);
 *  - join():     jako první řádek                  -> MatchFixes.returned(this, event);
 *  - finish():   jako první řádek                  -> MatchFixes.clear();
 * Pole roster a metody out() a announce() nesmí být private.
 */
final class MatchFixes {
    private record Away(long since, BukkitTask timeout) {}

    /** Kdo je právě odpojený a ještě se může vrátit. */
    private static final Map<UUID, Away> AWAY = new HashMap<>();
    /** Kolik ms už hráč v tomto zápase strávil odpojený. */
    private static final Map<UUID, Long> USED = new HashMap<>();
    /** Komu věci vypadly na zem; při dalším připojení se mu smažou. Přežívá konec zápasu. */
    private static final Set<UUID> DROPPED = new HashSet<>();

    private MatchFixes() {}

    /** Stejné podmínky pro všechny: plné životy i jídlo, ráno, jasno. */
    static void reset(Player player) {
        player.setHealth(player.getMaxHealth());
        player.setFoodLevel(20);
        player.setSaturation(5f);
        player.setExhaustion(0f);
        player.setFireTicks(0);
        player.setFreezeTicks(0);
        player.setRemainingAir(player.getMaximumAir());
        World world = player.getWorld();
        world.setTime(1000L);
        world.setStorm(false);
        world.setThundering(false);
        UhcExtras.started(player);
    }

    /** World.getPlayers() vynechá hráče na obrazovce smrti, proto přidáme i účastníky. */
    static List<Player> recipients(World arena, Roster roster) {
        Set<Player> all = new LinkedHashSet<>(arena.getPlayers());
        for (UUID id : roster.members()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) all.add(player);
        }
        return new ArrayList<>(all);
    }

    /** Účastník se odpojil. Živému běží čas na návrat, součet za celý zápas je omezený. */
    static void left(UhcPlugin plugin, Player player) {
        UUID id = player.getUniqueId();
        if (!plugin.roster.alive(id)) return;

        player.closeInventory(); // vrátí věci z kurzoru a craftění do inventáře
        Location place = player.getLocation();
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && !item.getType().isAir()) items.add(item.clone());
        }

        long limit = Math.max(0, Math.min(3600, plugin.getConfig().getInt("reconnect-seconds", 120)));
        long left = limit * 1000 - USED.getOrDefault(id, 0L);
        if (left < 1000) {
            expire(plugin, player, place, items);
            return;
        }
        BukkitTask timeout = Bukkit.getScheduler().runTaskLater(plugin,
                () -> expire(plugin, player, place, items), left / 50);
        AWAY.put(id, new Away(System.nanoTime(), timeout));
        plugin.announce(player.getName() + " se odpojil. Na návrat zbývá " + left / 1000 + " s, pak vypadne.");
    }

    private static void expire(UhcPlugin plugin, Player player, Location place, List<ItemStack> items) {
        UUID id = player.getUniqueId();
        AWAY.remove(id);
        if (!plugin.roster.alive(id)) return;
        DROPPED.add(id);
        for (ItemStack item : items) {
            if (!item.containsEnchantment(Enchantment.VANISHING_CURSE)) {
                place.getWorld().dropItemNaturally(place, item);
            }
        }
        plugin.out(player);
    }

    static void returned(UhcPlugin plugin, PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (DROPPED.remove(id)) {
            player.getInventory().clear();
            player.setItemOnCursor(null);
            player.setLevel(0);
            player.setExp(0f);
        }
        Away away = AWAY.remove(id);
        if (away == null) return;
        away.timeout().cancel();
        USED.merge(id, (System.nanoTime() - away.since()) / 1_000_000, Long::sum);
        plugin.announce(player.getName() + " je zpět ve hře.");
    }

    static void clear() {
        for (Away away : AWAY.values()) away.timeout().cancel();
        AWAY.clear();
        USED.clear();
        UhcExtras.stopped();
    }
}
