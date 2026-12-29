package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Critical hits, chain hits, and the damage numbers that float up from a mob that is hit. */
final class Hits implements Listener {

    static final double CRIT_DAMAGE = 1.5;

    /** The mob that the hit being dealt right now is a critical one on. */
    static UUID critOn;

    private final SummonersPlugin plugin;
    private final DamageSets combat;
    private final Set<TextDisplay> numbers = new HashSet<>();

    Hits(SummonersPlugin plugin, DamageSets combat) {
        this.plugin = plugin;
        this.combat = combat;
    }

    /** The held weapon's chance of a critical hit, as a percentage. */
    static double critChance(Player player) {
        String kind = Reforge.kind(player.getInventory().getItemInMainHand());
        if (kind == null) {
            return 0;
        }
        return (kind.equals("hammer") ? 5 : 1) + 3 * Enchants.level(player, Enchants.Type.CRITICAL)
                + Reforge.crit(player);
    }

    /** Jumps from one mob to the closest other one. */
    static void chain(DamageSets combat, Player player, Mob from, double damage) {
        Location start = from.getLocation().add(0, from.getHeight() / 2, 0);
        Mob best = null;
        for (Mob other : combat.mobs(start, 5)) {
            if (other != from && from.hasLineOfSight(other) && (best == null
                    || other.getLocation().distanceSquared(start) < best.getLocation().distanceSquared(start))) {
                best = other;
            }
        }
        if (best == null) {
            return;
        }
        Vector step = best.getLocation().add(0, best.getHeight() / 2, 0).subtract(start).toVector();
        double length = step.length();
        step.normalize();
        for (double along = 0; along < length; along += 0.25) {
            start.getWorld().spawnParticle(Particle.ELECTRIC_SPARK,
                    start.clone().add(step.clone().multiply(along)), 1, 0, 0, 0, 0);
        }
        combat.strike(player, best, damage);
    }

    /** Also sees cancelled hits, so that a critical one is never left over for the next. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onHit(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        Object source = damager instanceof Projectile shot ? shot.getShooter() : damager;
        if (!(source instanceof Player player) || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        boolean crit = mob.getUniqueId().equals(critOn);
        if (crit) {
            critOn = null;
        }
        double damage = event.getFinalDamage();
        if (event.isCancelled() || damage <= 0) {
            return;
        }
        if (Settings.on(player, Settings.Option.DAMAGE_NUMBERS)) {
            // Mobs with more health than the server allows take less, so show the hit at full size.
        Double scale = mob.getPersistentDataContainer().get(NamespacedKey.fromString("summoners:damage_scale"),
                PersistentDataType.DOUBLE);
        show(player, mob, scale == null ? damage : damage / scale, crit);
        }
    }

    private void show(Player player, Mob mob, double damage, boolean crit) {
        String amount = damage < 10 && Math.round(damage * 10) % 10 != 0
                ? Double.toString(Math.round(damage * 10) / 10.0) : Economy.number(Math.max(1, Math.round(damage)));
        Component text = crit
                ? Component.text("\u2727 " + amount + " \u2727", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD)
                : Component.text(amount, combat.overTime ? NamedTextColor.GRAY : NamedTextColor.WHITE);
        // Scattered round the mob, towards the player's side of it, so that numbers do not cover each other.
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vector towards = player.getLocation().toVector().subtract(mob.getLocation().toVector()).setY(0);
        if (towards.lengthSquared() > 0.01) {
            towards.normalize().multiply(mob.getWidth() / 2 + 0.3);
        }
        Location at = mob.getLocation().add(towards)
                .add(random.nextDouble(-0.4, 0.4), mob.getHeight() * 0.7 + random.nextDouble(0.4),
                        random.nextDouble(-0.4, 0.4));
        at.setYaw(0);
        at.setPitch(0);
        TextDisplay number = at.getWorld().spawn(at, TextDisplay.class, display -> {
            display.text(text);
            display.setBillboard(Display.Billboard.CENTER);
            display.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            display.setShadowed(true);
            display.setSeeThrough(true);
            display.setPersistent(false);
            display.setTeleportDuration(1);
            display.setVisibleByDefault(false);
        });
        // Only the player who dealt the damage sees it.
        player.showEntity(plugin, number);
        numbers.add(number);
        combat.repeat(16, tick -> {
            number.teleport(number.getLocation().add(0, 0.04, 0));
            return number.isValid();
        });
        combat.later(17, () -> {
            number.remove();
            numbers.remove(number);
        });
    }

    void shutdown() {
        numbers.forEach(TextDisplay::remove);
        numbers.clear();
    }
}
