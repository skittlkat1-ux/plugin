package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;

import java.util.Comparator;
import java.util.List;

/** Floating leaderboards. They are saved with the world; the tag says which category each one shows. */
final class Holograms {

    private final Economy economy;
    private final NamespacedKey key;

    Holograms(SummonersPlugin plugin, Economy economy) {
        this.economy = economy;
        this.key = new NamespacedKey(plugin, "leaderboard");
    }

    void place(Location location, Category category) {
        location.getWorld().spawn(location, TextDisplay.class, display -> {
            display.setBillboard(Display.Billboard.CENTER);
            display.setPersistent(true);
            display.getPersistentDataContainer().set(key, PersistentDataType.STRING, category.id());
            display.text(text(category));
        });
    }

    /** Removes the closest leaderboard within 5 blocks. Returns false if there is none. */
    boolean removeNearest(Location location) {
        return location.getWorld().getNearbyEntities(location, 5, 5, 5).stream()
                .filter(e -> e instanceof TextDisplay && e.getPersistentDataContainer().has(key))
                .min(Comparator.comparingDouble((Entity e) -> e.getLocation().distanceSquared(location)))
                .map(e -> {
                    e.remove();
                    return true;
                })
                .orElse(false);
    }

    /** Refreshes every loaded leaderboard. */
    void updateAll() {
        for (World world : Bukkit.getWorlds()) {
            for (TextDisplay display : world.getEntitiesByClass(TextDisplay.class)) {
                String id = display.getPersistentDataContainer().get(key, PersistentDataType.STRING);
                Category category = id == null ? null : Category.parse(id);
                if (category != null) {
                    display.text(text(category));
                } else if (id != null) {
                    // A category that no longer exists, such as the old pickups board.
                    display.remove();
                }
            }
        }
    }

    private Component text(Category category) {
        Component text = Component.text("✦ TOP 10 " + category.title.toUpperCase(java.util.Locale.ROOT) + " ✦",
                NamedTextColor.GOLD).decorate(TextDecoration.BOLD);
        List<Economy.Stats> top = economy.top(category);
        for (int rank = 0; rank < top.size(); rank++) {
            Economy.Stats stats = top.get(rank);
            // Built separately so the heading's bold does not carry into the rows.
            Component row = Component.text("#" + (rank + 1) + " ", NamedTextColor.YELLOW)
                    .append(Component.text(stats.name() + "  ", NamedTextColor.WHITE))
                    .append(Component.text(category.format(stats), NamedTextColor.AQUA))
                    .decoration(TextDecoration.BOLD, false);
            text = text.appendNewline().append(row);
        }
        return text;
    }
}
