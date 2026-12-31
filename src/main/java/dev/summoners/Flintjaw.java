package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The second boss: a grey beast with short legs, long heavy arms and black spikes on its back and
 * shoulders. It swipes, claps a shockwave across the ground and throws itself at players.
 */
final class Flintjaw extends BlockBoss {

    static final String NAME = "flintjaw";

    private static final double DAMAGE = 16;
    private static final double SWIPE_REACH = 4.5;
    private static final int WAVE_RANGE = 10;
    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);

    private static final List<Part> PARTS = build();

    // It stands on all fours, its arms for front legs, and rears up on its back legs to attack.
    // Swipes: a paw drawn out to one side, then dragged across.
    private static final Pose RIGHT_BACK = new Pose(-20, -20, 15, 5, -50, -80);
    private static final Pose RIGHT_SWIPE = new Pose(-10, 20, 5, 10, -70, 60);
    private static final Pose LEFT_BACK = new Pose(-20, 20, -50, 80, 15, -5);
    private static final Pose LEFT_SWIPE = new Pose(-10, -20, -70, -60, 5, -10);
    // Clap: reared up with its paws wide, then slammed together in front.
    private static final Pose CLAP_WIDE = new Pose(-35, 0, -50, 75, -50, -75);
    private static final Pose CLAP_SHUT = new Pose(-12, 0, -70, -35, -70, 35);
    // Ram: chest down to the ground, then a leap with the front legs reaching.
    private static final Pose CROUCH = new Pose(10, 0, -35, 5, -35, -5);
    private static final Pose DIVE = new Pose(-12, 0, -70, 5, -70, -5);

    private enum Attack { SWIPE, CLAP, RAM }

    private static final class Beast extends Body {
        Attack attack;
        int nextSwipe;
        int nextClap;
        int nextRam;
        /** The shockwave's start and direction, or where the ram is aimed. */
        Location from;
        Vector forward;
        Location aim;
        final Set<UUID> struck = new HashSet<>();

        Beast(Mob mob) {
            super(mob);
        }
    }

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        // A long back that slopes down from heavy shoulders to low hips.
        parts.add(new Part(Limb.UPPER, Material.ANDESITE, 0, 2.0f, 0.45f, 1.85f, 1.25f, 1.3f, -12, 0));
        parts.add(new Part(Limb.UPPER, Material.STONE, 0, 2.68f, 0.3f, 2.05f, 0.45f, 1.0f, -12, 0));
        parts.add(new Part(Limb.BODY, Material.COBBLESTONE, 0, 1.45f, -0.75f, 1.25f, 0.85f, 1.45f, -22, 0));
        // Head held low and forward, with jaw and eyes.
        parts.add(new Part(Limb.UPPER, Material.STONE, 0, 2.05f, 1.45f, 0.85f, 0.65f, 0.75f));
        parts.add(new Part(Limb.UPPER, Material.BLACKSTONE, 0, 1.66f, 1.55f, 0.9f, 0.22f, 0.7f));
        parts.add(new Part(Limb.UPPER, Material.OCHRE_FROGLIGHT, 0.2f, 2.15f, 1.84f, 0.17f, 0.11f, 0.05f));
        parts.add(new Part(Limb.UPPER, Material.OCHRE_FROGLIGHT, -0.2f, 2.15f, 1.84f, 0.17f, 0.11f, 0.05f));
        for (int side : new int[] {1, -1}) {
            Limb leg = side > 0 ? Limb.LEFT_LEG : Limb.RIGHT_LEG;
            Limb arm = side > 0 ? Limb.LEFT_ARM : Limb.RIGHT_ARM;
            // Short back legs.
            parts.add(new Part(leg, Material.COBBLESTONE, side * 0.6f, 0.82f, -1.15f, 0.6f, 0.75f, 0.8f));
            parts.add(new Part(leg, Material.STONE, side * 0.65f, 0.25f, -1.0f, 0.65f, 0.5f, 0.85f));
            // Big front legs that are also its arms.
            parts.add(new Part(arm, Material.ANDESITE, side * 1.25f, 1.5f, 0.6f, 0.75f, 1.35f, 0.85f));
            parts.add(new Part(arm, Material.STONE, side * 1.3f, 0.45f, 0.72f, 0.95f, 0.9f, 1.1f));
            // Shoulder spikes lean outwards.
            spike(parts, Limb.UPPER, side * 1.0f, 2.75f, 0.6f, -10, -side * 35);
            spike(parts, Limb.UPPER, side * 0.7f, 2.85f, 0.15f, -30, -side * 15);
            // Two rows down the back.
            spike(parts, Limb.UPPER, side * 0.4f, 2.6f, -0.2f, -40, -side * 10);
            spike(parts, Limb.BODY, side * 0.4f, 1.95f, -0.8f, -40, -side * 15);
            spike(parts, Limb.BODY, side * 0.3f, 1.7f, -1.3f, -60, -side * 15);
        }
        return List.copyOf(parts);
    }

    /** A thick base and a thin tip, standing out from (x, y, z) the way the tilt points. */
    private static void spike(List<Part> parts, Limb limb, float x, float y, float z, float tiltX, float tiltZ) {
        org.joml.Vector3f way = new org.joml.Quaternionf().rotateX((float) Math.toRadians(tiltX))
                .rotateZ((float) Math.toRadians(tiltZ)).transform(new org.joml.Vector3f(0, 1, 0));
        parts.add(new Part(limb, Material.BLACKSTONE, x + way.x * 0.2f, y + way.y * 0.2f, z + way.z * 0.2f,
                0.3f, 0.5f, 0.3f, tiltX, tiltZ));
        parts.add(new Part(limb, Material.BLACK_CONCRETE, x + way.x * 0.62f, y + way.y * 0.62f,
                z + way.z * 0.62f, 0.13f, 0.45f, 0.13f, tiltX, tiltZ));
    }

    @Override
    String name() {
        return NAME;
    }

    @Override
    List<Part> parts() {
        return PARTS;
    }

    @Override
    float hipHeight() {
        return 1.1f;
    }

    @Override
    float shoulderHeight() {
        return 2.1f;
    }

    @Override
    float shoulderZ() {
        return 0.6f;
    }

    @Override
    float hipZ() {
        return -1.1f;
    }

    @Override
    Body newBody(Mob mob) {
        Beast beast = new Beast(mob);
        beast.nextClap = Bukkit.getCurrentTick() + 60;
        beast.nextRam = Bukkit.getCurrentTick() + 40;
        return beast;
    }

    @Override
    boolean choose(Body body, Player target) {
        Beast beast = (Beast) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(beast.mob.getLocation());
        if (distance <= SWIPE_REACH - 0.5 && now >= beast.nextSwipe) {
            beast.attack = Attack.SWIPE;
        } else if (distance > 6 && distance <= 16 && now >= beast.nextRam && beast.mob.hasLineOfSight(target)) {
            beast.attack = Attack.RAM;
        } else if (distance <= WAVE_RANGE && now >= beast.nextClap) {
            beast.attack = Attack.CLAP;
        } else {
            return false;
        }
        beast.struck.clear();
        beast.aim = target.getLocation();
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Beast beast = (Beast) body;
        switch (beast.attack) {
            case SWIPE -> swipe(beast, tick);
            case CLAP -> clap(beast, tick);
            case RAM -> ram(beast, tick);
        }
    }

    /** One swipe with each paw, the reach drawn on the ground before each. */
    private void swipe(Beast beast, int tick) {
        if (tick == 0) {
            frame(beast, RIGHT_BACK, 12);
        } else if (tick == 18) {
            frame(beast, RIGHT_SWIPE, 4);
            sweep(beast, 1);
        } else if (tick == 26) {
            if (beast.mob.getTarget() instanceof Player target && target.getWorld() == beast.mob.getWorld()) {
                face(beast, target.getLocation());
            }
            frame(beast, LEFT_BACK, 10);
        } else if (tick == 42) {
            frame(beast, LEFT_SWIPE, 4);
            sweep(beast, -1);
        } else if (tick >= 56) {
            beast.nextSwipe = Bukkit.getCurrentTick() + 50;
            finish(beast);
        }
        if ((tick < 18 || tick >= 26 && tick < 42) && tick % 3 == 0) {
            reach(beast);
        }
    }

    /** The warning for a swipe: the half circle it will cover. */
    private static void reach(Beast beast) {
        Location feet = beast.mob.getLocation();
        Location last = null;
        for (int degrees = -90; degrees <= 90; degrees += 15) {
            double angle = Math.toRadians(beast.yaw + degrees);
            Location at = feet.clone().add(-Math.sin(angle) * SWIPE_REACH, 0.15, Math.cos(angle) * SWIPE_REACH);
            if (last != null) {
                line(last, at, AMBER, 1.2f);
            }
            if (Math.abs(degrees) == 90) {
                line(feet.clone().add(0, 0.15, 0), at, AMBER, 1.2f);
            }
            last = at;
        }
    }

    private void sweep(Beast beast, int side) {
        Location feet = beast.mob.getLocation();
        World world = feet.getWorld();
        world.playSound(feet, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 2, 0.5f);
        for (int degrees = -80; degrees <= 80; degrees += 8) {
            double angle = Math.toRadians(beast.yaw + degrees * side);
            for (double reach = 2.4; reach <= SWIPE_REACH; reach += 0.7) {
                Location at = feet.clone().add(-Math.sin(angle) * reach, 1.3 + degrees * 0.004, Math.cos(angle) * reach);
                DamageSets.dust(at, reach > 3.8 ? Color.fromRGB(0x212121) : Color.fromRGB(0x9E9E9E), 1, 0);
            }
            if (degrees % 40 == 0) {
                world.spawnParticle(Particle.SWEEP_ATTACK, feet.clone().add(-Math.sin(angle) * 3, 1.3,
                        Math.cos(angle) * 3), 1);
            }
        }
        for (Player player : world.getPlayers()) {
            Vector to = player.getLocation().toVector().subtract(feet.toVector());
            double up = to.getY();
            to.setY(0);
            double off = ((yawTo(feet, player.getLocation()) - beast.yaw) % 360 + 540) % 360 - 180;
            if (canHit(player) && to.length() <= SWIPE_REACH && up > -1.5 && up < 3
                    && (to.length() < 1.2 || Math.abs(off) <= 90)) {
                hit(beast.mob, player, damage(beast.mob, DAMAGE) * 0.75);
                player.setVelocity(to.lengthSquared() > 0.01 ? to.normalize().multiply(0.6).setY(0.35)
                        : new Vector(0, 0.35, 0));
            }
        }
    }

    /** A clap that throws an upright wave of force forwards, wider the further it goes. */
    private void clap(Beast beast, int tick) {
        Mob mob = beast.mob;
        if (tick == 0) {
            frame(beast, CLAP_WIDE, 14);
            mob.getWorld().playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1.5f, 0.8f);
        }
        // It follows the player at first, then the direction is fixed so there is time to step aside.
        if (tick <= 16) {
            if (mob.getTarget() instanceof Player target && target.getWorld() == mob.getWorld()) {
                face(beast, target.getLocation());
            }
            beast.from = mob.getLocation();
            double angle = Math.toRadians(beast.yaw);
            beast.forward = new Vector(-Math.sin(angle), 0, Math.cos(angle));
        }
        if (tick < 32 && tick % 3 == 0) {
            Color colour = tick <= 16 ? AMBER : DANGER;
            for (int side : new int[] {-1, 1}) {
                line(across(beast, 1, side * halfWidth(1)).add(0, 0.15, 0),
                        across(beast, WAVE_RANGE, side * halfWidth(WAVE_RANGE)).add(0, 0.15, 0), colour, 1.3f);
            }
            line(across(beast, WAVE_RANGE, -halfWidth(WAVE_RANGE)).add(0, 0.15, 0),
                    across(beast, WAVE_RANGE, halfWidth(WAVE_RANGE)).add(0, 0.15, 0), colour, 1.3f);
        }
        if (tick == 30) {
            frame(beast, CLAP_SHUT, 2);
        }
        if (tick == 32) {
            Location hands = across(beast, 2, 0).add(0, 2, 0);
            mob.getWorld().spawnParticle(Particle.EXPLOSION, hands, 3, 0.3, 0.3, 0.3);
            mob.getWorld().playSound(hands, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 1.3f);
        }
        // The wave covers a block a tick.
        int far = tick - 31;
        if (far >= 1 && far <= WAVE_RANGE) {
            wave(beast, far);
        }
        if (tick >= 55) {
            beast.nextClap = Bukkit.getCurrentTick() + 140;
            finish(beast);
        }
    }

    private static double halfWidth(double far) {
        return 0.5 + far * 0.25;
    }

    /** One upright slice of the wave. Forced, so it shows even with particles turned down. */
    private void slice(Beast beast, int far, float size) {
        double half = halfWidth(far);
        World world = beast.from.getWorld();
        for (double side = -half; side <= half + 0.01; side += 0.35) {
            for (double up = 0.2; up <= 2.6; up += 0.35) {
                Color colour = up > 2 || Math.abs(side) > half - 0.35 ? Color.WHITE : Color.fromRGB(0xBDBDBD);
                world.spawnParticle(Particle.DUST, across(beast, far, side).add(0, up, 0), 1, 0, 0, 0, 0,
                        new Particle.DustOptions(colour, size), true);
            }
        }
    }

    /** A spot this far along the wave and this far to the side of its middle. */
    private static Location across(Beast beast, double far, double side) {
        Vector right = new Vector(-beast.forward.getZ(), 0, beast.forward.getX());
        return beast.from.clone().add(beast.forward.clone().multiply(far)).add(right.multiply(side));
    }

    private void wave(Beast beast, int far) {
        double half = halfWidth(far);
        World world = beast.from.getWorld();
        slice(beast, far, 2.4f);
        // The slice behind is drawn again, smaller, so the wave leaves a trail the eye can follow.
        if (far > 1) {
            slice(beast, far - 1, 1.3f);
        }
        for (double side = -half; side <= half + 0.01; side += 0.6) {
            Location top = across(beast, far, side).add(0, 2.6, 0);
            world.spawnParticle(Particle.CLOUD, top, 1, 0.05, 0.05, 0.05, 0.01, null, true);
            burst(across(beast, far, side).add(0, 0.1, 0), Material.COBBLESTONE, 3, 0.2);
        }
        world.spawnParticle(Particle.SWEEP_ATTACK, across(beast, far, 0).add(0, 1.3, 0), 1, 0, 0, 0, 0,
                null, true);
        world.playSound(across(beast, far, 0), Sound.BLOCK_STONE_BREAK, 1, 0.6f);
        for (Player player : world.getPlayers()) {
            Vector to = player.getLocation().toVector().subtract(beast.from.toVector());
            double along = to.dot(beast.forward);
            double side = Math.abs(to.getX() * -beast.forward.getZ() + to.getZ() * beast.forward.getX());
            if (canHit(player) && along > far - 1.2 && along <= far + 0.3 && side <= half + 0.3
                    && to.getY() > -2 && to.getY() < 2.6 && beast.struck.add(player.getUniqueId())) {
                hit(beast.mob, player, damage(beast.mob, DAMAGE));
                player.setVelocity(beast.forward.clone().multiply(0.8).setY(0.45));
            }
        }
    }

    /** Crouches, then launches itself at where the player was. */
    private void ram(Beast beast, int tick) {
        Mob mob = beast.mob;
        if (tick == 0) {
            frame(beast, CROUCH, 14);
            mob.getWorld().playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1.5f, 1.2f);
        }
        // It follows the player at first, then the path is fixed.
        if (tick <= 14 && mob.getTarget() instanceof Player target && target.getWorld() == mob.getWorld()) {
            beast.aim = target.getLocation();
            face(beast, beast.aim);
        }
        // The warning: the lane it is about to charge down, and where it will come down.
        if (tick < 32 && tick % 3 == 0) {
            Location start = mob.getLocation().add(0, 0.15, 0);
            Location end = beast.aim.clone();
            end.setY(start.getY());
            Vector way = end.toVector().subtract(start.toVector());
            if (way.lengthSquared() > 0.01) {
                Vector side = new Vector(-way.getZ(), 0, way.getX()).normalize().multiply(1.6);
                Color colour = tick <= 14 ? AMBER : DANGER;
                line(start.clone().add(side), end.clone().add(side), colour, 1.3f);
                line(start.clone().subtract(side), end.clone().subtract(side), colour, 1.3f);
                circle(end, 1.9, colour, 1.3f);
            }
        }
        if (tick == 32) {
            frame(beast, DIVE, 3);
            Vector way = beast.aim.toVector().subtract(mob.getLocation().toVector()).setY(0);
            double speed = Math.clamp(way.length() / 6.5, 0.6, 2.3);
            Vector leap = way.lengthSquared() > 0.01 ? way.normalize().multiply(speed) : new Vector();
            mob.setVelocity(leap.setY(0.45));
            mob.getWorld().playSound(mob.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1, 1.5f);
        }
        if (tick > 32 && tick < 72) {
            Location at = mob.getLocation();
            burst(at.clone().add(0, 0.5, 0), Material.BLACKSTONE, 8, 0.5);
            for (Player player : mob.getWorld().getPlayers()) {
                Vector to = player.getLocation().toVector().subtract(at.toVector());
                double up = to.getY();
                to.setY(0);
                if (canHit(player) && to.length() <= 1.9 && up > -2 && up < 3.5
                        && beast.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE) * 1.25);
                    Vector away = to.lengthSquared() > 0.01 ? to.normalize() : new Vector(0, 0, 1);
                    player.setVelocity(away.multiply(1.1).setY(0.55));
                }
            }
            // Landed.
            if (tick > 37 && mob.isOnGround()) {
                mob.setVelocity(new Vector());
                burst(at.clone().add(0, 0.2, 0), Material.COBBLESTONE, 60, 1.2);
                mob.getWorld().playSound(at, Sound.BLOCK_ANVIL_LAND, 1, 0.5f);
                // Skips ahead to the recovery.
                beast.ticks = 72;
            }
        }
        if (tick >= 80) {
            beast.nextRam = Bukkit.getCurrentTick() + 180;
            finish(beast);
        }
    }
}
