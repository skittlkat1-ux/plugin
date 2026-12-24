package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Settings for one arena. */
final class ArenaEditMenu extends Menu {

    private static final int BOSS = 10;
    private static final int LEVEL = 11;
    private static final int COOLDOWN = 12;
    private static final int PLAYER_SPOT = 14;
    private static final int BOSS_SPOT = 15;
    private static final int RESAVE = 16;
    private static final int BACK = 22;

    private final ArenaManager manager;
    private final Arena arena;

    ArenaEditMenu(SummonersPlugin plugin, ArenaManager manager, Arena arena) {
        super(plugin);
        this.manager = manager;
        this.arena = arena;
        createInventory(27, "Arena: " + arena.name);
        render();
    }

    private void render() {
        inventory.setItem(BOSS, icon(Material.ZOMBIE_HEAD, "Boss: " + arena.boss,
                "Click to pick the next spawner"));
        inventory.setItem(LEVEL, icon(Material.EXPERIENCE_BOTTLE, "Combat level: " + arena.level,
                "Left click +1, right click -1"));
        inventory.setItem(COOLDOWN, icon(Material.CLOCK,
                "Cooldown: " + (arena.cooldown / 60) + "m " + (arena.cooldown % 60) + "s",
                "Left click +1 minute, right click -1 minute"));
        inventory.setItem(PLAYER_SPOT, icon(Material.PLAYER_HEAD,
                "Player spot: " + (arena.playerSpot == null ? "not set" : "set"),
                "Stand there in your build, then click"));
        inventory.setItem(BOSS_SPOT, icon(Material.SPAWNER,
                "Boss spot: " + (arena.bossSpot == null ? "not set" : "set"),
                "Stand there in your build, then click"));
        inventory.setItem(RESAVE, icon(Material.STRUCTURE_BLOCK, "Save the build again",
                "Use after changing the arena"));
        inventory.setItem(BACK, icon(Material.ARROW, "Back"));
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        change(player, slot, 1);
    }

    @Override
    void rightClick(Player player, int slot, ItemStack cursor) {
        change(player, slot, -1);
    }

    private void change(Player player, int slot, int step) {
        if (manager.arenas().get(arena.name) != arena) {
            openNextTick(player, new ArenaMenu(plugin, manager));
            return;
        }
        switch (slot) {
            case BOSS -> {
                List<String> names = plugin.store().types(true).stream().map(t -> t.name).toList();
                if (!names.isEmpty()) {
                    int now = names.indexOf(arena.boss);
                    arena.boss = names.get(Math.floorMod(now + step, names.size()));
                }
            }
            case LEVEL -> arena.level = Math.clamp(arena.level + step, 0, 1000);
            case COOLDOWN -> arena.cooldown = Math.clamp(arena.cooldown + step * 60, 0, 604800);
            case PLAYER_SPOT, BOSS_SPOT -> player.sendMessage(Component.text(
                    ArenaCommand.setSpot(player, arena, slot == BOSS_SPOT), NamedTextColor.YELLOW));
            case RESAVE -> player.sendMessage(Component.text(
                    ArenaCommand.resave(manager, arena), NamedTextColor.YELLOW));
            case BACK -> {
                openNextTick(player, new ArenaMenu(plugin, manager));
                return;
            }
            default -> {
                return;
            }
        }
        manager.arenas().save();
        render();
    }
}
