package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * /visible shows every spawner block as a redstone block, to whoever typed it only, until typed again.
 * The blocks in the world are not changed. Run every second, since the game redraws the real block
 * when it is clicked or its chunk reloads.
 */
final class VisibleCommand implements CommandExecutor, Listener, Runnable {

    /** Far blocks are not loaded by the player's game anyway. */
    private static final double RANGE = 160;

    private final Store store;
    private final Set<UUID> viewers = new HashSet<>();

    VisibleCommand(Store store) {
        this.store = store;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use this.", NamedTextColor.RED));
            return true;
        }
        if (viewers.remove(player.getUniqueId())) {
            show(player, false);
            player.sendMessage(Component.text("Spawner blocks look normal again.", NamedTextColor.YELLOW));
        } else {
            viewers.add(player.getUniqueId());
            int found = show(player, true);
            player.sendMessage(Component.text("Showing spawner blocks as redstone (" + found
                    + " nearby). Type /visible again to stop.", NamedTextColor.GREEN));
        }
        return true;
    }

    /** Draws the nearby spawners as redstone or as they are, returning how many there were. */
    private int show(Player player, boolean redstone) {
        int found = 0;
        for (Map.Entry<BlockKey, PlacedSummoner> entry : store.placed.entrySet()) {
            BlockKey key = entry.getKey();
            SummonerType type = store.byId(entry.getValue().typeId);
            if (type == null || !type.spawner || !key.world().equals(player.getWorld().getUID())
                    || !player.getWorld().isChunkLoaded(key.x() >> 4, key.z() >> 4)) {
                continue;
            }
            Location at = new Location(player.getWorld(), key.x(), key.y(), key.z());
            if (at.distanceSquared(player.getLocation()) > RANGE * RANGE) {
                continue;
            }
            Block block = at.getBlock();
            if (block.getType() != entry.getValue().material) {
                continue;
            }
            player.sendBlockChange(at, redstone ? Material.REDSTONE_BLOCK.createBlockData() : block.getBlockData());
            found++;
        }
        return found;
    }

    @Override
    public void run() {
        for (UUID id : viewers) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                show(player, true);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        viewers.remove(event.getPlayer().getUniqueId());
    }
}
