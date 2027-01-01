package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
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

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Gives weapons and mining tools their normal look back. For a while they were shown as other game items, and
 * copies made then still carry that look.
 */
final class Looks implements Listener {

    private static boolean isWeaponOrTool(String id) {
        return id.matches("(sword|axe|hammer|spear|bow)_.*")
                || MiningGear.TOOLS.values().stream().anyMatch(tool -> tool.id().equals(id));
    }

    /** Gives an armour set piece made with older figures the current ones, keeping its enchants. */
    private static boolean restat(Inventory inventory, int slot, ItemStack stack, String id) {
        ItemStack current = Stream.of(Catalogue.DAMAGE_SETS, Catalogue.TANK_SETS, Catalogue.SPEED_SETS)
                .flatMap(List::stream).flatMap(set -> set.pieces().stream())
                .filter(piece -> id.equals(piece.getItemMeta().getPersistentDataContainer()
                        .get(Catalogue.ID_KEY, PersistentDataType.STRING)))
                .findFirst().orElse(null);
        if (current == null) {
            return false;
        }
        ItemMeta meta = stack.getItemMeta();
        ItemMeta wanted = current.getItemMeta();
        List<Component> lore = new ArrayList<>(wanted.lore());
        if (meta.hasLore()) {
            meta.lore().stream().filter(line -> PlainTextComponentSerializer.plainText().serialize(line)
                    .startsWith("\u2726 ")).forEach(lore::add);
        }
        if (lore.equals(meta.lore())) {
            return false;
        }
        meta.lore(lore);
        meta.setAttributeModifiers(wanted.getAttributeModifiers());
        ItemStack updated = stack.clone();
        updated.setItemMeta(meta);
        inventory.setItem(slot, updated);
        return true;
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
            if (id != null && restat(inventory, slot, stack, id)) {
                continue;
            }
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
