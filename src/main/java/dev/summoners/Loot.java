package dev.summoners;

import org.bukkit.inventory.ItemStack;

/** One item a spawned mob holds, and its percentage chance of dropping. */
final class Loot {

    final ItemStack item;
    double chance;

    Loot(ItemStack item, double chance) {
        this.item = item;
        this.chance = chance;
    }
}
