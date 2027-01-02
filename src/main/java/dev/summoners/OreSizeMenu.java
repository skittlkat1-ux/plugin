package dev.summoners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** One ore summoner's section: its block in each of the three sizes, and its settings. */
final class OreSizeMenu extends Menu {

    private static final int SMALL = 11;
    private static final int MEDIUM = 13;
    private static final int LARGE = 15;
    private static final int BACK = 18;
    private static final int SETTINGS = 22;

    private final SummonerType type;

    OreSizeMenu(SummonersPlugin plugin, SummonerType type) {
        super(plugin);
        this.type = type;
        createInventory(27, type.name + ": ore sizes");
        inventory.setItem(SMALL, icon(type.ore.drop, "Small", "Needs 1x1x1 of air", "Click to get the block"));
        inventory.setItem(MEDIUM, icon(type.ore.drop, "Medium", "Needs 2x2 of air, 1 tall", "Click to get the block"));
        inventory.setItem(LARGE, icon(type.ore.drop, "Large", "Needs 3x3 of air, 2 tall", "Click to get the block"));
        inventory.setItem(BACK, icon(Material.ARROW, "Back"));
        inventory.setItem(SETTINGS, icon(Material.COMPARATOR, "Settings", "Edit this summoner"));
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (slot == BACK) {
            openNextTick(player, new MainMenu(plugin, false, 0));
        } else if (plugin.store().byId(type.id) == null || !type.growsOre()) {
            openNextTick(player, new MainMenu(plugin, false, 0));
        } else if (slot == SETTINGS) {
            openNextTick(player, new EditorMenu(plugin, type));
        } else if (slot == SMALL || slot == MEDIUM || slot == LARGE) {
            plugin.blocks().give(player, type, slot == SMALL ? 1 : slot == MEDIUM ? 2 : 3);
        }
    }
}
