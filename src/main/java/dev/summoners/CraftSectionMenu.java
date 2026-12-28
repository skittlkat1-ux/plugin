package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** The items in one section. Left-click crafts, right-click shows what is needed. */
final class CraftSectionMenu extends Menu {

    private static final int PER_PAGE = 45;
    private static final int PREVIOUS = 45;
    private static final int BACK = 48;
    private static final int RENAME = 49;
    private static final int DELETE = 50;
    private static final int NEXT = 53;

    private final CraftStore store;
    private final Economy economy;
    private final CraftStore.Section section;
    private final boolean editing;
    private final int page;
    private final int pages;
    private final List<CraftStore.Recipe> shown;
    private boolean confirming;

    CraftSectionMenu(SummonersPlugin plugin, CraftStore store, Economy economy, CraftStore.Section section,
                     boolean editing, int requestedPage) {
        super(plugin);
        this.store = store;
        this.economy = economy;
        this.section = section;
        this.editing = editing;
        this.pages = pageCount(section.recipes.size(), PER_PAGE);
        this.page = Math.clamp(requestedPage, 0, pages - 1);
        this.shown = List.copyOf(section.recipes.subList(page * PER_PAGE,
                Math.min(section.recipes.size(), (page + 1) * PER_PAGE)));
        createInventory(54, section.name + " (" + (page + 1) + "/" + pages + ")");

        for (int slot = 0; slot < shown.size(); slot++) {
            CraftStore.Recipe recipe = shown.get(slot);
            ItemStack preview = recipe.result.clone();
            ItemMeta meta = preview.getItemMeta();
            List<Component> lore = new ArrayList<>();
            if (meta.hasLore()) {
                lore.addAll(meta.lore());
            }
            lore.add(line("Crafting XP: " + Economy.number(recipe.xp), NamedTextColor.GREEN));
            if (editing) {
                lore.add(line("Left-click: edit what it needs", NamedTextColor.GRAY));
                lore.add(line("Right-click: remove", NamedTextColor.GRAY));
            } else {
                lore.add(line("Left-click: craft", NamedTextColor.YELLOW));
                lore.add(line("Right-click: what it needs", NamedTextColor.GRAY));
            }
            meta.lore(lore);
            preview.setItemMeta(meta);
            inventory.setItem(slot, preview);
        }
        if (shown.isEmpty()) {
            inventory.setItem(22, editing
                    ? icon(Material.PAPER, "Empty section", "Click an item in your inventory", "to make it craftable.")
                    : icon(Material.PAPER, "Nothing here yet"));
        }
        inventory.setItem(BACK, icon(Material.ARROW, "Back to sections"));
        if (editing) {
            inventory.setItem(RENAME, icon(Material.NAME_TAG, "Rename section", "Click an item in your inventory",
                    "to add it to this section."));
            inventory.setItem(DELETE, icon(Material.BARRIER, "Delete section", "Click twice."));
        }
        if (page > 0) {
            inventory.setItem(PREVIOUS, icon(Material.ARROW, "Previous page"));
        }
        if (page < pages - 1) {
            inventory.setItem(NEXT, icon(Material.ARROW, "Next page"));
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

    private CraftSectionMenu at(int newPage) {
        return new CraftSectionMenu(plugin, store, economy, section, editing, newPage);
    }

    private RecipeMenu recipeMenu(CraftStore.Recipe recipe) {
        return new RecipeMenu(plugin, store, economy, section, recipe, editing, page);
    }

    private boolean stillExists(Player player) {
        if (store.sections.contains(section)) {
            return true;
        }
        openNextTick(player, new CraftMenu(plugin, store, economy, editing));
        return false;
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (!stillExists(player)) {
            return;
        }
        if (slot == BACK) {
            openNextTick(player, new CraftMenu(plugin, store, economy, editing));
        } else if (slot == PREVIOUS && page > 0) {
            openNextTick(player, at(page - 1));
        } else if (slot == NEXT && page < pages - 1) {
            openNextTick(player, at(page + 1));
        } else if (editing && slot == RENAME) {
            plugin.input().prompt(player, "the new name of the section", text -> {
                section.name = CraftMenu.sectionName(text);
                store.save();
            }, () -> at(page));
        } else if (editing && slot == DELETE) {
            if (!confirming) {
                confirming = true;
                inventory.setItem(DELETE, icon(Material.TNT, "Click again to delete", "Its recipes go with it."));
                return;
            }
            store.sections.remove(section);
            store.save();
            openNextTick(player, new CraftMenu(plugin, store, economy, true));
        } else if (slot < shown.size() && section.recipes.contains(shown.get(slot))) {
            if (editing) {
                openNextTick(player, recipeMenu(shown.get(slot)).forPlayer(player));
            } else {
                RecipeMenu.craft(plugin, economy, player, shown.get(slot));
            }
        }
    }

    @Override
    void rightClick(Player player, int slot, ItemStack cursor) {
        if (slot >= shown.size()) {
            click(player, slot, cursor);
        } else if (stillExists(player) && section.recipes.contains(shown.get(slot))) {
            if (editing) {
                section.recipes.remove(shown.get(slot));
                store.save();
                openNextTick(player, at(page));
            } else {
                openNextTick(player, recipeMenu(shown.get(slot)).forPlayer(player));
            }
        }
    }

    @Override
    void shiftClick(Player player, ItemStack stack) {
        if (!editing || !stillExists(player)) {
            return;
        }
        CraftStore.Recipe recipe = new CraftStore.Recipe(stack);
        section.recipes.add(recipe);
        store.save();
        openNextTick(player, recipeMenu(recipe).forPlayer(player));
    }
}
