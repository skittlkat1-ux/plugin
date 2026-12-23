package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** All saved gear. Left-click takes a copy; right-click twice deletes. */
final class GearLibraryMenu extends Menu {

    private static final int PER_PAGE = 45;

    private final GearStore gear;
    private final List<ItemStack> items;
    private final int page;
    private final int pages;
    /** The slot waiting for a second right-click, or -1. */
    private int deleting = -1;

    GearLibraryMenu(SummonersPlugin plugin, int requestedPage) {
        super(plugin);
        this.gear = plugin.gearStore();
        this.items = gear.items();
        this.pages = pageCount(items.size(), PER_PAGE);
        this.page = Math.clamp(requestedPage, 0, pages - 1);
        createInventory(54, "Saved gear (" + (page + 1) + "/" + pages + ")");
        render();
    }

    private void render() {
        for (int slot = 0; slot < PER_PAGE && page * PER_PAGE + slot < items.size(); slot++) {
            ItemStack preview = items.get(page * PER_PAGE + slot).clone();
            ItemMeta meta = preview.getItemMeta();
            List<Component> lore = new ArrayList<>();
            if (meta.hasLore()) {
                lore.addAll(meta.lore());
            }
            lore.add(line("Left-click: take a copy", NamedTextColor.GREEN));
            lore.add(slot == deleting ? line("Right-click again to DELETE", NamedTextColor.RED)
                    : line("Right-click: delete", NamedTextColor.GRAY));
            meta.lore(lore);
            preview.setItemMeta(meta);
            inventory.setItem(slot, preview);
        }
        if (page > 0) {
            inventory.setItem(45, icon(Material.ARROW, "Previous page"));
        }
        inventory.setItem(49, icon(Material.ANVIL, "Gear creator",
                "Shift-click a /gear item in your", "inventory to save it here."));
        if (page < pages - 1) {
            inventory.setItem(53, icon(Material.ARROW, "Next page"));
        }
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        deleting = -1;
        if (slot == 45 && page > 0) {
            openNextTick(player, new GearLibraryMenu(plugin, page - 1));
        } else if (slot == 53 && page < pages - 1) {
            openNextTick(player, new GearLibraryMenu(plugin, page + 1));
        } else if (slot == 49) {
            openNextTick(player, plugin.gearMenu(player));
        } else if (slot < PER_PAGE && page * PER_PAGE + slot < items.size()) {
            player.getInventory().addItem(items.get(page * PER_PAGE + slot).clone()).values()
                    .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
            render();
        }
    }

    @Override
    void rightClick(Player player, int slot, ItemStack cursor) {
        if (slot >= PER_PAGE || page * PER_PAGE + slot >= items.size()) {
            click(player, slot, cursor);
        } else if (slot == deleting) {
            gear.remove(items.get(page * PER_PAGE + slot));
            openNextTick(player, new GearLibraryMenu(plugin, page));
        } else {
            deleting = slot;
            render();
        }
    }

    @Override
    void shiftClick(Player player, ItemStack stack) {
        if (!stack.getItemMeta().getPersistentDataContainer().has(GearDraft.GEAR_KEY)) {
            player.sendMessage(line("Only items made with /gear can be saved.", NamedTextColor.RED));
        } else if (gear.add(stack)) {
            openNextTick(player, new GearLibraryMenu(plugin, page));
        } else {
            player.sendMessage(line("That item is already saved.", NamedTextColor.YELLOW));
        }
    }
}
