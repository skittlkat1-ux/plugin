package dev.summoners;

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
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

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
            + "829d16edcdcced07ac1b8a15a5e956f9a48319ed/pack/depthfall-hud.zip";
    private static final byte[] PACK_HASH = HexFormat.of().parseHex("1470c7d12bb2b8cc40f0d34e5dd47d3a12878185");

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
                Hud.health(player, player.getHealth(), max.getValue(), player.getAbsorptionAmount());
            }
            economy.showBar(player);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        event.getPlayer().addResourcePack(PACK_ID, PACK_URL, PACK_HASH,
                "Shows your health as a number instead of hearts.", false);
    }

    /** The low health number needs the pack's font, so without it the plain one is shown. */
    @EventHandler
    public void onPack(PlayerResourcePackStatusEvent event) {
        if (PACK_ID.equals(event.getID())) {
            Hud.pack(event.getPlayer(),
                    event.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED);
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
