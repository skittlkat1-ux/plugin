package dev.summoners;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Gives weapons and mining tools their normal look back. For a while they were shown as other game items, and
 * copies made then still carry that look.
 */
final class Looks implements Listener {

    private static boolean isWeaponOrTool(String id) {
        return id.matches("(sword|axe|hammer|spear|bow)_.*")
                || MiningGear.TOOLS.values().stream().anyMatch(tool -> tool.id().equals(id));
    }

    static void refresh(Inventory inventory) {
        ItemStack[] contents = inventory.getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack stack = contents[slot];
            if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
                continue;
            }
            ItemMeta meta = stack.getItemMeta();
            String id = meta.getPersistentDataContainer().get(Catalogue.ID_KEY, PersistentDataType.STRING);
            if (id == null || !meta.hasItemModel() || !isWeaponOrTool(id)) {
                continue;
            }
            // Some weapons have a model of their own from their kind; everything else uses the item's.
            String model = Melee.model(id);
            NamespacedKey normal = model == null ? null : NamespacedKey.minecraft(model);
            if (!meta.getItemModel().equals(normal)) {
                meta.setItemModel(normal);
                ItemStack updated = stack.clone();
                updated.setItemMeta(meta);
                inventory.setItem(slot, updated);
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        refresh(event.getPlayer().getInventory());
        refresh(event.getPlayer().getEnderChest());
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player) {
            refresh(player.getInventory());
        }
    }
}
