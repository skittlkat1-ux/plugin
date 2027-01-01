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
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The last boss: a colossus of stone with a teal heart, boulders drifting round it. Its core fires a beam that
 * bursts into a sphere, and it leaps, hurls boulders and raises spikes from the floor.
 */
final class MountainHeart extends BlockBoss {

    static final String NAME = "heart";

    private static final double DAMAGE = 46;
    private static final double SPHERE = 10;
    private static final double WAVE = 13;
    private static final double BOULDER = 3;
    private static final double SPIKE = 2;
    private static final int ROCKS = 3;
    private static final int FLIGHT = 20;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color TEAL = Color.fromRGB(0x2FE0D0);
    private static final Color DEEP = Color.fromRGB(0x0E7C82);
    private static final Color PALE = Color.fromRGB(0xD6FFFA);
    private static final Color STONE = Color.fromRGB(0x8A929A);

    private static final Set<Part> GLOW = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<Part> CORE = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Boulders drifting round it, and where round the circle each one starts. */
    private static final Map<Part, Float> ORBIT = new IdentityHashMap<>();
    private static final List<Part> PARTS = build();

    private static final Pose OPEN = new Pose(-14, 0, -30, 70, -30, -70);
    private static final Pose BLAST = new Pose(10, 0, -10, 55, -10, -55);
    private static final Pose SQUAT = new Pose(20, 0, 20, 25, 20, -25);
    private static final Pose SOAR = new Pose(-12, 0, -160, 15, -160, -15);
    private static final Pose SLAM = new Pose(32, 0, -45, 10, -45, -10);
    private static final Pose CARRY = new Pose(-10, -30, 10, 10, -165, -8);
    private static final Pose HURL = new Pose(22, 30, 20, 15, -45, 20);
    private static final Pose GATHER = new Pose(-10, 0, -130, 30, -130, -30);
    private static final Pose DRIVE = new Pose(34, 0, -20, 20, -20, -20);

    private enum Attack { BEAM, LEAP, ROCKS, SPIKES }

    private static final class Boulder {
        BlockDisplay display;
        Location from;
        Location to;
        int age;
    }

    private static final class Colossus extends Body {
        Attack attack;
        int nextBeam;
        int nextLeap;
        int nextRocks;
        int nextSpikes;
        int rest;
        float orbit;
        int landed;
        int thrown;
        Location aim;
        Location from;
        BlockDisplay held;
        final List<BlockDisplay> beam = new ArrayList<>();
        final List<Boulder> boulders = new ArrayList<>();
        final List<Location> marks = new ArrayList<>();
        final List<BlockDisplay> spikes = new ArrayList<>();
        int crumble;
        final Set<UUID> struck = new HashSet<>();

        Colossus(Mob mob) {
            super(mob);
        }
    }

    private final Set<Colossus> colossi = new HashSet<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        Random random = new Random(11);
        Material stone = Material.STONE;
        Material rock = Material.ANDESITE;
        Material dark = Material.DEEPSLATE;
        Material rough = Material.COBBLESTONE;
        Material tuff = Material.TUFF;
        Material snow = Material.SNOW_BLOCK;
        // Legs that widen into crags at the feet.
        for (int side : new int[] {1, -1}) {
            Limb leg = side > 0 ? Limb.LEFT_LEG : Limb.RIGHT_LEG;
            boulder(parts, random, leg, dark, side * 1.2f, 3.5f, 0, 1.4f, 1.9f, 1.5f);
            boulder(parts, random, leg, stone, side * 1.6f, 2.2f, 0.25f, 1.6f, 1.2f, 1.6f);
            boulder(parts, random, leg, rock, side * 1.8f, 1.0f, 0.1f, 2.0f, 1.8f, 2.1f);
            add(parts, leg, rough, side * 1.85f, 0.35f, 0.45f, 2.3f, 0.7f, 2.5f, 0, 0);
            crack(parts, leg, side * 1.6f, 2.3f, 1.12f, 0.12f, 1.0f, side * 25);
            crack(parts, leg, side * 1.75f, 1.0f, 1.2f, 0.12f, 1.2f, side * -18);
        }
        boulder(parts, random, Limb.BODY, dark, 0, 4.45f, 0, 2.4f, 1.3f, 1.8f);
        // A waist rising into a mountain of a chest.
        boulder(parts, random, Limb.UPPER, tuff, 0, 5.4f, 0, 2.3f, 1.2f, 1.7f);
        for (int side : new int[] {1, -1}) {
            boulder(parts, random, Limb.UPPER, stone, side * 1.35f, 7.0f, 0.1f, 2.2f, 2.2f, 2.3f);
            boulder(parts, random, Limb.UPPER, rock, side * 2.2f, 8.2f, -0.2f, 1.9f, 1.3f, 2.0f);
            add(parts, Limb.UPPER, snow, side * 2.25f, 8.9f, -0.25f, 1.5f, 0.22f, 1.6f, 0, side * -12);
            peak(parts, side * 2.5f, 9.4f, -0.3f, 0.7f, 1.5f, side * -28, snow);
            peak(parts, side * 1.6f, 9.4f, -0.7f, 0.55f, 1.2f, side * -10, snow);
            crack(parts, Limb.UPPER, side * 1.15f, 7.3f, 1.4f, 0.14f, 1.4f, side * -55);
            crack(parts, Limb.UPPER, side * 1.0f, 6.3f, 1.35f, 0.12f, 1.2f, side * 40);
            crack(parts, Limb.UPPER, side * 0.5f, 5.4f, 0.93f, 0.12f, 1.0f, side * -20);
        }
        boulder(parts, random, Limb.UPPER, dark, 0, 7.3f, -0.9f, 3.0f, 2.6f, 1.4f);
        // The heart: a great teal crystal set in a ring of broken stone.
        for (float[] piece : new float[][] {{1.25f, 1.25f, 1.3f, 0}, {0.75f, 2.0f, 1.34f, 0}, {1.9f, 0.6f, 1.28f, 0}}) {
            Part part = add(parts, Limb.UPPER, Material.DIAMOND_BLOCK, 0, 7.0f, piece[2], piece[0], piece[1], 0.3f, 0,
                    piece[3]);
            CORE.add(part);
            GLOW.add(part);
        }
        Part middle = add(parts, Limb.UPPER, Material.SEA_LANTERN, 0, 7.0f, 1.52f, 0.75f, 0.75f, 0.14f, 0, 45);
        CORE.add(middle);
        GLOW.add(middle);
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4 + Math.PI / 8;
            add(parts, Limb.UPPER, i % 2 == 0 ? rock : dark, (float) Math.cos(angle) * 1.35f,
                    7.0f + (float) Math.sin(angle) * 1.25f, 1.28f, 0.8f, 0.55f, 0.55f, 0,
                    (float) Math.toDegrees(angle) + 90);
        }
        // A head that is a peak of its own, with burning teal eyes.
        boulder(parts, random, Limb.UPPER, stone, 0, 9.1f, 0.65f, 1.7f, 1.4f, 1.5f);
        add(parts, Limb.UPPER, Material.BLACK_CONCRETE, 0, 9.1f, 1.46f, 1.1f, 0.75f, 0.1f, 0, 0);
        add(parts, Limb.UPPER, rock, 0, 9.5f, 1.55f, 1.35f, 0.25f, 0.3f, 10, 0);
        add(parts, Limb.UPPER, rock, 0, 8.6f, 1.5f, 0.7f, 0.5f, 0.35f, 0, 45);
        for (int side : new int[] {1, -1}) {
            lit(parts, Limb.UPPER, Material.SEA_LANTERN, side * 0.3f, 9.2f, 1.54f, 0.42f, 0.14f, 0.06f, 0,
                    side * 24);
            lit(parts, Limb.UPPER, Material.DIAMOND_BLOCK, side * 0.1f, 8.88f, 1.57f, 0.34f, 0.1f, 0.05f, 0,
                    side * 52);
            peak(parts, side * 0.55f, 10.15f, 0.55f, 0.5f, 1.4f, side * -18, snow);
            peak(parts, side * 0.95f, 9.8f, 0.4f, 0.4f, 1.0f, side * -38, snow);
        }
        peak(parts, 0, 10.5f, 0.75f, 0.65f, 2.1f, 0, snow);
        // Arms like rockfalls, with boulders for fists.
        for (int side : new int[] {1, -1}) {
            Limb arm = side > 0 ? Limb.LEFT_ARM : Limb.RIGHT_ARM;
            boulder(parts, random, arm, stone, side * 3.4f, 7.5f, 0, 1.8f, 1.8f, 1.9f);
            boulder(parts, random, arm, dark, side * 3.9f, 6.0f, 0.15f, 1.3f, 1.7f, 1.4f);
            crack(parts, arm, side * 4.05f, 5.1f, 0.6f, 1.0f, 0.18f, side * 12);
            boulder(parts, random, arm, rock, side * 4.25f, 4.3f, 0.35f, 1.7f, 1.6f, 1.8f);
            boulder(parts, random, arm, rough, side * 4.5f, 2.5f, 0.6f, 2.6f, 2.3f, 2.6f);
            crack(parts, arm, side * 4.5f, 2.6f, 1.93f, 0.14f, 1.5f, side * 35);
            for (int finger = -1; finger <= 1; finger++) {
                add(parts, arm, tuff, side * 4.5f + finger * 0.8f, 1.35f, 1.4f, 0.7f, 1.0f, 0.75f, -15, 0);
            }
        }
        // Boulders drifting round it.
        for (int i = 0; i < 9; i++) {
            float size = 0.45f + random.nextFloat() * 0.5f;
            Part shard = add(parts, Limb.BODY, i % 3 == 0 ? rough : i % 3 == 1 ? stone : tuff, 0,
                    3.5f + (i * 4 % 9) * 0.8f, 5.6f + (i % 3) * 0.5f, size, size * 1.1f, size,
                    random.nextFloat() * 60 - 30, random.nextFloat() * 60 - 30);
            ORBIT.put(shard, i * 40f);
        }
        // Not copied, so that each block keeps its own place in the sets above.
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

    /** Two boxes set askew in each other, for a rough rock. */
    private static void boulder(List<Part> parts, Random random, Limb limb, Material block, float x, float y,
                                float z, float wide, float tall, float deep) {
        add(parts, limb, block, x, y, z, wide, tall * 0.78f, deep * 0.8f, random.nextFloat() * 12 - 6,
                random.nextFloat() * 12 - 6);
        add(parts, limb, block, x, y, z, wide * 0.76f, tall, deep, random.nextFloat() * 18 - 9,
                random.nextFloat() * 18 - 9);
    }

    /** A teal crack. */
    private static void crack(List<Part> parts, Limb limb, float x, float y, float z, float wide, float tall,
                              float tiltZ) {
        lit(parts, limb, Material.DIAMOND_BLOCK, x, y, z, wide, tall, 0.08f, 0, tiltZ);
    }

    /** A sharp peak of rock with snow on its point. */
    private static void peak(List<Part> parts, float x, float y, float z, float thick, float tall, float lean,
                             Material snow) {
        add(parts, Limb.UPPER, Material.ANDESITE, x, y - tall * 0.18f, z, thick, tall * 0.65f, thick, 0, lean);
        double angle = Math.toRadians(lean);
        add(parts, Limb.UPPER, Material.STONE, x - (float) Math.sin(angle) * tall * 0.25f,
                y + (float) Math.cos(angle) * tall * 0.25f, z, thick * 0.6f, tall * 0.4f, thick * 0.6f, 0, lean);
        add(parts, Limb.UPPER, snow, x - (float) Math.sin(angle) * tall * 0.5f,
                y + (float) Math.cos(angle) * tall * 0.5f, z, thick * 0.3f, tall * 0.25f, thick * 0.3f, 0, lean);
    }

    @Override
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
        Float place = ORBIT.get(part);
        if (place != null) {
            Quaternionf round = new Quaternionf()
                    .rotateY((float) Math.toRadians(place + ((Colossus) body).orbit));
            round.transform(corner);
            turn.premul(round);
        }
    }

    /** The heart beats. */
    @Override
    void resize(Body body, Part part, Vector3f corner, Quaternionf turn, Vector3f size) {
        if (!CORE.contains(part)) {
            return;
        }
        float swell = (float) Math.max(0, Math.sin(Bukkit.getCurrentTick() * 0.25)) * 0.12f;
        Vector3f grow = new Vector3f(size).mul(swell);
        corner.sub(turn.transform(new Vector3f(grow).mul(0.5f)));
        size.add(grow);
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
        return 4.2f;
    }

    @Override
    float shoulderHeight() {
        return 7.8f;
    }

    @Override
    float armX() {
        return 2.8f;
    }

    @Override
    Body newBody(Mob mob) {
        Colossus colossus = new Colossus(mob);
        int now = Bukkit.getCurrentTick();
        colossus.nextRocks = now + 40;
        colossus.nextBeam = now + 110;
        colossus.nextSpikes = now + 180;
        colossus.nextLeap = now + 250;
        colossi.add(colossus);
        return colossus;
    }

    @Override
    boolean choose(Body body, Player target) {
        Colossus colossus = (Colossus) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(colossus.mob.getLocation());
        boolean sees = colossus.mob.hasLineOfSight(target);
        if (now < colossus.rest) {
            return false;
        }
        if (distance <= 22 && now >= colossus.nextLeap) {
            colossus.attack = Attack.LEAP;
        } else if (distance <= 40 && sees && now >= colossus.nextBeam) {
            colossus.attack = Attack.BEAM;
        } else if (distance <= 30 && now >= colossus.nextSpikes) {
            colossus.attack = Attack.SPIKES;
        } else if (distance > 6 && distance <= 40 && sees && now >= colossus.nextRocks) {
            colossus.attack = Attack.ROCKS;
        } else {
            return false;
        }
        colossus.struck.clear();
        colossus.aim = target.getLocation();
        colossus.landed = 0;
        colossus.thrown = 0;
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Colossus colossus = (Colossus) body;
        switch (colossus.attack) {
            case BEAM -> beam(colossus, tick);
            case LEAP -> leap(colossus, tick);
            case ROCKS -> hurlRocks(colossus, tick);
            case SPIKES -> spikes(colossus, tick);
        }
    }

    private void done(Colossus colossus) {
        clearHeld(colossus);
        colossus.rest = Bukkit.getCurrentTick() + 30;
        finish(colossus);
    }

    /** Circles its boulders, beats its heart, flies what it has thrown and lets spikes crumble. */
    @Override
    void idle(Body body) {
        Colossus colossus = (Colossus) body;
        int now = Bukkit.getCurrentTick();
        World world = colossus.mob.getWorld();
        colossus.orbit = (colossus.orbit + 2.5f) % 360;
        if (now % 3 == 0) {
            for (int i = 0; i < colossus.parts.size() && i < PARTS.size(); i++) {
                Part part = PARTS.get(i);
                if (ORBIT.containsKey(part) || CORE.contains(part) && colossus.ticks < 0) {
                    glide(colossus, i, 3);
                }
            }
            ThreadLocalRandom random = ThreadLocalRandom.current();
            mote(local(colossus, random.nextDouble(-1.5, 1.5), random.nextDouble(6, 8), 2.0), TEAL, 1.4f);
            world.spawnParticle(Particle.CLOUD, colossus.mob.getLocation().add(0, 0.4, 0), 6, 2.5, 0.1, 2.5, 0.01);
        }
        for (Iterator<Boulder> it = colossus.boulders.iterator(); it.hasNext(); ) {
            Boulder boulder = it.next();
            if (fly(colossus, boulder)) {
                boulder.display.remove();
                it.remove();
            }
        }
        if (!colossus.spikes.isEmpty() && now >= colossus.crumble) {
            clearSpikes(colossus, true);
        }
    }

    /** A spot this far to the boss's left, up and forwards, level so displays there are not turned. */
    private static Location local(Colossus colossus, double left, double up, double forward) {
        double angle = Math.toRadians(colossus.yaw);
        Location at = colossus.mob.getLocation().add(Math.cos(angle) * left - Math.sin(angle) * forward, up,
                Math.sin(angle) * left + Math.cos(angle) * forward);
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private static Location level(Location spot) {
        Location at = spot.clone();
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private void track(Colossus colossus) {
        if (colossus.mob.getTarget() instanceof Player target && target.getWorld() == colossus.mob.getWorld()) {
            colossus.aim = target.getLocation();
            face(colossus, colossus.aim);
        }
    }

    private static BlockDisplay block(Location at, Material material, Quaternionf turn, Vector3f corner,
                                      Vector3f size, boolean lit) {
        return at.getWorld().spawn(at, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(material.createBlockData());
            if (lit) {
                display.setBrightness(new Display.Brightness(15, 15));
            }
            display.setTeleportDuration(1);
            display.setTransformation(new Transformation(corner, turn, size, new Quaternionf()));
        });
    }

    /** The heart gathers, fires down to a marked spot and bursts there in a great sphere. */
    private void beam(Colossus colossus, int tick) {
        Mob mob = colossus.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            frame(colossus, OPEN, 16);
            world.playSound(mob.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 4, 0.5f);
        }
        Location core = local(colossus, 0, 7.0, 2.4);
        if (tick <= 24) {
            track(colossus);
        }
        if (tick < 40) {
            for (int i = 0; i < 12; i++) {
                double angle = i * Math.PI / 6 + tick * 0.3;
                double reach = Math.max(0.6, 4 - tick * 0.09);
                mote(core.clone().add(Math.cos(angle) * reach, Math.sin(angle) * reach, 0),
                        i % 2 == 0 ? TEAL : PALE, 2.2f);
            }
        }
        if (tick % 3 == 0 && tick < 40) {
            Color colour = tick <= 24 ? AMBER : DANGER;
            circle(colossus.aim, SPHERE, colour, 1.6f);
            circle(colossus.aim, 2.0, colour, 1.6f);
            line(core, colossus.aim, colour, 1.2f);
        }
        if (tick == 40) {
            frame(colossus, BLAST, 3);
            Vector way = colossus.aim.toVector().subtract(core.toVector());
            Quaternionf point = new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                    new Vector3f((float) way.getX(), (float) way.getY(), (float) way.getZ()).normalize());
            Location middle = core.clone().add(way.clone().multiply(0.5));
            for (float thick : new float[] {0.8f, 1.7f}) {
                Vector3f size = new Vector3f(thick, thick, (float) way.length());
                colossus.beam.add(block(middle, thick < 1 ? Material.SEA_LANTERN : Material.CYAN_STAINED_GLASS, point,
                        point.transform(new Vector3f(size).mul(-0.5f)), size, true));
            }
            colossus.from = level(colossus.aim);
            world.playSound(core, Sound.ENTITY_WARDEN_SONIC_BOOM, 4, 0.8f);
            world.playSound(colossus.from, Sound.ENTITY_GENERIC_EXPLODE, 4, 0.5f);
            world.spawnParticle(Particle.EXPLOSION_EMITTER, colossus.from, 1, 0, 0, 0, 0, null, true);
        }
        if (tick == 48) {
            clearHeld(colossus);
        }
        // The sphere swells out from where the beam landed.
        int after = tick - 40;
        if (after >= 0 && after <= 18 && after % 2 == 0) {
            double radius = 1 + after / 2.0;
            sphere(colossus.from, radius);
            for (Player player : world.getPlayers()) {
                if (canHit(player)
                        && player.getLocation().add(0, 0.9, 0).distanceSquared(colossus.from) <= radius * radius
                        && colossus.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE));
                    Vector away = player.getLocation().toVector().subtract(colossus.from.toVector()).setY(0);
                    player.setVelocity((away.lengthSquared() > 0.01 ? away.normalize().multiply(1.1)
                            : new Vector()).setY(0.7));
                }
            }
        }
        if (tick >= 70) {
            colossus.nextBeam = Bukkit.getCurrentTick() + 200;
            done(colossus);
        }
    }

    private static void sphere(Location centre, double radius) {
        int points = (int) Math.min(220, 24 + radius * radius * 3);
        // Spread evenly by stepping round the golden angle.
        for (int i = 0; i < points; i++) {
            double y = 1 - 2.0 * (i + 0.5) / points;
            if (y < -0.1) {
                break;
            }
            double ring = Math.sqrt(1 - y * y);
            double angle = i * 2.39996;
            mote(centre.clone().add(Math.cos(angle) * ring * radius, Math.max(0.1, y * radius),
                    Math.sin(angle) * ring * radius), i % 3 == 0 ? PALE : i % 3 == 1 ? TEAL : DEEP, 2.4f);
        }
        circle(centre, radius, TEAL, 2.6f);
    }

    /** Heaves the whole mountain into the air and brings it down. */
    private void leap(Colossus colossus, int tick) {
        Mob mob = colossus.mob;
        World world = mob.getWorld();
        if (colossus.landed == 0) {
            if (tick == 0) {
                frame(colossus, SQUAT, 18);
                world.playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 4, 0.4f);
            }
            if (tick <= 20) {
                track(colossus);
            }
            if (tick % 3 == 0) {
                Color colour = tick <= 20 ? AMBER : DANGER;
                circle(colossus.aim, WAVE, colour, 1.4f);
                circle(colossus.aim, 4.5, colour, 1.7f);
            }
            if (tick == 26) {
                frame(colossus, SOAR, 9);
                Vector way = colossus.aim.toVector().subtract(mob.getLocation().toVector()).setY(0);
                double speed = Math.min(1.7, way.length() / 10);
                Vector jump = way.lengthSquared() > 0.01 ? way.normalize().multiply(speed) : new Vector();
                mob.setVelocity(jump.setY(1.0));
                world.playSound(mob.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 3, 0.8f);
            }
            if (tick > 32 && mob.isOnGround() || tick >= 80) {
                colossus.landed = tick;
                colossus.from = level(mob.getLocation());
                mob.setVelocity(new Vector());
                frame(colossus, SLAM, 2);
                Location at = colossus.from.clone().add(0, 0.5, 0);
                world.spawnParticle(Particle.EXPLOSION, at, 16, 3.5, 0.3, 3.5, 0, null, true);
                burst(at, Material.STONE, 200, 3);
                world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 4, 0.4f);
                world.playSound(at, Sound.BLOCK_ANVIL_LAND, 3, 0.4f);
            }
            return;
        }
        int after = tick - colossus.landed;
        if (after % 2 == 0 && after / 2 <= WAVE - 3) {
            double radius = after / 2 + 3;
            circle(colossus.from, radius, TEAL, 2.6f);
            circle(colossus.from.clone().add(0, 0.45, 0), radius, STONE, 2.4f);
            for (int degrees = 0; degrees < 360; degrees += 20) {
                double angle = Math.toRadians(degrees);
                burst(colossus.from.clone().add(Math.cos(angle) * radius, 0.2, Math.sin(angle) * radius),
                        Material.STONE, 3, 0.15);
            }
            for (Player player : world.getPlayers()) {
                Location at = player.getLocation();
                double far = Math.hypot(at.getX() - colossus.from.getX(), at.getZ() - colossus.from.getZ());
                double up = at.getY() - colossus.from.getY();
                if (canHit(player) && far <= radius + 0.3 && far > radius - 1.3 && up > -1.5 && up < 0.8
                        && colossus.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE));
                    Vector away = at.toVector().subtract(colossus.from.toVector()).setY(0);
                    player.setVelocity((away.lengthSquared() > 0.01 ? away.normalize().multiply(0.9)
                            : new Vector()).setY(0.75));
                }
            }
        }
        if (after >= 34) {
            colossus.nextLeap = Bukkit.getCurrentTick() + 240;
            done(colossus);
        }
    }

    /** Tears up three boulders and throws them one after another. */
    private void hurlRocks(Colossus colossus, int tick) {
        World world = colossus.mob.getWorld();
        int beat = tick % 24;
        if (tick / 24 < ROCKS) {
            Location over = local(colossus, -3.4, 12.5, -0.5);
            if (beat == 0) {
                frame(colossus, CARRY, 10);
                world.playSound(colossus.mob.getLocation(), Sound.BLOCK_STONE_BREAK, 4, 0.5f);
            }
            if (beat == 4) {
                Quaternionf turn = new Quaternionf().rotateX(0.6f).rotateZ(0.5f);
                colossus.held = block(over, Material.COBBLESTONE, turn, turn.transform(new Vector3f(-1.2f)),
                        new Vector3f(2.4f), false);
            }
            if (beat > 4 && beat < 16 && colossus.held != null) {
                colossus.held.teleport(over);
                mote(over, TEAL, 3.0f);
            }
            if (beat <= 14) {
                track(colossus);
            }
            if (beat == 16 && colossus.held != null) {
                frame(colossus, HURL, 3);
                Boulder boulder = new Boulder();
                boulder.display = colossus.held;
                colossus.held = null;
                boulder.from = over;
                boulder.to = level(colossus.aim);
                colossus.boulders.add(boulder);
                world.playSound(over, Sound.ENTITY_IRON_GOLEM_ATTACK, 4, 0.4f);
            }
        }
        if (tick >= ROCKS * 24 + FLIGHT) {
            colossus.nextRocks = Bukkit.getCurrentTick() + 100;
            done(colossus);
        }
    }

    private boolean fly(Colossus colossus, Boulder boulder) {
        double along = Math.min(1, (double) ++boulder.age / FLIGHT);
        Location at = boulder.from.clone().add(boulder.to.toVector().subtract(boulder.from.toVector())
                .multiply(along));
        at.add(0, Math.sin(Math.PI * along) * 3, 0);
        at.setYaw(boulder.age * 22 % 360);
        boulder.display.teleport(at);
        World world = at.getWorld();
        burst(at, Material.COBBLESTONE, 5, 0.6);
        if (boulder.age % 3 == 1) {
            circle(boulder.to, BOULDER, along < 0.6 ? AMBER : DANGER, 1.5f);
        }
        if (along < 1) {
            return false;
        }
        burst(at.clone().add(0, 0.5, 0), Material.STONE, 90, 1.4);
        world.spawnParticle(Particle.EXPLOSION, at, 5, 1.2, 0.3, 1.2);
        circle(boulder.to, BOULDER, STONE, 3.0f);
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 3, 0.7f);
        for (Player player : world.getPlayers()) {
            if (canHit(player) && player.getLocation().distanceSquared(boulder.to) <= BOULDER * BOULDER) {
                player.setNoDamageTicks(0);
                hit(colossus.mob, player, damage(colossus.mob, DAMAGE) * 0.8);
                player.setVelocity(new Vector(0, 0.6, 0));
            }
        }
        return true;
    }

    /** Drives its fists down, and three rounds of spikes burst up under the players. */
    private void spikes(Colossus colossus, int tick) {
        Mob mob = colossus.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            frame(colossus, GATHER, 14);
            world.playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 4, 0.6f);
        }
        if (tick == 14) {
            frame(colossus, DRIVE, 3);
            burst(mob.getLocation().add(0, 0.5, 0), Material.STONE, 120, 2.5);
            world.playSound(mob.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 3, 0.6f);
        }
        int round = (tick - 16) / 22;
        int beat = (tick - 16) % 22;
        if (tick >= 16 && round < 3) {
            if (beat == 0) {
                mark(colossus);
            }
            if (beat < 16 && beat % 3 == 0) {
                for (Location mark : colossus.marks) {
                    circle(mark, SPIKE, beat < 9 ? AMBER : DANGER, 1.4f);
                    burst(mark.clone().add(0, 0.2, 0), Material.STONE, 4, 0.6);
                }
            }
            if (beat == 16) {
                erupt(colossus);
            }
        }
        if (tick >= 16 + 3 * 22 + 10) {
            colossus.nextSpikes = Bukkit.getCurrentTick() + 180;
            done(colossus);
        }
    }

    /** Marks the spot under every player near by, and a few more round about. */
    private void mark(Colossus colossus) {
        Mob mob = colossus.mob;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        colossus.marks.clear();
        for (Player player : mob.getWorld().getPlayers()) {
            if (canHit(player) && player.getLocation().distanceSquared(mob.getLocation()) <= 30 * 30) {
                colossus.marks.add(level(player.getLocation()));
            }
        }
        for (int i = 0; i < 5; i++) {
            colossus.marks.add(level(colossus.aim).add(random.nextDouble(-8, 8), 0, random.nextDouble(-8, 8)));
        }
        mob.getWorld().playSound(colossus.aim, Sound.BLOCK_STONE_BREAK, 3, 0.6f);
    }

    private void erupt(Colossus colossus) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        World world = colossus.mob.getWorld();
        clearSpikes(colossus, false);
        colossus.crumble = Bukkit.getCurrentTick() + 16;
        colossus.struck.clear();
        for (Location mark : colossus.marks) {
            // A tall spike with two leaning against it.
            for (int i = 0; i < 3; i++) {
                float tall = i == 0 ? 4.2f : 2.4f;
                float thick = i == 0 ? 0.9f : 0.6f;
                Quaternionf lean = new Quaternionf().rotateY((float) (i * 2.6 + random.nextDouble()))
                        .rotateZ(i == 0 ? 0 : 0.4f).rotateY(0.785f);
                for (int level = 0; level < 2; level++) {
                    float wide = thick * (level == 0 ? 1 : 0.55f);
                    float high = tall * (level == 0 ? 0.65f : 0.45f);
                    Vector3f corner = lean.transform(new Vector3f(-wide / 2, level * tall * 0.6f - 0.2f, -wide / 2));
                    colossus.spikes.add(block(mark, level == 0 ? Material.ANDESITE : Material.STONE, lean, corner,
                            new Vector3f(wide, high, wide), false));
                }
            }
            burst(mark.clone().add(0, 0.5, 0), Material.STONE, 25, 0.8);
            mote(mark.clone().add(0, 4.4, 0), TEAL, 2.5f);
            for (Player player : world.getPlayers()) {
                Location at = player.getLocation();
                if (canHit(player) && Math.hypot(at.getX() - mark.getX(), at.getZ() - mark.getZ()) <= SPIKE
                        && Math.abs(at.getY() - mark.getY()) < 3 && colossus.struck.add(player.getUniqueId())) {
                    hit(colossus.mob, player, damage(colossus.mob, DAMAGE) * 0.7);
                    player.setVelocity(new Vector(0, 0.95, 0));
                }
            }
        }
        world.playSound(colossus.aim, Sound.BLOCK_ANVIL_LAND, 2, 0.8f);
    }

    private static void clearSpikes(Colossus colossus, boolean noisily) {
        if (noisily && !colossus.spikes.isEmpty()) {
            colossus.spikes.forEach(shown -> burst(shown.getLocation().add(0, 1, 0), Material.STONE, 6, 0.4));
        }
        colossus.spikes.forEach(BlockDisplay::remove);
        colossus.spikes.clear();
    }

    /** The beam, or a boulder still in its hand. */
    private static void clearHeld(Colossus colossus) {
        colossus.beam.forEach(BlockDisplay::remove);
        colossus.beam.clear();
        if (colossus.held != null) {
            colossus.held.remove();
            colossus.held = null;
        }
    }

    private static void clear(Colossus colossus) {
        clearHeld(colossus);
        clearSpikes(colossus, false);
        colossus.boulders.forEach(boulder -> boulder.display.remove());
        colossus.boulders.clear();
    }

    @Override
    public void run() {
        super.run();
        // Take away anything still out from a boss that has gone.
        colossi.removeIf(colossus -> {
            if (colossus.mob.isValid() && !colossus.mob.isDead()) {
                return false;
            }
            clear(colossus);
            return true;
        });
    }

    @Override
    void cleanUp() {
        colossi.forEach(MountainHeart::clear);
        colossi.clear();
    }
}
