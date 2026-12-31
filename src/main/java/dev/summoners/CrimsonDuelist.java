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
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The twelfth boss: a slender swordsman of red gemstone who floats above the floor. It cuts four times with its
 * twin blades, stomps a line of crystals out of the ground and dashes about.
 */
final class CrimsonDuelist extends BlockBoss {

    static final String NAME = "duelist";

    private static final double DAMAGE = 36;
    private static final double SLASH_REACH = 5.5;
    private static final int LENGTH = 10;
    /** Half of the ten degrees the crystal line opens by. */
    private static final double HALF_ANGLE = 5;
    private static final float HOVER = 0.7f;
    private static final float BLADE_TILT = 30;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color CRIMSON = Color.fromRGB(0xE0003C);
    private static final Color PINK = Color.fromRGB(0xFF4D70);
    private static final Color PALE = Color.fromRGB(0xFFD0DA);
    private static final Color WINE = Color.fromRGB(0x6E0030);

    private static final Set<Part> GLOW = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<Part> LEGS = Collections.newSetFromMap(new IdentityHashMap<>());
    /** The blocks of each sword: 1 for the left hand, -1 for the right. */
    private static final Map<Part, Integer> SWORDS = new IdentityHashMap<>();
    /** The strips of the cape, and how freely each one swings. */
    private static final Map<Part, Float> CAPE = new IdentityHashMap<>();
    /** Gems circling it, and where round the circle each one starts. */
    private static final Map<Part, Float> GEMS = new IdentityHashMap<>();
    private static final List<Part> PARTS = build();

    private static final Pose READY = new Pose(6, 0, -10, 20, -10, -20);
    private static final Pose RIGHT_BACK = new Pose(8, -40, -25, 30, -80, -75);
    private static final Pose RIGHT_CUT = new Pose(16, 40, 10, 45, -75, 65);
    private static final Pose LEFT_BACK = new Pose(8, 40, -80, 75, -25, -30);
    private static final Pose LEFT_CUT = new Pose(16, -40, -75, -65, 10, -45);
    private static final Pose BOTH_UP = new Pose(-14, 0, -150, -20, -150, 20);
    private static final Pose BOTH_DOWN = new Pose(24, 0, -45, -30, -45, 30);
    private static final Pose STOMP_UP = new Pose(-10, 0, -40, 55, -40, -55);
    private static final Pose STOMP_DOWN = new Pose(30, 0, -20, 35, -20, -35);
    private static final Pose CROUCH = new Pose(30, -30, 30, 30, -70, -30);
    private static final Pose LUNGE = new Pose(40, 0, 45, 25, -85, -10);

    private enum Attack { SLASH, STOMP, DASH, SIDESTEP }

    private static final class Duelist extends Body {
        Attack attack;
        int nextSlash;
        int nextStomp;
        int nextDash;
        int nextStep;
        int rest;
        float lift = HOVER;
        float trail = 8;
        float sway = 12;
        float orbit;
        float gripLeft;
        float gripRight;
        float splay = 24;
        Location aim;
        Location from;
        Vector way;
        /** Crystals standing in the floor, and the tick they break. */
        final List<BlockDisplay> crystals = new ArrayList<>();
        int crumble;
        final Set<UUID> struck = new HashSet<>();

        Duelist(Mob mob) {
            super(mob);
        }
    }

    private final Set<Duelist> duelists = new HashSet<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        Material gem = Material.REDSTONE_BLOCK;
        Material red = Material.RED_CONCRETE;
        Material dark = Material.RED_NETHER_BRICKS;
        Material suit = Material.CRIMSON_HYPHAE;
        Material cloth = Material.NETHER_WART_BLOCK;
        // Long thin legs hanging in the air, pointed at the toes, plated in crystal.
        for (int side : new int[] {1, -1}) {
            float out = side * 0.42f;
            // The left knee is drawn up a little, as if poised.
            float knee = side > 0 ? 0.28f : 0;
            leg(parts, suit, out, 2.0f, knee * 0.5f, 0.34f, 1.0f, 0.38f, side > 0 ? -16 : 0, side * 7);
            leg(parts, gem, out + side * 0.08f, 2.05f, knee * 0.5f + 0.18f, 0.28f, 0.7f, 0.18f, -16, side * 14);
            leg(parts, red, out + side * 0.12f, 1.5f, knee + 0.1f, 0.36f, 0.36f, 0.36f, 45, 45);
            leg(parts, suit, out + side * 0.15f, 0.95f, knee * 0.5f, 0.26f, 0.95f, 0.3f, side > 0 ? 18 : 0,
                    side * 5);
            leg(parts, gem, out + side * 0.18f, 1.0f, knee * 0.5f + 0.14f, 0.34f, 0.75f, 0.2f, side > 0 ? 18 : 0,
                    side * 5);
            leg(parts, dark, out + side * 0.19f, 0.38f, 0.03f, 0.3f, 0.45f, 0.4f, 0, 0);
            leg(parts, red, out + side * 0.19f, 0.1f, 0.25f, 0.22f, 0.22f, 0.6f, 28, 0);
        }
        // Narrow hips with a torn skirt.
        add(parts, Limb.BODY, dark, 0, 2.55f, 0, 0.85f, 0.3f, 0.55f, 0, 0);
        add(parts, Limb.BODY, gem, 0, 2.45f, 0.32f, 0.34f, 0.34f, 0.12f, 0, 45);
        add(parts, Limb.BODY, cloth, 0, 1.95f, 0.26f, 0.34f, 1.0f, 0.06f, -8, 0);
        for (int side : new int[] {1, -1}) {
            add(parts, Limb.BODY, cloth, side * 0.5f, 2.05f, -0.12f, 0.1f, 0.85f, 0.5f, 0, side * 14);
            add(parts, Limb.BODY, suit, side * 0.55f, 1.55f, -0.18f, 0.08f, 0.45f, 0.24f, 0, side * 22);
        }
        // A wasp waist rising to a sharp chest.
        add(parts, Limb.UPPER, suit, 0, 2.95f, 0, 0.55f, 0.6f, 0.42f, 0, 0);
        add(parts, Limb.UPPER, dark, 0, 3.45f, 0, 0.95f, 0.55f, 0.62f, 0, 0);
        add(parts, Limb.UPPER, red, 0, 3.92f, 0, 1.4f, 0.55f, 0.72f, 0, 0);
        add(parts, Limb.UPPER, gem, 0, 3.7f, 0.36f, 0.55f, 0.55f, 0.16f, 0, 45);
        lit(parts, Limb.UPPER, Material.PINK_CONCRETE, 0, 3.7f, 0.46f, 0.18f, 0.42f, 0.05f, 0, 0);
        for (int side : new int[] {1, -1}) {
            add(parts, Limb.UPPER, gem, side * 0.42f, 4.0f, 0.36f, 0.55f, 0.24f, 0.14f, 0, side * 28);
            add(parts, Limb.UPPER, red, side * 0.22f, 3.15f, 0.24f, 0.22f, 0.5f, 0.1f, 0, -side * 20);
            // Shards bursting up from the shoulders.
            add(parts, Limb.UPPER, red, side * 0.9f, 4.25f, 0, 0.62f, 0.42f, 0.72f, 0, side * 14);
            add(parts, Limb.UPPER, gem, side * 1.22f, 4.62f, -0.05f, 0.22f, 0.85f, 0.3f, -8, -side * 40);
            add(parts, Limb.UPPER, gem, side * 0.95f, 4.72f, -0.2f, 0.18f, 0.6f, 0.22f, -18, -side * 18);
            lit(parts, Limb.UPPER, Material.PINK_CONCRETE, side * 1.45f, 4.92f, -0.05f, 0.09f, 0.3f, 0.12f, -8,
                    -side * 40);
        }
        // A scarf wound high round the neck.
        add(parts, Limb.UPPER, cloth, 0, 4.33f, 0.04f, 1.05f, 0.32f, 0.85f, 0, 0);
        add(parts, Limb.UPPER, cloth, 0, 4.14f, 0.36f, 0.6f, 0.34f, 0.14f, 0, 45);
        // A faceless helm with two slits of light and a tall crown of crystal.
        add(parts, Limb.UPPER, suit, 0, 4.78f, 0.06f, 0.56f, 0.6f, 0.56f, 0, 0);
        add(parts, Limb.UPPER, red, 0, 5.05f, 0.04f, 0.66f, 0.24f, 0.64f, 0, 0);
        add(parts, Limb.UPPER, dark, 0, 4.57f, 0.34f, 0.26f, 0.26f, 0.1f, 0, 45);
        for (int side : new int[] {1, -1}) {
            lit(parts, Limb.UPPER, Material.PEARLESCENT_FROGLIGHT, side * 0.13f, 4.83f, 0.35f, 0.2f, 0.07f, 0.03f, 0,
                    side * 22);
            add(parts, Limb.UPPER, gem, side * 0.34f, 5.3f, 0.08f, 0.16f, 0.6f, 0.22f, -12, -side * 28);
            add(parts, Limb.UPPER, red, side * 0.3f, 4.66f, 0.2f, 0.1f, 0.46f, 0.3f, 0, side * 12);
        }
        add(parts, Limb.UPPER, gem, 0, 5.48f, 0.2f, 0.2f, 0.8f, 0.26f, 10, 0);
        add(parts, Limb.UPPER, red, 0, 5.36f, -0.18f, 0.18f, 0.6f, 0.22f, -30, 0);
        lit(parts, Limb.UPPER, Material.PINK_CONCRETE, 0, 5.98f, 0.29f, 0.08f, 0.26f, 0.1f, 10, 0);
        // Slim arms with a crystal blade off each elbow.
        for (int side : new int[] {1, -1}) {
            Limb arm = side > 0 ? Limb.LEFT_ARM : Limb.RIGHT_ARM;
            add(parts, arm, suit, side * 1.12f, 3.65f, 0, 0.28f, 0.85f, 0.32f, 0, side * 12);
            add(parts, arm, red, side * 1.27f, 3.2f, 0, 0.34f, 0.3f, 0.36f, 45, 0);
            add(parts, arm, gem, side * 1.5f, 3.35f, -0.2f, 0.14f, 0.65f, 0.2f, -35, -side * 35);
            add(parts, arm, dark, side * 1.36f, 2.85f, 0.18f, 0.32f, 0.8f, 0.36f, -20, side * 6);
            add(parts, arm, gem, side * 1.5f, 2.9f, 0.2f, 0.14f, 0.62f, 0.26f, -20, side * 6);
            add(parts, arm, suit, side * 1.42f, 2.42f, 0.36f, 0.3f, 0.3f, 0.34f, 0, 0);
            sword(parts, side);
        }
        // A long tattered cape.
        float[] lengths = {2.0f, 2.8f, 2.4f, 3.2f, 2.2f};
        for (int i = 0; i < lengths.length; i++) {
            float x = (i - 2) * 0.34f;
            float length = lengths[i];
            float loose = 0.85f + (i % 3) * 0.2f;
            CAPE.put(add(parts, Limb.UPPER, i % 2 == 0 ? Material.RED_WOOL : cloth, x, 4.3f - length / 2,
                    -0.5f - (i % 2) * 0.05f, 0.4f, length, 0.07f, 0, -x * 9), loose);
            CAPE.put(add(parts, Limb.UPPER, cloth, x * 1.22f, 4.3f - length - 0.12f, -0.52f, 0.2f, 0.45f, 0.06f, 0,
                    -x * 18 + (i % 2 == 0 ? 12 : -12)), loose);
        }
        for (int i = 0; i < 8; i++) {
            Part shard = add(parts, Limb.BODY, i % 2 == 0 ? gem : red, 0, 1.0f + (i * 5 % 8) * 0.6f,
                    1.9f + (i % 3) * 0.3f, 0.12f, 0.32f, 0.12f, 0, i % 2 == 0 ? 28 : -28);
            GEMS.put(shard, i * 45f);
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

    /** Legs hang as part of the body, so they never stride. */
    private static void leg(List<Part> parts, Material block, float x, float y, float z, float wide, float tall,
                            float deep, float tiltX, float tiltZ) {
        LEGS.add(add(parts, Limb.BODY, block, x, y, z, wide, tall, deep, tiltX, tiltZ));
    }

    /** A long thin blade of crystal running forwards and down from one hand. */
    private static void sword(List<Part> parts, int side) {
        blade(parts, side, Material.NETHERITE_BLOCK, -0.2f, 0, 0.13f, 0.15f, 0.55f, false);
        blade(parts, side, Material.RED_NETHER_BRICKS, 0.2f, 0, 0.18f, 0.62f, 0.16f, false);
        // distance from the hand, depth of the blade there, length of the piece
        float[][] pieces = {{0.75f, 0.34f, 0.95f}, {1.7f, 0.38f, 0.95f}, {2.65f, 0.32f, 0.95f},
                {3.45f, 0.22f, 0.7f}};
        for (float[] piece : pieces) {
            blade(parts, side, Material.REDSTONE_BLOCK, piece[0], 0, 0.1f, piece[1], piece[2], true);
            blade(parts, side, Material.PINK_CONCRETE, piece[0], -piece[1] / 2, 0.07f, 0.07f, piece[2], true);
        }
        blade(parts, side, Material.PINK_CONCRETE, 3.98f, -0.04f, 0.06f, 0.1f, 0.4f, true);
    }

    private static void blade(List<Part> parts, int side, Material block, float far, float above, float wide,
                              float tall, float deep, boolean lit) {
        double tilt = Math.toRadians(BLADE_TILT);
        float y = 2.42f - (float) Math.sin(tilt) * far + (float) Math.cos(tilt) * above;
        float z = 0.36f + (float) Math.cos(tilt) * far + (float) Math.sin(tilt) * above;
        Part part = add(parts, side > 0 ? Limb.LEFT_ARM : Limb.RIGHT_ARM, block, side * 1.42f, y, z, wide, tall,
                deep, BLADE_TILT, 0);
        SWORDS.put(part, side);
        if (lit) {
            GLOW.add(part);
        }
    }

    @Override
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
        Duelist duelist = (Duelist) body;
        Pose pose = body.pose;
        Float loose = CAPE.get(part);
        Float place = GEMS.get(part);
        Integer side = SWORDS.get(part);
        if (place != null) {
            Quaternionf round = new Quaternionf().rotateY((float) Math.toRadians(place + duelist.orbit));
            round.transform(corner);
            turn.premul(round);
        } else if (LEGS.contains(part)) {
            Quaternionf back = new Quaternionf().rotateX((float) Math.toRadians(duelist.trail));
            Vector3f hips = new Vector3f(0, hipHeight(), 0);
            back.transform(corner.sub(hips)).add(hips);
            turn.premul(back);
        } else if (loose != null || side != null) {
            Quaternionf lean = new Quaternionf().rotateY((float) Math.toRadians(pose.twist()))
                    .rotateX((float) Math.toRadians(pose.lean()));
            Vector3f hips = new Vector3f(0, hipHeight() + 0.2f, 0);
            Quaternionf frame = new Quaternionf(lean);
            Quaternionf move = new Quaternionf();
            Vector3f pivot;
            if (side == null) {
                pivot = new Vector3f(0, 4.3f, -0.45f);
                move.rotateX((float) Math.toRadians(duelist.sway * loose));
            } else {
                // Where the hand has got to, after the arm has swung.
                Quaternionf arm = new Quaternionf()
                        .rotateY((float) Math.toRadians(side > 0 ? pose.leftTurn() : pose.rightTurn()))
                        .rotateX((float) Math.toRadians(side > 0 ? pose.leftPitch() : pose.rightPitch()));
                Vector3f shoulder = new Vector3f(side * armX(), shoulderHeight(), 0);
                pivot = arm.transform(new Vector3f(side * 1.42f, 2.42f, 0.36f).sub(shoulder)).add(shoulder);
                frame.mul(arm);
                move.rotateX((float) Math.toRadians(side > 0 ? duelist.gripLeft : duelist.gripRight))
                        .rotateY((float) Math.toRadians(side * duelist.splay));
            }
            lean.transform(pivot.sub(hips)).add(hips);
            Quaternionf by = new Quaternionf(frame).mul(move).mul(new Quaternionf(frame).conjugate());
            by.transform(corner.sub(pivot)).add(pivot);
            turn.premul(by);
        }
        corner.y += duelist.lift;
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
        return 2.5f;
    }

    @Override
    float shoulderHeight() {
        return 4.05f;
    }

    @Override
    float armX() {
        return 1.0f;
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
        Duelist duelist = new Duelist(mob);
        int now = Bukkit.getCurrentTick();
        duelist.nextDash = now + 50;
        duelist.nextStomp = now + 90;
        duelists.add(duelist);
        return duelist;
    }

    @Override
    boolean choose(Body body, Player target) {
        Duelist duelist = (Duelist) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(duelist.mob.getLocation());
        boolean sees = duelist.mob.hasLineOfSight(target);
        if (now < duelist.rest) {
            return false;
        }
        if (distance <= LENGTH && sees && now >= duelist.nextStomp) {
            duelist.attack = Attack.STOMP;
        } else if (distance <= SLASH_REACH - 0.5 && now >= duelist.nextSlash) {
            duelist.attack = Attack.SLASH;
        } else if (distance > 6 && distance <= 18 && sees && now >= duelist.nextDash) {
            duelist.attack = Attack.DASH;
        } else if (distance <= 12 && sees && now >= duelist.nextStep) {
            duelist.attack = Attack.SIDESTEP;
        } else {
            return false;
        }
        duelist.struck.clear();
        duelist.aim = target.getLocation();
        duelist.way = null;
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Duelist duelist = (Duelist) body;
        switch (duelist.attack) {
            case SLASH -> slash(duelist, tick);
            case STOMP -> stomp(duelist, tick);
            case DASH -> dash(duelist, tick);
            case SIDESTEP -> sidestep(duelist, tick);
        }
    }

    private void done(Duelist duelist, int rest) {
        duelist.gripLeft = 0;
        duelist.gripRight = 0;
        duelist.splay = 24;
        duelist.lift = HOVER;
        duelist.trail = 8;
        duelist.rest = Bukkit.getCurrentTick() + rest;
        finish(duelist);
    }

    /** Changes pose, holding the blades level for a cut or letting them hang. */
    private void move(Duelist duelist, Pose pose, boolean level, int ticks) {
        duelist.gripLeft = level ? -BLADE_TILT - pose.leftPitch() : 0;
        duelist.gripRight = level ? -BLADE_TILT - pose.rightPitch() : 0;
        duelist.splay = level ? 0 : 24;
        frame(duelist, pose, ticks);
    }

    /** A spot this far to the boss's left, up and forwards, level so displays there are not turned. */
    private static Location local(Duelist duelist, double left, double up, double forward) {
        double angle = Math.toRadians(duelist.yaw);
        Location at = duelist.mob.getLocation().add(Math.cos(angle) * left - Math.sin(angle) * forward, up,
                Math.sin(angle) * left + Math.cos(angle) * forward);
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private void track(Duelist duelist) {
        if (duelist.mob.getTarget() instanceof Player target && target.getWorld() == duelist.mob.getWorld()) {
            duelist.aim = target.getLocation();
            face(duelist, duelist.aim);
        }
    }

    /** Bobs in the air, streams its cape, circles its gems and clears away old crystals. */
    @Override
    void idle(Body body) {
        Duelist duelist = (Duelist) body;
        int now = Bukkit.getCurrentTick();
        World world = duelist.mob.getWorld();
        boolean dashing = duelist.ticks >= 0
                && (duelist.attack == Attack.SIDESTEP || duelist.attack == Attack.DASH && duelist.ticks >= 18);
        float wanted = dashing ? 60 : 12 + (float) Math.sin(now * 0.12) * 7;
        duelist.sway += Math.clamp(wanted - duelist.sway, -9, 9);
        duelist.orbit = (duelist.orbit + 5) % 360;
        boolean bob = duelist.ticks < 0 && now % 4 == 0;
        if (bob) {
            duelist.lift = HOVER + (float) Math.sin(now * 0.09) * 0.18f;
        }
        for (int i = 0; i < duelist.parts.size() && i < PARTS.size(); i++) {
            Part part = PARTS.get(i);
            if (bob) {
                glide(duelist, i, 4);
            } else if (now % 2 == 0 && (CAPE.containsKey(part) || GEMS.containsKey(part))) {
                glide(duelist, i, 2);
            }
        }
        if (now % 2 == 0) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            mote(local(duelist, random.nextDouble(-0.7, 0.7), random.nextDouble(0.1, 0.6),
                    random.nextDouble(-0.6, 0.4)), random.nextBoolean() ? CRIMSON : WINE, 1.3f);
        }
        if (now % 8 == 0) {
            circle(duelist.mob.getLocation(), 0.9, WINE, 0.9f);
        }
        if (!duelist.crystals.isEmpty() && now >= duelist.crumble) {
            duelist.crystals.forEach(shown -> burst(shown.getLocation().add(0, 0.5, 0), Material.REDSTONE_BLOCK, 10,
                    0.3));
            world.playSound(duelist.crystals.get(0).getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 2, 0.8f);
            clear(duelist);
        }
    }

    /** Right, left, right, then both blades down together. */
    private void slash(Duelist duelist, int tick) {
        Mob mob = duelist.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            move(duelist, RIGHT_BACK, true, 12);
            world.playSound(mob.getLocation(), Sound.ITEM_TRIDENT_RETURN, 2, 1.1f);
        }
        if (tick <= 10) {
            track(duelist);
        }
        if (tick < 14 && tick % 3 == 0) {
            fan(duelist, tick <= 9 ? AMBER : DANGER);
        }
        // Each cut: the tick it lands on, and the wind up for the next follows it.
        if (tick == 14) {
            cut(duelist, RIGHT_CUT, 1);
        } else if (tick == 19) {
            track(duelist);
            move(duelist, LEFT_BACK, true, 4);
            step(duelist);
            fan(duelist, DANGER);
        } else if (tick == 24) {
            cut(duelist, LEFT_CUT, -1);
        } else if (tick == 29) {
            track(duelist);
            move(duelist, RIGHT_BACK, true, 4);
            step(duelist);
            fan(duelist, DANGER);
        } else if (tick == 34) {
            cut(duelist, RIGHT_CUT, 1);
        } else if (tick == 39) {
            track(duelist);
            move(duelist, BOTH_UP, false, 9);
            duelist.lift = HOVER + 0.6f;
            frame(duelist, BOTH_UP, 9);
            world.playSound(mob.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 3, 1.4f);
        } else if (tick > 39 && tick < 50 && tick % 3 == 0) {
            fan(duelist, DANGER);
        } else if (tick == 50) {
            duelist.lift = HOVER;
            move(duelist, BOTH_DOWN, true, 3);
            crescent(duelist, 1);
            crescent(duelist, -1);
            world.playSound(mob.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 3, 0.6f);
            world.playSound(mob.getLocation(), Sound.BLOCK_GLASS_BREAK, 2, 1.0f);
            duelist.struck.clear();
            cone(duelist, damage(mob, DAMAGE) * 0.55);
        }
        if (tick >= 66) {
            duelist.nextSlash = Bukkit.getCurrentTick() + 70;
            done(duelist, 20);
        }
    }

    private void cut(Duelist duelist, Pose pose, int way) {
        Mob mob = duelist.mob;
        move(duelist, pose, true, 3);
        crescent(duelist, way);
        mob.getWorld().playSound(mob.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 3, 1.1f);
        duelist.struck.clear();
        cone(duelist, damage(mob, DAMAGE) * 0.35);
    }

    /** Presses forwards a little between cuts, if there is anyone still ahead. */
    private void step(Duelist duelist) {
        Vector way = duelist.aim.toVector().subtract(duelist.mob.getLocation().toVector()).setY(0);
        if (way.length() > 2.5) {
            duelist.mob.setVelocity(way.normalize().multiply(0.6).setY(0.1));
        }
    }

    private void fan(Duelist duelist, Color colour) {
        Location feet = duelist.mob.getLocation().add(0, 0.15, 0);
        Location last = feet;
        for (int degrees = -80; degrees <= 80; degrees += 20) {
            double angle = Math.toRadians(duelist.yaw + degrees);
            Location at = feet.clone().add(-Math.sin(angle) * SLASH_REACH, 0, Math.cos(angle) * SLASH_REACH);
            line(last, at, colour, 1.2f);
            last = at;
        }
        line(last, feet, colour, 1.2f);
    }

    /** A sweep of light, slanting down one way or the other. */
    private void crescent(Duelist duelist, int way) {
        Mob mob = duelist.mob;
        for (int degrees = -85; degrees <= 85; degrees += 5) {
            double angle = Math.toRadians(duelist.yaw + degrees);
            double thick = 1.7 * Math.cos(Math.toRadians(degrees));
            for (double in = 0; in <= thick; in += 0.4) {
                Location at = mob.getLocation().add(-Math.sin(angle) * (SLASH_REACH - in),
                        2.0 + way * degrees * 0.014, Math.cos(angle) * (SLASH_REACH - in));
                mote(at, in < 0.3 ? PALE : in < 1.0 ? PINK : CRIMSON, 1.5f);
            }
        }
        mob.getWorld().spawnParticle(Particle.SWEEP_ATTACK, local(duelist, 0, 2, 3.5), 3, 1.2, 0.4, 1.2);
    }

    /** Hurts whoever is within reach and in front; each cut can hurt again. */
    private void cone(Duelist duelist, double amount) {
        Mob mob = duelist.mob;
        for (Player player : mob.getWorld().getPlayers()) {
            Vector to = player.getLocation().toVector().subtract(mob.getLocation().toVector());
            double up = to.getY();
            to.setY(0);
            double off = ((yawTo(mob.getLocation(), player.getLocation()) - duelist.yaw) % 360 + 540) % 360 - 180;
            if (canHit(player) && to.length() <= SLASH_REACH + 0.2 && up > -2 && up < 4
                    && (to.length() < 1.6 || Math.abs(off) <= 85) && duelist.struck.add(player.getUniqueId())) {
                player.setNoDamageTicks(0);
                hit(mob, player, amount);
                player.setVelocity(to.lengthSquared() > 0.01 ? to.normalize().multiply(0.35).setY(0.25)
                        : new Vector(0, 0.25, 0));
            }
        }
    }

    /** How far to either side of the line the crystals reach, so far along it. */
    private static double half(double along) {
        return Math.max(0.8, along * Math.tan(Math.toRadians(HALF_ANGLE)));
    }

    /** Rises, drives down, and sends crystals racing out of the floor in front. */
    private void stomp(Duelist duelist, int tick) {
        Mob mob = duelist.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            duelist.lift = HOVER + 1.3f;
            duelist.trail = -20;
            move(duelist, STOMP_UP, false, 16);
            world.playSound(mob.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 3, 0.6f);
        }
        if (tick <= 16) {
            track(duelist);
            duelist.from = mob.getLocation();
            Vector way = duelist.aim.toVector().subtract(duelist.from.toVector()).setY(0);
            duelist.way = way.lengthSquared() > 0.01 ? way.normalize() : new Vector(0, 0, 1);
        }
        Vector side = new Vector(-duelist.way.getZ(), 0, duelist.way.getX());
        if (tick < 28 && tick % 3 == 0) {
            Color colour = tick <= 16 ? AMBER : DANGER;
            Location start = duelist.from.clone().add(0, 0.15, 0);
            Location end = start.clone().add(duelist.way.clone().multiply(LENGTH));
            Location nearLeft = start.clone().add(side.clone().multiply(half(0)));
            Location nearRight = start.clone().subtract(side.clone().multiply(half(0)));
            Location farLeft = end.clone().add(side.clone().multiply(half(LENGTH)));
            Location farRight = end.clone().subtract(side.clone().multiply(half(LENGTH)));
            line(nearLeft, farLeft, colour, 1.4f);
            line(nearRight, farRight, colour, 1.4f);
            line(farLeft, farRight, colour, 1.4f);
        }
        if (tick == 26) {
            duelist.lift = 0.05f;
            duelist.trail = 0;
            move(duelist, STOMP_DOWN, false, 2);
        }
        if (tick == 28) {
            Location feet = mob.getLocation();
            world.spawnParticle(Particle.EXPLOSION, feet, 4, 0.8, 0.2, 0.8);
            burst(feet, Material.REDSTONE_BLOCK, 60, 1.0);
            circle(feet, 1.5, CRIMSON, 2.0f);
            circle(feet, 2.5, PINK, 1.6f);
            world.playSound(feet, Sound.ENTITY_GENERIC_EXPLODE, 2, 0.7f);
            clear(duelist);
            duelist.crumble = Bukkit.getCurrentTick() + 45;
        }
        // A block and a half further every tick.
        if (tick >= 29 && tick <= 35) {
            double far = Math.min(LENGTH, (tick - 28) * 1.5);
            double near = (tick - 29) * 1.5;
            for (double along = near + 0.75; along <= far; along += 0.75) {
                crystal(duelist, along, side);
            }
            Location front = duelist.from.clone().add(duelist.way.clone().multiply(far));
            world.playSound(front, Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 3, 0.6f);
            for (Player player : world.getPlayers()) {
                Vector to = player.getLocation().toVector().subtract(duelist.from.toVector());
                double along = to.getX() * duelist.way.getX() + to.getZ() * duelist.way.getZ();
                double across = Math.abs(to.getX() * side.getX() + to.getZ() * side.getZ());
                if (canHit(player) && along > 0 && along <= far + 0.4 && across <= half(along) + 0.3
                        && to.getY() > -2 && to.getY() < 2.5 && duelist.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE));
                    player.setVelocity(new Vector(0, 0.85, 0));
                }
            }
        }
        if (tick == 40) {
            duelist.lift = HOVER;
            duelist.trail = 8;
            move(duelist, READY, false, 10);
        }
        if (tick >= 52) {
            duelist.nextStomp = Bukkit.getCurrentTick() + 140;
            done(duelist, 20);
        }
    }

    private void crystal(Duelist duelist, double along, Vector side) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Location spot = duelist.from.clone().add(duelist.way.clone().multiply(along))
                .add(side.clone().multiply(random.nextDouble(-0.6, 0.6) * half(along)));
        spot.setYaw(0);
        spot.setPitch(0);
        float tall = (float) (0.9 + along * 0.13 + random.nextDouble(0.5));
        float thick = (float) random.nextDouble(0.3, 0.5);
        Quaternionf lean = new Quaternionf()
                .rotateX((float) random.nextDouble(-0.35, 0.35))
                .rotateZ((float) random.nextDouble(-0.35, 0.35)).rotateY(0.785f);
        Vector3f size = new Vector3f(thick, tall, thick);
        Vector3f corner = lean.transform(new Vector3f(-thick / 2, -0.15f, -thick / 2));
        duelist.crystals.add(spot.getWorld().spawn(spot, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(Material.REDSTONE_BLOCK.createBlockData());
            display.setBrightness(new Display.Brightness(14, 14));
            display.setTransformation(new Transformation(corner, lean, size, new Quaternionf()));
        }));
        burst(spot, Material.REDSTONE_BLOCK, 8, 0.3);
        mote(spot.clone().add(0, tall, 0), PALE, 1.6f);
    }

    /** Streaks along a marked line, cutting everyone on the way. */
    private void dash(Duelist duelist, int tick) {
        Mob mob = duelist.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            duelist.trail = 25;
            move(duelist, CROUCH, true, 12);
            world.playSound(mob.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 1, 1.4f);
        }
        if (tick <= 12) {
            track(duelist);
            duelist.from = mob.getLocation();
            Vector way = duelist.aim.toVector().subtract(duelist.from.toVector()).setY(0);
            duelist.way = way.lengthSquared() > 0.01 ? way.normalize() : new Vector(0, 0, 1);
        }
        if (tick < 20 && tick % 3 == 0) {
            Vector side = new Vector(-duelist.way.getZ(), 0, duelist.way.getX()).multiply(1.8);
            Location start = duelist.from.clone().add(0, 0.15, 0);
            Location end = start.clone().add(duelist.way.clone().multiply(16));
            Color colour = tick <= 12 ? AMBER : DANGER;
            line(start.clone().add(side), end.clone().add(side), colour, 1.3f);
            line(start.clone().subtract(side), end.clone().subtract(side), colour, 1.3f);
        }
        if (tick == 20) {
            duelist.trail = 60;
            move(duelist, LUNGE, true, 2);
            world.playSound(mob.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_3, 2, 1.2f);
        }
        if (tick >= 20 && tick < 31) {
            mob.setVelocity(duelist.way.clone().multiply(1.45).setY(Math.min(0.1, mob.getVelocity().getY())));
            streak(duelist, duelist.way);
            for (Player player : world.getPlayers()) {
                Vector to = player.getLocation().toVector().subtract(mob.getLocation().toVector());
                double up = to.getY();
                to.setY(0);
                if (canHit(player) && to.length() <= 2.3 && up > -2 && up < 4
                        && duelist.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE) * 0.8);
                    player.setVelocity(new Vector(0, 0.5, 0));
                    world.spawnParticle(Particle.SWEEP_ATTACK, player.getLocation().add(0, 1, 0), 1);
                }
            }
        }
        if (tick == 31) {
            mob.setVelocity(new Vector());
        }
        if (tick >= 38) {
            duelist.nextDash = Bukkit.getCurrentTick() + 80;
            // Ready to cut straight away if it has ended beside someone.
            done(duelist, 8);
        }
    }

    /** A quick glide to one side, so it is never where it was. */
    private void sidestep(Duelist duelist, int tick) {
        Mob mob = duelist.mob;
        if (tick == 0) {
            Vector ahead = duelist.aim.toVector().subtract(mob.getLocation().toVector()).setY(0);
            ahead = ahead.lengthSquared() > 0.01 ? ahead.normalize() : new Vector(0, 0, 1);
            double way = ThreadLocalRandom.current().nextBoolean() ? 1 : -1;
            duelist.way = new Vector(-ahead.getZ() * way, 0, ahead.getX() * way).add(ahead.clone().multiply(0.35))
                    .normalize();
            duelist.trail = 30;
            move(duelist, CROUCH, true, 3);
            mob.getWorld().playSound(mob.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 1, 1.8f);
        }
        if (tick >= 2 && tick < 9) {
            mob.setVelocity(duelist.way.clone().multiply(0.9).setY(Math.min(0.1, mob.getVelocity().getY())));
            streak(duelist, duelist.way);
        }
        if (tick == 9) {
            mob.setVelocity(new Vector());
            track(duelist);
        }
        if (tick >= 12) {
            duelist.nextStep = Bukkit.getCurrentTick() + 60;
            done(duelist, 4);
        }
    }

    private void streak(Duelist duelist, Vector way) {
        for (double up = 0.8; up <= 4.6; up += 0.4) {
            for (double behind = 0.6; behind <= 2.6; behind += 1.0) {
                mote(duelist.mob.getLocation().add(-way.getX() * behind, up, -way.getZ() * behind),
                        behind < 1 ? PINK : behind < 2 ? CRIMSON : WINE, 1.9f);
            }
        }
    }

    @Override
    public void run() {
        super.run();
        // Take away anything still out from a boss that has gone.
        duelists.removeIf(duelist -> {
            if (duelist.mob.isValid() && !duelist.mob.isDead()) {
                return false;
            }
            clear(duelist);
            return true;
        });
    }

    @Override
    void cleanUp() {
        duelists.forEach(CrimsonDuelist::clear);
        duelists.clear();
    }

    private static void clear(Duelist duelist) {
        duelist.crystals.forEach(BlockDisplay::remove);
        duelist.crystals.clear();
    }
}
