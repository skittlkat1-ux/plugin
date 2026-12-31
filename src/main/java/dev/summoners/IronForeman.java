package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The sixth boss: an undead mine boss in riveted iron, wreathed in purple fire and swinging a great hammer
 * with both hands. It smashes, swipes, and leaps, calling up wither skeletons where it lands.
 */
final class IronForeman extends BlockBoss {

    static final String NAME = "ironforeman";

    private static final double DAMAGE = 24;
    private static final double SMASH_WAVE = 4;
    private static final double LEAP_WAVE = 8;
    private static final double SWIPE_REACH = 4.8;
    private static final int SKELETONS = 2;
    private static final double SKELETON_HEALTH = 60;
    private static final double SKELETON_DAMAGE = 8;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color SPIRIT = Color.fromRGB(0xA040FF);
    private static final Color GLOOM = Color.fromRGB(0x5E1AA8);
    private static final Color PALE = Color.fromRGB(0xD9B3FF);

    /** The arms and the hammer, which move as one so the hands never leave the handle. */
    private static final Set<Part> HELD = new HashSet<>();
    private static final Set<Part> GLOW = new HashSet<>();
    private static final List<Part> PARTS = build();

    // For this boss the first pair of arm angles swing the hammer and both arms together.
    private static final Pose SMASH_UP = new Pose(-15, -10, -100, 25, 0, 0);
    private static final Pose SMASH_MID = new Pose(10, 5, -40, 35, 0, 0);
    private static final Pose SMASH_DOWN = new Pose(35, 10, 40, 40, 0, 0);
    private static final Pose SWIPE_BACK = new Pose(5, -30, 5, -45, 0, 0);
    private static final Pose SWIPE_MID = new Pose(12, 0, 15, 15, 0, 0);
    private static final Pose SWIPE_THROUGH = new Pose(15, 30, 15, 75, 0, 0);
    private static final Pose SQUAT = new Pose(20, 0, 15, 10, 0, 0);

    private enum Attack { SMASH, SWIPE, LEAP }

    private static final class Foreman extends Body {
        Attack attack;
        int nextSmash;
        int nextSwipe;
        int nextLeap;
        /** Where the hammer or the leap is aimed. */
        Location aim;
        /** Where the current shockwave started. */
        Location from;
        int landed;
        final List<Mob> skeletons = new ArrayList<>();
        final Set<UUID> struck = new HashSet<>();

        Foreman(Mob mob) {
            super(mob);
        }
    }

    private final Set<Foreman> foremen = new HashSet<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        Material dark = Material.DEEPSLATE_TILES;
        Material plate = Material.POLISHED_DEEPSLATE;
        Material iron = Material.NETHERITE_BLOCK;
        Material rivet = Material.POLISHED_ANDESITE;
        for (int side : new int[] {1, -1}) {
            Limb leg = side > 0 ? Limb.LEFT_LEG : Limb.RIGHT_LEG;
            add(parts, leg, iron, side * 0.65f, 1.55f, -0.05f, 0.45f, 0.75f, 0.45f);
            add(parts, leg, plate, side * 0.72f, 1.15f, 0.1f, 0.75f, 0.38f, 0.7f);
            add(parts, leg, dark, side * 0.8f, 0.72f, 0.02f, 0.65f, 0.75f, 0.65f);
            add(parts, leg, plate, side * 0.85f, 0.22f, 0.2f, 1.0f, 0.44f, 1.3f);
            add(parts, leg, rivet, side * 0.85f, 1.15f, 0.46f, 0.14f, 0.14f, 0.06f);
        }
        add(parts, Limb.BODY, iron, 0, 1.95f, 0, 1.35f, 0.35f, 0.9f);
        add(parts, Limb.BODY, plate, 0, 1.45f, 0.45f, 0.5f, 1.1f, 0.14f);
        add(parts, Limb.BODY, rivet, 0, 1.95f, 0.48f, 0.3f, 0.2f, 0.08f);
        add(parts, Limb.BODY, rivet, 0, 1.1f, 0.54f, 0.13f, 0.13f, 0.06f);
        // A narrow waist under a broad armoured chest.
        add(parts, Limb.UPPER, iron, 0, 2.32f, -0.05f, 0.85f, 0.55f, 0.65f);
        add(parts, Limb.UPPER, dark, 0, 2.95f, 0, 1.9f, 0.95f, 1.15f);
        add(parts, Limb.UPPER, plate, 0, 3.08f, 0.6f, 1.55f, 0.55f, 0.14f);
        add(parts, Limb.UPPER, iron, 0, 3.55f, 0, 1.45f, 0.3f, 1.05f);
        for (int side : new int[] {1, -1}) {
            add(parts, Limb.UPPER, rivet, side * 0.62f, 3.22f, 0.7f, 0.13f, 0.13f, 0.06f);
            // Great riveted shoulder plates with a spike.
            parts.add(new Part(Limb.UPPER, plate, side * 1.4f, 3.7f, 0, 1.15f, 0.7f, 1.35f, 0, -side * 12));
            parts.add(new Part(Limb.UPPER, iron, side * 1.45f, 3.36f, 0, 1.25f, 0.18f, 1.45f, 0, -side * 12));
            parts.add(new Part(Limb.UPPER, dark, side * 1.75f, 4.2f, 0, 0.25f, 0.45f, 0.25f, 0, -side * 30));
            add(parts, Limb.UPPER, rivet, side * 1.15f, 3.75f, 0.69f, 0.16f, 0.16f, 0.06f);
            add(parts, Limb.UPPER, rivet, side * 1.7f, 3.65f, 0.69f, 0.16f, 0.16f, 0.06f);
        }
        // A skull under an iron cap, with burning eyes.
        add(parts, Limb.UPPER, Material.LIGHT_GRAY_TERRACOTTA, 0, 4.08f, 0.25f, 0.75f, 0.7f, 0.7f);
        add(parts, Limb.UPPER, Material.LIGHT_GRAY_TERRACOTTA, 0, 3.68f, 0.35f, 0.5f, 0.22f, 0.45f);
        add(parts, Limb.UPPER, plate, 0, 4.5f, 0.2f, 0.88f, 0.22f, 0.86f);
        for (int side : new int[] {1, -1}) {
            add(parts, Limb.UPPER, iron, side * 0.42f, 4.05f, 0.25f, 0.14f, 0.75f, 0.6f);
            add(parts, Limb.UPPER, Material.BLACK_CONCRETE, side * 0.19f, 4.14f, 0.6f, 0.24f, 0.2f, 0.03f);
            Part eye = new Part(Limb.UPPER, Material.AMETHYST_BLOCK, side * 0.19f, 4.14f, 0.625f, 0.15f, 0.12f,
                    0.03f);
            parts.add(eye);
            GLOW.add(eye);
        }
        add(parts, Limb.UPPER, Material.BLACK_CONCRETE, 0, 3.95f, 0.61f, 0.1f, 0.14f, 0.03f);
        for (float x : new float[] {-0.14f, 0, 0.14f}) {
            add(parts, Limb.UPPER, Material.BLACK_CONCRETE, x, 3.68f, 0.58f, 0.05f, 0.18f, 0.03f);
        }

        // Arms reaching forwards to the hammer: upper arm, huge gauntlet, band and fist.
        held(parts, iron, -1.55f, 3.0f, 0.3f, 0.4f, 0.85f, 0.45f, -35, 0);
        held(parts, dark, -1.4f, 2.7f, 0.9f, 0.7f, 0.7f, 0.85f, 15, 0);
        held(parts, plate, -1.4f, 2.72f, 0.8f, 0.82f, 0.82f, 0.2f, 15, 0);
        held(parts, plate, -1.15f, 2.63f, 1.45f, 0.5f, 0.62f, 0.55f, 0, -14);
        held(parts, iron, 1.6f, 2.95f, 0.3f, 0.4f, 0.9f, 0.45f, -35, 0);
        held(parts, dark, 1.35f, 2.35f, 0.9f, 0.85f, 0.85f, 1.0f, 20, 0);
        held(parts, plate, 1.35f, 2.5f, 0.6f, 0.98f, 0.98f, 0.22f, 20, 0);
        held(parts, plate, 1.35f, 2.2f, 1.2f, 0.98f, 0.98f, 0.22f, 20, 0);
        held(parts, plate, 1.05f, 2.06f, 1.45f, 0.5f, 0.62f, 0.55f, 0, -14);
        // The hammer: a long wooden haft and a banded block of a head.
        held(parts, Material.SPRUCE_PLANKS, 0.05f, 2.33f, 1.45f, 3.5f, 0.24f, 0.24f, 0, -14.4f);
        held(parts, rivet, 1.85f, 1.87f, 1.45f, 0.38f, 0.42f, 0.42f, 0, -14.4f);
        held(parts, dark, -2.15f, 2.9f, 1.45f, 1.0f, 1.7f, 1.15f, 0, -14.4f);
        for (float along : new float[] {-0.62f, 0.62f}) {
            float x = -2.15f + 0.25f * along;
            float y = 2.9f + 0.97f * along;
            held(parts, plate, x, y, 1.45f, 1.14f, 0.24f, 1.29f, 0, -14.4f);
            held(parts, rivet, x - 0.3f, y + 0.08f, 2.12f, 0.14f, 0.14f, 0.06f, 0, -14.4f);
            held(parts, rivet, x + 0.3f, y - 0.08f, 2.12f, 0.14f, 0.14f, 0.06f, 0, -14.4f);
        }
        return List.copyOf(parts);
    }

    private static void add(List<Part> parts, Limb limb, Material block, float x, float y, float z, float wide,
                            float tall, float deep) {
        parts.add(new Part(limb, block, x, y, z, wide, tall, deep));
    }

    private static void held(List<Part> parts, Material block, float x, float y, float z, float wide, float tall,
                             float deep, float tiltX, float tiltZ) {
        Part part = new Part(Limb.UPPER, block, x, y, z, wide, tall, deep, tiltX, tiltZ);
        parts.add(part);
        HELD.add(part);
    }

    @Override
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
        if (!HELD.contains(part)) {
            return;
        }
        Pose pose = body.pose;
        Quaternionf lean = new Quaternionf().rotateY((float) Math.toRadians(pose.twist()))
                .rotateX((float) Math.toRadians(pose.lean()));
        Vector3f hips = new Vector3f(0, hipHeight() + 0.2f, 0);
        Vector3f shoulders = lean.transform(new Vector3f(0, shoulderHeight(), 0).sub(hips)).add(hips);
        // The swing is worked out as if standing straight, then tipped with the body.
        Quaternionf swing = new Quaternionf().rotateY((float) Math.toRadians(pose.leftTurn()))
                .rotateX((float) Math.toRadians(pose.leftPitch()));
        Quaternionf tipped = new Quaternionf(lean).mul(swing).mul(new Quaternionf(lean).conjugate());
        tipped.transform(corner.sub(shoulders)).add(shoulders);
        turn.premul(tipped);
    }

    @Override
    void style(BlockDisplay display, Part part) {
        if (GLOW.contains(part)) {
            display.setBrightness(new Display.Brightness(15, 15));
        }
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
        return 1.8f;
    }

    @Override
    float shoulderHeight() {
        return 3.4f;
    }

    @Override
    Body newBody(Mob mob) {
        Foreman foreman = new Foreman(mob);
        foreman.nextLeap = Bukkit.getCurrentTick() + 120;
        foremen.add(foreman);
        return foreman;
    }

    @Override
    boolean choose(Body body, Player target) {
        Foreman foreman = (Foreman) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(foreman.mob.getLocation());
        if (distance <= 16 && now >= foreman.nextLeap && foreman.mob.hasLineOfSight(target)) {
            foreman.attack = Attack.LEAP;
        } else if (distance <= SMASH_WAVE && now >= foreman.nextSmash) {
            foreman.attack = Attack.SMASH;
        } else if (distance <= SWIPE_REACH - 0.5 && now >= foreman.nextSwipe) {
            foreman.attack = Attack.SWIPE;
        } else {
            return false;
        }
        foreman.struck.clear();
        foreman.aim = target.getLocation();
        foreman.from = null;
        foreman.landed = 0;
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Foreman foreman = (Foreman) body;
        switch (foreman.attack) {
            case SMASH -> smash(foreman, tick);
            case SWIPE -> swipe(foreman, tick);
            case LEAP -> leap(foreman, tick);
        }
    }

    /** Purple fire licking off it. */
    @Override
    void idle(Body body) {
        Foreman foreman = (Foreman) body;
        foreman.skeletons.removeIf(skeleton -> !skeleton.isValid() || skeleton.isDead());
        int now = Bukkit.getCurrentTick();
        if (now % 3 != 0) {
            return;
        }
        double[][] fires = {{1.6, 4.3, 0}, {-1.6, 4.3, 0}, {0, 4.75, 0.2}, {0.6, 0.4, 0}, {-0.6, 0.4, 0}};
        for (int i = 0; i < fires.length; i++) {
            // Each flame climbs a little, then starts again at the bottom.
            double climb = (now + i * 7) % 24 / 40.0;
            Location at = local(foreman, fires[i][0] + Math.sin(now * 0.3 + i) * 0.2, fires[i][1] + climb,
                    fires[i][2]);
            mote(at, climb < 0.2 ? PALE : SPIRIT, (float) (1.8 - climb * 2));
            mote(at.clone().add(0, -0.2, 0.1), GLOOM, 1.3f);
        }
        foreman.mob.getWorld().spawnParticle(Particle.PORTAL, local(foreman, 0, 1.5, 0), 5, 0.6, 0.8, 0.6, 0.2);
    }

    /** A spot this far to the boss's left, up and forwards. */
    private static Location local(Foreman foreman, double left, double up, double forward) {
        double angle = Math.toRadians(foreman.yaw);
        return foreman.mob.getLocation().add(Math.cos(angle) * left - Math.sin(angle) * forward, up,
                Math.sin(angle) * left + Math.cos(angle) * forward);
    }

    /** Turns to the player while it still can. */
    private void track(Foreman foreman) {
        if (foreman.mob.getTarget() instanceof Player target && target.getWorld() == foreman.mob.getWorld()) {
            foreman.aim = target.getLocation();
            face(foreman, foreman.aim);
        }
    }

    /** The hammer brought down in front, with a small ring of force. */
    private void smash(Foreman foreman, int tick) {
        World world = foreman.mob.getWorld();
        if (tick == 0) {
            frame(foreman, SMASH_UP, 16);
            world.playSound(foreman.mob.getLocation(), Sound.ENTITY_WITHER_SKELETON_AMBIENT, 2, 0.5f);
        }
        if (tick <= 14) {
            track(foreman);
            foreman.from = local(foreman, -0.9, 0, 2.3);
        }
        if (tick < 26 && tick % 3 == 0) {
            circle(foreman.from, SMASH_WAVE, tick <= 14 ? AMBER : DANGER, 1.3f);
            circle(foreman.from, SMASH_WAVE * (tick + 1) / 26, SPIRIT, 1.0f);
        }
        if (tick == 22) {
            frame(foreman, SMASH_MID, 2);
        }
        if (tick == 24) {
            frame(foreman, SMASH_DOWN, 2);
        }
        if (tick == 26) {
            impact(foreman);
        }
        if (tick >= 26) {
            shockwave(foreman, tick - 26, SMASH_WAVE, DAMAGE);
        }
        if (tick >= 48) {
            foreman.nextSmash = Bukkit.getCurrentTick() + 90;
            finish(foreman);
        }
    }

    /** A wide, level swing from its right round to its left. */
    private void swipe(Foreman foreman, int tick) {
        Mob mob = foreman.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            frame(foreman, SWIPE_BACK, 14);
            world.playSound(mob.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 2, 0.5f);
        }
        if (tick <= 10) {
            track(foreman);
        }
        if (tick < 18 && tick % 3 == 0) {
            Color colour = tick <= 10 ? AMBER : DANGER;
            Location feet = mob.getLocation().add(0, 0.15, 0);
            Location last = feet;
            for (int degrees = -80; degrees <= 80; degrees += 20) {
                double angle = Math.toRadians(foreman.yaw + degrees);
                Location at = feet.clone().add(-Math.sin(angle) * SWIPE_REACH, 0, Math.cos(angle) * SWIPE_REACH);
                line(last, at, colour, 1.3f);
                last = at;
            }
            line(last, feet, colour, 1.3f);
        }
        if (tick == 18) {
            frame(foreman, SWIPE_MID, 2);
        }
        if (tick == 20) {
            frame(foreman, SWIPE_THROUGH, 3);
            world.playSound(mob.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 2, 0.5f);
            world.playSound(mob.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 1, 0.6f);
            for (int degrees = -80; degrees <= 80; degrees += 5) {
                double angle = Math.toRadians(foreman.yaw + degrees);
                for (double reach = 2.6; reach <= SWIPE_REACH; reach += 0.55) {
                    Location at = mob.getLocation().add(-Math.sin(angle) * reach, 1.6 - degrees * 0.004,
                            Math.cos(angle) * reach);
                    mote(at, reach > 4.2 ? PALE : reach > 3.4 ? SPIRIT : GLOOM, 1.5f);
                }
                if (degrees % 40 == 0) {
                    world.spawnParticle(Particle.SWEEP_ATTACK, mob.getLocation().add(-Math.sin(angle) * 3.4, 1.6,
                            Math.cos(angle) * 3.4), 1);
                }
            }
            for (Player player : world.getPlayers()) {
                Vector to = player.getLocation().toVector().subtract(mob.getLocation().toVector());
                double up = to.getY();
                to.setY(0);
                double off = ((yawTo(mob.getLocation(), player.getLocation()) - foreman.yaw) % 360 + 540) % 360 - 180;
                if (canHit(player) && to.length() <= SWIPE_REACH + 0.2 && up > -1.5 && up < 3.5
                        && (to.length() < 1.5 || Math.abs(off) <= 85)) {
                    hit(mob, player, damage(mob, DAMAGE) * 0.75);
                    player.setVelocity(to.lengthSquared() > 0.01 ? to.normalize().multiply(1.0).setY(0.4)
                            : new Vector(0, 0.4, 0));
                }
            }
        }
        if (tick >= 38) {
            foreman.nextSwipe = Bukkit.getCurrentTick() + 60;
            finish(foreman);
        }
    }

    /** Leaps at the player, slams the hammer down and calls up the dead. */
    private void leap(Foreman foreman, int tick) {
        Mob mob = foreman.mob;
        World world = mob.getWorld();
        if (foreman.landed == 0) {
            if (tick == 0) {
                frame(foreman, SQUAT, 14);
                world.playSound(mob.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 1.5f, 0.6f);
            }
            if (tick <= 16) {
                track(foreman);
            }
            if (tick % 3 == 0) {
                Color colour = tick <= 16 ? AMBER : DANGER;
                circle(foreman.aim, LEAP_WAVE, colour, 1.3f);
                circle(foreman.aim, 2.2, colour, 1.3f);
            }
            if (tick == 22) {
                frame(foreman, SMASH_UP, 8);
                Vector way = foreman.aim.toVector().subtract(mob.getLocation().toVector()).setY(0);
                // Stops a little short, so the hammer lands where the player stood.
                double speed = Math.min(1.5, Math.max(0, way.length() - 2) / 9.5);
                Vector jump = way.lengthSquared() > 0.01 ? way.normalize().multiply(speed) : new Vector();
                mob.setVelocity(jump.setY(0.9));
                world.playSound(mob.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1, 1.5f);
            }
            if (tick > 22) {
                world.spawnParticle(Particle.PORTAL, mob.getLocation().add(0, 1.5, 0), 20, 0.7, 0.9, 0.7, 0.4);
                mote(local(foreman, 0, 1, 0), SPIRIT, 2.5f);
            }
            if (tick > 28 && mob.isOnGround() || tick >= 70) {
                foreman.landed = tick;
                foreman.from = mob.getLocation();
                mob.setVelocity(new Vector());
                frame(foreman, SMASH_DOWN, 2);
                impact(foreman);
                raise(foreman);
            }
            return;
        }
        int after = tick - foreman.landed;
        shockwave(foreman, after, LEAP_WAVE, DAMAGE);
        if (after >= 32) {
            foreman.nextLeap = Bukkit.getCurrentTick() + 260;
            finish(foreman);
        }
    }

    private void impact(Foreman foreman) {
        Location at = foreman.from.clone().add(0, 0.4, 0);
        World world = at.getWorld();
        world.spawnParticle(Particle.EXPLOSION, at, 5, 0.9, 0.2, 0.9, 0, null, true);
        world.spawnParticle(Particle.PORTAL, at, 80, 0.3, 0.3, 0.3, 1.2);
        burst(at, Material.DEEPSLATE, 80, 1.2);
        world.playSound(at, Sound.BLOCK_ANVIL_LAND, 2, 0.5f);
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 2, 0.6f);
    }

    /** A ring running out a block every two ticks. It can be jumped. */
    private void shockwave(Foreman foreman, int after, double reach, double damage) {
        if (after % 2 != 0 || after / 2 >= reach) {
            return;
        }
        double radius = after / 2 + 1;
        Location middle = foreman.from;
        World world = middle.getWorld();
        circle(middle, radius, SPIRIT, 2.2f);
        circle(middle.clone().add(0, 0.4, 0), radius, PALE, 1.5f);
        for (int degrees = 0; degrees < 360; degrees += 30) {
            double angle = Math.toRadians(degrees);
            burst(middle.clone().add(Math.cos(angle) * radius, 0.15, Math.sin(angle) * radius), Material.DEEPSLATE,
                    3, 0.15);
        }
        for (Player player : world.getPlayers()) {
            Location at = player.getLocation();
            double far = Math.hypot(at.getX() - middle.getX(), at.getZ() - middle.getZ());
            double up = at.getY() - middle.getY();
            if (canHit(player) && far <= radius + 0.3 && far > radius - 1.3 && up > -1.5 && up < 0.8
                    && foreman.struck.add(player.getUniqueId())) {
                hit(foreman.mob, player, damage(foreman.mob, damage));
                Vector away = at.toVector().subtract(middle.toVector()).setY(0);
                player.setVelocity((away.lengthSquared() > 0.01 ? away.normalize().multiply(0.8) : new Vector())
                        .setY(0.55));
            }
        }
    }

    /** Two wither skeletons with pickaxes, unless the last pair are still up. */
    private void raise(Foreman foreman) {
        if (!foreman.skeletons.isEmpty()) {
            return;
        }
        for (int i = 0; i < SKELETONS; i++) {
            Location at = local(foreman, i == 0 ? 3 : -3, 0, 0);
            // Comes up beside the boss if that spot is inside a wall.
            if (!at.getBlock().isPassable() || !at.clone().add(0, 2, 0).getBlock().isPassable()) {
                at = foreman.mob.getLocation();
            }
            World world = at.getWorld();
            if (!(world.spawnEntity(at, EntityType.WITHER_SKELETON) instanceof Mob skeleton)) {
                continue;
            }
            skeleton.setPersistent(false);
            skeleton.setRemoveWhenFarAway(false);
            AttributeInstance health = skeleton.getAttribute(Attribute.MAX_HEALTH);
            if (health != null) {
                health.setBaseValue(SKELETON_HEALTH);
                skeleton.setHealth(SKELETON_HEALTH);
            }
            AttributeInstance attack = skeleton.getAttribute(Attribute.ATTACK_DAMAGE);
            if (attack != null) {
                attack.setBaseValue(SKELETON_DAMAGE);
            }
            EntityEquipment equipment = skeleton.getEquipment();
            if (equipment != null) {
                equipment.setItemInMainHand(new ItemStack(Material.IRON_PICKAXE));
            }
            skeleton.setCustomName("§5Undead Miner");
            skeleton.setCustomNameVisible(true);
            if (foreman.mob.getTarget() != null) {
                skeleton.setTarget(foreman.mob.getTarget());
            }
            foreman.skeletons.add(skeleton);
            for (double up = 0; up < 2.4; up += 0.2) {
                double angle = up * 5;
                mote(at.clone().add(Math.cos(angle) * 0.8, up, Math.sin(angle) * 0.8), SPIRIT, 1.8f);
            }
            world.spawnParticle(Particle.PORTAL, at.clone().add(0, 1, 0), 60, 0.4, 0.8, 0.4, 0.8);
            world.playSound(at, Sound.ENTITY_EVOKER_PREPARE_SUMMON, 1.5f, 0.8f);
        }
    }

    /** The called skeletons leave nothing behind, so the boss cannot be farmed for skulls. */
    @EventHandler
    public void onSkeletonDeath(EntityDeathEvent event) {
        if (foremen.stream().anyMatch(foreman -> foreman.skeletons.contains(event.getEntity()))) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    @Override
    public void run() {
        super.run();
        // Its skeletons go when it does.
        foremen.removeIf(foreman -> {
            if (foreman.mob.isValid() && !foreman.mob.isDead()) {
                return false;
            }
            foreman.skeletons.forEach(Mob::remove);
            return true;
        });
    }

    @Override
    void cleanUp() {
        foremen.forEach(foreman -> foreman.skeletons.forEach(Mob::remove));
        foremen.clear();
    }
}
