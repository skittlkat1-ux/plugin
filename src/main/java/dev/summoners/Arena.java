package dev.summoners;

import org.bukkit.util.Vector;

/** A saved boss arena. Spots are measured from the lowest corner of the saved area. */
final class Arena {

    final String name;
    static final int MAX_BOSSES = 10;

    /** Spawner type names, one entry for each boss. A name can appear more than once. */
    final java.util.List<String> bosses = new java.util.ArrayList<>();
    int level;
    /** Seconds a player waits between fights here. */
    int cooldown = 300;
    /** Each arena has its own row in the arena world, so different arenas never overlap. */
    int row;
    /** The area in the world it was built in, kept so that it can be saved again. */
    String world;
    int minX;
    int minY;
    int minZ;
    int sizeX;
    int sizeY;
    int sizeZ;
    Vector playerSpot;
    float playerYaw;
    Vector bossSpot;

    Arena(String name) {
        this.name = name;
    }

    boolean ready() {
        return playerSpot != null && bossSpot != null;
    }
}
