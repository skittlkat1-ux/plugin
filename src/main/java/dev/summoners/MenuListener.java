package dev.summoners;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;

import java.util.EnumSet;
import java.util.Set;

/** Keeps menu items from being taken and forwards clicks to the open menu. */
public final class MenuListener implements Listener {

    /** Things a player may still do in their own inventory, so they can pick up an item to drag in. */
    private static final Set<InventoryAction> OWN_INVENTORY = EnumSet.of(
            InventoryAction.PICKUP_ALL, InventoryAction.PICKUP_HALF, InventoryAction.PICKUP_ONE,
            InventoryAction.PICKUP_SOME, InventoryAction.PLACE_ALL, InventoryAction.PLACE_ONE,
            InventoryAction.PLACE_SOME, InventoryAction.SWAP_WITH_CURSOR);

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu) || menu instanceof SellMenu
                || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        boolean own = event.getClickedInventory() == event.getView().getBottomInventory();
        if (own && !menu.takesInventoryClicks() && !event.isShiftClick() && OWN_INVENTORY.contains(event.getAction())) {
            return;
        }
        event.setCancelled(true);
        if (menu.adminOnly() && !player.hasPermission(SummonersPlugin.PERMISSION)
                || own && Hub.is(event.getCurrentItem())) {
            return;
        }
        if (own && menu instanceof EtableMenu table) {
            if (event.isLeftClick() || event.isRightClick()) {
                table.put(player, event.getSlot());
            }
        } else if (own) {
            ItemStack current = event.getCurrentItem();
            if ((event.isShiftClick() || menu.takesInventoryClicks() && (event.isLeftClick() || event.isRightClick()))
                    && current != null && !current.isEmpty()) {
                menu.shiftClick(player, current.clone());
            }
        } else if (event.getRawSlot() >= 0 && event.getRawSlot() < menu.getInventory().getSize()
                && (event.isLeftClick() || event.isRightClick())) {
            if (event.isRightClick()) {
                menu.rightClick(player, event.getRawSlot(), event.getCursor().clone());
            } else {
                menu.click(player, event.getRawSlot(), event.getCursor().clone());
            }
        }
    }

    /** A click while the mouse moves slightly arrives as a drag. */
    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu) || menu instanceof SellMenu
                || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int size = menu.getInventory().getSize();
        if (event.getRawSlots().stream().noneMatch(slot -> slot < size)) {
            return;
        }
        event.setCancelled(true);
        if (event.getRawSlots().size() == 1 && (!menu.adminOnly() || player.hasPermission(SummonersPlugin.PERMISSION))) {
            menu.click(player, event.getRawSlots().iterator().next(), event.getOldCursor().clone());
        }
    }
}
