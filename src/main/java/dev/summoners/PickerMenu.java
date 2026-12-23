package dev.summoners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.List;

/** A paged list of all items, or of all usable blocks. */
final class PickerMenu extends Menu {

    private static final int PER_PAGE = 45;

    private final SummonerType type;
    private final boolean blockMode;
    private final List<Material> choices;
    private final int page;
    private final int pages;

    PickerMenu(SummonersPlugin plugin, SummonerType type, boolean blockMode, int requestedPage) {
        super(plugin);
        this.type = type;
        this.blockMode = blockMode;
        this.choices = Arrays.stream(Material.values())
                .filter(m -> !m.isLegacy() && m.isItem() && !m.isAir())
                .filter(m -> !blockMode || SummonerBlocks.isAllowedBlock(m))
                .filter(m -> blockMode || !type.placeBlock || SummonerType.canBePlaced(m))
                .toList();
        this.pages = pageCount(choices.size(), PER_PAGE);
        this.page = Math.clamp(requestedPage, 0, pages - 1);
        createInventory(54, (blockMode ? "Choose block (" : "Choose item (") + (page + 1) + "/" + pages + ")");

        for (int slot = 0; slot < PER_PAGE && page * PER_PAGE + slot < choices.size(); slot++) {
            ItemStack stack = new ItemStack(choices.get(page * PER_PAGE + slot));
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                meta.lore(lines("Click to select"));
                stack.setItemMeta(meta);
            }
            inventory.setItem(slot, stack);
        }
        if (page > 0) {
            inventory.setItem(45, icon(Material.ARROW, "Previous page"));
        }
        inventory.setItem(49, icon(Material.BARRIER, "Back"));
        if (page < pages - 1) {
            inventory.setItem(53, icon(Material.ARROW, "Next page"));
        }
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (plugin.store().byId(type.id) == null) {
            openNextTick(player, new MainMenu(plugin, 0));
        } else if (slot == 45 && page > 0) {
            openNextTick(player, new PickerMenu(plugin, type, blockMode, page - 1));
        } else if (slot == 53 && page < pages - 1) {
            openNextTick(player, new PickerMenu(plugin, type, blockMode, page + 1));
        } else if (slot == 49) {
            openNextTick(player, new EditorMenu(plugin, type));
        } else if (slot < PER_PAGE && page * PER_PAGE + slot < choices.size()) {
            Material chosen = choices.get(page * PER_PAGE + slot);
            if (blockMode) {
                type.block = chosen;
            } else {
                type.item = new ItemStack(chosen);
            }
            plugin.store().save();
            openNextTick(player, new EditorMenu(plugin, type));
        }
    }
}
