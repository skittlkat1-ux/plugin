package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;

/** The /sell screen: 45 slots for items and a bottom row with the sell button. */
final class SellMenu extends Menu {

    private static final int SELL_SLOTS = 45;
    private static final int BUTTON = 49;

    private final Economy economy;

    SellMenu(SummonersPlugin plugin, Economy economy) {
        super(plugin);
        this.economy = economy;
        createInventory(54, "Sell items");
        ItemStack filler = icon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int slot = SELL_SLOTS; slot < 54; slot++) {
            inventory.setItem(slot, filler);
        }
        updateButton();
    }

    /** Coins paid for one of this item, or 0 if it cannot be sold. */
    private static int price(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return 0;
        }
        return stack.getItemMeta().getPersistentDataContainer()
                .getOrDefault(SummonerType.PRICE_KEY, PersistentDataType.INTEGER, 0);
    }

    private long total() {
        long total = 0;
        for (int slot = 0; slot < SELL_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (price(stack) > 0) {
                total += (long) price(stack) * stack.getAmount();
            }
        }
        return total;
    }

    private void updateButton() {
        inventory.setItem(BUTTON, icon(Material.EMERALD, "Sell for " + total() + " coins",
                "Click to sell now.", "Closing the menu also sells."));
    }

    private static void giveBack(Player player, ItemStack stack) {
        player.getInventory().addItem(stack).values()
                .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
    }

    /** Sends anything without a price straight back to the player. */
    private void rejectUnsellable(Player player) {
        boolean rejected = false;
        for (int slot = 0; slot < SELL_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack != null && !stack.isEmpty() && price(stack) == 0) {
                inventory.setItem(slot, null);
                giveBack(player, stack);
                rejected = true;
            }
        }
        if (rejected) {
            player.sendMessage(line("That item cannot be sold.", NamedTextColor.RED));
        }
        updateButton();
    }

    private void sell(Player player) {
        long total = total();
        if (total == 0) {
            return;
        }
        for (int slot = 0; slot < SELL_SLOTS; slot++) {
            if (price(inventory.getItem(slot)) > 0) {
                inventory.setItem(slot, null);
            }
        }
        economy.add(player.getUniqueId(), total);
        player.sendMessage(Component.text("Sold for " + total + " coins.", NamedTextColor.GREEN));
        updateButton();
    }

    /** Sells everything priced that is left in the menu, and hands back anything else. */
    void close(Player player, boolean drop) {
        sell(player);
        for (int slot = 0; slot < SELL_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            inventory.setItem(slot, null);
            if (drop) {
                player.getWorld().dropItemNaturally(player.getLocation(), stack);
            } else {
                giveBack(player, stack);
            }
        }
    }

    /** /sell all: everything priced in the hotbar, inventory and off hand. Armour is left alone. */
    static void sellAll(Player player, Economy economy) {
        PlayerInventory held = player.getInventory();
        long total = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = held.getItem(slot);
            if (price(stack) > 0) {
                total += (long) price(stack) * stack.getAmount();
                held.setItem(slot, null);
            }
        }
        ItemStack off = held.getItemInOffHand();
        if (price(off) > 0) {
            total += (long) price(off) * off.getAmount();
            held.setItemInOffHand(null);
        }
        if (total == 0) {
            player.sendMessage(Component.text("You have nothing that can be sold.", NamedTextColor.RED));
            return;
        }
        economy.add(player.getUniqueId(), total);
        player.sendMessage(Component.text("Sold for " + total + " coins.", NamedTextColor.GREEN));
    }

    /** Never called: MenuListener ignores this menu, which needs no admin permission. */
    @Override
    void click(Player player, int slot, ItemStack cursor) {
    }

    private void checkNextTick(Player player) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.getOpenInventory().getTopInventory().getHolder(false) == this) {
                rejectUnsellable(player);
            }
        });
    }

    static final class Events implements Listener {

        @EventHandler(ignoreCancelled = true)
        public void onClick(InventoryClickEvent event) {
            if (!(event.getView().getTopInventory().getHolder(false) instanceof SellMenu menu)
                    || !(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            int slot = event.getRawSlot();
            if (slot >= SELL_SLOTS && slot < 54) {
                event.setCancelled(true);
                if (slot == BUTTON && (event.isLeftClick() || event.isRightClick())) {
                    menu.sell(player);
                }
                return;
            }
            // Double-clicking could otherwise pull the button row onto the cursor.
            if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
                event.setCancelled(true);
                return;
            }
            menu.checkNextTick(player);
        }

        @EventHandler(ignoreCancelled = true)
        public void onDrag(InventoryDragEvent event) {
            if (!(event.getView().getTopInventory().getHolder(false) instanceof SellMenu menu)
                    || !(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            if (event.getRawSlots().stream().anyMatch(slot -> slot >= SELL_SLOTS && slot < 54)) {
                event.setCancelled(true);
                return;
            }
            menu.checkNextTick(player);
        }

        @EventHandler
        public void onClose(InventoryCloseEvent event) {
            if (event.getInventory().getHolder(false) instanceof SellMenu menu
                    && event.getPlayer() instanceof Player player) {
                menu.close(player, event.getReason() == InventoryCloseEvent.Reason.DEATH);
            }
        }
    }
}
