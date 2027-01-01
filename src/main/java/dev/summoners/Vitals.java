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
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.HexFormat;
import java.util.UUID;

/**
 * Health as a number above the hotbar in place of the hearts, the experience bar showing whichever
 * skill was trained last, and no health coming back by itself. Run every few ticks.
 */
final class Vitals implements Listener, Runnable {

    /** A small resource pack of see-through hearts and hunger icons, so that only the number is left. */
    private static final UUID PACK_ID = UUID.fromString("6b0f3c2e-8f0a-4d55-9a1e-2d6c7a51b9e4");
    private static final String PACK_URL = "https://raw.githubusercontent.com/skittlkat1-ux/plugin/"
            + "a480ca78d4087287de4c99ae14d5907258dc3ec9/pack/depthfall-hud.zip";
    private static final byte[] PACK_HASH = HexFormat.of().parseHex("03f50c7bdcb892c2ba03c4233a992a6e17f9d044");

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

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        event.getPlayer().addResourcePack(PACK_ID, PACK_URL, PACK_HASH,
                "Shows your health as a number instead of hearts.", false);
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
