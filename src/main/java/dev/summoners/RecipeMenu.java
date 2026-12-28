package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** What one item needs, and in edit mode the place to set that. */
final class RecipeMenu extends Menu {

    private static final int RESULT = 4;
    /** Ingredients fill three rows from here. */
    private static final int FIRST = 18;
    private static final int BACK = 45;
    private static final int XP = 47;
    private static final int CRAFT = 49;
    private static final int AMOUNT = 51;

    private final CraftStore store;
    private final Economy economy;
    private final CraftStore.Section section;
    private final CraftStore.Recipe recipe;
    private final boolean editing;
    private final int page;
    private final List<CraftStore.Ingredient> shown;
    private Player viewer;

    RecipeMenu(SummonersPlugin plugin, CraftStore store, Economy economy, CraftStore.Section section,
               CraftStore.Recipe recipe, boolean editing, int page) {
        super(plugin);
        this.store = store;
        this.economy = economy;
        this.section = section;
        this.recipe = recipe;
        this.editing = editing;
        this.page = page;
        this.shown = List.copyOf(recipe.ingredients);
        createInventory(54, editing ? "Edit recipe" : "Recipe");
    }

    /** Filled in once the viewer is known, so it can count what they have. */
    private void render() {
        inventory.clear();
        inventory.setItem(RESULT, recipe.result.clone());
        for (int i = 0; i < shown.size() && i < CraftStore.MAX_INGREDIENTS; i++) {
            CraftStore.Ingredient ingredient = shown.get(i);
            ItemStack preview = ingredient.item.clone();
            preview.setAmount(Math.clamp(ingredient.count, 1, preview.getMaxStackSize()));
            ItemMeta meta = preview.getItemMeta();
            List<Component> lore = new ArrayList<>();
            if (meta.hasLore()) {
                lore.addAll(meta.lore());
            }
            if (editing) {
                lore.add(line("Needed: " + Economy.number(ingredient.count), NamedTextColor.YELLOW));
                lore.add(line("Left-click: change amount", NamedTextColor.GRAY));
                lore.add(line("Right-click: remove", NamedTextColor.GRAY));
            } else {
                long has = count(viewer, ingredient.item)
                        + plugin.features().pouch.count(viewer.getUniqueId(), ingredient.item);
                lore.add(line("Needed: " + Economy.number(ingredient.count) + " (you have " + Economy.number(has) + ")",
                        has >= ingredient.count ? NamedTextColor.GREEN : NamedTextColor.RED));
            }
            meta.lore(lore);
            preview.setItemMeta(meta);
            inventory.setItem(FIRST + i, preview);
        }
        inventory.setItem(BACK, icon(Material.ARROW, "Back"));
        if (editing) {
            if (shown.isEmpty()) {
                inventory.setItem(31, icon(Material.PAPER, "Nothing needed yet", "Click items in your inventory",
                        "to add them. The stack size", "is the amount needed."));
            }
            inventory.setItem(XP, icon(Material.EXPERIENCE_BOTTLE, "Crafting XP: " + Economy.number(recipe.xp),
                    "Click to change"));
            inventory.setItem(AMOUNT, icon(Material.HOPPER, "Makes: " + recipe.result.getAmount(), "Click to change"));
        } else {
            inventory.setItem(CRAFT, icon(Material.CRAFTING_TABLE, "Craft",
                    "Gives " + Economy.number(recipe.xp) + " crafting XP"));
        }
    }

    /** Shows this screen to the player with their own counts. */
    RecipeMenu forPlayer(Player player) {
        viewer = player;
        render();
        return this;
    }

    @Override
    boolean adminOnly() {
        return editing;
    }

    @Override
    boolean takesInventoryClicks() {
        return editing;
    }

    private RecipeMenu again(Player player) {
        return new RecipeMenu(plugin, store, economy, section, recipe, editing, page).forPlayer(player);
    }

    private boolean stillExists(Player player) {
        if (store.sections.contains(section) && section.recipes.contains(recipe)) {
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
        int index = slot - FIRST;
        if (slot == BACK) {
            openNextTick(player, new CraftSectionMenu(plugin, store, economy, section, editing, page));
        } else if (!editing) {
            if (slot == CRAFT || slot == RESULT) {
                craft(plugin, economy, player, recipe);
                openNextTick(player, again(player));
            }
        } else if (slot == XP) {
            askNumber(player, "the crafting XP it gives (0 to 1000000)", 0, 1_000_000, value -> recipe.xp = value);
        } else if (slot == AMOUNT) {
            int most = recipe.result.getMaxStackSize();
            askNumber(player, "how many it makes (1 to " + most + ")", 1, most,
                    value -> recipe.result.setAmount((int) value));
        } else if (index >= 0 && index < shown.size() && recipe.ingredients.contains(shown.get(index))) {
            CraftStore.Ingredient ingredient = shown.get(index);
            askNumber(player, "how many are needed (1 to " + CraftStore.MAX_COUNT + ")", 1, CraftStore.MAX_COUNT,
                    value -> ingredient.count = (int) value);
        }
    }

    @Override
    void rightClick(Player player, int slot, ItemStack cursor) {
        int index = slot - FIRST;
        if (editing && index >= 0 && index < shown.size() && stillExists(player)) {
            recipe.ingredients.remove(shown.get(index));
            store.save();
            openNextTick(player, again(player));
        } else {
            click(player, slot, cursor);
        }
    }

    @Override
    void shiftClick(Player player, ItemStack stack) {
        if (!editing || !stillExists(player)) {
            return;
        }
        CraftStore.Ingredient same = recipe.ingredients.stream()
                .filter(i -> i.item.isSimilar(stack)).findFirst().orElse(null);
        if (same != null) {
            same.count = Math.min(CraftStore.MAX_COUNT, same.count + stack.getAmount());
        } else if (recipe.ingredients.size() >= CraftStore.MAX_INGREDIENTS) {
            player.sendMessage(line("That is as many ingredients as fit.", NamedTextColor.RED));
            return;
        } else {
            recipe.ingredients.add(new CraftStore.Ingredient(stack, stack.getAmount()));
        }
        store.save();
        openNextTick(player, again(player));
    }

    private interface Setter {
        void accept(long value);
    }

    private void askNumber(Player player, String question, long min, long max, Setter apply) {
        plugin.input().prompt(player, question, text -> {
            String value = text.trim();
            if (!value.matches("\\d{1,9}") || Long.parseLong(value) < min || Long.parseLong(value) > max) {
                throw new IllegalArgumentException("Enter a whole number from " + min + " to " + max + ".");
            }
            apply.accept(Long.parseLong(value));
            store.save();
        }, () -> again(player));
    }

    /** How many of this item are in the main inventory. Worn armour and the off hand do not count. */
    private static int count(Player player, ItemStack item) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack != null && stack.isSimilar(item)) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    /** Takes the ingredients and gives the item, or says what is missing. */
    static void craft(SummonersPlugin plugin, Economy economy, Player player, CraftStore.Recipe recipe) {
        if (recipe.ingredients.isEmpty()) {
            player.sendMessage(line("That has no recipe yet.", NamedTextColor.RED));
            return;
        }
        for (CraftStore.Ingredient ingredient : recipe.ingredients) {
            long short_ = ingredient.count - count(player, ingredient.item)
                    - plugin.features().pouch.count(player.getUniqueId(), ingredient.item);
            if (short_ > 0) {
                player.sendMessage(line("You need " + Economy.number(short_) + " more ", NamedTextColor.RED)
                        .append(Component.translatable(ingredient.item.getType().translationKey())
                                .color(NamedTextColor.RED)
                                .hoverEvent(ingredient.item.asHoverEvent()))
                        .append(line(". Right-click the item to see the recipe.", NamedTextColor.RED)));
                return;
            }
        }
        PlayerInventory inventory = player.getInventory();
        ItemStack[] contents = inventory.getStorageContents();
        for (CraftStore.Ingredient ingredient : recipe.ingredients) {
            int left = ingredient.count;
            for (int i = 0; i < contents.length && left > 0; i++) {
                if (contents[i] != null && contents[i].isSimilar(ingredient.item)) {
                    int take = Math.min(left, contents[i].getAmount());
                    contents[i].setAmount(contents[i].getAmount() - take);
                    left -= take;
                }
            }
            // Whatever the inventory did not have comes out of the pouch.
            if (left > 0) {
                plugin.features().pouch.remove(player.getUniqueId(), ingredient.item, left);
            }
        }
        inventory.setStorageContents(contents);
        inventory.addItem(recipe.result.clone()).values()
                .forEach(over -> player.getWorld().dropItem(player.getLocation(), over));
        player.playSound(player.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, 0.8f, 1.2f);
        economy.addCraftingXp(player.getUniqueId(), recipe.xp);
        plugin.features().quests.crafted(player.getUniqueId());
    }
}
