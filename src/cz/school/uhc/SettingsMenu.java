package cz.school.uhc;

import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Klikací nastavení: /uhc settings. */
final class SettingsMenu implements Listener {
    private static final int RESET = 26;
    private final UhcPlugin plugin;

    SettingsMenu(UhcPlugin plugin) {
        this.plugin = plugin;
    }

    private static final class Holder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    void open(Player player) {
        Holder holder = new Holder();
        holder.inventory = Bukkit.createInventory(holder, 27, "Nastavení UHC");
        fill(holder.inventory);
        player.openInventory(holder.inventory);
    }

    private void fill(Inventory inventory) {
        for (Setting setting : Setting.values()) {
            boolean toggle = setting.kind == Setting.Kind.SWITCH || setting.kind == Setting.Kind.MODE;
            ItemStack icon = item(setting.icon, "§f" + setting.title + ": " + setting.show(plugin.value(setting)),
                    toggle ? List.of("§7" + setting.help, "", "§8Klik: přepnout")
                            : List.of("§7" + setting.help, "", "§8Levý klik: víc, pravý: míň", "§8Se Shiftem po pěti krocích"));
            int value = plugin.value(setting);
            // Hodnota je vidět i bez najetí myší: číslo na ikoně (časy v minutách), zapnutý přepínač se leskne.
            int number = setting.kind == Setting.Kind.TIME ? value / 60 : setting.kind == Setting.Kind.NUMBER ? value : 1;
            ItemMeta meta = icon.getItemMeta();
            meta.setMaxStackSize(99);
            if (setting.kind == Setting.Kind.SWITCH) meta.setEnchantmentGlintOverride(value == 1);
            icon.setItemMeta(meta);
            icon.setAmount(number >= 1 && number <= 99 ? number : 1);
            inventory.setItem(setting.ordinal(), icon);
        }
        inventory.setItem(RESET, item(Material.LAVA_BUCKET, "§cVrátit výchozí hodnoty", List.of("§8Shift + klik")));
    }

    private static ItemStack item(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void drag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Holder) event.setCancelled(true);
    }

    @EventHandler
    public void click(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != event.getInventory()) return;
        if (!player.hasPermission(UhcPlugin.ADMIN)) return;
        int slot = event.getSlot();
        String error = null;
        if (slot == RESET) {
            if (!event.isShiftClick()) return;
            error = plugin.reset();
        } else if (slot >= 0 && slot < Setting.values().length && (event.isLeftClick() || event.isRightClick())) {
            Setting setting = Setting.values()[slot];
            error = plugin.change(setting, setting.clicked(plugin.value(setting), event.isLeftClick(), event.isShiftClick() ? 5 : 1));
        }
        if (error != null) player.sendMessage(UhcPlugin.TAG + error);
        // Menu může mít otevřené víc pořadatelů, obnoví se všem.
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Inventory top = viewer.getOpenInventory().getTopInventory();
            if (top.getHolder() instanceof Holder) fill(top);
        }
    }
}
