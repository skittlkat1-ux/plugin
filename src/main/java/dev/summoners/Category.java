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
