package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** The shop, 45 items a page. In edit mode, admins add, price and remove items. */
final class ShopMenu extends Menu {

    private static final int PER_PAGE = 45;

    private final ShopStore store;
    private final Economy economy;
    private final boolean editing;
    private final int page;
    private final int pages;
    /** What this screen is showing, so a click cannot land on something that has since moved. */
    private final List<ShopStore.Entry> shown;

    ShopMenu(SummonersPlugin plugin, ShopStore store, Economy economy, boolean editing, int requestedPage) {
        super(plugin);
        this.store = store;
        this.economy = economy;
        this.editing = editing;
        this.pages = pageCount(store.entries.size(), PER_PAGE);
        this.page = Math.clamp(requestedPage, 0, pages - 1);
        this.shown = List.copyOf(store.entries.subList(page * PER_PAGE,
                Math.min(store.entries.size(), (page + 1) * PER_PAGE)));
        createInventory(54, (editing ? "Edit shop (" : "Shop (") + (page + 1) + "/" + pages + ")");

        for (int slot = 0; slot < shown.size(); slot++) {
            ShopStore.Entry entry = shown.get(slot);
            ItemStack preview = entry.item.clone();
            ItemMeta meta = preview.getItemMeta();
            List<Component> lore = new ArrayList<>();
            if (meta.hasLore()) {
                lore.addAll(meta.lore());
            }
            lore.add(line("Price: " + Economy.number(entry.price) + " coins", NamedTextColor.GOLD));
            if (editing) {
                lore.add(line("Left-click: change price", NamedTextColor.GRAY));
                lore.add(line("Right-click: remove", NamedTextColor.GRAY));
            } else {
                lore.add(line("Click to buy", NamedTextColor.GREEN));
            }
            meta.lore(lore);
            preview.setItemMeta(meta);
            inventory.setItem(slot, preview);
        }
        if (shown.isEmpty()) {
            inventory.setItem(22, editing
                    ? icon(Material.PAPER, "Nothing for sale yet", "Click an item in your inventory", "to add it.")
                    : icon(Material.PAPER, "Nothing for sale yet"));
        } else if (editing) {
            inventory.setItem(49, icon(Material.PAPER, "Add an item", "Click one in your inventory.",
                    "The whole stack is sold together."));
        }
        if (page > 0) {
            inventory.setItem(45, icon(Material.ARROW, "Previous page"));
        }
        if (page < pages - 1) {
            inventory.setItem(53, icon(Material.ARROW, "Next page"));
        }
    }

    @Override
    boolean adminOnly() {
        return editing;
    }

    @Override
    boolean takesInventoryClicks() {
        return editing;
    }

    private ShopMenu at(int newPage) {
        return new ShopMenu(plugin, store, economy, editing, newPage);
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (slot == 45 && page > 0) {
            openNextTick(player, at(page - 1));
        } else if (slot == 53 && page < pages - 1) {
            openNextTick(player, at(page + 1));
        } else if (slot < shown.size()) {
            ShopStore.Entry entry = shown.get(slot);
            if (!store.entries.contains(entry)) {
                openNextTick(player, at(page));
            } else if (editing) {
                askPrice(player, "the new price in coins", price -> {
                    entry.price = price;
                    store.save();
                });
            } else {
                buy(player, entry);
            }
        }
    }

    @Override
    void rightClick(Player player, int slot, ItemStack cursor) {
        if (editing && slot < shown.size()) {
            store.entries.remove(shown.get(slot));
            store.save();
            openNextTick(player, at(page));
        } else {
            click(player, slot, cursor);
        }
    }

    @Override
    void shiftClick(Player player, ItemStack stack) {
        if (!editing) {
            return;
        }
        askPrice(player, "the price in coins", price -> {
            store.entries.add(new ShopStore.Entry(stack, price));
            store.save();
            int worth = stack.getItemMeta().getPersistentDataContainer().getOrDefault(SummonerType.PRICE_KEY,
                    org.bukkit.persistence.PersistentDataType.INTEGER, 0);
            if ((long) worth * stack.getAmount() > price) {
                player.sendMessage(line("Warning: players can /sell this for more than it costs.",
                        NamedTextColor.RED));
            }
        });
    }

    private interface Price {
        void accept(long price);
    }

    private void askPrice(Player player, String question, Price apply) {
        plugin.input().prompt(player, question, text -> {
            String value = text.trim();
            if (!value.matches("\\d{1,10}") || Long.parseLong(value) < 1
                    || Long.parseLong(value) > ShopStore.MAX_PRICE) {
                throw new IllegalArgumentException("Price must be a whole number from 1 to " + ShopStore.MAX_PRICE + ".");
            }
            apply.accept(Long.parseLong(value));
        }, () -> at(page));
    }

    private void buy(Player player, ShopStore.Entry entry) {
        long balance = economy.balance(player.getUniqueId());
        if (balance < entry.price) {
            player.sendMessage(line("You need " + Economy.number(entry.price - balance) + " more coins.",
                    NamedTextColor.RED));
            return;
        }
        economy.add(player.getUniqueId(), -entry.price);
        player.getInventory().addItem(entry.item.clone()).values()
                .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.2f);
        player.sendMessage(line("Bought for " + Economy.number(entry.price) + " coins.", NamedTextColor.GREEN));
    }
}
