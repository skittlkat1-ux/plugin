package dev.summoners;

import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A burst of particles on a mob, on the side it was hit from, whenever a player's attack lands. */
final class Impacts implements Listener {

    private final DamageSets combat;
    /** The tick each mob last showed a burst, so that hits landing together show one. */
    private final Map<UUID, Integer> shown = new HashMap<>();

    Impacts(DamageSets combat) {
        this.combat = combat;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        Object source = damager instanceof Projectile shot ? shot.getShooter() : damager;
        // Poison, burning and the like ticking away are not fresh hits.
        if (!(source instanceof Player player) || !(event.getEntity() instanceof Mob mob) || combat.overTime) {
            return;
        }
        int now = Bukkit.getCurrentTick();
        Integer last = shown.put(mob.getUniqueId(), now);
        if (last != null && last == now) {
            return;
        }
        if (shown.size() > 500) {
            shown.values().removeIf(tick -> tick < now);
        }
        Location at = point(damager instanceof Projectile ? damager.getLocation() : player.getEyeLocation(), mob);
        at.getWorld().spawnParticle(Particle.CRIT, at, 12, 0.1, 0.1, 0.1, 0.35);
        at.getWorld().spawnParticle(Particle.DUST, at, 14, 0.2, 0.2, 0.2, 0,
                new Particle.DustOptions(colour(player.getInventory().getItemInMainHand()), 1.2f));
    }

    /** The point on the edge of the mob that faces where the attack came from. */
    private static Location point(Location from, Mob mob) {
        BoundingBox box = mob.getBoundingBox();
        Vector towards = from.toVector().subtract(box.getCenter()).setY(0);
        double out = Math.min(towards.length(), box.getWidthX() / 2);
        Vector spot = box.getCenter();
        if (towards.lengthSquared() > 0.01) {
            spot.add(towards.normalize().multiply(out));
        }
        double margin = Math.min(0.2, box.getHeight() / 3);
        spot.setY(Math.clamp(from.getY() - 0.3, box.getMinY() + margin, box.getMaxY() - margin));
        return spot.toLocation(mob.getWorld());
    }

    /** The colour of a custom weapon's name, or white. */
    private static Color colour(ItemStack held) {
        if (!held.isEmpty() && held.hasItemMeta() && held.getItemMeta().getPersistentDataContainer()
                .getOrDefault(Catalogue.ID_KEY, PersistentDataType.STRING, "")
                .matches("(sword|bow|hammer|axe|spear)_.*")) {
            net.kyori.adventure.text.Component name = held.getItemMeta().customName();
            TextColor colour = name == null ? null : name.color();
            if (colour != null) {
                return Color.fromRGB(colour.value());
            }
        }
        return Color.WHITE;
    }
}
