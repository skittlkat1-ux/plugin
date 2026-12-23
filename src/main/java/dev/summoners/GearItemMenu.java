package dev.summoners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Arrays;
import java.util.List;

/** A paged list of every item, for /gear. */
final class GearItemMenu extends Menu {

    private static final int PER_PAGE = 45;

    private final GearDraft draft;
    private final List<Material> items;
    private final int page;
    private final int pages;

    GearItemMenu(SummonersPlugin plugin, GearDraft draft, int requestedPage) {
        super(plugin);
        this.draft = draft;
        this.items = Arrays.stream(Material.values())
                .filter(m -> !m.isLegacy() && m.isItem() && !m.isAir())
                .toList();
        this.pages = pageCount(items.size(), PER_PAGE);
        this.page = Math.clamp(requestedPage, 0, pages - 1);
        createInventory(54, "Choose item (" + (page + 1) + "/" + pages + ")");
        for (int slot = 0; slot < PER_PAGE && page * PER_PAGE + slot < items.size(); slot++) {
            inventory.setItem(slot, new ItemStack(items.get(page * PER_PAGE + slot)));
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
        if (slot == 45 && page > 0) {
            openNextTick(player, new GearItemMenu(plugin, draft, page - 1));
        } else if (slot == 53 && page < pages - 1) {
            openNextTick(player, new GearItemMenu(plugin, draft, page + 1));
        } else if (slot == 49) {
            openNextTick(player, new GearMenu(plugin, draft));
        } else if (slot < PER_PAGE && page * PER_PAGE + slot < items.size()) {
            draft.setBase(new ItemStack(items.get(page * PER_PAGE + slot)));
            openNextTick(player, new GearMenu(plugin, draft));
        }
    }
}
