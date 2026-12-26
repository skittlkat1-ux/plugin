package dev.summoners;

import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Makes tough summoner-placed blocks slower to mine by lowering the player's break speed
 * while they are mining one. The player's tool and bonuses still count.
 */
public final class Toughness implements Listener {

    private static final NamespacedKey KEY = new NamespacedKey("summoners", "toughness");

    private final Store store;

    Toughness(Store store) {
        this.store = store;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStartMining(BlockDamageEvent event) {
        clear(event.getPlayer());
        Block block = event.getBlock();
        PlacedSummoner record = store.generated.get(BlockKey.of(block));
        if (record == null || record.material != block.getType()) {
            return;
        }
        SummonerType type = store.byId(record.typeId);
        AttributeInstance speed = event.getPlayer().getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (type == null || type.toughness <= 1 || speed == null) {
            return;
        }
        // Transient, so it is never saved with the player.
        speed.addTransientModifier(new AttributeModifier(KEY, 1 / type.toughness - 1,
                AttributeModifier.Operation.MULTIPLY_SCALAR_1));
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
