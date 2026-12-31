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
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The fourth boss: a wind-up automaton of dented tin, with a spiked mace for a left arm and a grabber for
 * a right. It smashes the ground, punches and calls up angry copper golems.
 */
final class TinTinker extends BlockBoss {

    static final String NAME = "tintinker";

    private static final double DAMAGE = 20;
    private static final double WAVE = 6;
    private static final double PUNCH_REACH = 5;
    private static final int GOLEMS = 3;
    private static final double GOLEM_HEALTH = 50;
    private static final double GOLEM_DAMAGE = 6;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color TIN = Color.fromRGB(0xCFD8DC);
    private static final Color COPPER = Color.fromRGB(0xE07A4F);

    /** The blocks of the wind-up key, which turns on its own. */
    private static final Set<Part> KEY = new HashSet<>();
    private static final float KEY_Z = 0.2f;
    private static final List<Part> PARTS = build();

    // Mace smash: heaved up over the head, then brought down to the ground.
    private static final Pose MACE_UP = new Pose(-15, -10, -175, 5, -30, -20);
    private static final Pose MACE_DOWN = new Pose(45, 10, -60, -5, 25, -15);
    // Punch: the grabber drawn back, then driven forwards.
    private static final Pose PUNCH_BACK = new Pose(5, -35, -20, 10, 45, -10);
    private static final Pose PUNCH_OUT = new Pose(18, 30, 15, 10, -100, 5);
    // Summon: both arms thrown up.
    private static final Pose CALL = new Pose(-12, 0, -135, 45, -135, -45);
    private static final Pose SHAKE = new Pose(-8, 0, -155, 30, -155, -30);

    private enum Attack { SMASH, PUNCH, SUMMON }

    private static final class Tinker extends Body {
        Attack attack;
        int nextSmash;
        int nextPunch;
        int nextSummon;
        float key;
        /** Where the mace will land, or the punch starts from. */
        Location spot;
        final Location[] doors = new Location[GOLEMS];
        final List<Mob> golems = new ArrayList<>();
        final Set<UUID> struck = new HashSet<>();

        Tinker(Mob mob) {
            super(mob);
        }
    }

    private final Set<Tinker> tinkers = new HashSet<>();
    private final Map<UUID, Integer> golemSwing = new HashMap<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        for (int side : new int[] {1, -1}) {
            Limb leg = side > 0 ? Limb.LEFT_LEG : Limb.RIGHT_LEG;
            add(parts, leg, Material.POLISHED_BLACKSTONE, side * 0.6f, 1.45f, -0.05f, 0.32f, 0.75f, 0.32f);
            add(parts, leg, Material.RAW_IRON_BLOCK, side * 0.65f, 1.05f, 0.08f, 0.55f, 0.3f, 0.55f);
            add(parts, leg, Material.POLISHED_ANDESITE, side * 0.7f, 0.65f, 0.02f, 0.65f, 0.65f, 0.65f);
            add(parts, leg, side > 0 ? Material.WEATHERED_COPPER : Material.RAW_IRON_BLOCK, side * 0.72f, 0.18f,
                    0.2f, 0.95f, 0.36f, 1.25f);
        }
        add(parts, Limb.BODY, Material.NETHERITE_BLOCK, 0, 1.82f, 0, 1.25f, 0.4f, 0.8f);
        add(parts, Limb.BODY, Material.IRON_BLOCK, 0, 1.55f, 0.44f, 0.75f, 0.75f, 0.14f);
        // The dented barrel of a body, with plates bolted on crooked.
        add(parts, Limb.UPPER, Material.RAW_IRON_BLOCK, 0, 2.25f, 0, 1.45f, 0.6f, 1.05f);
        add(parts, Limb.UPPER, Material.IRON_BLOCK, 0, 2.95f, 0, 2.0f, 1.05f, 1.35f);
        add(parts, Limb.UPPER, Material.POLISHED_ANDESITE, 0, 3.55f, 0, 1.7f, 0.25f, 1.2f);
        parts.add(new Part(Limb.UPPER, Material.SMOOTH_STONE, 0.1f, 3.05f, 0.72f, 1.55f, 0.75f, 0.12f, 0, 5));
        parts.add(new Part(Limb.UPPER, Material.EXPOSED_COPPER, -0.45f, 2.4f, 0.6f, 0.65f, 0.55f, 0.12f, 0, -9));
        parts.add(new Part(Limb.UPPER, Material.SMOOTH_STONE, 0, 2.95f, -0.72f, 1.3f, 0.8f, 0.12f, 0, -4));
        for (float x : new float[] {-0.6f, 0.75f}) {
            for (float y : new float[] {2.8f, 3.32f}) {
                add(parts, Limb.UPPER, Material.NETHERITE_BLOCK, x, y, 0.8f, 0.11f, 0.11f, 0.08f);
            }
        }
        // Pipes sticking out of its back.
        parts.add(new Part(Limb.UPPER, Material.POLISHED_BLACKSTONE, -0.75f, 3.9f, -0.5f, 0.32f, 1.0f, 0.32f, 0, 18));
        parts.add(new Part(Limb.UPPER, Material.NETHERITE_BLOCK, -0.92f, 4.42f, -0.5f, 0.42f, 0.14f, 0.42f, 0, 18));
        parts.add(new Part(Limb.UPPER, Material.NETHERITE_BLOCK, 0.82f, 4.05f, -0.45f, 0.12f, 1.2f, 0.12f, 0, -20));
        parts.add(new Part(Limb.UPPER, Material.NETHERITE_BLOCK, 0.62f, 4.05f, -0.5f, 0.12f, 1.0f, 0.12f, 0, -20));
        // A tin can of a head with glowing eyes and a jagged grin.
        add(parts, Limb.UPPER, Material.IRON_BLOCK, 0, 4.1f, 0.2f, 1.0f, 0.85f, 0.9f);
        add(parts, Limb.UPPER, Material.SMOOTH_STONE, 0, 4.6f, 0.2f, 0.8f, 0.18f, 0.72f);
        add(parts, Limb.UPPER, Material.BLACK_CONCRETE, 0, 3.87f, 0.65f, 0.82f, 0.24f, 0.04f);
        for (int i = 0; i < 4; i++) {
            float x = -0.3f + i * 0.2f;
            parts.add(new Part(Limb.UPPER, Material.IRON_BLOCK, x, 3.98f, 0.67f, 0.11f, 0.11f, 0.03f, 0, 45));
            parts.add(new Part(Limb.UPPER, Material.IRON_BLOCK, x + 0.1f, 3.76f, 0.67f, 0.11f, 0.11f, 0.03f, 0, 45));
        }
        for (int side : new int[] {1, -1}) {
            add(parts, Limb.UPPER, Material.NETHERITE_BLOCK, side * 0.24f, 4.25f, 0.65f, 0.36f, 0.36f, 0.05f);
            add(parts, Limb.UPPER, Material.OCHRE_FROGLIGHT, side * 0.24f, 4.25f, 0.68f, 0.25f, 0.25f, 0.05f);
            add(parts, Limb.UPPER, Material.POLISHED_BLACKSTONE, side * 0.54f, 4.1f, 0.2f, 0.12f, 0.35f, 0.35f);
        }
        // The wind-up key: a stem and two square loops.
        key(parts, 0, 4.82f, 0.14f, 0.3f);
        for (int side : new int[] {1, -1}) {
            key(parts, side * 0.25f, 5.24f, 0.4f, 0.1f);
            key(parts, side * 0.25f, 4.96f, 0.4f, 0.1f);
            key(parts, side * 0.1f, 5.1f, 0.1f, 0.2f);
            key(parts, side * 0.4f, 5.1f, 0.1f, 0.2f);
        }
        // Right arm: a red shoulder plate and a heavy grabber.
        parts.add(new Part(Limb.RIGHT_ARM, Material.RED_TERRACOTTA, -1.38f, 3.48f, 0, 0.95f, 0.65f, 1.05f, 0, 20));
        add(parts, Limb.RIGHT_ARM, Material.NETHERITE_BLOCK, -1.52f, 2.82f, 0.05f, 0.3f, 0.85f, 0.3f);
        add(parts, Limb.RIGHT_ARM, Material.RAW_IRON_BLOCK, -1.6f, 2.35f, 0.1f, 0.6f, 0.22f, 0.6f);
        parts.add(new Part(Limb.RIGHT_ARM, Material.EXPOSED_COPPER, -1.7f, 1.85f, 0.2f, 1.0f, 0.75f, 1.0f, -10, -8));
        add(parts, Limb.RIGHT_ARM, Material.POLISHED_BLACKSTONE, -1.72f, 1.38f, 0.25f, 0.75f, 0.25f, 0.75f);
        for (int side : new int[] {1, -1}) {
            parts.add(new Part(Limb.RIGHT_ARM, Material.RAW_IRON_BLOCK, -1.72f + side * 0.35f, 0.98f, 0.45f, 0.24f,
                    0.7f, 0.35f, 0, side * 20));
            parts.add(new Part(Limb.RIGHT_ARM, Material.BROWN_TERRACOTTA, -1.72f + side * 0.3f, 0.52f, 0.48f, 0.17f,
                    0.45f, 0.22f, 0, -side * 30));
        }
        parts.add(new Part(Limb.RIGHT_ARM, Material.RAW_IRON_BLOCK, -1.72f, 0.95f, -0.15f, 0.25f, 0.75f, 0.28f,
                18, 0));
        // Left arm: a rod with discs, ending in a spiked ball.
        add(parts, Limb.LEFT_ARM, Material.POLISHED_ANDESITE, 1.35f, 3.48f, 0, 0.85f, 0.6f, 0.9f);
        add(parts, Limb.LEFT_ARM, Material.NETHERITE_BLOCK, 1.52f, 2.75f, 0.05f, 0.3f, 1.0f, 0.3f);
        add(parts, Limb.LEFT_ARM, Material.RAW_IRON_BLOCK, 1.55f, 2.45f, 0.05f, 0.62f, 0.18f, 0.62f);
        add(parts, Limb.LEFT_ARM, Material.RAW_IRON_BLOCK, 1.58f, 2.15f, 0.07f, 0.62f, 0.18f, 0.62f);
        add(parts, Limb.LEFT_ARM, Material.POLISHED_BLACKSTONE, 1.62f, 1.85f, 0.1f, 0.4f, 0.55f, 0.4f);
        Material ball = Material.POLISHED_DEEPSLATE;
        add(parts, Limb.LEFT_ARM, ball, 1.65f, 1.15f, 0.1f, 0.9f, 0.9f, 0.9f);
        parts.add(new Part(Limb.LEFT_ARM, ball, 1.65f, 1.15f, 0.1f, 0.85f, 0.85f, 0.85f, 0, 45));
        parts.add(new Part(Limb.LEFT_ARM, ball, 1.65f, 1.15f, 0.1f, 0.84f, 0.84f, 0.84f, 45, 0));
        float[][] nails = {{90, 0}, {-90, 0}, {0, 90}, {0, -90}, {180, 0}, {90, 45}, {90, -45}, {-90, 45},
                {-90, -45}, {0, 135}, {0, -135}};
        for (float[] nail : nails) {
            Vector3f way = new Quaternionf().rotateX((float) Math.toRadians(nail[0]))
                    .rotateZ((float) Math.toRadians(nail[1])).transform(new Vector3f(0, 1, 0));
            parts.add(new Part(Limb.LEFT_ARM, Material.IRON_BLOCK, 1.65f + way.x * 0.62f, 1.15f + way.y * 0.62f,
                    0.1f + way.z * 0.62f, 0.1f, 0.42f, 0.1f, nail[0], nail[1]));
            parts.add(new Part(Limb.LEFT_ARM, Material.RAW_IRON_BLOCK, 1.65f + way.x * 0.84f,
                    1.15f + way.y * 0.84f, 0.1f + way.z * 0.84f, 0.2f, 0.07f, 0.2f, nail[0], nail[1]));
        }
        return List.copyOf(parts);
    }

    private static void add(List<Part> parts, Limb limb, Material block, float x, float y, float z, float wide,
                            float tall, float deep) {
        parts.add(new Part(limb, block, x, y, z, wide, tall, deep));
    }

    private static void key(List<Part> parts, float x, float y, float wide, float tall) {
        Part part = new Part(Limb.UPPER, Material.NETHERITE_BLOCK, x, y, KEY_Z, wide, tall, 0.12f);
        parts.add(part);
        KEY.add(part);
    }

    @Override
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
        if (!KEY.contains(part)) {
            return;
        }
        // Turns about the stem, which leans with the body.
        Quaternionf lean = new Quaternionf().rotateY((float) Math.toRadians(body.pose.twist()))
                .rotateX((float) Math.toRadians(body.pose.lean()));
        Vector3f pivot = new Vector3f(0, hipHeight() + 0.2f, 0);
        Vector3f stem = lean.transform(new Vector3f(0, 4.8f, KEY_Z).sub(pivot)).add(pivot);
        Vector3f up = lean.transform(new Vector3f(0, 1, 0));
        Quaternionf spin = new Quaternionf().rotateAxis((float) Math.toRadians(((Tinker) body).key), up);
        spin.transform(corner.sub(stem)).add(stem);
        turn.premul(spin);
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
        return 1.6f;
    }

    @Override
    float shoulderHeight() {
        return 3.4f;
    }

    @Override
    Body newBody(Mob mob) {
        Tinker tinker = new Tinker(mob);
        tinker.nextSmash = Bukkit.getCurrentTick() + 60;
        tinker.nextSummon = Bukkit.getCurrentTick() + 160;
        tinkers.add(tinker);
        return tinker;
    }

    @Override
    boolean choose(Body body, Player target) {
        Tinker tinker = (Tinker) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(tinker.mob.getLocation());
        if (tinker.golems.isEmpty() && distance <= 24 && now >= tinker.nextSummon) {
            tinker.attack = Attack.SUMMON;
        } else if (distance <= WAVE && now >= tinker.nextSmash) {
            tinker.attack = Attack.SMASH;
        } else if (distance <= PUNCH_REACH && now >= tinker.nextPunch) {
            tinker.attack = Attack.PUNCH;
        } else {
            return false;
        }
        tinker.struck.clear();
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Tinker tinker = (Tinker) body;
        switch (tinker.attack) {
            case SMASH -> smash(tinker, tick);
            case PUNCH -> punch(tinker, tick);
            case SUMMON -> summon(tinker, tick);
        }
    }

    /** Turns the key, puffs steam and drives the golems. */
    @Override
    void idle(Body body) {
        Tinker tinker = (Tinker) body;
        int now = Bukkit.getCurrentTick();
        if (now % 3 == 0) {
            boolean calling = tinker.ticks >= 0 && tinker.attack == Attack.SUMMON;
            tinker.key = (tinker.key + (calling ? 80 : 30)) % 360;
            for (int i = 0; i < PARTS.size() && i < tinker.parts.size(); i++) {
                if (KEY.contains(PARTS.get(i))) {
                    glide(tinker, i, 3);
                }
            }
        }
        World world = tinker.mob.getWorld();
        if (now % 8 == 0) {
            Location pipe = local(tinker, -0.95, 4.6, -0.5);
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, pipe, 0, 0, 1, 0, 0.04);
        }
        if (now % 25 == 0) {
            world.spawnParticle(Particle.ELECTRIC_SPARK, local(tinker, 0, 2.8, 0), 6, 0.8, 0.6, 0.6, 0.05);
        }
        drive(tinker);
    }

    /** A spot this far to the boss's left, up and forwards. */
    private static Location local(Tinker tinker, double left, double up, double forward) {
        double angle = Math.toRadians(tinker.yaw);
        return tinker.mob.getLocation().add(Math.cos(angle) * left - Math.sin(angle) * forward, up,
                Math.sin(angle) * left + Math.cos(angle) * forward);
    }

    /** The mace comes down and a ring of force runs out along the ground. It can be jumped. */
    private void smash(Tinker tinker, int tick) {
        Mob mob = tinker.mob;
        if (tick == 0) {
            frame(tinker, MACE_UP, 18);
            mob.getWorld().playSound(mob.getLocation(), Sound.BLOCK_IRON_DOOR_OPEN, 2, 0.5f);
        }
        if (tick <= 14) {
            if (mob.getTarget() instanceof Player target && target.getWorld() == mob.getWorld()) {
                face(tinker, target.getLocation());
            }
            tinker.spot = local(tinker, 1.5, 0, 1.8);
        }
        Location spot = tinker.spot;
        World world = spot.getWorld();
        if (tick < 28 && tick % 3 == 0) {
            circle(spot, WAVE, tick <= 14 ? AMBER : DANGER, 1.3f);
            circle(spot, WAVE * (tick + 1) / 28, TIN, 1.0f);
            world.spawnParticle(Particle.ELECTRIC_SPARK, local(tinker, 1.6, 4.8, -0.5), 8, 0.4, 0.4, 0.4, 0.1);
        }
        if (tick == 26) {
            frame(tinker, MACE_DOWN, 3);
        }
        if (tick == 29) {
            world.spawnParticle(Particle.EXPLOSION, spot.clone().add(0, 0.5, 0), 4, 0.6, 0.2, 0.6);
            world.spawnParticle(Particle.ELECTRIC_SPARK, spot.clone().add(0, 0.5, 0), 60, 0.5, 0.3, 0.5, 0.4);
            world.playSound(spot, Sound.BLOCK_ANVIL_LAND, 2, 0.5f);
            world.playSound(spot, Sound.ENTITY_GENERIC_EXPLODE, 2, 0.7f);
        }
        // Outwards a block every two ticks.
        if (tick >= 29 && (tick - 29) % 2 == 0 && (tick - 29) / 2 < WAVE) {
            double radius = (tick - 29) / 2 + 1;
            circle(spot, radius, Color.WHITE, 2.2f);
            circle(spot.clone().add(0, 0.35, 0), radius, TIN, 1.6f);
            for (int degrees = 0; degrees < 360; degrees += 30) {
                double angle = Math.toRadians(degrees);
                burst(spot.clone().add(Math.cos(angle) * radius, 0.15, Math.sin(angle) * radius),
                        Material.IRON_BLOCK, 3, 0.15);
            }
            for (Player player : world.getPlayers()) {
                Location at = player.getLocation();
                double far = Math.hypot(at.getX() - spot.getX(), at.getZ() - spot.getZ());
                double up = at.getY() - spot.getY();
                if (canHit(player) && far <= radius + 0.3 && far > radius - 1.3 && up > -1.5 && up < 0.8
                        && tinker.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE));
                    Vector away = at.toVector().subtract(spot.toVector()).setY(0);
                    player.setVelocity((away.lengthSquared() > 0.01 ? away.normalize().multiply(0.8)
                            : new Vector()).setY(0.55));
                }
            }
        }
        if (tick >= 55) {
            tinker.nextSmash = Bukkit.getCurrentTick() + 140;
            finish(tinker);
        }
    }

    /** A straight drive with the grabber. */
    private void punch(Tinker tinker, int tick) {
        Mob mob = tinker.mob;
        if (tick == 0) {
            frame(tinker, PUNCH_BACK, 12);
            mob.getWorld().playSound(mob.getLocation(), Sound.BLOCK_PISTON_CONTRACT, 2, 0.6f);
        }
        if (tick <= 8 && mob.getTarget() instanceof Player target && target.getWorld() == mob.getWorld()) {
            face(tinker, target.getLocation());
        }
        if (tick < 18 && tick % 3 == 0) {
            Color colour = tick <= 8 ? AMBER : DANGER;
            for (double side : new double[] {-1.4, 1.4}) {
                line(local(tinker, side, 0.15, 0.5), local(tinker, side, 0.15, PUNCH_REACH), colour, 1.3f);
            }
            line(local(tinker, -1.4, 0.15, PUNCH_REACH), local(tinker, 1.4, 0.15, PUNCH_REACH), colour, 1.3f);
        }
        if (tick == 18) {
            frame(tinker, PUNCH_OUT, 3);
        }
        if (tick == 20) {
            World world = mob.getWorld();
            world.playSound(mob.getLocation(), Sound.BLOCK_PISTON_EXTEND, 2, 0.5f);
            world.playSound(mob.getLocation(), Sound.ENTITY_IRON_GOLEM_ATTACK, 2, 0.8f);
            for (double far = 1.5; far <= PUNCH_REACH; far += 0.5) {
                mote(local(tinker, -0.4, 2.2, far), TIN, 2.0f);
                world.spawnParticle(Particle.CRIT, local(tinker, -0.4, 2.0, far), 6, 0.2, 0.2, 0.2, 0.2);
            }
            world.spawnParticle(Particle.EXPLOSION, local(tinker, -0.4, 2.0, PUNCH_REACH - 0.5), 1);
            Vector way = local(tinker, 0, 0, 1).toVector().subtract(mob.getLocation().toVector());
            for (Player player : world.getPlayers()) {
                Vector to = player.getLocation().toVector().subtract(mob.getLocation().toVector());
                double along = to.dot(way);
                double side = Math.abs(to.getX() * -way.getZ() + to.getZ() * way.getX());
                if (canHit(player) && along > 0 && along <= PUNCH_REACH + 0.3 && side <= 1.6
                        && to.getY() > -1.5 && to.getY() < 3.5) {
                    hit(mob, player, damage(mob, DAMAGE) * 0.75);
                    player.setVelocity(way.clone().multiply(1.4).setY(0.4));
                }
            }
        }
        if (tick >= 36) {
            tinker.nextPunch = Bukkit.getCurrentTick() + 60;
            finish(tinker);
        }
    }

    /** Winds itself up and calls three copper golems out of the floor. */
    private void summon(Tinker tinker, int tick) {
        Mob mob = tinker.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            frame(tinker, CALL, 12);
            for (int i = 0; i < GOLEMS; i++) {
                double angle = Math.toRadians(tinker.yaw - 100 + i * 100);
                Location door = mob.getLocation().add(-Math.sin(angle) * 3.5, 0, Math.cos(angle) * 3.5);
                // Stays by the boss if that spot is inside a wall.
                boolean open = door.getBlock().isPassable() && door.clone().add(0, 1, 0).getBlock().isPassable();
                tinker.doors[i] = open ? door : mob.getLocation();
            }
        } else if (tick % 6 == 0 && tick <= 36) {
            frame(tinker, tick % 12 == 0 ? CALL : SHAKE, 6);
            world.playSound(mob.getLocation(), Sound.BLOCK_COPPER_BULB_TURN_ON, 2, 0.5f + tick * 0.02f);
        }
        if (tick < 36 && tick % 2 == 0) {
            for (Location door : tinker.doors) {
                circle(door, 0.9, COPPER, 1.3f);
                // A spiral climbing out of the circle.
                double angle = tick * 0.5;
                mote(door.clone().add(Math.cos(angle) * 0.6, 0.2 + tick * 0.05, Math.sin(angle) * 0.6), AMBER, 1.5f);
                mote(door.clone().add(-Math.cos(angle) * 0.6, 0.2 + tick * 0.05, -Math.sin(angle) * 0.6), COPPER, 1.5f);
            }
        }
        if (tick == 36) {
            for (Location door : tinker.doors) {
                spawnGolem(tinker, door);
            }
        }
        if (tick >= 48) {
            tinker.nextSummon = Bukkit.getCurrentTick() + 300;
            finish(tinker);
        }
    }

    private void spawnGolem(Tinker tinker, Location at) {
        World world = at.getWorld();
        if (!(world.spawnEntity(at, EntityType.COPPER_GOLEM) instanceof Mob golem)) {
            return;
        }
        golem.setPersistent(false);
        golem.setRemoveWhenFarAway(false);
        AttributeInstance health = golem.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(GOLEM_HEALTH);
            golem.setHealth(GOLEM_HEALTH);
        }
        golem.setCustomName("§cAngry Copper Golem");
        golem.setCustomNameVisible(true);
        tinker.golems.add(golem);
        world.spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(0, 0.8, 0), 30, 0.3, 0.5, 0.3, 0.2);
        world.spawnParticle(Particle.CLOUD, at.clone().add(0, 0.3, 0), 12, 0.3, 0.2, 0.3, 0.05);
        world.playSound(at, Sound.BLOCK_ANVIL_USE, 1, 1.6f);
    }

    /** Copper golems are peaceful by nature, so they are walked at players and hit for them. */
    private void drive(Tinker tinker) {
        int now = Bukkit.getCurrentTick();
        tinker.golems.removeIf(golem -> !golem.isValid() || golem.isDead());
        for (Mob golem : tinker.golems) {
            Player nearest = null;
            double best = 32 * 32;
            for (Player player : golem.getWorld().getPlayers()) {
                double far = player.getLocation().distanceSquared(golem.getLocation());
                if (canHit(player) && far < best) {
                    best = far;
                    nearest = player;
                }
            }
            if (nearest == null) {
                continue;
            }
            if (now % 4 == 0) {
                golem.getPathfinder().moveTo(nearest, 1.4);
            }
            if (now % 10 == 0) {
                mote(golem.getLocation().add(0, 1.4, 0), DANGER, 1.2f);
            }
            if (best <= 1.7 * 1.7 && now >= golemSwing.getOrDefault(golem.getUniqueId(), 0)) {
                golemSwing.put(golem.getUniqueId(), now + 25);
                nearest.damage(GOLEM_DAMAGE, golem);
                golem.getWorld().spawnParticle(Particle.CRIT, nearest.getLocation().add(0, 1, 0), 8, 0.3, 0.3, 0.3,
                        0.2);
                golem.getWorld().playSound(golem.getLocation(), Sound.ENTITY_IRON_GOLEM_ATTACK, 0.7f, 1.6f);
            }
        }
    }

    /** The called golems leave nothing behind, so the boss cannot be farmed for copper. */
    @EventHandler
    public void onGolemDeath(EntityDeathEvent event) {
        if (tinkers.stream().anyMatch(tinker -> tinker.golems.contains(event.getEntity()))) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    @Override
    public void run() {
        super.run();
        // Its golems go when it does.
        tinkers.removeIf(tinker -> {
            if (tinker.mob.isValid() && !tinker.mob.isDead()) {
                return false;
            }
            clear(tinker);
            return true;
        });
    }

    @Override
    void cleanUp() {
        tinkers.forEach(this::clear);
        tinkers.clear();
        golemSwing.clear();
    }

    private void clear(Tinker tinker) {
        for (Mob golem : tinker.golems) {
            golemSwing.remove(golem.getUniqueId());
            golem.remove();
        }
        tinker.golems.clear();
    }
}
