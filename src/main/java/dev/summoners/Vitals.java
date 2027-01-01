package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;

/**
 * One row of hearts with the real health as a number above the hotbar, the experience bar showing whichever
 * skill was trained last, and no health coming back by itself. Run every few ticks.
 */
final class Vitals implements Listener, Runnable {

    private final Economy economy;

    Vitals(Economy economy) {
        this.economy = economy;
    }

    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.isHealthScaled() || player.getHealthScale() != 20) {
                player.setHealthScale(20);
            }
            AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
            if (max != null) {
                String text = "\u2764 " + (int) Math.ceil(player.getHealth()) + " / " + (int) Math.ceil(max.getValue());
                if (player.getAbsorptionAmount() > 0) {
                    text += " (+" + (int) Math.ceil(player.getAbsorptionAmount()) + ")";
                }
                Hud.health(player, Component.text(text, NamedTextColor.RED));
            }
            economy.showBar(player);
        }
    }

    /** No healing from a full hunger bar or on peaceful. Potions, items and abilities still heal. */
    @EventHandler(ignoreCancelled = true)
    public void onRegain(EntityRegainHealthEvent event) {
        if (event.getEntity() instanceof Player
                && (event.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED
                || event.getRegainReason() == EntityRegainHealthEvent.RegainReason.REGEN)) {
            event.setCancelled(true);
        }
    }

    /** The experience bar shows skills, so the game's own experience is not collected or dropped. */
    @EventHandler
    public void onExperience(PlayerExpChangeEvent event) {
        event.setAmount(0);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        event.setDroppedExp(0);
    }
}
