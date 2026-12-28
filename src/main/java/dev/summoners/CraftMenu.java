package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** The first screen of /craft: the sections. */
final class CraftMenu extends Menu {

    private static final int NEW = 49;

    private final CraftStore store;
    private final Economy economy;
    private final boolean editing;
    private final List<CraftStore.Section> shown;

    CraftMenu(SummonersPlugin plugin, CraftStore store, Economy economy, boolean editing) {
        super(plugin);
        this.store = store;
        this.economy = economy;
        this.editing = editing;
        this.shown = List.copyOf(store.sections);
        createInventory(54, editing ? "Edit crafting" : "Crafting");
        for (int slot = 0; slot < shown.size() && slot < CraftStore.MAX_SECTIONS; slot++) {
            CraftStore.Section section = shown.get(slot);
            ItemStack preview = section.icon();
            ItemMeta meta = preview.getItemMeta();
            meta.customName(line(section.name, NamedTextColor.GOLD));
            meta.lore(lines(section.recipes.size() + " items", editing ? "Click to edit" : "Click to open"));
            preview.setItemMeta(meta);
            inventory.setItem(slot, preview);
        }
        if (editing) {
            inventory.setItem(NEW, icon(Material.LIME_DYE, "New section", "Click, then type its name."));
        } else if (shown.isEmpty()) {
            inventory.setItem(22, icon(Material.PAPER, "Nothing to craft yet"));
        }
    }

    @Override
    boolean adminOnly() {
        return editing;
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (editing && slot == NEW) {
            if (store.sections.size() >= CraftStore.MAX_SECTIONS) {
                player.sendMessage(line("There is no room for more sections.", NamedTextColor.RED));
                return;
            }
            plugin.input().prompt(player, "the name of the new section", text -> {
                store.sections.add(new CraftStore.Section(sectionName(text)));
                store.save();
            }, () -> new CraftMenu(plugin, store, economy, true));
        } else if (slot < shown.size() && store.sections.contains(shown.get(slot))) {
            openNextTick(player, new CraftSectionMenu(plugin, store, economy, shown.get(slot), editing, 0));
        }
    }

    static String sectionName(String text) {
        String name = text.trim();
        if (name.isEmpty() || name.length() > 30) {
            throw new IllegalArgumentException("Names are 1 to 30 characters.");
        }
        return name;
    }
}
