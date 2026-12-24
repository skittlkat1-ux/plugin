package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Edits one warp. */
final class WarpEditMenu extends Menu {

    private static final int PREVIEW = 4;
    private static final int NAME = 11;
    private static final int COLOUR = 12;
    private static final int BOLD = 13;
    private static final int MOVE = 14;
    private static final int TEST = 15;
    private static final int BACK = 18;
    private static final int DELETE = 26;

    private final WarpCommand warps;
    private final Warp warp;
    private boolean confirmDelete;

    WarpEditMenu(SummonersPlugin plugin, WarpCommand warps, Warp warp) {
        super(plugin);
        this.warps = warps;
        this.warp = warp;
        createInventory(27, "Edit warp: " + warp.name);
        render();
    }

    private void render() {
        ItemStack preview = new ItemStack(warp.item);
        ItemMeta meta = preview.getItemMeta();
        meta.customName(warp.title());
        meta.lore(lines("Click an item in your inventory", "to use it as the icon"));
        meta.addItemFlags(ItemFlag.values());
        preview.setItemMeta(meta);
        inventory.setItem(PREVIEW, preview);
        inventory.setItem(NAME, icon(Material.PAPER, "Name: " + warp.name, "Click to change"));
        inventory.setItem(COLOUR, icon(Material.ORANGE_DYE, "Colour: " + warp.colour, "Click to change"));
        inventory.setItem(BOLD, icon(warp.bold ? Material.LIME_DYE : Material.GRAY_DYE,
                "Bold: " + (warp.bold ? "on" : "off"), "Click to toggle"));
        inventory.setItem(MOVE, icon(Material.COMPASS, "Move warp here", "Sets it where you stand"));
        inventory.setItem(TEST, icon(Material.ENDER_EYE, "Go there"));
        inventory.setItem(BACK, icon(Material.OAK_DOOR, "Back"));
        inventory.setItem(DELETE, icon(Material.BARRIER, confirmDelete ? "Click again to DELETE" : "Delete warp"));
    }

    @Override
    boolean takesInventoryClicks() {
        return true;
    }

    @Override
    void shiftClick(Player player, ItemStack stack) {
        if (warps.store().warps().contains(warp)) {
            warp.item = stack.getType();
            warps.store().save();
            render();
        }
    }

    private void ask(Player player, String prompt, java.util.function.Consumer<String> apply) {
        plugin.input().prompt(player, prompt, text -> {
            apply.accept(text);
            warps.store().save();
        }, () -> new WarpEditMenu(plugin, warps, warp));
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (!warps.store().warps().contains(warp)) {
            openNextTick(player, new WarpMenu(plugin, warps, true));
            return;
        }
        if (slot != DELETE) {
            confirmDelete = false;
        }
        switch (slot) {
            case NAME -> ask(player, "the new name", text -> {
                warps.store().checkName(text.trim(), warp);
                warp.name = text.trim();
            });
            case COLOUR -> ask(player, "a hex colour such as #FF8800",
                    text -> warp.colour = InputParser.parseHex(text));
            case BOLD -> {
                warp.bold = !warp.bold;
                warps.store().save();
            }
            case MOVE -> {
                if (warps.canPlace(player)) {
                    warp.moveTo(player.getLocation());
                    warps.store().save();
                    player.sendMessage(line("Warp moved to where you are.", NamedTextColor.GREEN));
                }
            }
            case TEST -> org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                player.closeInventory();
                warps.travel(player, warp);
            });
            case BACK -> openNextTick(player, new WarpMenu(plugin, warps, true));
            case DELETE -> {
                if (confirmDelete) {
                    warps.store().remove(warp);
                    openNextTick(player, new WarpMenu(plugin, warps, true));
                    return;
                }
                confirmDelete = true;
            }
            default -> {
            }
        }
        render();
    }
}
