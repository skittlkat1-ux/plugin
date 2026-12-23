package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.List;

/** Base class for the editor screens. */
abstract class Menu implements InventoryHolder {

    protected final SummonersPlugin plugin;
    protected Inventory inventory;

    Menu(SummonersPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    protected void createInventory(int size, String title) {
        inventory = Bukkit.createInventory(this, size, Component.text(title));
    }

    /** Whether clicking in this menu needs the admin permission. */
    boolean adminOnly() {
        return true;
    }

    /** A click on a slot of this menu. The cursor is a copy and may be empty. */
    abstract void click(Player player, int slot, ItemStack cursor);

    void rightClick(Player player, int slot, ItemStack cursor) {
        click(player, slot, cursor);
    }

    /** True if any click on an item in the player's inventory should reach shiftClick. */
    boolean takesInventoryClicks() {
        return false;
    }

    /** An item from the player's inventory was shift-clicked. */
    void shiftClick(Player player, ItemStack stack) {
    }

    /** Opening or closing an inventory inside a click event is unsafe, so wait one tick. */
    protected void openNextTick(Player player, Menu menu) {
        Bukkit.getScheduler().runTask(plugin, () -> player.openInventory(menu.getInventory()));
    }

    protected static ItemStack icon(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(line(name, NamedTextColor.YELLOW));
        meta.lore(lines(lore));
        stack.setItemMeta(meta);
        return stack;
    }

    protected static Component line(String text, NamedTextColor colour) {
        return Component.text(text, colour).decoration(TextDecoration.ITALIC, false);
    }

    protected static List<Component> lines(String... text) {
        return Arrays.stream(text).map(t -> line(t, NamedTextColor.GRAY)).toList();
    }

    protected static int pageCount(int entries, int perPage) {
        return Math.max(1, (entries + perPage - 1) / perPage);
    }
}
