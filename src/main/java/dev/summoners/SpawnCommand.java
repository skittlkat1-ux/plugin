package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/** /spawn and /setspawn, and starting new players at spawn. */
final class SpawnCommand implements CommandExecutor, Listener {

    private final SummonersPlugin plugin;
    private final SpawnStore store;

    SpawnCommand(SummonersPlugin plugin, SpawnStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (command.getName().equalsIgnoreCase("setspawn")) {
            if (!player.hasPermission(SummonersPlugin.PERMISSION)) {
                return true;
            }
            if (player.getWorld().getName().equals("summoners_arenas")) {
                player.sendMessage(Component.text("Spawn cannot be in a boss arena.", NamedTextColor.RED));
                return true;
            }
            store.set(player.getLocation());
            player.sendMessage(Component.text("Spawn set here.", NamedTextColor.GREEN));
            return true;
        }
        // Until /setspawn is used, the main world's own spawn point.
        Location spawn = store.location() != null ? store.location()
                : Bukkit.getWorlds().get(0).getSpawnLocation().add(0.5, 0, 0.5);
        player.leaveVehicle();
        if (player.teleport(spawn)) {
            player.setFallDistance(0);
            player.sendMessage(Component.text("Teleported to spawn.", NamedTextColor.GREEN));
        }
        return true;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPlayedBefore() && store.location() != null) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline() && store.location() != null) {
                    player.teleport(store.location());
                }
            });
        }
    }
}
