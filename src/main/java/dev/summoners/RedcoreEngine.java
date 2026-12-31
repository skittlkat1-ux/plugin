package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The ninth boss: a mining machine ten blocks tall with a redstone heart and a great drill for each arm. It
 * burns a beam out of its chest, throws out a dome of redstone and charges drills first.
 */
final class RedcoreEngine extends BlockBoss {

    static final String NAME = "redcore";

    private static final double DAMAGE = 30;
    private static final double DOME = 11;
    private static final double BEAM_RANGE = 30;
    /** Half of the beam's width of two blocks. */
    private static final double BEAM_HALF = 1.0;
    private static final float HEART_Y = 5.3f;
    private static final float HEART_Z = 1.85f;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color RED = Color.fromRGB(0xFF1F2E);
    private static final Color BLOOD = Color.fromRGB(0x8E0F18);
    private static final Color HOT = Color.fromRGB(0xFFC9B0);

    /** A block of a drill: whether it is turned to round the drill off, and how far out it rides. */
    private record Drill(float turn, float out) {
    }

    private static final Map<Part, Drill> DRILLS = new IdentityHashMap<>();
    private static final Set<Part> HEART = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<Part> GLOW = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<Part> PARTS = build();

    // Beam: drills spread wide, leaning back and then into it.
    private static final Pose CHARGE_UP = new Pose(-8, 0, -20, 40, -20, -40);
    private static final Pose FIRE = new Pose(8, 0, -10, 30, -10, -30);
    // Pulse: drills drawn in, then thrown out.
    private static final Pose GATHER = new Pose(12, 0, -45, -25, -45, 25);
    private static final Pose BURST = new Pose(-10, 0, -55, 55, -55, -55);
    // Drill charge: both drills levelled ahead.
    private static final Pose LEVEL = new Pose(15, 0, -55, -15, -55, 15);
    private static final Pose DRIVE = new Pose(25, 0, -80, -18, -80, 18);

    private enum Attack { BEAM, PULSE, CHARGE }

    private static final class Engine extends Body {
        Attack attack;
        int nextBeam;
        int nextPulse;
        int nextCharge;
        int rest;
        float spin;
        float throb;
        /** Where the beam or the charge is heading. */
        Location aim;
        Location from;
        Vector way;
        final List<BlockDisplay> beam = new ArrayList<>();
        final Map<UUID, Integer> burnt = new HashMap<>();
        final Set<UUID> struck = new HashSet<>();

        Engine(Mob mob) {
            super(mob);
        }
    }

    private final Set<Engine> engines = new HashSet<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        Material dark = Material.NETHERITE_BLOCK;
        Material plate = Material.POLISHED_BLACKSTONE;
        Material trim = Material.DEEPSLATE_TILES;
        // Legs: a thigh out from the hips, a heavy shin and a broad foot.
        for (int side : new int[] {1, -1}) {
            Limb leg = side > 0 ? Limb.LEFT_LEG : Limb.RIGHT_LEG;
            add(parts, leg, dark, side * 2.3f, 2.85f, 0, 1.9f, 0.9f, 1.0f, side * -25);
            add(parts, leg, plate, side * 3.3f, 2.5f, 0.1f, 1.3f, 1.3f, 1.4f, 0);
            add(parts, leg, trim, side * 3.75f, 1.45f, 0.1f, 1.0f, 1.6f, 1.1f, side * 15);
            add(parts, leg, plate, side * 4.0f, 0.4f, 0.35f, 1.9f, 0.8f, 2.4f, 0);
            add(parts, leg, dark, side * 4.0f, 0.18f, 1.65f, 1.3f, 0.36f, 0.5f, 0);
            light(parts, leg, side * 3.3f, 2.5f, 0.85f, 0.35f, 0.8f, side * -30);
        }
        // Hips and the vent under the body.
        add(parts, Limb.BODY, dark, 0, 3.1f, 0, 2.8f, 0.9f, 1.8f, 0);
        add(parts, Limb.BODY, plate, 0, 2.45f, 0.45f, 1.4f, 0.9f, 1.1f, 0);
        for (float x : new float[] {-0.35f, 0, 0.35f}) {
            light(parts, Limb.BODY, x, 2.45f, 1.02f, 0.16f, 0.55f, 0);
        }
        // The great housing round the heart.
        add(parts, Limb.UPPER, trim, 0, 3.9f, 0, 2.6f, 0.9f, 2.0f, 0);
        add(parts, Limb.UPPER, dark, 0, 5.3f, 0, 3.6f, 2.1f, 2.7f, 0);
        add(parts, Limb.UPPER, plate, 0, 6.55f, 0, 3.0f, 0.5f, 2.5f, 0);
        add(parts, Limb.UPPER, Material.BLACK_CONCRETE, 0, 5.25f, 1.4f, 2.4f, 2.2f, 0.15f, 0);
        for (int side : new int[] {1, -1}) {
            // The frame: a slanted brace above and below each side of the heart.
            add(parts, Limb.UPPER, plate, side * 1.35f, 5.55f, 1.55f, 0.4f, 1.5f, 0.45f, 0);
            add(parts, Limb.UPPER, plate, side * 0.95f, 4.3f, 1.55f, 0.4f, 1.3f, 0.45f, side * -40);
            add(parts, Limb.UPPER, plate, side * 0.75f, 6.4f, 1.55f, 1.3f, 0.35f, 0.45f, side * -10);
            light(parts, Limb.UPPER, side * 1.65f, 4.4f, 1.4f, 0.7f, 0.25f, side * 35);
            // Shoulders.
            add(parts, Limb.UPPER, trim, side * 2.45f, 6.3f, 0, 1.6f, 1.4f, 1.8f, side * -10);
            add(parts, Limb.UPPER, plate, side * 2.55f, 7.1f, 0, 1.3f, 0.35f, 1.5f, side * -14);
            light(parts, Limb.UPPER, side * 2.5f, 6.35f, 0.94f, 0.45f, 0.45f, 0);
            // Thick pipes looping from the engine down to the shoulders.
            for (int i = 0; i <= 8; i++) {
                float t = i / 8f;
                float x = (1 - t) * (1 - t) * 1.1f + 2 * t * (1 - t) * 2.8f + t * t * 2.7f;
                float y = (1 - t) * (1 - t) * 8.0f + 2 * t * (1 - t) * 10.0f + t * t * 7.2f;
                add(parts, Limb.UPPER, i % 2 == 0 ? dark : plate, side * x, y, -0.5f, 0.45f, 0.45f, 0.45f, 0);
                if (i % 3 == 1) {
                    light(parts, Limb.UPPER, side * x, y, -0.25f, 0.3f, 0.14f, 0);
                }
            }
        }
        heart(parts);
        // The engine block on top, with its slits, and the chimney.
        add(parts, Limb.UPPER, plate, 0, 6.95f, 0.1f, 2.9f, 0.3f, 2.3f, 0);
        add(parts, Limb.UPPER, dark, 0, 7.7f, 0.1f, 2.3f, 1.3f, 1.9f, 0);
        add(parts, Limb.UPPER, trim, 0, 8.45f, 0.1f, 1.8f, 0.25f, 1.5f, 0);
        for (float x : new float[] {-0.4f, 0, 0.4f}) {
            light(parts, Limb.UPPER, x, 7.7f, 1.07f, 0.2f, 0.7f, 0);
        }
        add(parts, Limb.UPPER, plate, 0, 9.05f, 0, 1.05f, 1.0f, 1.05f, 0);
        light(parts, Limb.UPPER, 0, 9.05f, 0.54f, 0.22f, 0.8f, 0);
        add(parts, Limb.UPPER, dark, 0, 9.7f, 0, 1.4f, 0.35f, 1.4f, 0);
        drill(parts, 1);
        drill(parts, -1);
        // Not copied, so that each block keeps its own place in the maps above.
        return Collections.unmodifiableList(parts);
    }

    /** The redstone heart, two blocks wide, built up in rows. */
    private static void heart(List<Part> parts) {
        float[][] rows = {
                // across, height, wide, tall
                {-0.52f, 5.98f, 0.72f, 0.34f}, {0.52f, 5.98f, 0.72f, 0.34f}, {0, 5.6f, 2.0f, 0.44f},
                {0, 5.19f, 1.66f, 0.4f}, {0, 4.82f, 1.2f, 0.36f}, {0, 4.49f, 0.74f, 0.32f},
                {0, 4.23f, 0.3f, 0.22f}};
        for (float[] row : rows) {
            Part part = new Part(Limb.UPPER, Material.REDSTONE_BLOCK, row[0], row[1], HEART_Z, row[2], row[3], 0.4f);
            parts.add(part);
            HEART.add(part);
            GLOW.add(part);
        }
        // The bright cracks across it.
        for (float[] crack : new float[][] {{-0.28f, 5.45f, 40}, {0.02f, 5.2f, -10}, {0.3f, 5.5f, -45}}) {
            Part part = new Part(Limb.UPPER, Material.PEARLESCENT_FROGLIGHT, crack[0], crack[1], HEART_Z + 0.21f,
                    0.09f, 0.62f, 0.03f, 0, crack[2]);
            parts.add(part);
            HEART.add(part);
            GLOW.add(part);
        }
    }

    /** One drill arm: a jointed strut and then rings stepping down to a point, banded in red. */
    private static void drill(List<Part> parts, int side) {
        Limb arm = side > 0 ? Limb.LEFT_ARM : Limb.RIGHT_ARM;
        Quaternionf slope = new Quaternionf().rotateX((float) Math.toRadians(-12))
                .rotateZ((float) Math.toRadians(side * 28));
        Vector3f along = slope.transform(new Vector3f(0, -1, 0));
        Vector3f shoulder = new Vector3f(side * 2.8f, 6.3f, 0.2f);
        along(parts, arm, Material.DEEPSLATE_TILES, shoulder, along, 0.55f, 0.85f, 1.1f, side, null);
        // distance along the arm, width, length
        float[][] rings = {{1.55f, 2.7f, 0.95f}, {2.5f, 2.35f, 0.85f}, {3.35f, 1.9f, 0.8f}, {4.15f, 1.45f, 0.75f},
                {4.85f, 1.0f, 0.65f}, {5.45f, 0.62f, 0.55f}, {5.95f, 0.3f, 0.45f}};
        for (int i = 0; i < rings.length; i++) {
            float far = rings[i][0];
            float wide = rings[i][1];
            float length = rings[i][2];
            Material block = i >= 5 ? Material.IRON_BLOCK : i % 2 == 0 ? Material.POLISHED_BLACKSTONE
                    : Material.NETHERITE_BLOCK;
            float square = wide * 0.8f;
            along(parts, arm, block, shoulder, along, far, square, length * 0.82f, side, new Drill(0, 0));
            along(parts, arm, block, shoulder, along, far, square * 0.98f, length * 0.8f, side, new Drill(45, 0));
            if (i < 5) {
                Part band = along(parts, arm, Material.REDSTONE_BLOCK, shoulder, along, far + length * 0.45f,
                        square * 0.86f, 0.14f, side, new Drill(22, 0));
                GLOW.add(band);
                // Slashes of light round the ring, which show it spinning.
                for (int slash = 0; slash < 3; slash++) {
                    Part light = along(parts, arm, Material.REDSTONE_BLOCK, shoulder, along, far, 0.12f,
                            length * 0.6f, side, new Drill(slash * 120 + i * 37, square * 0.56f));
                    GLOW.add(light);
                }
            }
        }
    }

    private static Part along(List<Part> parts, Limb limb, Material block, Vector3f from, Vector3f way, float far,
                              float wide, float length, int side, Drill drill) {
        Part part = new Part(limb, block, from.x + way.x * far, from.y + way.y * far, from.z + way.z * far, wide,
                length, wide, -12, side * 28);
        parts.add(part);
        if (drill != null) {
            DRILLS.put(part, drill);
        }
        return part;
    }

    private static void add(List<Part> parts, Limb limb, Material block, float x, float y, float z, float wide,
                            float tall, float deep, float tiltZ) {
        parts.add(new Part(limb, block, x, y, z, wide, tall, deep, 0, tiltZ));
    }

    /** A glowing red panel. */
    private static void light(List<Part> parts, Limb limb, float x, float y, float z, float wide, float tall,
                              float tiltZ) {
        Part part = new Part(limb, Material.REDSTONE_BLOCK, x, y, z, wide, tall, 0.08f, 0, tiltZ);
        parts.add(part);
        GLOW.add(part);
    }

    @Override
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
        Drill drill = DRILLS.get(part);
        if (drill == null) {
            return;
        }
        // Turns the block about the drill's own length, wherever the arm has taken it.
        Vector3f half = new Vector3f(part.wide() / 2, part.tall() / 2, part.deep() / 2);
        Vector3f middle = turn.transform(new Vector3f(half)).add(corner);
        turn.rotateY((float) Math.toRadians(drill.turn() + ((Engine) body).spin));
        middle.add(turn.transform(new Vector3f(drill.out(), 0, 0)));
        corner.set(middle).sub(turn.transform(half));
    }

    /** The heart beats. */
    @Override
    void resize(Body body, Part part, Vector3f corner, Quaternionf turn, Vector3f size) {
        if (!HEART.contains(part)) {
            return;
        }
        float beat = ((Engine) body).throb;
        Vector3f middle = turn.transform(new Vector3f(size).mul(0.5f)).add(corner);
        size.mul(1 + beat);
        // Also a little forwards, so it swells out of its frame.
        middle.add(0, (part.y() - HEART_Y) * beat, beat);
        corner.set(middle).sub(turn.transform(new Vector3f(size).mul(0.5f)));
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
        return 3.1f;
    }

    @Override
    float shoulderHeight() {
        return 6.3f;
    }

    @Override
    float armX() {
        return 2.8f;
    }

    @Override
    Body newBody(Mob mob) {
        Engine engine = new Engine(mob);
        int now = Bukkit.getCurrentTick();
        engine.nextBeam = now + 60;
        engine.nextPulse = now + 100;
        engine.nextCharge = now + 110;
        engines.add(engine);
        return engine;
    }

    @Override
    boolean choose(Body body, Player target) {
        Engine engine = (Engine) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(engine.mob.getLocation());
        boolean sees = engine.mob.hasLineOfSight(target);
        if (now < engine.rest) {
            return false;
        }
        if (distance <= DOME + 2 && now >= engine.nextPulse) {
            engine.attack = Attack.PULSE;
        } else if (distance > 7 && distance <= 22 && sees && now >= engine.nextCharge) {
            engine.attack = Attack.CHARGE;
        } else if (distance <= BEAM_RANGE - 4 && sees && now >= engine.nextBeam) {
            engine.attack = Attack.BEAM;
        } else {
            return false;
        }
        engine.struck.clear();
        engine.burnt.clear();
        engine.aim = target.getLocation();
        engine.way = null;
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Engine engine = (Engine) body;
        switch (engine.attack) {
            case BEAM -> beam(engine, tick);
            case PULSE -> pulse(engine, tick);
            case CHARGE -> charge(engine, tick);
        }
    }

    private void done(Engine engine) {
        engine.rest = Bukkit.getCurrentTick() + 30;
        finish(engine);
    }

    /** Spins the drills, beats the heart and smokes. */
    @Override
    void idle(Body body) {
        Engine engine = (Engine) body;
        int now = Bukkit.getCurrentTick();
        boolean busy = engine.ticks >= 0;
        engine.spin = (engine.spin + (busy ? 16 : 4)) % 360;
        // Two quick beats and a rest, faster while attacking.
        int beat = now % (busy ? 12 : 30);
        engine.throb = beat < 3 ? 0.1f : beat >= 5 && beat < 8 ? 0.06f : 0;
        if (now % 2 == 0) {
            for (int i = 0; i < engine.parts.size() && i < PARTS.size(); i++) {
                Part part = PARTS.get(i);
                if (DRILLS.containsKey(part) || HEART.contains(part)) {
                    glide(engine, i, 2);
                }
            }
        }
        World world = engine.mob.getWorld();
        if (now % 3 == 0) {
            Location chimney = local(engine, 0, 10.0, 0);
            world.spawnParticle(Particle.LARGE_SMOKE, chimney, 0, 0, 1, 0, 0.08, null, true);
            mote(chimney.clone().add(Math.sin(now * 0.4) * 0.3, 0.3 + (now % 12) * 0.08, 0), now % 2 == 0 ? RED : BLOOD,
                    3.0f);
        }
    }

    /** A spot this far to the boss's left, up and forwards. */
    private static Location local(Engine engine, double left, double up, double forward) {
        double angle = Math.toRadians(engine.yaw);
        return engine.mob.getLocation().add(Math.cos(angle) * left - Math.sin(angle) * forward, up,
                Math.sin(angle) * left + Math.cos(angle) * forward);
    }

    private void track(Engine engine) {
        if (engine.mob.getTarget() instanceof Player target && target.getWorld() == engine.mob.getWorld()) {
            engine.aim = target.getLocation();
            face(engine, engine.aim);
        }
    }

    /** Charges its heart, then burns a two block wide beam at where the player was. */
    private void beam(Engine engine, int tick) {
        World world = engine.mob.getWorld();
        if (tick == 0) {
            frame(engine, CHARGE_UP, 20);
            world.playSound(engine.mob.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 4, 0.5f);
        }
        if (tick <= 26) {
            track(engine);
            engine.from = local(engine, 0, HEART_Y, HEART_Z + 0.4);
            Vector way = engine.aim.clone().add(0, 0.8, 0).toVector().subtract(engine.from.toVector());
            engine.way = way.normalize();
        }
        Location from = engine.from;
        RayTraceResult wall = world.rayTraceBlocks(from, engine.way, BEAM_RANGE, FluidCollisionMode.NEVER, true);
        double length = wall == null ? BEAM_RANGE : wall.getHitPosition().distance(from.toVector());
        if (tick < 40) {
            // Sparks drawn into the heart, and the path marked out.
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4 + tick * 0.35;
                double reach = 3.0 * (1 - tick / 40.0) + 0.4;
                double across = Math.toRadians(engine.yaw);
                mote(from.clone().add(Math.cos(across) * Math.cos(angle) * reach, Math.sin(angle) * reach,
                        Math.sin(across) * Math.cos(angle) * reach), i % 2 == 0 ? RED : HOT, 1.8f);
            }
            if (tick % 3 == 0) {
                Vector side = new Vector(-engine.way.getZ(), 0, engine.way.getX()).normalize().multiply(BEAM_HALF);
                Location end = from.clone().add(engine.way.clone().multiply(length));
                Color colour = tick <= 26 ? AMBER : DANGER;
                line(from.clone().add(side), end.clone().add(side), colour, 1.2f);
                line(from.clone().subtract(side), end.clone().subtract(side), colour, 1.2f);
                circle(end.clone().subtract(0, 0.5, 0), 1.3, colour, 1.3f);
            }
        }
        if (tick == 36) {
            frame(engine, FIRE, 4);
        }
        if (tick == 40) {
            engine.beam.add(bar(from, engine.way, Material.RED_STAINED_GLASS, 2.0f, (float) length));
            engine.beam.add(bar(from, engine.way, Material.SHROOMLIGHT, 0.8f, (float) length));
            world.playSound(from, Sound.ENTITY_WARDEN_SONIC_BOOM, 4, 0.7f);
        }
        if (tick >= 40 && tick < 66) {
            Location end = from.clone().add(engine.way.clone().multiply(length));
            for (double far = tick % 3 * 0.4; far < length; far += 1.2) {
                double angle = far * 1.3 - tick * 0.9;
                Vector side = new Vector(-engine.way.getZ(), 0, engine.way.getX()).normalize();
                Vector up = side.clone().crossProduct(engine.way).normalize();
                mote(from.clone().add(engine.way.clone().multiply(far)).add(side.multiply(Math.cos(angle) * 1.15))
                        .add(up.multiply(Math.sin(angle) * 1.15)), far % 2 < 1 ? RED : HOT, 1.6f);
            }
            world.spawnParticle(Particle.LAVA, end, 4, 0.5, 0.2, 0.5);
            world.spawnParticle(Particle.FLAME, end, 10, 0.4, 0.2, 0.4, 0.12, null, true);
            if (tick % 5 == 0) {
                world.playSound(end, Sound.ENTITY_BLAZE_SHOOT, 2, 0.5f);
                circle(end.clone().subtract(0, 0.3, 0), 1.5, RED, 1.8f);
            }
            for (Player player : world.getPlayers()) {
                Vector to = player.getLocation().add(0, 0.9, 0).toVector().subtract(from.toVector());
                double along = to.dot(engine.way);
                if (!canHit(player) || along < 0 || along > length + 0.5
                        || to.clone().subtract(engine.way.clone().multiply(along)).length() > BEAM_HALF + 0.35) {
                    continue;
                }
                // Full damage on first touch, then less for staying in it.
                Integer last = engine.burnt.get(player.getUniqueId());
                if (last == null || tick - last >= 10) {
                    engine.burnt.put(player.getUniqueId(), tick);
                    hit(engine.mob, player, damage(engine.mob, DAMAGE) * (last == null ? 1 : 0.35));
                    player.setFireTicks(40);
                }
            }
        }
        if (tick == 66) {
            clear(engine);
        }
        if (tick >= 78) {
            engine.nextBeam = Bukkit.getCurrentTick() + 160;
            done(engine);
        }
    }

    /** A square bar running from a spot one way, which grows out in a few ticks. */
    private static BlockDisplay bar(Location from, Vector way, Material block, float thick, float length) {
        Quaternionf point = new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                new Vector3f((float) way.getX(), (float) way.getY(), (float) way.getZ()));
        Vector3f corner = point.transform(new Vector3f(-thick / 2, -thick / 2, 0));
        // A display turns with the spot it is spawned at, on top of the turn given here, so that must be level.
        Location level = from.clone();
        level.setYaw(0);
        level.setPitch(0);
        BlockDisplay display = from.getWorld().spawn(level, BlockDisplay.class, made -> {
            made.setPersistent(false);
            made.setBlock(block.createBlockData());
            made.setBrightness(new Display.Brightness(15, 15));
            made.setViewRange(2);
            made.setTransformation(new Transformation(corner, point, new Vector3f(thick, thick, 0.1f),
                    new Quaternionf()));
        });
        // A tick later, so the client sees where it starts before it glides.
        Bukkit.getScheduler().runTaskLater(SummonersPlugin.getPlugin(SummonersPlugin.class), () -> {
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(3);
            display.setTransformation(new Transformation(corner, point, new Vector3f(thick, thick, length),
                    new Quaternionf()));
        }, 1);
        return display;
    }

    /** The redstone pulse: a dome that swells out from the machine. */
    private void pulse(Engine engine, int tick) {
        World world = engine.mob.getWorld();
        if (tick == 0) {
            engine.from = engine.mob.getLocation();
            frame(engine, GATHER, 20);
            world.playSound(engine.from, Sound.ENTITY_WARDEN_SONIC_CHARGE, 4, 0.8f);
        }
        Location middle = engine.from;
        if (tick < 34 && tick % 3 == 0) {
            circle(middle, DOME, tick < 22 ? AMBER : DANGER, 1.6f);
            circle(middle, DOME * (tick + 1) / 34, BLOOD, 1.3f);
        }
        if (tick == 32) {
            frame(engine, BURST, 3);
        }
        if (tick == 34) {
            world.spawnParticle(Particle.EXPLOSION, middle.clone().add(0, 1, 0), 8, 2, 0.5, 2, 0, null, true);
            world.playSound(middle, Sound.ENTITY_GENERIC_EXPLODE, 4, 0.5f);
            world.playSound(middle, Sound.BLOCK_BEACON_DEACTIVATE, 4, 0.5f);
        }
        // Half a block a tick.
        double radius = 1 + (tick - 34) * 0.5;
        if (tick >= 34 && radius <= DOME) {
            if (tick % 2 == 0) {
                dome(middle, radius, tick);
            }
            for (Player player : world.getPlayers()) {
                Vector to = player.getLocation().add(0, 0.9, 0).toVector().subtract(middle.toVector());
                double far = to.length();
                if (canHit(player) && far <= radius + 0.4 && far > radius - 2.2 && to.getY() > -2
                        && engine.struck.add(player.getUniqueId())) {
                    hit(engine.mob, player, damage(engine.mob, DAMAGE));
                    Vector away = to.setY(0);
                    player.setVelocity((away.lengthSquared() > 0.01 ? away.normalize().multiply(1.1) : new Vector())
                            .setY(0.6));
                }
            }
        }
        if (tick >= 68) {
            engine.nextPulse = Bukkit.getCurrentTick() + 220;
            done(engine);
        }
    }

    /** A shell of red dots, with a bright ring where it meets the ground. */
    private static void dome(Location middle, double radius, int tick) {
        int dots = (int) Math.min(320, 30 + radius * radius * 4);
        for (int i = 0; i < dots; i++) {
            double y = (i + 0.5) / dots;
            double round = Math.sqrt(1 - y * y);
            double angle = i * Math.PI * (3 - Math.sqrt(5)) + tick * 0.05;
            mote(middle.clone().add(Math.cos(angle) * round * radius, y * radius, Math.sin(angle) * round * radius),
                    i % 4 == 0 ? HOT : i % 2 == 0 ? RED : BLOOD, 2.2f);
        }
        circle(middle, radius, RED, 2.5f);
    }

    /** Levels its drills and drives down a marked lane. */
    private void charge(Engine engine, int tick) {
        Mob mob = engine.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            frame(engine, LEVEL, 20);
            world.playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 3, 0.5f);
        }
        if (tick <= 20) {
            track(engine);
            engine.from = mob.getLocation();
            Vector way = engine.aim.toVector().subtract(engine.from.toVector()).setY(0);
            engine.way = way.lengthSquared() > 0.01 ? way.normalize() : new Vector(0, 0, 1);
        }
        if (tick < 36) {
            if (tick % 3 == 0) {
                Vector side = new Vector(-engine.way.getZ(), 0, engine.way.getX()).multiply(3.5);
                Location start = engine.from.clone().add(0, 0.15, 0);
                Location end = start.clone().add(engine.way.clone().multiply(20));
                Color colour = tick <= 20 ? AMBER : DANGER;
                line(start.clone().add(side), end.clone().add(side), colour, 1.5f);
                line(start.clone().subtract(side), end.clone().subtract(side), colour, 1.5f);
                world.playSound(mob.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 3, 0.5f);
            }
            return;
        }
        if (tick == 36) {
            frame(engine, DRIVE, 4);
            world.playSound(mob.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 3, 1.3f);
        }
        if (tick < 58) {
            mob.setVelocity(engine.way.clone().multiply(0.95).setY(Math.min(0.3, mob.getVelocity().getY())));
            for (double side : new double[] {-3, 3}) {
                Location tip = local(engine, side, 2.0, 4.5);
                world.spawnParticle(Particle.CRIT, tip, 14, 0.4, 0.4, 0.4, 0.4);
                mote(tip, RED, 2.5f);
            }
            burst(mob.getLocation().add(0, 0.3, 0), Material.BLACKSTONE, 30, 1.8);
            for (Player player : world.getPlayers()) {
                Vector to = player.getLocation().toVector().subtract(mob.getLocation().toVector());
                double along = to.getX() * engine.way.getX() + to.getZ() * engine.way.getZ();
                double side = Math.abs(to.getX() * -engine.way.getZ() + to.getZ() * engine.way.getX());
                if (canHit(player) && along > -1.5 && along < 6 && side <= 3.6 && to.getY() > -2 && to.getY() < 6
                        && engine.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE) * 0.85);
                    player.setVelocity(engine.way.clone().multiply(1.3).setY(0.7));
                }
            }
        }
        if (tick == 58) {
            mob.setVelocity(new Vector());
        }
        if (tick >= 70) {
            engine.nextCharge = Bukkit.getCurrentTick() + 200;
            done(engine);
        }
    }

    @Override
    public void run() {
        super.run();
        // Take away a beam left behind by a boss that has gone.
        engines.removeIf(engine -> {
            if (engine.mob.isValid() && !engine.mob.isDead()) {
                return false;
            }
            clear(engine);
            return true;
        });
    }

    @Override
    void cleanUp() {
        engines.forEach(RedcoreEngine::clear);
        engines.clear();
    }

    private static void clear(Engine engine) {
        engine.beam.forEach(BlockDisplay::remove);
        engine.beam.clear();
    }
}
