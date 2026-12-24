package dev.summoners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Every arena; click one to edit it. */
final class ArenaMenu extends Menu {

    private final ArenaManager manager;
    private final List<Arena> arenas;

    ArenaMenu(SummonersPlugin plugin, ArenaManager manager) {
        super(plugin);
        this.manager = manager;
        this.arenas = manager.arenas().all();
        createInventory(54, "Boss arenas");
        for (int slot = 0; slot < Math.min(54, arenas.size()); slot++) {
            Arena arena = arenas.get(slot);
            inventory.setItem(slot, icon(arena.ready() ? Material.NETHER_STAR : Material.BARRIER, arena.name,
                    "Bosses: " + String.join(", ", arena.bosses), arena.ready() ? "Click to edit" : "Needs its spots set"));
        }
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (slot >= 0 && slot < arenas.size() && manager.arenas().get(arenas.get(slot).name) == arenas.get(slot)) {
            openNextTick(player, new ArenaEditMenu(plugin, manager, arenas.get(slot)));
        }
    }
}
