package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/** /levels: each of your levels and how far it is to the next one. */
final class LevelsMenu extends Menu {

    LevelsMenu(SummonersPlugin plugin, Economy economy, Player player) {
        super(plugin);
        createInventory(27, "Your levels");
        UUID id = player.getUniqueId();
        long combat = economy.combatXp(id);
        long mining = economy.miningXp(id);
        long crafting = economy.craftingXp(id);
        skill(10, Material.DIAMOND_SWORD, "Combat", combat, "Kill mobs");
        skill(12, Material.DIAMOND_PICKAXE, "Mining", mining, "Mine blocks");
        skill(14, Material.CRAFTING_TABLE, "Crafting", crafting, "Craft items with /craft");
        long overall = economy.overallLevel(id);
        long sum = Economy.level(combat) + Economy.level(mining) + Economy.level(crafting);
        inventory.setItem(16, icon(Material.NETHER_STAR, "Overall: level " + overall,
                "The average of your other three.",
                "Gain " + (3 * (overall + 1) - sum) + " more levels in any of them",
                "to reach level " + (overall + 1) + "."));
    }

    private void skill(int slot, Material material, String name, long xp, String how) {
        long level = Economy.level(xp);
        long into = xp - Economy.xpForLevel(level);
        long needed = Economy.xpForLevel(level + 1) - Economy.xpForLevel(level);
        int filled = (int) (into * 20 / needed);
        inventory.setItem(slot, icon(material, name + ": level " + level,
                "|".repeat(filled) + ".".repeat(20 - filled),
                Economy.number(into) + " / " + Economy.number(needed) + " XP",
                Economy.number(needed - into) + " XP to level " + (level + 1),
                how + " to earn XP."));
    }

    @Override
    boolean adminOnly() {
        return false;
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
    }
}
