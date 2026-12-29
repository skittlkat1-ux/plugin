package dev.summoners;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Summoner-placed blocks mine as quickly as stone with whatever the player is holding, then slower by
 * the spawner's toughness. Done by changing the player's break speed while they are mining one.
 */
public final class Toughness implements Listener {

    private static final NamespacedKey KEY = new NamespacedKey("summoners", "toughness");

    private final Store store;

    Toughness(Store store) {
        this.store = store;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStartMining(BlockDamageEvent event) {
        apply(event.getPlayer(), event.getBlock());
    }

    /** Sets the player's break speed for mining this block. */
    void apply(Player player, Block block) {
        clear(player);
        PlacedSummoner record = store.generated.get(BlockKey.of(block));
        if (record == null || record.material != block.getType()) {
            return;
        }
        SummonerType type = store.byId(record.typeId);
        AttributeInstance speed = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        float hardness = block.getType().getHardness();
        // Blocks that break at once, or never, are left alone.
        if (type == null || speed == null || hardness <= 0) {
            return;
        }
        double change = likeStone(block, player.getInventory().getItemInMainHand(), hardness)
                / Math.max(1, type.toughness) - 1;
        // Transient, so it is never saved with the player.
        speed.addTransientModifier(new AttributeModifier(KEY, change,
                AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    private static final float STONE_HARDNESS = 1.5f;

    /** How much faster this block has to be mined to take as long as stone would with the same item. */
    private static double likeStone(Block block, ItemStack held, float hardness) {
        BlockData here = block.getBlockData();
        BlockData stone = Material.STONE.createBlockData();
        // The game mines at a third of the speed or less when the tool cannot collect the block.
        double asStone = stone.getDestroySpeed(held, true) / STONE_HARDNESS / (stone.isPreferredTool(held) ? 30 : 100);
        boolean collects = !here.requiresCorrectToolForDrops() || here.isPreferredTool(held);
        double asItIs = here.getDestroySpeed(held, true) / hardness / (collects ? 30 : 100);
        return asItIs > 0 ? asStone / asItIs : 1;
    }

    @EventHandler
    public void onStopMining(BlockDamageAbortEvent event) {
        clear(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBreak(BlockBreakEvent event) {
        clear(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clear(event.getPlayer());
    }

    private static void clear(Player player) {
        AttributeInstance speed = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (speed != null) {
            speed.removeModifier(new AttributeModifier(KEY, 0, AttributeModifier.Operation.ADD_NUMBER));
        }
    }
}
