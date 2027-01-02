package dev.summoners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Lists every summoner type, 45 per page. */
final class MainMenu extends Menu {

    private static final int PER_PAGE = 45;

    private final List<SummonerType> types;
    private final int page;
    private final int pages;
    private final boolean spawners;

    MainMenu(SummonersPlugin plugin, boolean spawners, int requestedPage) {
        super(plugin);
        this.spawners = spawners;
        this.types = plugin.store().types(spawners);
        this.pages = pageCount(types.size(), PER_PAGE);
        this.page = Math.clamp(requestedPage, 0, pages - 1);
        createInventory(54, (spawners ? "Spawners (" : "Summoners (") + (page + 1) + "/" + pages + ")");

        for (int slot = 0; slot < PER_PAGE && page * PER_PAGE + slot < types.size(); slot++) {
            SummonerType type = types.get(page * PER_PAGE + slot);
            String item = spawners ? (type.mob == null ? "no mob yet" : type.mob.name())
                    : (type.item == null ? "no item yet" : type.item.getType().name());
            inventory.setItem(slot, icon(type.block, type.name,
                    "Spawns: " + item, "Every " + type.interval + "s",
                    type.growsOre() ? "Click for the three ore sizes" : "Click to edit"));
        }
        if (types.isEmpty()) {
            inventory.setItem(22, icon(Material.PAPER, spawners ? "No spawners yet" : "No summoners yet",
                    "Use /" + (spawners ? "spawners" : "summoner") + " create <name>"));
        }
        if (page > 0) {
            inventory.setItem(45, icon(Material.ARROW, "Previous page"));
        }
        if (page < pages - 1) {
            inventory.setItem(53, icon(Material.ARROW, "Next page"));
        }
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (slot == 45 && page > 0) {
            openNextTick(player, new MainMenu(plugin, spawners, page - 1));
        } else if (slot == 53 && page < pages - 1) {
            openNextTick(player, new MainMenu(plugin, spawners, page + 1));
        } else if (slot < PER_PAGE && page * PER_PAGE + slot < types.size()) {
            SummonerType type = types.get(page * PER_PAGE + slot);
            if (plugin.store().byId(type.id) != null) {
                // An ore summoner has a section of its own for picking the size.
                openNextTick(player, type.growsOre() ? new OreSizeMenu(plugin, type) : new EditorMenu(plugin, type));
            } else {
                openNextTick(player, new MainMenu(plugin, spawners, page));
            }
        }
    }
}
