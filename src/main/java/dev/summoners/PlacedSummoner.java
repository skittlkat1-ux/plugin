package dev.summoners;

import org.bukkit.Material;

import java.util.UUID;

/** One summoner block in the world. */
public final class PlacedSummoner {

    final UUID typeId;
    /** The block we last put or saw there. A mismatch means something else replaced it. */
    Material material;
    /** What an ability turned this block from, or null. */
    Material original;
    /** Loaded ticks since the last spawn. Not saved. */
    int elapsed;

    PlacedSummoner(UUID typeId, Material material) {
        this.typeId = typeId;
        this.material = material;
    }
}
