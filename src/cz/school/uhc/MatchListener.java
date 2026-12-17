package cz.school.uhc;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Pravidla, která se hlídají během zápasu. */
final class MatchListener implements Listener {
    private static final Set<String> PRIVATE = Set.of("msg", "tell", "w", "r", "reply", "me", "teammsg", "tm");

    private final UhcPlugin plugin;
    private final Match match;
    private final NamespacedKey headKey;

    MatchListener(UhcPlugin plugin) {
        this.plugin = plugin;
        this.match = plugin.match;
        this.headKey = new NamespacedKey(plugin, "golden_head");
    }

    // ---------------------------------------------------------------- příchod a odchod

    @EventHandler
    public void join(PlayerJoinEvent event) {
        match.joined(event.getPlayer());
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        match.left(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(PlayerDeathEvent event) {
        match.out(event.getEntity());
    }

    @EventHandler
    public void respawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (match.participant(player)) event.setRespawnLocation(Arena.lobby(match.world()));
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (match.participant(player)) match.watch(player);
            else match.release(player);
        });
    }

    @EventHandler
    public void changedWorld(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        if (match.active() && player.getWorld() == match.world() && !match.participant(player)) match.watch(player);
    }

    @EventHandler(ignoreCancelled = true)
    public void mode(PlayerGameModeChangeEvent event) {
        Player player = event.getPlayer();
        if (match.participant(player) && !match.alive(player) && event.getNewGameMode() != GameMode.SPECTATOR) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void portal(PlayerPortalEvent event) {
        if (match.participant(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) {
        if (match.participant(event.getPlayer()) && event.getTo() != null && event.getTo().getWorld() != match.world()) event.setCancelled(true);
    }

    // ---------------------------------------------------------------- boj a léčení

    @EventHandler(ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !match.participant(victim)) return;
        Player attacker = attacker(event);
        if (attacker == null || attacker == victim) return;
        boolean mate = match.sameSide(attacker, victim) && !plugin.on(Setting.FRIENDLY_FIRE);
        if (!match.participant(attacker) || match.grace() || mate) event.setCancelled(true);
    }

    private static Player attacker(EntityDamageEvent event) {
        if (event.getDamageSource().getCausingEntity() instanceof Player player) return player;
        if (!(event instanceof EntityDamageByEntityEvent hit)) return null;
        if (hit.getDamager() instanceof Player player) return player;
        return hit.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Player player ? player : null;
    }

    @EventHandler(ignoreCancelled = true)
    public void heal(EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof Player player) || !match.participant(player)) return;
        var reason = event.getRegainReason();
        if (reason == EntityRegainHealthEvent.RegainReason.SATIATED || reason == EntityRegainHealthEvent.RegainReason.REGEN) event.setCancelled(true);
    }

    /** Během ochrany nejde soupeře upálit lávou, ohněm ani TNT. Dál než 10 bloků je vše povolené. */
    private void trap(Player player, Block block, Cancellable event) {
        if (player == null || !match.grace() || !match.participant(player)) return;
        for (Player other : match.living()) {
            if (match.sameSide(player, other) || other.getWorld() != block.getWorld()) continue;
            if (other.getLocation().distanceSquared(block.getLocation()) > 100) continue;
            event.setCancelled(true);
            plugin.tell(player, "Do začátku PvP tohle u soupeře nejde.");
            return;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void lava(PlayerBucketEmptyEvent event) {
        if (event.getBucket() == Material.LAVA_BUCKET) trap(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void fire(BlockIgniteEvent event) {
        trap(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void tnt(BlockPlaceEvent event) {
        if (event.getBlock().getType() == Material.TNT) trap(event.getPlayer(), event.getBlock(), event);
    }

    // ---------------------------------------------------------------- zlaté hlavy

    void addRecipe() {
        ItemStack item = new ItemStack(Material.GOLDEN_APPLE);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§6Zlatá hlava");
        meta.setLore(List.of("§7Vyléčí 4 srdce"));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(headKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        ShapedRecipe recipe = new ShapedRecipe(headKey, item);
        recipe.shape("GGG", "GHG", "GGG");
        recipe.setIngredient('G', Material.GOLD_INGOT);
        recipe.setIngredient('H', Material.PLAYER_HEAD);
        Bukkit.removeRecipe(headKey);
        Bukkit.addRecipe(recipe);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void head(PlayerDeathEvent event) {
        Player player = event.getEntity();
        Player killer = player.getKiller();
        if (!plugin.on(Setting.GOLDEN_HEADS) || killer == null || killer == player || !match.alive(player)) return;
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

    // ---------------------------------------------------------------- chat

    /** Vyřazení a diváci si píšou jen mezi sebou, aby neprozrazovali polohu živých. Pořadatel mimo hru smí vše. */
    private boolean silenced(Player player) {
        return match.active() && !match.alive(player) && (match.participant(player) || !player.hasPermission(UhcPlugin.ADMIN));
    }

    @EventHandler(ignoreCancelled = true)
    public void chat(AsyncChatEvent event) {
        if (!silenced(event.getPlayer())) return;
        event.viewers().removeIf(viewer -> viewer instanceof Player player && match.alive(player));
        event.getPlayer().sendActionBar(Component.text("Píšeš jen vyřazeným a divákům."));
    }

    @EventHandler(ignoreCancelled = true)
    public void whisper(PlayerCommandPreprocessEvent event) {
        String name = event.getMessage().substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT);
        if (!PRIVATE.contains(name.substring(name.indexOf(':') + 1)) || !silenced(event.getPlayer())) return;
        event.setCancelled(true);
        plugin.tell(event.getPlayer(), "Do konce zápasu nejde posílat soukromé zprávy.");
    }
}
