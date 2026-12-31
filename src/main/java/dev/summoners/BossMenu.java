package dev.summoners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Every boss that can be fought, lowest level first. Ones the player is too low for show as barriers. */
final class BossMenu extends Menu {

    private static final int PER_PAGE = 45;
    private static final int PREVIOUS = 45;
    private static final int CLOSE = 49;
    private static final int NEXT = 53;

    private final ArenaManager manager;
    private final Player owner;
    private final List<Arena> bosses = new ArrayList<>();
    private int page;

    BossMenu(SummonersPlugin plugin, ArenaManager manager, Player owner) {
        super(plugin);
        this.manager = manager;
        this.owner = owner;
        manager.arenas().all().stream().filter(Arena::ready)
                .sorted(Comparator.comparingInt((Arena a) -> a.level).thenComparing(a -> a.name))
                .forEach(bosses::add);
        createInventory(54, "Bosses");
        render();
    }

    private void render() {
        inventory.clear();
        long level = Economy.level(plugin.economy().combatXp(owner.getUniqueId()));
        for (int slot = 0; slot < PER_PAGE && page * PER_PAGE + slot < bosses.size(); slot++) {
            Arena arena = bosses.get(page * PER_PAGE + slot);
            SummonerType type = arena.bosses.isEmpty() ? null : plugin.store().byName(true, arena.bosses.get(0));
            String name = type != null && type.customName != null ? type.customName : arena.name;
            if (level < arena.level) {
                inventory.setItem(slot, icon(Material.BARRIER, name, "Locked",
                        "Needs combat level " + arena.level, "You are level " + level));
                continue;
            }
            long wait = manager.arenas().cooldownLeft(arena, owner.getUniqueId());
            Material shown = type != null && type.block != null && type.block.isItem() ? type.block
                    : Material.WITHER_SKELETON_SKULL;
            inventory.setItem(slot, icon(shown, name, "Combat level " + arena.level,
                    wait > 0 ? "Ready in " + (wait / 60) + "m " + (wait % 60) + "s" : "Click to fight"));
        }
        if (page > 0) {
            inventory.setItem(PREVIOUS, icon(Material.ARROW, "Previous page"));
        }
        if (page < pageCount(bosses.size(), PER_PAGE) - 1) {
            inventory.setItem(NEXT, icon(Material.ARROW, "Next page"));
        }
        inventory.setItem(CLOSE, icon(Material.BARRIER, "Close"));
    }

    @Override
    boolean adminOnly() {
        return false;
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (slot == PREVIOUS && page > 0) {
            page--;
            render();
        } else if (slot == NEXT && page < pageCount(bosses.size(), PER_PAGE) - 1) {
            page++;
            render();
        } else if (slot == CLOSE) {
            org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> player.closeInventory());
        } else if (slot < PER_PAGE && page * PER_PAGE + slot < bosses.size()) {
            Arena arena = bosses.get(page * PER_PAGE + slot);
            org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                player.closeInventory();
                manager.start(player, arena);
            });
        }
    }
}
