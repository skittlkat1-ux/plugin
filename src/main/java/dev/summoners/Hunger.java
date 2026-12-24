package dev.summoners;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

/** Players never lose hunger. */
final class Hunger implements Listener {

    static final int FULL = 20;

    @EventHandler(ignoreCancelled = true)
    public void onChange(FoodLevelChangeEvent event) {
        if (event.getFoodLevel() < event.getEntity().getFoodLevel()) {
            event.setCancelled(true);
        }
    }

    /** Tops up anyone who was already hungry. */
    static void fill(Player player) {
        player.setFoodLevel(FULL);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        fill(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        fill(event.getPlayer());
    }
}
