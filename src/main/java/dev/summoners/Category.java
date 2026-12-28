package dev.summoners;

import org.bukkit.Material;

import java.util.Locale;
import java.util.function.ToLongFunction;

/** The things players can be ranked by. */
enum Category {
    COINS("Coins", Material.GOLD_INGOT, Economy.Stats::coins),
    PLAYTIME("Playtime", Material.CLOCK, Economy.Stats::playtime),
    KILLS("Mob Kills", Material.IRON_SWORD, Economy.Stats::kills),
    COMBAT("Combat Level", Material.DIAMOND_SWORD, Economy.Stats::combatXp),
    MINING("Mining Level", Material.DIAMOND_PICKAXE, Economy.Stats::miningXp),
    CRAFTING("Crafting Level", Material.CRAFTING_TABLE, Economy.Stats::craftingXp),
    /** Ranked by the levels added together, which separates players with the same rounded average. */
    OVERALL("Overall Level", Material.NETHER_STAR,
            stats -> Economy.level(stats.combatXp()) + Economy.level(stats.miningXp())
                    + Economy.level(stats.craftingXp())),
    BLOCKS("Blocks Mined", Material.IRON_PICKAXE, Economy.Stats::blocks);

    final String title;
    final Material icon;
    final ToLongFunction<Economy.Stats> value;

    Category(String title, Material icon, ToLongFunction<Economy.Stats> value) {
        this.title = title;
        this.icon = icon;
        this.value = value;
    }

    String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    String format(Economy.Stats stats) {
        if (this == COMBAT) {
            return "Lv " + Economy.level(stats.combatXp());
        }
        if (this == MINING) {
            return "Lv " + Economy.level(stats.miningXp());
        }
        if (this == CRAFTING) {
            return "Lv " + Economy.level(stats.craftingXp());
        }
        if (this == OVERALL) {
            return "Lv " + stats.overall();
        }
        return this == PLAYTIME ? Economy.formatTime(stats.playtime()) : Economy.number(value.applyAsLong(stats));
    }

    /** The category with this id, or null. */
    static Category parse(String text) {
        for (Category category : values()) {
            if (category.id().equalsIgnoreCase(text)) {
                return category;
            }
        }
        return null;
    }
}
