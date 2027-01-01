package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The thirteenth boss: a hulking ape of charred rock, split by molten seams, with a piglin's face and great
 * fists. It throws fireballs, pounds the ground and charges.
 */
final class CinderBrute extends BlockBoss {

    static final String NAME = "brute";

    private static final double DAMAGE = 38;
    private static final double BLAST = 3.5;
    private static final double WAVE = 11;
    private static final int LANE = 22;
    private static final int FLIGHT = 20;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color FLAME = Color.fromRGB(0xFF6A1F);
    private static final Color GLOWING = Color.fromRGB(0xFFC04D);
    private static final Color SMOKE = Color.fromRGB(0x3A2A28);

    private static final Set<Part> GLOW = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<Part> PARTS = build();

    private static final Pose ROAR = new Pose(-12, 0, -40, 55, -40, -55);
    private static final Pose CARRY = new Pose(-8, -30, 10, 10, -165, -10);
    private static final Pose HURL = new Pose(20, 30, 20, 20, -50, 15);
    private static final Pose RAISE = new Pose(-22, 0, -160, -8, -160, 8);
    private static final Pose POUND = new Pose(34, 0, -50, -12, -50, 12);
    private static final Pose HUNCH = new Pose(28, 0, -20, 15, -20, -15);
    private static final Pose CHARGE = new Pose(40, 0, 35, 20, 35, -20);

    private enum Attack { FIREBALL, POUND, CHARGE }

    private static final class Brute extends Body {
        Attack attack;
        int nextFireball;
        int nextPound;
        int nextCharge;
        int rest;
        int landed;
        Location aim;
        Location from;
        Vector way;
        /** The fireball in its hand or in the air. */
        BlockDisplay ball;
        /** Rocks thrown up by a pound, and the tick they sink away. */
        final List<BlockDisplay> rocks = new ArrayList<>();
        int crumble;
        final Set<UUID> struck = new HashSet<>();

        Brute(Mob mob) {
            super(mob);
        }
    }

    private final Set<Brute> brutes = new HashSet<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        Material rock = Material.BLACKSTONE;
        Material slab = Material.POLISHED_BLACKSTONE;
        Material char_ = Material.POLISHED_BLACKSTONE_BRICKS;
        Material snout = Material.NETHER_BRICKS;
        // Short, bent, heavy legs.
        for (int side : new int[] {1, -1}) {
            Limb leg = side > 0 ? Limb.LEFT_LEG : Limb.RIGHT_LEG;
            add(parts, leg, rock, side * 0.9f, 1.85f, -0.15f, 1.0f, 1.1f, 1.1f, -18, side * 8);
            seam(parts, leg, side * 1.0f, 1.3f, 0.2f, 0.9f, 0.22f, 0.7f, side * 10);
            add(parts, leg, slab, side * 1.15f, 0.9f, 0.05f, 1.0f, 0.9f, 1.05f, 12, 0);
            add(parts, leg, char_, side * 1.2f, 0.28f, 0.25f, 1.3f, 0.56f, 1.5f, 0, 0);
            seam(parts, leg, side * 1.2f, 0.58f, 0.3f, 0.9f, 0.08f, 1.0f, 0);
        }
        add(parts, Limb.BODY, rock, 0, 2.35f, -0.2f, 1.9f, 0.8f, 1.35f, 0, 0);
        seam(parts, Limb.BODY, 0, 2.8f, -0.15f, 1.5f, 0.2f, 1.2f, 0);
        // A belly of cracked plates rising into a huge chest.
        add(parts, Limb.UPPER, slab, 0, 3.25f, 0, 2.1f, 0.9f, 1.5f, 0, 0);
        seam(parts, Limb.UPPER, 0, 3.75f, 0.05f, 2.0f, 0.18f, 1.45f, 0);
        seam(parts, Limb.UPPER, 0.05f, 3.3f, 0.77f, 0.2f, 0.95f, 0.08f, 12);
        seam(parts, Limb.UPPER, -0.5f, 3.2f, 0.77f, 0.7f, 0.13f, 0.08f, -20);
        for (int side : new int[] {1, -1}) {
            add(parts, Limb.UPPER, rock, side * 0.85f, 4.5f, 0.1f, 1.65f, 1.4f, 1.85f, 0, side * -6);
            add(parts, Limb.UPPER, char_, side * 0.8f, 5.3f, -0.35f, 1.5f, 0.6f, 1.6f, -10, side * -10);
            seam(parts, Limb.UPPER, side * 0.75f, 4.25f, 1.04f, 0.85f, 0.14f, 0.08f, side * 28);
            seam(parts, Limb.UPPER, side * 1.15f, 4.65f, 1.04f, 0.13f, 0.7f, 0.08f, side * -30);
            seam(parts, Limb.UPPER, side * 0.7f, 4.6f, -0.83f, 0.13f, 1.1f, 0.08f, side * 30);
        }
        seam(parts, Limb.UPPER, 0, 4.5f, 1.0f, 0.24f, 1.4f, 0.12f, 0);
        // The humped back.
        add(parts, Limb.UPPER, slab, 0, 5.0f, -0.75f, 2.2f, 1.3f, 1.0f, -14, 0);
        add(parts, Limb.UPPER, rock, 0, 5.75f, -0.5f, 1.5f, 0.7f, 1.2f, -8, 0);
        seam(parts, Limb.UPPER, 0, 5.2f, -1.25f, 1.5f, 0.15f, 0.08f, 8);
        // The head, low and forward, with a piglin's snout and tusks.
        add(parts, Limb.UPPER, rock, 0, 5.55f, 0.95f, 1.6f, 1.3f, 1.2f, 0, 0);
        add(parts, Limb.UPPER, char_, 0, 6.15f, 1.15f, 1.75f, 0.32f, 1.05f, 8, 0);
        add(parts, Limb.UPPER, snout, 0, 5.28f, 1.72f, 0.95f, 0.58f, 0.4f, 0, 0);
        add(parts, Limb.UPPER, slab, 0, 4.82f, 1.35f, 1.35f, 0.35f, 0.85f, 0, 0);
        seam(parts, Limb.UPPER, 0, 5.0f, 1.6f, 1.0f, 0.07f, 0.4f, 0);
        for (int side : new int[] {1, -1}) {
            add(parts, Limb.UPPER, Material.BLACK_CONCRETE, side * 0.22f, 5.28f, 1.93f, 0.17f, 0.27f, 0.04f, 0, 0);
            lit(parts, Limb.UPPER, Material.SHROOMLIGHT, side * 0.47f, 5.77f, 1.57f, 0.34f, 0.17f, 0.08f, 0,
                    side * 16);
            add(parts, Limb.UPPER, Material.SMOOTH_SANDSTONE, side * 0.72f, 5.05f, 1.7f, 0.26f, 0.75f, 0.28f, 0,
                    side * -8);
            add(parts, Limb.UPPER, Material.SMOOTH_SANDSTONE, side * 0.78f, 5.5f, 1.7f, 0.18f, 0.25f, 0.2f, 0,
                    side * -14);
            // Square ears with a hollow in each.
            add(parts, Limb.UPPER, snout, side * 1.05f, 6.0f, 0.85f, 0.55f, 0.65f, 0.35f, 0, side * -14);
            add(parts, Limb.UPPER, Material.BLACK_TERRACOTTA, side * 1.07f, 5.98f, 1.04f, 0.26f, 0.34f, 0.05f, 0,
                    side * -14);
        }
        // Enormous arms reaching to the floor, ending in hammer fists.
        for (int side : new int[] {1, -1}) {
            Limb arm = side > 0 ? Limb.LEFT_ARM : Limb.RIGHT_ARM;
            add(parts, arm, slab, side * 2.15f, 5.25f, 0, 1.55f, 1.25f, 1.55f, 0, side * -18);
            add(parts, arm, rock, side * 2.35f, 5.85f, -0.1f, 0.95f, 0.5f, 1.1f, 0, side * -24);
            seam(parts, arm, side * 2.25f, 4.6f, 0, 1.1f, 0.22f, 1.15f, side * -15);
            add(parts, arm, rock, side * 2.55f, 3.9f, 0.1f, 1.1f, 1.3f, 1.15f, -6, side * 10);
            seam(parts, arm, side * 2.7f, 3.15f, 0.2f, 0.95f, 0.22f, 1.0f, side * 6);
            add(parts, arm, char_, side * 2.8f, 2.2f, 0.4f, 1.5f, 1.75f, 1.55f, -10, side * 4);
            seam(parts, arm, side * 2.8f, 2.25f, 1.24f, 0.17f, 1.35f, 0.07f, side * 24);
            seam(parts, arm, side * 2.88f, 1.28f, 0.55f, 1.15f, 0.2f, 1.2f, 0);
            add(parts, arm, slab, side * 2.9f, 0.68f, 0.6f, 1.75f, 1.05f, 1.6f, 0, 0);
            for (int finger = -1; finger <= 1; finger++) {
                add(parts, arm, rock, side * 2.9f + finger * 0.55f, 0.55f, 1.55f, 0.48f, 0.8f, 0.5f, 0, 0);
            }
        }
        // Not copied, so that each block keeps its own place in the set above.
        return Collections.unmodifiableList(parts);
    }

    private static Part add(List<Part> parts, Limb limb, Material block, float x, float y, float z, float wide,
                            float tall, float deep, float tiltX, float tiltZ) {
        Part part = new Part(limb, block, x, y, z, wide, tall, deep, tiltX, tiltZ);
        parts.add(part);
        return part;
    }

    private static void lit(List<Part> parts, Limb limb, Material block, float x, float y, float z, float wide,
                            float tall, float deep, float tiltX, float tiltZ) {
        GLOW.add(add(parts, limb, block, x, y, z, wide, tall, deep, tiltX, tiltZ));
    }

    /** A glowing molten seam. */
    private static void seam(List<Part> parts, Limb limb, float x, float y, float z, float wide, float tall,
                             float deep, float tiltZ) {
        lit(parts, limb, parts.size() % 3 == 0 ? Material.SHROOMLIGHT : Material.MAGMA_BLOCK, x, y, z, wide, tall,
                deep, 0, tiltZ);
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
        return 2.3f;
    }

    @Override
    float shoulderHeight() {
        return 5.2f;
    }

    @Override
    float armX() {
        return 2.0f;
    }

    @Override
    Body newBody(Mob mob) {
        Brute brute = new Brute(mob);
        int now = Bukkit.getCurrentTick();
        brute.nextFireball = now + 40;
        brute.nextCharge = now + 100;
        brute.nextPound = now + 60;
        brutes.add(brute);
        return brute;
    }

    @Override
    boolean choose(Body body, Player target) {
        Brute brute = (Brute) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(brute.mob.getLocation());
        boolean sees = brute.mob.hasLineOfSight(target);
        if (now < brute.rest) {
            return false;
        }
        if (distance <= 9 && now >= brute.nextPound) {
            brute.attack = Attack.POUND;
        } else if (distance > 6 && distance <= 20 && sees && now >= brute.nextCharge) {
            brute.attack = Attack.CHARGE;
        } else if (distance > 5 && distance <= 30 && sees && now >= brute.nextFireball) {
            brute.attack = Attack.FIREBALL;
        } else {
            return false;
        }
        brute.struck.clear();
        brute.aim = target.getLocation();
        brute.way = null;
        brute.landed = 0;
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Brute brute = (Brute) body;
        switch (brute.attack) {
            case FIREBALL -> fireball(brute, tick);
            case POUND -> pound(brute, tick);
            case CHARGE -> charge(brute, tick);
        }
    }

    private void done(Brute brute) {
        brute.rest = Bukkit.getCurrentTick() + 30;
        finish(brute);
    }

    /** Sheds embers and smoke, and lets thrown up rocks sink away. */
    @Override
    void idle(Body body) {
        Brute brute = (Brute) body;
        int now = Bukkit.getCurrentTick();
        World world = brute.mob.getWorld();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (now % 3 == 0) {
            Location at = local(brute, random.nextDouble(-3, 3), random.nextDouble(1, 6), random.nextDouble(-1, 1));
            mote(at, random.nextBoolean() ? FLAME : GLOWING, 1.2f);
            world.spawnParticle(Particle.SMOKE, local(brute, random.nextDouble(-1.5, 1.5), 6, -0.8), 2, 0.3, 0.3,
                    0.3, 0.01);
        }
        if (now % 10 == 0) {
            world.spawnParticle(Particle.LAVA, brute.mob.getLocation().add(0, 4, 0), 1, 1.2, 0.8, 1.2);
        }
        if (!brute.rocks.isEmpty() && now >= brute.crumble) {
            brute.rocks.forEach(shown -> burst(shown.getLocation().add(0, 0.5, 0), Material.BLACKSTONE, 10, 0.3));
            brute.rocks.forEach(BlockDisplay::remove);
            brute.rocks.clear();
        }
    }

    /** A spot this far to the boss's left, up and forwards, level so displays there are not turned. */
    private static Location local(Brute brute, double left, double up, double forward) {
        double angle = Math.toRadians(brute.yaw);
        Location at = brute.mob.getLocation().add(Math.cos(angle) * left - Math.sin(angle) * forward, up,
                Math.sin(angle) * left + Math.cos(angle) * forward);
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private void track(Brute brute) {
        if (brute.mob.getTarget() instanceof Player target && target.getWorld() == brute.mob.getWorld()) {
            brute.aim = target.getLocation();
            face(brute, brute.aim);
        }
    }

    private static BlockDisplay block(Location at, Material material, Quaternionf turn, Vector3f corner,
                                      Vector3f size) {
        return at.getWorld().spawn(at, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(material.createBlockData());
            display.setBrightness(material == Material.MAGMA_BLOCK ? new Display.Brightness(15, 15) : null);
            display.setTeleportDuration(1);
            display.setTransformation(new Transformation(corner, turn, size, new Quaternionf()));
        });
    }

    /** Gathers a ball of molten rock over its head and hurls it. */
    private void fireball(Brute brute, int tick) {
        World world = brute.mob.getWorld();
        if (tick == 0) {
            frame(brute, CARRY, 12);
            world.playSound(brute.mob.getLocation(), Sound.ENTITY_BLAZE_AMBIENT, 3, 0.5f);
        }
        Location held = local(brute, -2.4, 9.0, -0.3);
        if (tick <= 24) {
            track(brute);
        }
        if (tick == 8) {
            Quaternionf turn = new Quaternionf().rotateX(0.785f).rotateZ(0.615f);
            brute.ball = block(held, Material.MAGMA_BLOCK, turn, turn.transform(new Vector3f(-0.9f)),
                    new Vector3f(1.8f));
        }
        if (tick > 8 && tick < 30) {
            brute.ball.teleport(held);
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4 + tick * 0.4;
                double reach = Math.max(1.3, 3.2 - (tick - 8) * 0.1);
                mote(held.clone().add(Math.cos(angle) * reach, Math.sin(angle) * reach, 0),
                        i % 2 == 0 ? FLAME : GLOWING, 2.0f);
            }
            world.spawnParticle(Particle.FLAME, held, 8, 0.7, 0.7, 0.7, 0.02);
        }
        if (tick == 30) {
            frame(brute, HURL, 3);
            brute.from = held;
            brute.way = null;
            world.playSound(held, Sound.ENTITY_GHAST_SHOOT, 3, 0.6f);
        }
        if (tick >= 6 && tick % 3 == 0 && tick < 30 + FLIGHT) {
            circle(brute.aim, BLAST, tick <= 24 ? AMBER : DANGER, 1.5f);
        }
        if (tick > 30 && tick <= 30 + FLIGHT && brute.ball != null) {
            double along = (double) (tick - 30) / FLIGHT;
            Location at = brute.from.clone().add(brute.aim.toVector().subtract(brute.from.toVector())
                    .multiply(along));
            at.add(0, Math.sin(Math.PI * along) * 3, 0);
            at.setYaw((tick * 25) % 360);
            at.setPitch(0);
            brute.ball.teleport(at);
            world.spawnParticle(Particle.FLAME, at, 25, 0.5, 0.5, 0.5, 0.03, null, true);
            mote(at.clone().add(0, 0.9, 0), SMOKE, 3.0f);
            if (tick == 30 + FLIGHT) {
                explode(brute, brute.aim.clone().add(0, 0.5, 0));
            }
        }
        if (tick >= 30 + FLIGHT + 14) {
            brute.nextFireball = Bukkit.getCurrentTick() + 90;
            done(brute);
        }
    }

    private void explode(Brute brute, Location at) {
        World world = at.getWorld();
        brute.ball.remove();
        brute.ball = null;
        world.spawnParticle(Particle.EXPLOSION, at, 5, 1.2, 0.5, 1.2, 0, null, true);
        world.spawnParticle(Particle.FLAME, at, 150, 0.5, 0.3, 0.5, 0.25, null, true);
        world.spawnParticle(Particle.LAVA, at, 30, 1.5, 0.3, 1.5);
        circle(brute.aim, BLAST, FLAME, 2.5f);
        circle(brute.aim, BLAST * 0.5, GLOWING, 2.2f);
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 3, 0.7f);
        for (Player player : world.getPlayers()) {
            if (canHit(player) && player.getLocation().add(0, 0.5, 0).distanceSquared(at) <= BLAST * BLAST) {
                hit(brute.mob, player, damage(brute.mob, DAMAGE));
                player.setFireTicks(60);
            }
        }
    }

    /** Both fists high, then down, cracking the floor into a ring of fire. */
    private void pound(Brute brute, int tick) {
        Mob mob = brute.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            frame(brute, RAISE, 18);
            world.playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 3, 0.5f);
        }
        if (tick <= 12) {
            track(brute);
        }
        if (tick < 24 && tick % 3 == 0) {
            Color colour = tick <= 12 ? AMBER : DANGER;
            circle(mob.getLocation(), 3.5, colour, 1.6f);
            circle(mob.getLocation(), WAVE, colour, 1.3f);
        }
        if (tick == 24) {
            frame(brute, POUND, 2);
        }
        if (tick == 26) {
            brute.from = mob.getLocation();
            brute.from.setYaw(0);
            brute.from.setPitch(0);
            Location at = brute.from.clone().add(0, 0.4, 0);
            world.spawnParticle(Particle.EXPLOSION, at, 10, 2.5, 0.2, 2.5, 0, null, true);
            world.spawnParticle(Particle.LAVA, at, 60, 2.5, 0.2, 2.5);
            burst(at, Material.BLACKSTONE, 120, 2.0);
            world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 3, 0.5f);
            world.playSound(at, Sound.BLOCK_ANVIL_LAND, 2, 0.5f);
            throwRocks(brute);
        }
        int after = tick - 26;
        if (after >= 0 && after % 2 == 0 && after / 2 <= WAVE - 2) {
            double radius = after / 2 + 2;
            circle(brute.from, radius, FLAME, 2.6f);
            circle(brute.from.clone().add(0, 0.45, 0), radius, GLOWING, 1.8f);
            for (int degrees = 0; degrees < 360; degrees += 24) {
                double angle = Math.toRadians(degrees);
                world.spawnParticle(Particle.FLAME, brute.from.clone().add(Math.cos(angle) * radius, 0.25,
                        Math.sin(angle) * radius), 2, 0.2, 0.1, 0.2, 0.01);
            }
            for (Player player : world.getPlayers()) {
                Location at = player.getLocation();
                double far = Math.hypot(at.getX() - brute.from.getX(), at.getZ() - brute.from.getZ());
                double up = at.getY() - brute.from.getY();
                if (canHit(player) && far <= radius + 0.3 && far > radius - 1.3 && up > -1.5 && up < 0.8
                        && brute.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE));
                    Vector away = at.toVector().subtract(brute.from.toVector()).setY(0);
                    player.setVelocity((away.lengthSquared() > 0.01 ? away.normalize().multiply(0.8)
                            : new Vector()).setY(0.7));
                }
            }
        }
        if (tick >= 58) {
            brute.nextPound = Bukkit.getCurrentTick() + 130;
            done(brute);
        }
    }

    private void throwRocks(Brute brute) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        brute.crumble = Bukkit.getCurrentTick() + 30;
        for (int i = 0; i < 10; i++) {
            double angle = i * Math.PI / 5;
            float tall = i % 2 == 0 ? 1.5f : 0.9f;
            Quaternionf lean = new Quaternionf().rotateY((float) -angle).rotateZ(-0.4f)
                    .rotateY((float) random.nextDouble(1.5));
            brute.rocks.add(block(brute.from.clone().add(Math.cos(angle) * 4, 0, Math.sin(angle) * 4),
                    i % 3 == 0 ? Material.MAGMA_BLOCK : Material.BLACKSTONE, lean,
                    lean.transform(new Vector3f(-0.4f, -0.1f, -0.4f)), new Vector3f(0.8f, tall, 0.8f)));
        }
    }

    /** Lowers its head and barrels down a marked lane. */
    private void charge(Brute brute, int tick) {
        Mob mob = brute.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            frame(brute, ROAR, 10);
            world.playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 3, 0.7f);
        }
        if (tick == 14) {
            frame(brute, HUNCH, 8);
        }
        if (tick <= 20) {
            track(brute);
            brute.from = mob.getLocation();
            Vector way = brute.aim.toVector().subtract(brute.from.toVector()).setY(0);
            brute.way = way.lengthSquared() > 0.01 ? way.normalize() : new Vector(0, 0, 1);
        }
        if (tick < 30 && tick % 3 == 0) {
            Vector side = new Vector(-brute.way.getZ(), 0, brute.way.getX()).multiply(3.2);
            Location start = brute.from.clone().add(0, 0.15, 0);
            Location end = start.clone().add(brute.way.clone().multiply(LANE));
            Color colour = tick <= 20 ? AMBER : DANGER;
            line(start.clone().add(side), end.clone().add(side), colour, 1.5f);
            line(start.clone().subtract(side), end.clone().subtract(side), colour, 1.5f);
        }
        if (tick == 30) {
            frame(brute, CHARGE, 3);
        }
        if (tick >= 30 && brute.landed == 0) {
            mob.setVelocity(brute.way.clone().multiply(0.95).setY(Math.min(0.2, mob.getVelocity().getY())));
            burst(mob.getLocation().add(0, 0.3, 0), Material.BLACKSTONE, 14, 1.5);
            world.spawnParticle(Particle.FLAME, mob.getLocation().add(0, 0.4, 0), 20, 1.5, 0.2, 1.5, 0.05);
            for (double up = 0.8; up <= 6; up += 0.8) {
                mote(mob.getLocation().add(-brute.way.getX() * 2.5, up, -brute.way.getZ() * 2.5),
                        up % 1.6 < 0.8 ? FLAME : SMOKE, 2.4f);
            }
            if (tick % 5 == 0) {
                world.playSound(mob.getLocation(), Sound.ENTITY_IRON_GOLEM_STEP, 3, 0.5f);
            }
            for (Player player : world.getPlayers()) {
                Vector to = player.getLocation().toVector().subtract(mob.getLocation().toVector());
                double up = to.getY();
                to.setY(0);
                if (canHit(player) && to.length() <= 3.4 && up > -2 && up < 5
                        && brute.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE));
                    player.setVelocity(brute.way.clone().multiply(1.3).setY(0.8));
                }
            }
            // Stops at the end of the lane, or against whatever is in the way.
            double gone = Math.hypot(mob.getLocation().getX() - brute.from.getX(),
                    mob.getLocation().getZ() - brute.from.getZ());
            boolean stuck = tick > 36 && Math.hypot(mob.getVelocity().getX(), mob.getVelocity().getZ()) < 0.05;
            if (gone >= LANE || stuck || tick >= 60) {
                brute.landed = tick;
                mob.setVelocity(new Vector());
                frame(brute, POUND, 3);
                world.spawnParticle(Particle.EXPLOSION, mob.getLocation().add(0, 1, 0), 5, 1.5, 0.5, 1.5);
                world.playSound(mob.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 2, 0.8f);
            }
        }
        // A moment to recover, and for players to hit back.
        if (brute.landed > 0 && tick >= brute.landed + 24) {
            brute.nextCharge = Bukkit.getCurrentTick() + 140;
            done(brute);
        }
    }

    @Override
    public void run() {
        super.run();
        // Take away anything still out from a boss that has gone.
        brutes.removeIf(brute -> {
            if (brute.mob.isValid() && !brute.mob.isDead()) {
                return false;
            }
            clear(brute);
            return true;
        });
    }

    @Override
    void cleanUp() {
        brutes.forEach(CinderBrute::clear);
        brutes.clear();
    }

    private static void clear(Brute brute) {
        if (brute.ball != null) {
            brute.ball.remove();
        }
        brute.rocks.forEach(BlockDisplay::remove);
        brute.rocks.clear();
    }
}
