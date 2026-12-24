package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** Every warp. Players click one to travel; the editor version opens it for editing. */
final class WarpMenu extends Menu {

    private static final int NEW = 49;

    private final WarpCommand warps;
    private final boolean editing;
    private final List<Warp> shown;

    WarpMenu(SummonersPlugin plugin, WarpCommand warps, boolean editing) {
        super(plugin);
        this.warps = warps;
        this.editing = editing;
        this.shown = List.copyOf(warps.store().warps());
        createInventory(54, editing ? "Warp editor" : "Warps");
        for (int slot = 0; slot < shown.size(); slot++) {
            Warp warp = shown.get(slot);
            ItemStack stack = new ItemStack(warp.item);
            ItemMeta meta = stack.getItemMeta();
            meta.customName(warp.title());
            meta.lore(lines(editing ? "Click to edit" : "Click to travel"));
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
            stack.setItemMeta(meta);
            inventory.setItem(slot, stack);
        }
        if (editing) {
            inventory.setItem(NEW, icon(Material.EMERALD, "New warp here", "Click, then type its name"));
        }
    }

    @Override
    boolean adminOnly() {
        return editing;
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (editing && slot == NEW) {
            warps.create(player);
        } else if (slot >= 0 && slot < shown.size() && warps.store().warps().contains(shown.get(slot))) {
            if (editing) {
                openNextTick(player, new WarpEditMenu(plugin, warps, shown.get(slot)));
            } else {
                Warp warp = shown.get(slot);
                org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                    player.closeInventory();
                    warps.travel(player, warp);
                });
            }
        } else if (slot >= 0 && slot < shown.size()) {
            player.sendMessage(line("That warp no longer exists.", NamedTextColor.RED));
        }
    }
}
