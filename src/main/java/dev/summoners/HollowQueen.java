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
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The fifteenth boss: a tall crystal queen who floats in a gown of shards, with more circling her. She drives
 * shards down on players, slices those close by and calls up three orbs that spin around her.
 */
final class HollowQueen extends BlockBoss {

    static final String NAME = "queen";

    private static final double DAMAGE = 42;
    private static final double SLICE = 7;
    private static final int SHARDS = 8;
    private static final double STRIKE = 2.5;
    /** How close a player must be for her to call the orbs, how long they spin and how near one must pass to hit. */
    private static final int ORB_RANGE = 16;
    private static final int ORB_TICKS = 200;
    private static final double ORB_HIT = 1.4;
    private static final float HOVER = 0.5f;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color MAGENTA = Color.fromRGB(0xE83FD0);
    private static final Color VIOLET = Color.fromRGB(0x9B30FF);
    private static final Color PALE = Color.fromRGB(0xFFD6FA);
    private static final Color DEEP = Color.fromRGB(0x4A0E72);

    private static final Set<Part> GLOW = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Crystals circling her, and where round the circle each one starts. */
    private static final Map<Part, Float> ORBIT = new IdentityHashMap<>();
    private static final List<Part> PARTS = build();

    private static final Pose REGAL = new Pose(0, 0, -30, 30, -30, -30);
    private static final Pose SUMMON = new Pose(-10, 0, -150, 30, -150, -30);
    private static final Pose CAST = new Pose(16, 0, -70, 10, -70, -10);
    private static final Pose CROSS_BACK = new Pose(0, -30, -70, 85, -70, -85);
    private static final Pose CROSS_CUT = new Pose(20, 30, -65, -45, -65, 45);
    private static final Pose CHARGE = new Pose(-8, 0, -80, -25, -80, 25);
    private static final Pose FIRE = new Pose(12, 0, -90, -15, -90, 15);

    private enum Attack { SHARDS, SLICE, ORBS }

    /** One spinning orb: a bright core inside a glass shell. */
    private record Orb(BlockDisplay core, BlockDisplay shell) {
    }

    /** A shard hanging over her head, then flying down to its mark. */
    private static final class Shard {
        BlockDisplay display;
        Location from;
        Location to;
        /** Ticks until it is loosed, then ticks in flight. */
        int wait;
        int age;
    }

    private static final class Queen extends Body {
        Attack attack;
        int nextShards;
        int nextSlice;
        int nextOrbs;
        /** Ticks the orbs have been out, and when each player they hit may be hit again. */
        int orbAge;
        final Map<UUID, Integer> orbHit = new java.util.HashMap<>();
        int rest;
        float lift = HOVER;
        float orbit;
        Location aim;
        Location from;
        Vector way;
        final List<Shard> shards = new ArrayList<>();
        final List<Orb> orbs = new ArrayList<>();
        final Set<UUID> struck = new HashSet<>();

        Queen(Mob mob) {
            super(mob);
        }
    }

    private final Set<Queen> queens = new HashSet<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        Material dark = Material.OBSIDIAN;
        Material black = Material.BLACK_CONCRETE;
        Material violet = Material.AMETHYST_BLOCK;
        Material pink = Material.MAGENTA_CONCRETE;
        Material bright = Material.PINK_CONCRETE;
        // The gown: a dark core narrowing to the waist, hung all round with long crystals.
        float[][] tiers = {{0.5f, 3.2f, 1.0f}, {1.4f, 2.6f, 0.9f}, {2.3f, 2.0f, 0.9f}, {3.1f, 1.45f, 0.8f}};
        for (float[] tier : tiers) {
            add(parts, Limb.BODY, dark, 0, tier[0], 0, tier[1], tier[2], tier[1] * 0.8f, 0, 0);
            add(parts, Limb.BODY, black, 0, tier[0] - 0.05f, 0, tier[1] * 0.75f, tier[2], tier[1], 0, 0);
        }
        for (int i = 0; i < 10; i++) {
            double angle = i * Math.PI / 5;
            Material block = i % 3 == 0 ? bright : i % 2 == 0 ? pink : violet;
            panel(parts, block, angle, 1.75f, 1.0f, 0.62f, 2.2f, 24);
            panel(parts, i % 2 == 0 ? violet : dark, angle + Math.PI / 10, 1.15f, 2.3f, 0.5f, 1.7f, 22);
        }
        // The long pink blade of cloth down the front.
        add(parts, Limb.BODY, pink, 0, 2.9f, 0.9f, 0.5f, 1.6f, 0.1f, -20, 0);
        lit(parts, Limb.BODY, bright, 0, 2.0f, 1.25f, 0.34f, 0.34f, 0.09f, -20, 45);
        add(parts, Limb.BODY, violet, 0, 3.75f, 0, 1.25f, 0.28f, 0.9f, 0, 0);
        // A slender waist rising to a crystal breastplate.
        add(parts, Limb.UPPER, black, 0, 4.15f, 0, 0.65f, 0.65f, 0.5f, 0, 0);
        add(parts, Limb.UPPER, dark, 0, 4.75f, 0, 1.15f, 0.65f, 0.7f, 0, 0);
        add(parts, Limb.UPPER, violet, 0, 5.25f, 0, 1.45f, 0.5f, 0.75f, 0, 0);
        for (int side : new int[] {1, -1}) {
            add(parts, Limb.UPPER, pink, side * 0.32f, 5.05f, 0.4f, 0.55f, 0.45f, 0.2f, 0, side * 25);
            // Great shards sweeping up from the shoulders.
            add(parts, Limb.UPPER, violet, side * 0.95f, 5.55f, 0, 0.7f, 0.45f, 0.75f, 0, side * 20);
            lit(parts, Limb.UPPER, pink, side * 1.4f, 6.0f, -0.1f, 0.34f, 1.25f, 0.4f, -10, side * -42);
            add(parts, Limb.UPPER, violet, side * 1.05f, 6.15f, -0.3f, 0.26f, 1.0f, 0.3f, -20, side * -20);
            lit(parts, Limb.UPPER, bright, side * 1.82f, 6.48f, -0.1f, 0.15f, 0.45f, 0.18f, -10, side * -42);
        }
        lit(parts, Limb.UPPER, bright, 0, 4.9f, 0.5f, 0.36f, 0.36f, 0.14f, 0, 45);
        // A helm with two slits of violet light, and a crown of crystal.
        add(parts, Limb.UPPER, black, 0, 5.65f, 0, 0.35f, 0.35f, 0.35f, 0, 0);
        add(parts, Limb.UPPER, dark, 0, 6.15f, 0.05f, 0.8f, 0.75f, 0.75f, 0, 0);
        add(parts, Limb.UPPER, violet, 0, 6.55f, 0.05f, 0.9f, 0.22f, 0.85f, 0, 0);
        add(parts, Limb.UPPER, black, 0, 6.18f, 0.43f, 0.66f, 0.26f, 0.04f, 0, 0);
        for (int side : new int[] {1, -1}) {
            lit(parts, Limb.UPPER, Material.PEARLESCENT_FROGLIGHT, side * 0.17f, 6.19f, 0.46f, 0.22f, 0.08f, 0.03f, 0,
                    side * 16);
            add(parts, Limb.UPPER, violet, side * 0.46f, 6.05f, 0.1f, 0.16f, 0.6f, 0.6f, 0, 0);
        }
        float[][] crown = {{0, 1.3f, 0}, {0.24f, 0.85f, -10}, {-0.24f, 0.85f, 10}, {0.44f, 0.6f, -26},
                {-0.44f, 0.6f, 26}};
        for (float[] point : crown) {
            lit(parts, Limb.UPPER, point[0] == 0 ? bright : pink, point[0], 6.65f + point[1] / 2, 0.2f, 0.2f,
                    point[1], 0.24f, 0, point[2]);
        }
        add(parts, Limb.UPPER, violet, 0, 7.0f, -0.3f, 0.3f, 0.8f, 0.24f, -18, 0);
        // Thin arms held wide, in crystal gauntlets.
        for (int side : new int[] {1, -1}) {
            Limb arm = side > 0 ? Limb.LEFT_ARM : Limb.RIGHT_ARM;
            add(parts, arm, dark, side * 1.15f, 4.85f, 0, 0.28f, 0.95f, 0.3f, 0, side * 16);
            add(parts, arm, violet, side * 1.35f, 4.35f, 0, 0.42f, 0.4f, 0.45f, 45, 0);
            add(parts, arm, dark, side * 1.45f, 3.9f, 0.1f, 0.25f, 0.85f, 0.28f, -14, side * 6);
            add(parts, arm, violet, side * 1.53f, 3.8f, 0.14f, 0.46f, 0.75f, 0.5f, -14, side * 6);
            lit(parts, arm, pink, side * 1.82f, 3.95f, 0.05f, 0.16f, 0.7f, 0.22f, -30, side * -38);
            add(parts, arm, black, side * 1.58f, 3.3f, 0.25f, 0.34f, 0.3f, 0.36f, 0, 0);
            for (int finger = -1; finger <= 1; finger++) {
                add(parts, arm, violet, side * 1.58f + finger * 0.14f, 3.0f, 0.33f, 0.09f, 0.38f, 0.1f, -20,
                        finger * 12);
            }
        }
        // Crystals circling at two heights.
        for (int i = 0; i < 12; i++) {
            boolean high = i % 2 == 0;
            Part shard = add(parts, Limb.BODY, i % 3 == 0 ? violet : i % 3 == 1 ? pink : bright, 0,
                    (high ? 5.4f : 2.9f) + (i % 3) * 0.25f, high ? 2.7f : 3.4f, 0.24f, 0.62f, 0.24f, 0, 45);
            ORBIT.put(shard, i * 30f);
            GLOW.add(shard);
        }
        // Not copied, so that each block keeps its own place in the maps above.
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

    /** One long crystal of the gown, at this angle round her, leaning its top inwards. */
    private static void panel(List<Part> parts, Material block, double angle, float out, float up, float wide,
                              float tall, float lean) {
        float sin = (float) Math.sin(angle);
        float cos = (float) Math.cos(angle);
        // Thin towards whichever way it faces.
        float across = Math.abs(cos) * wide + Math.abs(sin) * 0.22f;
        float along = Math.abs(sin) * wide + Math.abs(cos) * 0.22f;
        add(parts, Limb.BODY, block, sin * out, up, cos * out, across, tall, along, -lean * cos, lean * sin);
        add(parts, Limb.BODY, block, sin * (out + 0.52f), up - tall * 0.52f + 0.12f, cos * (out + 0.52f),
                across * 0.6f, 0.5f, along * 0.6f, -lean * 1.6f * cos, lean * 1.6f * sin);
    }

    @Override
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
        Queen queen = (Queen) body;
        Float place = ORBIT.get(part);
        if (place != null) {
            Quaternionf round = new Quaternionf().rotateY((float) Math.toRadians(place + queen.orbit));
            round.transform(corner);
            turn.premul(round);
        }
        corner.y += queen.lift;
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
        return 3.7f;
    }

    @Override
    float shoulderHeight() {
        return 5.35f;
    }

    @Override
    float armX() {
        return 0.95f;
    }

    @Override
    boolean swings() {
        return false;
    }

    @Override
    boolean footsteps() {
        return false;
    }

    @Override
    Body newBody(Mob mob) {
        Queen queen = new Queen(mob);
        int now = Bukkit.getCurrentTick();
        queen.nextShards = now + 30;
        queen.nextOrbs = now + 98;
        queens.add(queen);
        return queen;
    }

    @Override
    boolean choose(Body body, Player target) {
        Queen queen = (Queen) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(queen.mob.getLocation());
        boolean sees = queen.mob.hasLineOfSight(target);
        if (now < queen.rest) {
            return false;
        }
        if (distance <= SLICE - 0.5 && now >= queen.nextSlice) {
            queen.attack = Attack.SLICE;
        } else if (distance <= ORB_RANGE && queen.orbs.isEmpty() && now >= queen.nextOrbs) {
            queen.attack = Attack.ORBS;
        } else if (distance <= 30 && sees && now >= queen.nextShards) {
            queen.attack = Attack.SHARDS;
        } else {
            return false;
        }
        queen.struck.clear();
        queen.aim = target.getLocation();
        queen.way = null;
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Queen queen = (Queen) body;
        switch (queen.attack) {
            case SHARDS -> shardStrike(queen, tick);
            case SLICE -> slice(queen, tick);
            case ORBS -> summonOrbs(queen, tick);
        }
    }

    private void done(Queen queen) {
        queen.rest = Bukkit.getCurrentTick() + 19;
        finish(queen);
    }

    /** Floats, circles her crystals in rings of light and flies the shards that are out. */
    @Override
    void idle(Body body) {
        Queen queen = (Queen) body;
        int now = Bukkit.getCurrentTick();
        queen.orbit = (queen.orbit + 4) % 360;
        boolean bob = queen.ticks < 0 && now % 4 == 0;
        if (bob) {
            queen.lift = HOVER + (float) Math.sin(now * 0.07) * 0.2f;
        }
        for (int i = 0; i < queen.parts.size() && i < PARTS.size(); i++) {
            if (bob) {
                glide(queen, i, 4);
            } else if (now % 2 == 0 && ORBIT.containsKey(PARTS.get(i))) {
                glide(queen, i, 2);
            }
        }
        if (now % 2 == 0) {
            for (int i = 0; i < 6; i++) {
                double angle = Math.toRadians(queen.orbit * 2 + i * 60);
                mote(queen.mob.getLocation().add(Math.cos(angle) * 2.7, 6.0, Math.sin(angle) * 2.7), MAGENTA, 0.9f);
                mote(queen.mob.getLocation().add(Math.cos(-angle) * 3.4, 3.6, Math.sin(-angle) * 3.4), VIOLET, 0.9f);
            }
        }
        if (!queen.orbs.isEmpty()) {
            spinOrbs(queen);
        }
        for (Iterator<Shard> it = queen.shards.iterator(); it.hasNext(); ) {
            Shard shard = it.next();
            if (fly(queen, shard)) {
                shard.display.remove();
                it.remove();
            }
        }
    }

    /** A spot this far to the boss's left, up and forwards, level so displays there are not turned. */
    private static Location local(Queen queen, double left, double up, double forward) {
        double angle = Math.toRadians(queen.yaw);
        Location at = queen.mob.getLocation().add(Math.cos(angle) * left - Math.sin(angle) * forward, up,
                Math.sin(angle) * left + Math.cos(angle) * forward);
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private void track(Queen queen) {
        if (queen.mob.getTarget() instanceof Player target && target.getWorld() == queen.mob.getWorld()) {
            queen.aim = target.getLocation();
            face(queen, queen.aim);
        }
    }

    /** A long block pointing along a way, centred on where it is spawned. The spot must be level. */
    private static BlockDisplay spike(Location at, Material material, Vector way, float thick, float length) {
        Quaternionf point = new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                new Vector3f((float) way.getX(), (float) way.getY(), (float) way.getZ()).normalize()).rotateZ(0.785f);
        Vector3f size = new Vector3f(thick, thick, length);
        Vector3f corner = point.transform(new Vector3f(size).mul(-0.5f));
        return at.getWorld().spawn(at, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(material.createBlockData());
            display.setBrightness(new Display.Brightness(15, 15));
            display.setTeleportDuration(1);
            display.setTransformation(new Transformation(corner, point, size, new Quaternionf()));
        });
    }

    /** Conjures a crown of shards above her, then drives them down one by one. */
    private void shardStrike(Queen queen, int tick) {
        World world = queen.mob.getWorld();
        if (tick == 0) {
            frame(queen, SUMMON, 12);
            world.playSound(queen.mob.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 3, 0.6f);
        }
        if (tick < 16 + SHARDS * 6) {
            track(queen);
        }
        if (tick < SHARDS * 2 && tick % 2 == 0) {
            int i = tick / 2;
            Shard shard = new Shard();
            shard.from = local(queen, (i - (SHARDS - 1) / 2.0) * 1.1, 10 - Math.abs(i - (SHARDS - 1) / 2.0) * 0.4, 0);
            shard.wait = 16 + i * 4;
            shard.display = spike(shard.from, Material.AMETHYST_BLOCK, new Vector(0, -1, 0), 0.5f, 1.8f);
            queen.shards.add(shard);
            world.playSound(shard.from, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 2, 0.6f + i * 0.1f);
        }
        if (tick == 20) {
            frame(queen, CAST, 6);
        }
        if (tick >= 16 + SHARDS * 6 + 10) {
            queen.nextShards = Bukkit.getCurrentTick() + 68;
            done(queen);
        }
    }

    private boolean fly(Queen queen, Shard shard) {
        World world = shard.from.getWorld();
        if (shard.wait > 0) {
            mote(shard.from, MAGENTA, 2.0f);
            if (--shard.wait == 0) {
                // Marks the spot its target stands on now.
                shard.to = queen.aim.clone().add(0, 0.6, 0);
                shard.to.setYaw(0);
                shard.to.setPitch(0);
                shard.display.remove();
                shard.display = spike(shard.from, Material.AMETHYST_BLOCK,
                        shard.to.toVector().subtract(shard.from.toVector()), 0.5f, 1.8f);
                world.playSound(shard.from, Sound.ENTITY_BREEZE_SHOOT, 2, 1.2f);
            }
            return false;
        }
        // Hangs a moment over its mark, then falls, so there is time to move.
        int age = ++shard.age;
        Location spot = shard.to.clone().subtract(0, 0.6, 0);
        if (age % 3 == 1) {
            circle(spot, STRIKE, age < 8 ? AMBER : DANGER, 1.2f);
        }
        if (age <= 8) {
            mote(shard.from, DANGER, 2.4f);
            return false;
        }
        double along = Math.min(1, (age - 8) / 8.0);
        Location at = shard.from.clone().add(shard.to.toVector().subtract(shard.from.toVector()).multiply(along));
        shard.display.teleport(at);
        mote(at, PALE, 2.0f);
        if (along < 1) {
            return false;
        }
        burst(at, Material.AMETHYST_BLOCK, 45, 0.7);
        world.spawnParticle(Particle.EXPLOSION, at, 1);
        circle(spot, STRIKE, MAGENTA, 2.2f);
        world.playSound(at, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 3, 0.6f);
        for (Player player : world.getPlayers()) {
            if (canHit(player) && player.getLocation().distanceSquared(spot) <= STRIKE * STRIKE) {
                player.setNoDamageTicks(0);
                hit(queen.mob, player, damage(queen.mob, DAMAGE) * 0.55);
            }
        }
        return true;
    }

    /** Both arms wide, then drawn across in two crossing blades of light. */
    private void slice(Queen queen, int tick) {
        Mob mob = queen.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            frame(queen, CROSS_BACK, 12);
            world.playSound(mob.getLocation(), Sound.ITEM_TRIDENT_RETURN, 3, 0.8f);
        }
        if (tick <= 12) {
            track(queen);
        }
        if (tick < 20 && tick % 3 == 0) {
            Color colour = tick <= 12 ? AMBER : DANGER;
            Location feet = mob.getLocation().add(0, 0.15, 0);
            Location last = feet;
            for (int degrees = -90; degrees <= 90; degrees += 20) {
                double angle = Math.toRadians(queen.yaw + degrees);
                Location at = feet.clone().add(-Math.sin(angle) * SLICE, 0, Math.cos(angle) * SLICE);
                line(last, at, colour, 1.3f);
                last = at;
            }
            line(last, feet, colour, 1.3f);
        }
        if (tick == 20) {
            frame(queen, CROSS_CUT, 3);
            for (int way : new int[] {1, -1}) {
                for (int degrees = -90; degrees <= 90; degrees += 4) {
                    double angle = Math.toRadians(queen.yaw + degrees);
                    double thick = 2.0 * Math.cos(Math.toRadians(degrees));
                    for (double in = 0; in <= thick; in += 0.4) {
                        mote(mob.getLocation().add(-Math.sin(angle) * (SLICE - in), 2.2 + way * degrees * 0.018,
                                        Math.cos(angle) * (SLICE - in)),
                                in < 0.3 ? PALE : in < 1.1 ? MAGENTA : VIOLET, 1.7f);
                    }
                }
            }
            world.spawnParticle(Particle.SWEEP_ATTACK, local(queen, 0, 2, 4), 6, 2, 0.6, 2);
            world.playSound(mob.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 3, 0.7f);
            world.playSound(mob.getLocation(), Sound.BLOCK_GLASS_BREAK, 3, 1.3f);
            for (Player player : world.getPlayers()) {
                Vector to = player.getLocation().toVector().subtract(mob.getLocation().toVector());
                double up = to.getY();
                to.setY(0);
                double off = ((yawTo(mob.getLocation(), player.getLocation()) - queen.yaw) % 360 + 540) % 360 - 180;
                if (canHit(player) && to.length() <= SLICE + 0.2 && up > -2 && up < 5
                        && (to.length() < 2.5 || Math.abs(off) <= 95)) {
                    hit(mob, player, damage(mob, DAMAGE));
                    player.setVelocity(to.lengthSquared() > 0.01 ? to.normalize().multiply(1.1).setY(0.5)
                            : new Vector(0, 0.5, 0));
                }
            }
        }
        if (tick >= 40) {
            queen.nextSlice = Bukkit.getCurrentTick() + 45;
            done(queen);
        }
    }

    /** Gathers light between her hands and burns it down a marked line. */
    /** Raises her arms as three orbs appear. They then spin on their own while she carries on fighting. */
    private void summonOrbs(Queen queen, int tick) {
        Mob mob = queen.mob;
        if (tick == 0) {
            frame(queen, CHARGE, 14);
            mob.getWorld().playSound(mob.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 3, 1.4f);
        }
        if (tick < 24) {
            for (int i = 0; i < 12; i++) {
                double angle = i * Math.PI / 6 + tick * 0.25;
                mote(mob.getLocation().add(Math.cos(angle) * 4, 1.2, Math.sin(angle) * 4),
                        i % 2 == 0 ? MAGENTA : PALE, 1.5f);
            }
        }
        if (tick == 24) {
            frame(queen, FIRE, 4);
            queen.orbAge = 0;
            queen.orbHit.clear();
            for (int i = 0; i < 3; i++) {
                Location at = orbAt(queen, i);
                queen.orbs.add(new Orb(cube(at, Material.PEARLESCENT_FROGLIGHT, 0.8f),
                        cube(at, Material.MAGENTA_STAINED_GLASS, 1.3f)));
                mob.getWorld().spawnParticle(Particle.END_ROD, at, 30, 0.2, 0.2, 0.2, 0.12);
            }
            mob.getWorld().playSound(mob.getLocation(), Sound.ENTITY_ILLUSIONER_CAST_SPELL, 3, 0.8f);
        }
        if (tick == 40) {
            frame(queen, REGAL, 10);
        }
        if (tick >= 44) {
            done(queen);
        }
    }

    private static BlockDisplay cube(Location at, Material material, float size) {
        return at.getWorld().spawn(at, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(material.createBlockData());
            display.setBrightness(new Display.Brightness(15, 15));
            display.setTeleportDuration(1);
            display.setTransformation(new Transformation(new Vector3f(-size / 2), new Quaternionf(),
                    new Vector3f(size), new Quaternionf()));
        });
    }

    /** Where an orb is now: a third of a circle from the next, swinging in and out so nowhere near her is safe. */
    private static Location orbAt(Queen queen, int index) {
        double angle = queen.orbAge * 0.1 + index * Math.PI * 2 / 3;
        double reach = 5 + 2.5 * Math.sin(queen.orbAge * 0.05 + index * 2);
        Location at = queen.mob.getLocation().add(Math.cos(angle) * reach, 1.1, Math.sin(angle) * reach);
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private void spinOrbs(Queen queen) {
        queen.orbAge++;
        int now = Bukkit.getCurrentTick();
        World world = queen.mob.getWorld();
        for (int i = 0; i < queen.orbs.size(); i++) {
            Orb orb = queen.orbs.get(i);
            Location at = orbAt(queen, i);
            orb.core().teleport(at);
            orb.shell().teleport(at);
            mote(at, queen.orbAge % 4 < 2 ? MAGENTA : VIOLET, 2.0f);
            for (Player player : world.getPlayers()) {
                if (canHit(player) && now >= queen.orbHit.getOrDefault(player.getUniqueId(), 0)
                        && player.getLocation().add(0, 0.9, 0).distanceSquared(at) <= ORB_HIT * ORB_HIT) {
                    queen.orbHit.put(player.getUniqueId(), now + 20);
                    player.setNoDamageTicks(0);
                    hit(queen.mob, player, damage(queen.mob, DAMAGE) * 0.5);
                    world.spawnParticle(Particle.END_ROD, at, 15, 0.2, 0.2, 0.2, 0.15);
                    world.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 2, 0.8f);
                }
            }
        }
        if (queen.orbAge % 20 == 0) {
            world.playSound(queen.mob.getLocation(), Sound.BLOCK_BEACON_AMBIENT, 2, 1.8f);
        }
        if (queen.orbAge >= ORB_TICKS) {
            clearOrbs(queen);
            queen.nextOrbs = now + 120;
        }
    }

    private static void clearOrbs(Queen queen) {
        queen.orbs.forEach(orb -> {
            orb.core().remove();
            orb.shell().remove();
        });
        queen.orbs.clear();
    }

    private static void clear(Queen queen) {
        clearOrbs(queen);
        queen.shards.forEach(shard -> shard.display.remove());
        queen.shards.clear();
    }

    @Override
    public void run() {
        super.run();
        // Take away anything still out from a boss that has gone.
        queens.removeIf(queen -> {
            if (queen.mob.isValid() && !queen.mob.isDead()) {
                return false;
            }
            clear(queen);
            return true;
        });
    }

    @Override
    void cleanUp() {
        queens.forEach(HollowQueen::clear);
        queens.clear();
    }
}
