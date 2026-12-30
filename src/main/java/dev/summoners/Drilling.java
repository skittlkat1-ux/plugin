package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.SoundGroup;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Drills mine while right-click is held, so there is no swinging animation. Left-click does nothing with them.
 */
final class Drilling implements Listener, Runnable {

    private static final NamespacedKey LOCK = new NamespacedKey("summoners", "drill_lock");
    /** A held right-click repeats every 4 ticks. A few more allow for lag. */
    private static final int HELD_TICKS = 7;

    private static final class Session {
        int until;
        int wait;
        Block block;
        float progress;
    }

    private final Store store;
    private final Toughness toughness;
    private final Map<UUID, Session> sessions = new HashMap<>();

    Drilling(Store store, Toughness toughness) {
        this.store = store;
        this.toughness = toughness;
    }

    private static boolean drill(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return false;
        }
        String id = stack.getItemMeta().getPersistentDataContainer()
                .getOrDefault(Catalogue.ID_KEY, PersistentDataType.STRING, "");
        return id.startsWith("drill_") || id.startsWith("newdrill_");
    }

    private static boolean drilling(Player player) {
        return player.getGameMode() != GameMode.SPECTATOR && drill(player.getInventory().getItemInMainHand());
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK
                || block == null || block.getState() instanceof TileState || !drilling(event.getPlayer())) {
            return;
        }
        sessions.computeIfAbsent(event.getPlayer().getUniqueId(), id -> new Session()).until =
                Bukkit.getCurrentTick() + HELD_TICKS;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onLeftClick(BlockDamageEvent event) {
        if (drilling(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** Starts afresh, so nothing from the old mode is left on the player or their screen. */
    @EventHandler(ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent event) {
        Player player = event.getPlayer();
        Session session = sessions.remove(player.getUniqueId());
        if (session != null && session.block != null) {
            player.sendBlockDamage(session.block.getLocation(), 0);
        }
        // Put back next tick if a drill is still held, which also tells the player's game about it again.
        lock(player, false);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        sessions.remove(event.getPlayer().getUniqueId());
        lock(event.getPlayer(), false);
    }

    /** A break speed of nothing while a drill is held stops left-click showing any mining. */
    private static void lock(Player player, boolean on) {
        AttributeInstance speed = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (speed == null) {
            return;
        }
        AttributeModifier modifier = new AttributeModifier(LOCK, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        boolean has = speed.getModifiers().stream().anyMatch(m -> LOCK.equals(m.getKey()));
        if (on && !has) {
            speed.addTransientModifier(modifier);
        } else if (!on && has) {
            speed.removeModifier(modifier);
        }
    }

    /** Runs every tick. */
    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            boolean holding = drilling(player);
            Session session = sessions.get(player.getUniqueId());
            if (session != null && (!holding || Bukkit.getCurrentTick() > session.until)) {
                if (session.block != null) {
                    player.sendBlockDamage(session.block.getLocation(), 0);
                }
                sessions.remove(player.getUniqueId());
                session = null;
            }
            if (session != null) {
                drillOn(player, session);
            }
            lock(player, holding);
        }
    }

    private void drillOn(Player player, Session session) {
        if (session.wait > 0) {
            session.wait--;
            return;
        }
        Block block = player.getTargetBlockExact(5);
        BlockFace face = player.getTargetBlockFace(5);
        if (block == null || face == null || block.getState() instanceof TileState
                || store.placed.containsKey(BlockKey.of(block))) {
            return;
        }
        PlacedSummoner record = store.generated.get(BlockKey.of(block));
        if (record == null && !(Tag.MINEABLE_PICKAXE.isTagged(block.getType())
                && block.getType().getHardness() >= 0)) {
            return;
        }
        if (!block.equals(session.block)) {
            if (session.block != null) {
                player.sendBlockDamage(session.block.getLocation(), 0);
            }
            session.block = block;
            session.progress = 0;
        }
        lock(player, false);
        toughness.apply(player, block);
        float speed = block.getBreakSpeed(player);
        // The same blocks that break at once when left-clicked.
        if (record != null && (record.original != null || Abilities.worn(player).equals("miner_flint")
                && ThreadLocalRandom.current().nextInt(100) < 5)) {
            speed = 1;
        }
        boolean creative = player.getGameMode() == GameMode.CREATIVE;
        if (creative) {
            speed = 1;
        }
        session.progress += speed;

        int tick = Bukkit.getCurrentTick();
        if (tick % 3 == 0) {
            Vector out = face.getDirection().multiply(0.55);
            var at = block.getLocation().add(0.5, 0.5, 0.5).add(out);
            player.getWorld().spawnParticle(Particle.BLOCK, at, 4, 0.2, 0.2, 0.2, block.getBlockData());
            player.getWorld().spawnParticle(Particle.CRIT, at, 2, 0.15, 0.15, 0.15, 0.05);
        }
        if (tick % 4 == 0) {
            SoundGroup sounds = block.getBlockData().getSoundGroup();
            player.getWorld().playSound(block.getLocation(), sounds.getHitSound(), SoundCategory.BLOCKS, 0.4f, 0.8f);
        }

        if (session.progress < 1) {
            player.sendBlockDamage(block.getLocation(), Math.max(0, session.progress));
            return;
        }
        player.sendBlockDamage(block.getLocation(), 0);
        session.block = null;
        session.progress = 0;
        // As in the normal game, only blocks that break at once have no pause after them.
        // Creative breaks anything at once, so it pauses too, or it would race ahead.
        session.wait = speed >= 1 && !creative ? 0 : 5;
        player.breakBlock(block);
    }
}
