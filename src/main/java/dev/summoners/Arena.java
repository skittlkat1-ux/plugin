package dev.summoners;

import org.bukkit.util.Vector;

/** A saved boss arena. Spots are measured from the lowest corner of the saved area. */
final class Arena {

    final String name;
    /** The spawner type whose mob is the boss. */
    String boss;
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
