package dev.summoners;

import org.bukkit.Location;

import java.util.UUID;

/** A box of the world that needs a level to enter. */
final class Area {

    String name;
    int level;
    String colour = "#FF3B3B";
    /** Covers every height, so the border cannot be jumped, pillared or tunnelled past. */
    boolean fullHeight = true;
    UUID world;
    int minX;
    int minY;
    int minZ;
    int maxX;
    int maxY;
    int maxZ;

    Area(String name) {
        this.name = name;
    }

    void bounds(Location a, Location b) {
        world = a.getWorld().getUID();
        minX = Math.min(a.getBlockX(), b.getBlockX());
        minY = Math.min(a.getBlockY(), b.getBlockY());
        minZ = Math.min(a.getBlockZ(), b.getBlockZ());
        maxX = Math.max(a.getBlockX(), b.getBlockX());
        maxY = Math.max(a.getBlockY(), b.getBlockY());
        maxZ = Math.max(a.getBlockZ(), b.getBlockZ());
    }

    /** Whether a player standing here is inside, counting their head as well as their feet. */
    boolean contains(Location at) {
        return at.getWorld() != null && at.getWorld().getUID().equals(world)
                && at.getBlockX() >= minX && at.getBlockX() <= maxX
                && at.getBlockZ() >= minZ && at.getBlockZ() <= maxZ
                && (fullHeight || at.getY() + 1.8 > minY && at.getY() < maxY + 1);
    }
}
