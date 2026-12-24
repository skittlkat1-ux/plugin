package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Collections;
import java.util.List;

/** Which spawners fight in an arena, and how many of each. */
final class ArenaBossMenu extends Menu {

    private static final int PER_PAGE = 45;
    private static final int BACK = 49;

    private final ArenaManager manager;
    private final Arena arena;
    private final List<SummonerType> types;
    private final int page;
    private final int pages;

    ArenaBossMenu(SummonersPlugin plugin, ArenaManager manager, Arena arena, int requestedPage) {
        super(plugin);
        this.manager = manager;
        this.arena = arena;
        this.types = plugin.store().types(true);
        this.pages = pageCount(types.size(), PER_PAGE);
        this.page = Math.clamp(requestedPage, 0, pages - 1);
        createInventory(54, "Bosses: " + arena.name);
        render();
    }

    private void render() {
        for (int slot = 0; slot < PER_PAGE && page * PER_PAGE + slot < types.size(); slot++) {
            SummonerType type = types.get(page * PER_PAGE + slot);
            int chosen = Collections.frequency(arena.bosses, type.name);
            ItemStack stack = icon(type.mob == null ? Material.BARRIER : MobMenu.iconFor(type.mob), type.name,
                    "In this arena: " + chosen, "Left click: add one", "Right click: remove one");
            stack.setAmount(Math.max(1, chosen));
            inventory.setItem(slot, stack);
        }
        if (page > 0) {
            inventory.setItem(45, icon(Material.ARROW, "Previous page"));
        }
        inventory.setItem(BACK, icon(Material.BARRIER, "Back",
                arena.bosses.size() + " of " + Arena.MAX_BOSSES + " bosses chosen"));
        if (page < pages - 1) {
            inventory.setItem(53, icon(Material.ARROW, "Next page"));
        }
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        change(player, slot, true);
    }

    @Override
    void rightClick(Player player, int slot, ItemStack cursor) {
        change(player, slot, false);
    }

    private void change(Player player, int slot, boolean add) {
        if (manager.arenas().get(arena.name) != arena) {
            openNextTick(player, new ArenaMenu(plugin, manager));
        } else if (slot == BACK) {
            openNextTick(player, new ArenaEditMenu(plugin, manager, arena));
        } else if (slot == 45 && page > 0) {
            openNextTick(player, new ArenaBossMenu(plugin, manager, arena, page - 1));
        } else if (slot == 53 && page < pages - 1) {
            openNextTick(player, new ArenaBossMenu(plugin, manager, arena, page + 1));
        } else if (slot < PER_PAGE && page * PER_PAGE + slot < types.size()) {
            String name = types.get(page * PER_PAGE + slot).name;
            if (!add) {
                arena.bosses.remove(name);
            } else if (arena.bosses.size() < Arena.MAX_BOSSES) {
                arena.bosses.add(name);
            } else {
                player.sendMessage(line("An arena can have up to " + Arena.MAX_BOSSES + " bosses.",
                        NamedTextColor.RED));
            }
            manager.arenas().save();
            render();
        }
    }
}
