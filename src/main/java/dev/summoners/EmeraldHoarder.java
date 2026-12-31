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
import org.bukkit.inventory.ItemStack;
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
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The eleventh boss: a bloated, hooded treasure keeper in a purple robe and gold chains, with emeralds growing
 * from its back. It throws emeralds, leaps, and curls into a ball to roll over players.
 */
final class EmeraldHoarder extends BlockBoss {

    static final String NAME = "hoarder";

    private static final double DAMAGE = 34;
    private static final int GEMS = 5;
    private static final int FLIGHT = 22;
    private static final double BLAST = 2.5;
    private static final double WAVE = 9;
    /** The point the whole body turns about when it rolls. */
    private static final float CENTRE = 2.7f;
    /** Degrees turned each step of a roll; a whole number of steps makes a full turn. */
    private static final float ROLL_STEP = 40;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color GOLD = Color.fromRGB(0xFFD23F);
    private static final Color GREEN = Color.fromRGB(0x1FE07A);
    private static final Color DEEP = Color.fromRGB(0x0B7A45);
    private static final Color MINT = Color.fromRGB(0xC9FFE0);

    private static final Set<Part> GLOW = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<Part> BELLY = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<Part> PARTS = build();

    private static final Pose WIND_UP = new Pose(-8, -30, -150, -20, 10, -5);
    private static final Pose THROW = new Pose(14, 25, -60, -10, -10, 5);
    private static final Pose SQUAT = new Pose(16, 0, 20, 25, 20, -25);
    private static final Pose SOAR = new Pose(-10, 0, -150, 25, -150, -25);
    private static final Pose SLAM = new Pose(24, 0, -45, 20, -45, -20);
    private static final Pose CURL = new Pose(20, 0, -55, -30, -55, 30);

    private enum Attack { THROW, LEAP, ROLL }

    private static final class Gem {
        BlockDisplay display;
        Location from;
        Location to;
        int age;
    }

    private static final class Hoarder extends Body {
        Attack attack;
        int nextThrow;
        int nextLeap;
        int nextRoll;
        int rest;
        float roll;
        /** How far it has curled into a ball, from 0 to 1. */
        float tuck;
        int thrown;
        int landed;
        Location aim;
        Location from;
        Vector way;
        final List<Gem> gems = new ArrayList<>();
        final List<BlockDisplay> crystals = new ArrayList<>();
        final Set<UUID> struck = new HashSet<>();

        Hoarder(Mob mob) {
            super(mob);
        }
    }

    private final Set<Hoarder> hoarders = new HashSet<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        Random random = new Random(3);
        Material skin = Material.LIGHT_GRAY_TERRACOTTA;
        Material hand = Material.LIGHT_BLUE_TERRACOTTA;
        Material robe = Material.PURPLE_TERRACOTTA;
        Material deep = Material.PURPLE_CONCRETE;
        Material gold = Material.GOLD_BLOCK;
        Material trim = Material.RAW_GOLD_BLOCK;
        // Short, thick legs.
        for (int side : new int[] {1, -1}) {
            Limb leg = side > 0 ? Limb.LEFT_LEG : Limb.RIGHT_LEG;
            add(parts, leg, hand, side * 0.9f, 0.75f, 0, 0.85f, 0.9f, 0.9f, 0, 0);
            add(parts, leg, hand, side * 0.95f, 0.2f, 0.25f, 1.1f, 0.4f, 1.45f, 0, 0);
            add(parts, leg, gold, side * 0.9f, 0.48f, 0.02f, 0.95f, 0.2f, 1.0f, 0, 0);
        }
        // The robe hanging round the back and sides, hemmed in gold.
        cloth(parts, robe, trim, 0, 1.35f, -1.4f, 3.5f, 1.9f, 0.25f, 12, 0);
        for (int side : new int[] {1, -1}) {
            cloth(parts, robe, trim, side * 1.9f, 1.4f, -0.4f, 0.28f, 1.8f, 1.9f, 0, side * 15);
            cloth(parts, deep, trim, side * 1.4f, 1.25f, 1.05f, 0.85f, 1.45f, 0.2f, -8, side * 20);
        }
        // The great belly and the robed back and shoulders above it.
        for (Part part : rounded(parts, Limb.UPPER, skin, 0, 2.45f, 0.3f, 3.3f, 2.3f, 2.7f)) {
            BELLY.add(part);
        }
        add(parts, Limb.UPPER, Material.BROWN_TERRACOTTA, 0, 2.3f, 1.66f, 0.14f, 0.14f, 0.04f, 0, 45);
        rounded(parts, Limb.UPPER, robe, 0, 3.65f, -0.25f, 3.6f, 1.5f, 2.35f);
        rounded(parts, Limb.UPPER, robe, 0, 2.55f, -0.85f, 3.45f, 2.0f, 1.0f);
        for (int side : new int[] {1, -1}) {
            // The open front of the robe, edged in gold.
            add(parts, Limb.UPPER, robe, side * 1.55f, 2.8f, 0.75f, 0.55f, 1.6f, 1.0f, 0, side * -8);
            add(parts, Limb.UPPER, trim, side * 1.3f, 2.8f, 1.28f, 0.14f, 1.6f, 0.08f, 0, side * -8);
        }
        // A heavy chain belt with a great emerald for a buckle.
        for (int i = -7; i <= 7; i++) {
            float x = i * 0.24f;
            boolean flat = i % 2 == 0;
            add(parts, Limb.UPPER, gold, x, 1.72f + x * x * 0.08f, 1.72f - x * x * 0.14f, 0.28f, flat ? 0.3f : 0.16f,
                    flat ? 0.14f : 0.22f, 0, i * 3);
        }
        add(parts, Limb.UPPER, gold, 0, 1.72f, 1.84f, 0.72f, 0.72f, 0.12f, 0, 45);
        gem(parts, Limb.UPPER, 0, 1.72f, 1.92f, 0.44f, 0.44f, 0.1f);
        // The necklace.
        for (int side : new int[] {1, -1}) {
            for (int i = 0; i <= 7; i++) {
                float t = i / 7f;
                add(parts, Limb.UPPER, gold, side * 1.35f * (1 - t), 4.38f - 1.0f * (float) Math.sin(t * Math.PI / 2),
                        0.55f + 0.95f * t, 0.22f, i % 2 == 0 ? 0.22f : 0.12f, i % 2 == 0 ? 0.14f : 0.22f, 0,
                        side * 35);
            }
        }
        add(parts, Limb.UPPER, gold, 0, 3.2f, 1.62f, 0.45f, 0.6f, 0.1f, 0, 0);
        gem(parts, Limb.UPPER, 0, 3.2f, 1.7f, 0.28f, 0.42f, 0.08f);
        // A hooded head with nothing to see but two green eyes.
        rounded(parts, Limb.UPPER, deep, 0, 4.7f, 0.35f, 1.4f, 1.2f, 1.25f);
        add(parts, Limb.UPPER, Material.BLACK_CONCRETE, 0, 4.64f, 0.99f, 0.9f, 0.72f, 0.04f, 0, 0);
        for (int side : new int[] {1, -1}) {
            Part eye = new Part(Limb.UPPER, Material.EMERALD_BLOCK, side * 0.2f, 4.68f, 1.03f, 0.18f, 0.12f, 0.03f,
                    0, side * 14);
            parts.add(eye);
            GLOW.add(eye);
        }
        // The crown.
        add(parts, Limb.UPPER, gold, 0, 5.4f, 0.35f, 1.0f, 0.22f, 0.9f, 0, 0);
        for (int i = -2; i <= 2; i++) {
            add(parts, Limb.UPPER, gold, i * 0.22f, 5.63f - Math.abs(i) * 0.03f, 0.75f, 0.13f,
                    i % 2 == 0 ? 0.42f : 0.26f, 0.1f, 0, -i * 7);
        }
        gem(parts, Limb.UPPER, 0, 5.4f, 0.82f, 0.16f, 0.16f, 0.06f);
        // Coins heaped on the shoulders.
        for (int i = 0; i < 16; i++) {
            float side = i % 2 == 0 ? 1 : -1;
            add(parts, Limb.UPPER, i % 3 == 0 ? trim : gold, side * (0.8f + random.nextFloat() * 0.8f),
                    4.42f + random.nextFloat() * 0.14f, -0.6f + random.nextFloat() * 1.1f, 0.34f, 0.09f, 0.34f,
                    random.nextFloat() * 24 - 12, random.nextFloat() * 24 - 12);
        }
        // Emeralds bursting out of its back: place, length, thickness and lean.
        float[][] gems = {
                {0, 4.7f, -1.2f, 2.3f, 0.85f, -30, 0}, {0.85f, 4.4f, -1.2f, 1.7f, 0.58f, -38, -28},
                {-0.85f, 4.3f, -1.2f, 1.6f, 0.58f, -38, 32}, {1.55f, 3.7f, -1.05f, 1.15f, 0.42f, -45, -58},
                {-1.55f, 3.8f, -1.05f, 1.2f, 0.42f, -45, 56}, {0.15f, 3.5f, -1.65f, 1.35f, 0.6f, -72, -6},
                {0.95f, 2.8f, -1.5f, 0.9f, 0.36f, -85, -35}, {-0.9f, 2.95f, -1.5f, 1.0f, 0.38f, -82, 32},
                {-0.2f, 2.35f, -1.55f, 0.75f, 0.32f, -100, 10}};
        for (float[] g : gems) {
            Vector3f way = new Quaternionf().rotateX((float) Math.toRadians(g[5]))
                    .rotateZ((float) Math.toRadians(g[6])).transform(new Vector3f(0, 1, 0));
            jewel(parts, g[0], g[1], g[2], g[4], g[3] * 0.72f, g[5], g[6]);
            jewel(parts, g[0] + way.x * g[3] * 0.45f, g[1] + way.y * g[3] * 0.45f, g[2] + way.z * g[3] * 0.45f,
                    g[4] * 0.6f, g[3] * 0.34f, g[5], g[6]);
        }
        // Arms with gold bracers and fat hands.
        for (int side : new int[] {1, -1}) {
            Limb arm = side > 0 ? Limb.LEFT_ARM : Limb.RIGHT_ARM;
            add(parts, arm, robe, side * 2.1f, 3.5f, 0, 0.95f, 1.25f, 1.1f, 0, side * 22);
            add(parts, arm, hand, side * 2.4f, 2.5f, 0.4f, 0.95f, 1.2f, 1.0f, -16, side * 6);
            add(parts, arm, gold, side * 2.37f, 2.75f, 0.33f, 1.15f, 0.24f, 1.2f, -16, side * 6);
            add(parts, arm, trim, side * 2.43f, 2.38f, 0.44f, 1.1f, 0.14f, 1.15f, -16, side * 6);
            add(parts, arm, gold, side * 2.48f, 2.05f, 0.53f, 1.15f, 0.24f, 1.2f, -16, side * 6);
            add(parts, arm, hand, side * 2.55f, 1.55f, 0.72f, 1.05f, 0.65f, 0.95f, 0, 0);
            for (int finger = -1; finger <= 1; finger++) {
                add(parts, arm, hand, side * 2.55f + finger * 0.34f, 1.12f, 0.95f, 0.28f, 0.5f, 0.32f, -20, 0);
            }
            add(parts, arm, hand, side * 1.98f, 1.45f, 0.95f, 0.28f, 0.45f, 0.32f, -20, side * 25);
            gem(parts, arm, side * 3.0f, 2.6f, 0.3f, 0.2f, 0.55f, 0.3f);
        }
        // The sack of treasure in its right fist.
        rounded(parts, Limb.RIGHT_ARM, Material.BROWN_WOOL, -2.6f, 0.95f, 1.4f, 1.35f, 1.25f, 1.25f);
        add(parts, Limb.RIGHT_ARM, Material.BROWN_TERRACOTTA, -2.58f, 1.7f, 1.2f, 0.55f, 0.4f, 0.55f, -20, 0);
        add(parts, Limb.RIGHT_ARM, gold, -2.58f, 1.62f, 1.23f, 0.66f, 0.1f, 0.66f, -20, 0);
        for (int i = 0; i < 4; i++) {
            add(parts, Limb.RIGHT_ARM, gold, -2.85f + i * 0.18f, 0.85f + (i % 2) * 0.3f, 2.04f, 0.24f, 0.24f, 0.05f, 0,
                    i * 30);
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

    /** Three crossed boxes, which together look far rounder than one. */
    private static List<Part> rounded(List<Part> parts, Limb limb, Material block, float x, float y, float z,
                                      float wide, float tall, float deep) {
        return List.of(
                add(parts, limb, block, x, y, z, wide, tall * 0.7f, deep * 0.72f, 0, 0),
                add(parts, limb, block, x, y, z, wide * 0.72f, tall, deep * 0.7f, 0, 0),
                add(parts, limb, block, x, y, z, wide * 0.74f, tall * 0.72f, deep, 0, 0),
                add(parts, limb, block, x, y, z, wide * 0.88f, tall * 0.86f, deep * 0.86f, 0, 0));
    }

    /** A panel of robe with a gold hem along its bottom. */
    private static void cloth(List<Part> parts, Material cloth, Material hem, float x, float y, float z, float wide,
                              float tall, float deep, float tiltX, float tiltZ) {
        add(parts, Limb.BODY, cloth, x, y, z, wide, tall, deep, tiltX, tiltZ);
        Vector3f down = new Quaternionf().rotateX((float) Math.toRadians(tiltX))
                .rotateZ((float) Math.toRadians(tiltZ)).transform(new Vector3f(0, -tall / 2, 0));
        add(parts, Limb.BODY, hem, x + down.x, y + down.y, z + down.z, wide + 0.04f, 0.14f, deep + 0.04f, tiltX,
                tiltZ);
    }

    private static void gem(List<Part> parts, Limb limb, float x, float y, float z, float wide, float tall,
                            float deep) {
        GLOW.add(add(parts, limb, Material.EMERALD_BLOCK, x, y, z, wide, tall, deep, 0, 45));
    }

    private static void jewel(List<Part> parts, float x, float y, float z, float thick, float length, float tiltX,
                              float tiltZ) {
        GLOW.add(add(parts, Limb.UPPER, Material.EMERALD_BLOCK, x, y, z, thick, length, thick, tiltX, tiltZ));
    }

    @Override
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
        Hoarder hoarder = (Hoarder) body;
        if (hoarder.tuck == 0 && hoarder.roll == 0) {
            return;
        }
        Vector3f centre = new Vector3f(0, CENTRE, 0);
        Vector3f half = new Vector3f(part.wide() / 2, part.tall() / 2, part.deep() / 2);
        Vector3f middle = turn.transform(new Vector3f(half)).add(corner);
        // Arms, legs and robe are drawn in towards the middle as it curls up.
        float draw = part.limb() == Limb.UPPER ? 0.12f : 0.3f;
        Vector3f drawn = new Vector3f(middle).sub(centre).mul(1 - draw * hoarder.tuck).add(centre);
        corner.add(drawn.sub(middle));
        Quaternionf over = new Quaternionf().rotateX((float) Math.toRadians(hoarder.roll));
        over.transform(corner.sub(centre)).add(centre);
        turn.premul(over);
    }

    /** The belly swells as it breathes. */
    @Override
    void resize(Body body, Part part, Vector3f corner, Quaternionf turn, Vector3f size) {
        if (!BELLY.contains(part)) {
            return;
        }
        float swell = (float) Math.sin(Bukkit.getCurrentTick() * 0.12) * 0.02f;
        Vector3f grow = new Vector3f(size).mul(swell);
        corner.sub(turn.transform(new Vector3f(grow).mul(0.5f)));
        size.add(grow);
    }

    @Override
    void style(BlockDisplay display, Part part) {
        if (GLOW.contains(part)) {
            display.setBrightness(new Display.Brightness(14, 14));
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
        return 1.15f;
    }

    @Override
    float shoulderHeight() {
        return 3.85f;
    }

    @Override
    float armX() {
        return 1.9f;
    }

    @Override
    Body newBody(Mob mob) {
        Hoarder hoarder = new Hoarder(mob);
        int now = Bukkit.getCurrentTick();
        hoarder.nextThrow = now + 40;
        hoarder.nextRoll = now + 110;
        hoarder.nextLeap = now + 180;
        hoarders.add(hoarder);
        return hoarder;
    }

    @Override
    boolean choose(Body body, Player target) {
        Hoarder hoarder = (Hoarder) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(hoarder.mob.getLocation());
        boolean sees = hoarder.mob.hasLineOfSight(target);
        if (now < hoarder.rest) {
            return false;
        }
        if (distance <= 16 && now >= hoarder.nextLeap) {
            hoarder.attack = Attack.LEAP;
        } else if (distance > 5 && distance <= 24 && sees && now >= hoarder.nextRoll) {
            hoarder.attack = Attack.ROLL;
        } else if (distance <= 28 && sees && now >= hoarder.nextThrow) {
            hoarder.attack = Attack.THROW;
        } else {
            return false;
        }
        hoarder.struck.clear();
        hoarder.aim = target.getLocation();
        hoarder.thrown = 0;
        hoarder.landed = 0;
        hoarder.way = null;
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Hoarder hoarder = (Hoarder) body;
        switch (hoarder.attack) {
            case THROW -> throwGems(hoarder, tick);
            case LEAP -> leap(hoarder, tick);
            case ROLL -> roll(hoarder, tick);
        }
    }

    private void done(Hoarder hoarder) {
        hoarder.tuck = 0;
        hoarder.roll = 0;
        hoarder.rest = Bukkit.getCurrentTick() + 25;
        finish(hoarder);
    }

    /** Breathes, sheds coins and flies the emeralds still in the air. */
    @Override
    void idle(Body body) {
        Hoarder hoarder = (Hoarder) body;
        int now = Bukkit.getCurrentTick();
        World world = hoarder.mob.getWorld();
        if (now % 5 == 0 && hoarder.tuck == 0) {
            for (int i = 0; i < hoarder.parts.size() && i < PARTS.size(); i++) {
                if (BELLY.contains(PARTS.get(i))) {
                    glide(hoarder, i, 5);
                }
            }
        }
        if (now % 6 == 0) {
            Location sack = local(hoarder, -2.6, 0.9, 1.4);
            coins(sack, 2, 0.3, 0.02);
            ThreadLocalRandom random = ThreadLocalRandom.current();
            mote(local(hoarder, random.nextDouble(-1.6, 1.6), random.nextDouble(3.5, 6), -1.6), MINT, 0.9f);
        }
        for (Iterator<Gem> it = hoarder.gems.iterator(); it.hasNext(); ) {
            Gem gem = it.next();
            if (fly(hoarder, gem)) {
                gem.display.remove();
                it.remove();
            }
        }
    }

    private static void coins(Location at, int count, double spread, double speed) {
        at.getWorld().spawnParticle(Particle.ITEM, at, count, spread, spread, spread, speed,
                new ItemStack(Material.GOLD_NUGGET));
    }

    /** A spot this far to the boss's left, up and forwards, level so displays there are not turned. */
    private static Location local(Hoarder hoarder, double left, double up, double forward) {
        double angle = Math.toRadians(hoarder.yaw);
        Location at = hoarder.mob.getLocation().add(Math.cos(angle) * left - Math.sin(angle) * forward, up,
                Math.sin(angle) * left + Math.cos(angle) * forward);
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private void track(Hoarder hoarder) {
        if (hoarder.mob.getTarget() instanceof Player target && target.getWorld() == hoarder.mob.getWorld()) {
            hoarder.aim = target.getLocation();
            face(hoarder, hoarder.aim);
        }
    }

    /** Five great emeralds, lobbed one after another. */
    private void throwGems(Hoarder hoarder, int tick) {
        World world = hoarder.mob.getWorld();
        int beat = tick % 12;
        if (tick / 12 < GEMS) {
            if (beat == 0) {
                frame(hoarder, WIND_UP, 7);
                world.playSound(hoarder.mob.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 3,
                        0.6f + tick * 0.01f);
            }
            if (beat < 8) {
                track(hoarder);
                // The emerald gathering above its hand.
                Location held = local(hoarder, 2.2, 6.0, 0.4);
                for (int i = 0; i < 6; i++) {
                    double angle = i * Math.PI / 3 + tick * 0.5;
                    double reach = 1.3 - beat * 0.14;
                    mote(held.clone().add(Math.cos(angle) * reach, Math.sin(angle) * reach, 0), GREEN, 1.6f);
                }
            }
            if (beat == 8) {
                frame(hoarder, THROW, 3);
            }
            if (beat == 9) {
                lob(hoarder, hoarder.thrown++);
            }
        }
        if (tick >= GEMS * 12 + 10) {
            hoarder.nextThrow = Bukkit.getCurrentTick() + 90;
            done(hoarder);
        }
    }

    private void lob(Hoarder hoarder, int number) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Gem gem = new Gem();
        gem.from = local(hoarder, 2.0, 5.2, 1.2);
        gem.to = hoarder.aim.clone().add(0, 0.3, 0);
        gem.to.setYaw(0);
        gem.to.setPitch(0);
        if (number % 2 == 1) {
            gem.to.add(random.nextDouble(-3, 3), 0, random.nextDouble(-3, 3));
        }
        gem.display = gem.from.getWorld().spawn(gem.from, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(Material.EMERALD_BLOCK.createBlockData());
            display.setBrightness(new Display.Brightness(15, 15));
            display.setTeleportDuration(1);
            // Stood on a corner, so it shows as a cut stone and tumbles well.
            Quaternionf cut = new Quaternionf().rotateX(0.785f).rotateZ(0.615f);
            Vector3f size = new Vector3f(0.85f);
            display.setTransformation(new Transformation(cut.transform(new Vector3f(size).mul(-0.5f)), cut, size,
                    new Quaternionf()));
        });
        hoarder.gems.add(gem);
        gem.from.getWorld().playSound(gem.from, Sound.ENTITY_BREEZE_SHOOT, 2, 0.8f);
    }

    private boolean fly(Hoarder hoarder, Gem gem) {
        double along = Math.min(1, (double) ++gem.age / FLIGHT);
        Location at = gem.from.clone().add(gem.to.toVector().subtract(gem.from.toVector()).multiply(along));
        at.add(0, Math.sin(Math.PI * along) * 3, 0);
        at.setYaw(gem.age * 30 % 360);
        gem.display.teleport(at);
        World world = at.getWorld();
        mote(at, GREEN, 2.0f);
        mote(at.clone().add(0, -0.2, 0), DEEP, 1.4f);
        Location spot = gem.to.clone().subtract(0, 0.3, 0);
        if (gem.age % 3 == 1) {
            circle(spot, BLAST, along < 0.65 ? AMBER : DANGER, 1.2f);
        }
        boolean touched = world.getPlayers().stream().anyMatch(player -> canHit(player)
                && player.getLocation().add(0, 1, 0).distanceSquared(at) < 1.4 * 1.4);
        if (along < 1 && !touched) {
            return false;
        }
        burst(at, Material.EMERALD_BLOCK, 50, 0.6);
        world.spawnParticle(Particle.EXPLOSION, at, 2, 0.4, 0.2, 0.4);
        circle(spot, BLAST, GREEN, 2.0f);
        for (int i = 0; i < 24; i++) {
            double angle = i * Math.PI / 12;
            line(at, at.clone().add(Math.cos(angle) * BLAST, i % 3 * 0.5, Math.sin(angle) * BLAST),
                    i % 2 == 0 ? GREEN : MINT, 1.0f);
        }
        world.playSound(at, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 3, 0.6f);
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 1.4f);
        for (Player player : world.getPlayers()) {
            if (canHit(player) && player.getLocation().add(0, 0.8, 0).distanceSquared(at) <= BLAST * BLAST) {
                hit(hoarder.mob, player, damage(hoarder.mob, DAMAGE) * 0.6);
                player.setNoDamageTicks(0);
            }
        }
        return true;
    }

    /** Heaves itself into the air and comes down in a burst of gold and emerald. */
    private void leap(Hoarder hoarder, int tick) {
        Mob mob = hoarder.mob;
        World world = mob.getWorld();
        if (hoarder.landed == 0) {
            if (tick == 0) {
                frame(hoarder, SQUAT, 16);
                world.playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 2, 0.5f);
            }
            if (tick <= 18) {
                track(hoarder);
            }
            if (tick % 3 == 0) {
                Color colour = tick <= 18 ? AMBER : DANGER;
                circle(hoarder.aim, WAVE, colour, 1.3f);
                circle(hoarder.aim, 3.0, colour, 1.5f);
            }
            if (tick == 24) {
                frame(hoarder, SOAR, 8);
                Vector way = hoarder.aim.toVector().subtract(mob.getLocation().toVector()).setY(0);
                double speed = Math.min(1.5, way.length() / 9.5);
                Vector jump = way.lengthSquared() > 0.01 ? way.normalize().multiply(speed) : new Vector();
                mob.setVelocity(jump.setY(0.95));
                world.playSound(mob.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 1.2f);
            }
            if (tick > 24) {
                coins(mob.getLocation().add(0, 2, 0), 6, 1.4, 0.05);
            }
            if (tick > 30 && mob.isOnGround() || tick >= 72) {
                hoarder.landed = tick;
                hoarder.from = mob.getLocation();
                hoarder.from.setYaw(0);
                hoarder.from.setPitch(0);
                mob.setVelocity(new Vector());
                frame(hoarder, SLAM, 2);
                slam(hoarder);
            }
            return;
        }
        int after = tick - hoarder.landed;
        if (after % 2 == 0 && after / 2 < WAVE) {
            double radius = after / 2 + 1.5;
            circle(hoarder.from, radius, GOLD, 2.4f);
            circle(hoarder.from.clone().add(0, 0.45, 0), radius, GREEN, 1.7f);
            for (int degrees = 0; degrees < 360; degrees += 30) {
                double angle = Math.toRadians(degrees);
                Location at = hoarder.from.clone().add(Math.cos(angle) * radius, 0.2, Math.sin(angle) * radius);
                burst(at, Material.GOLD_BLOCK, 3, 0.15);
            }
            for (Player player : world.getPlayers()) {
                Location at = player.getLocation();
                double far = Math.hypot(at.getX() - hoarder.from.getX(), at.getZ() - hoarder.from.getZ());
                double up = at.getY() - hoarder.from.getY();
                if (canHit(player) && far <= radius + 0.3 && far > radius - 1.3 && up > -1.5 && up < 0.8
                        && hoarder.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE));
                    Vector away = at.toVector().subtract(hoarder.from.toVector()).setY(0);
                    player.setVelocity((away.lengthSquared() > 0.01 ? away.normalize().multiply(0.9)
                            : new Vector()).setY(0.6));
                }
            }
        }
        if (after == 24) {
            hoarder.crystals.forEach(shown -> burst(shown.getLocation(), Material.EMERALD_BLOCK, 16, 0.4));
            clearCrystals(hoarder);
        }
        if (after >= 32) {
            hoarder.nextLeap = Bukkit.getCurrentTick() + 200;
            done(hoarder);
        }
    }

    private void slam(Hoarder hoarder) {
        Location at = hoarder.from.clone().add(0, 0.5, 0);
        World world = at.getWorld();
        world.spawnParticle(Particle.EXPLOSION, at, 9, 2, 0.3, 2, 0, null, true);
        coins(at, 150, 1.5, 0.35);
        burst(at, Material.GOLD_BLOCK, 100, 1.8);
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 3, 0.5f);
        world.playSound(at, Sound.BLOCK_CHAIN_BREAK, 3, 0.5f);
        // Emeralds stand up out of the floor round it for a moment.
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            float tall = i % 2 == 0 ? 2.2f : 1.4f;
            Location spot = hoarder.from.clone().add(Math.cos(angle) * 3.4, 0, Math.sin(angle) * 3.4);
            Quaternionf lean = new Quaternionf().rotateY((float) -angle).rotateZ(-0.35f).rotateY(0.785f);
            Vector3f size = new Vector3f(0.45f, tall, 0.45f);
            Vector3f corner = lean.transform(new Vector3f(-0.225f, 0, -0.225f));
            hoarder.crystals.add(world.spawn(spot, BlockDisplay.class, display -> {
                display.setPersistent(false);
                display.setBlock(Material.EMERALD_BLOCK.createBlockData());
                display.setBrightness(new Display.Brightness(14, 14));
                display.setTransformation(new Transformation(corner, lean, size, new Quaternionf()));
            }));
        }
    }

    /** Curls into a ball, spins up on the spot and then rolls down a marked lane. */
    private void roll(Hoarder hoarder, int tick) {
        Mob mob = hoarder.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            frame(hoarder, CURL, 10);
            world.playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 2, 0.8f);
        }
        if (tick <= 22) {
            track(hoarder);
            hoarder.from = mob.getLocation();
            Vector way = hoarder.aim.toVector().subtract(hoarder.from.toVector()).setY(0);
            hoarder.way = way.lengthSquared() > 0.01 ? way.normalize() : new Vector(0, 0, 1);
        }
        boolean rolling = tick >= 34 && hoarder.landed == 0;
        if (tick < 34 && tick % 3 == 0) {
            Vector side = new Vector(-hoarder.way.getZ(), 0, hoarder.way.getX()).multiply(3);
            Location start = hoarder.from.clone().add(0, 0.15, 0);
            Location end = start.clone().add(hoarder.way.clone().multiply(22));
            Color colour = tick <= 22 ? AMBER : DANGER;
            line(start.clone().add(side), end.clone().add(side), colour, 1.5f);
            line(start.clone().subtract(side), end.clone().subtract(side), colour, 1.5f);
        }
        if (tick >= 12 && tick % 2 == 0 && hoarder.landed == 0) {
            // Turns on the spot first, gathering itself.
            hoarder.tuck = Math.min(1, hoarder.tuck + 0.2f);
            if (rolling || tick >= 20) {
                hoarder.roll = (hoarder.roll + ROLL_STEP) % 360;
            }
            frame(hoarder, CURL, 2);
            coins(mob.getLocation().add(0, 0.4, 0), 6, 1.2, 0.1);
            world.playSound(mob.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 2, rolling ? 0.6f : 0.5f + tick * 0.02f);
        }
        if (rolling) {
            mob.setVelocity(hoarder.way.clone().multiply(0.8).setY(Math.min(0.2, mob.getVelocity().getY())));
            burst(mob.getLocation().add(0, 0.3, 0), Material.GOLD_BLOCK, 14, 1.6);
            for (double up = 0.6; up <= 4.5; up += 0.7) {
                double behind = 2.6;
                mote(mob.getLocation().add(-hoarder.way.getX() * behind, up, -hoarder.way.getZ() * behind),
                        up % 1.4 < 0.7 ? GOLD : GREEN, 2.2f);
            }
            for (Player player : world.getPlayers()) {
                Vector to = player.getLocation().toVector().subtract(mob.getLocation().toVector());
                double up = to.getY();
                to.setY(0);
                if (canHit(player) && to.length() <= 3.2 && up > -2 && up < 5
                        && hoarder.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE) * 0.9);
                    player.setVelocity(hoarder.way.clone().multiply(1.2).setY(0.8));
                }
            }
            // Stops at the end of the lane, or against whatever is in the way.
            double gone = Math.hypot(mob.getLocation().getX() - hoarder.from.getX(),
                    mob.getLocation().getZ() - hoarder.from.getZ());
            boolean stuck = tick > 40 && Math.hypot(mob.getVelocity().getX(), mob.getVelocity().getZ()) < 0.05;
            if (gone >= 22 || stuck || tick >= 66) {
                hoarder.landed = tick;
                mob.setVelocity(new Vector());
                world.spawnParticle(Particle.EXPLOSION, mob.getLocation().add(0, 1, 0), 4, 1.5, 0.5, 1.5);
                world.playSound(mob.getLocation(), Sound.BLOCK_ANVIL_LAND, 2, 0.5f);
            }
        }
        // Rolls on round to upright before it uncurls.
        if (hoarder.landed > 0 && tick % 2 == 0 && hoarder.roll != 0) {
            hoarder.roll = (hoarder.roll + ROLL_STEP) % 360;
            frame(hoarder, CURL, 2);
        }
        if (hoarder.landed > 0 && tick >= hoarder.landed + 20 && hoarder.roll == 0) {
            hoarder.nextRoll = Bukkit.getCurrentTick() + 180;
            done(hoarder);
        }
    }

    @Override
    public void run() {
        super.run();
        // Take away anything still out from a boss that has gone.
        hoarders.removeIf(hoarder -> {
            if (hoarder.mob.isValid() && !hoarder.mob.isDead()) {
                return false;
            }
            clear(hoarder);
            return true;
        });
    }

    @Override
    void cleanUp() {
        hoarders.forEach(EmeraldHoarder::clear);
        hoarders.clear();
    }

    private static void clear(Hoarder hoarder) {
        hoarder.gems.forEach(gem -> gem.display.remove());
        hoarder.gems.clear();
        clearCrystals(hoarder);
    }

    private static void clearCrystals(Hoarder hoarder) {
        hoarder.crystals.forEach(BlockDisplay::remove);
        hoarder.crystals.clear();
    }
}
