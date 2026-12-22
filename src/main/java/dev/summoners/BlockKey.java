package dev.summoners;

import org.bukkit.block.Block;

import java.util.UUID;

/** Position of a block in a particular world. */
public record BlockKey(UUID world, int x, int y, int z) {

    static BlockKey of(Block block) {
        return new BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
    }
}
