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
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The tenth boss: a tall knight of black glass with purple cracks, a tattered cape and a jagged blade. It
 * slashes, throws shards, dashes through players and drives its sword into the ground to make shards rain.
 */
final class NightglassKnight extends BlockBoss {

    static final String NAME = "nightglass";

    private static final double DAMAGE = 32;
    private static final double SLASH_REACH = 5.5;
    private static final double STAB_RADIUS = 4;
    private static final int RAIN = 90;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color VIOLET = Color.fromRGB(0xA235FF);
    private static final Color DEEP = Color.fromRGB(0x4A0E8F);
    private static final Color LILAC = Color.fromRGB(0xE6C4FF);

    private static final Set<Part> SWORD = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<Part> GLOW = Collections.newSetFromMap(new IdentityHashMap<>());
    /** The strips of the cape, and how freely each one swings. */
    private static final Map<Part, Float> CAPE = new IdentityHashMap<>();
    /** Splinters of glass hanging round it, and where round the circle each one starts. */
    private static final Map<Part, Float> SHARDS = new IdentityHashMap<>();
    private static final Vector3f HAND = new Vector3f(-1.55f, 2.45f, 0.35f);
    private static final float BLADE_TILT = 25;
    private static final List<Part> PARTS = build();

    private static final Pose SLASH_BACK = new Pose(5, -45, -15, 15, -75, -75);
    private static final Pose SLASH_MID = new Pose(12, 0, 5, 5, -85, 0);
    private static final Pose SLASH_THROUGH = new Pose(18, 45, 25, -10, -75, 70);
    private static final Pose AIM = new Pose(-8, -30, -110, -40, 15, -15);
    private static final Pose FLING = new Pose(10, 20, -85, 5, 25, -15);
    private static final Pose CROUCH = new Pose(30, -35, -30, 15, 35, -30);
    private static final Pose LUNGE = new Pose(35, 0, 40, 25, -80, -40);
    private static final Pose CUT = new Pose(20, 45, 35, 20, -80, 70);
    private static final Pose STAB_UP = new Pose(-12, 0, -140, -35, -150, 25);
    private static final Pose STAB_DOWN = new Pose(28, 0, -60, -40, -75, 30);

    private enum Attack { SLASH, SHARDS, DASH, RUIN }

    /** A shard in flight, or falling. */
    private static final class Shard {
        BlockDisplay display;
        Location at;
        /** How far it goes each tick, or for a falling one the spot it is falling on. */
        Vector way;
        Location spot;
        int age;
    }

    private static final class Knight extends Body {
        Attack attack;
        int nextSlash;
        int nextShards;
        int nextDash;
        int nextRuin;
        int rest;
        /** How far the sword is turned in the hand, in degrees. */
        float grip;
        float sway = 8;
        float orbit;
        int rainEnds;
        Location aim;
        Location from;
        Vector way;
        final List<Shard> shards = new ArrayList<>();
        final List<BlockDisplay> crystals = new ArrayList<>();
        final Set<UUID> struck = new HashSet<>();

        Knight(Mob mob) {
            super(mob);
        }
    }

    private final Set<Knight> knights = new HashSet<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        Material glass = Material.OBSIDIAN;
        Material black = Material.BLACK_CONCRETE;
        Material plate = Material.POLISHED_BLACKSTONE;
        for (int side : new int[] {1, -1}) {
            Limb leg = side > 0 ? Limb.LEFT_LEG : Limb.RIGHT_LEG;
            add(parts, leg, black, side * 0.45f, 2.05f, 0, 0.45f, 0.95f, 0.5f, 0, side * 6);
            add(parts, leg, glass, side * 0.55f, 1.45f, 0.1f, 0.55f, 0.45f, 0.6f, 0, 45);
            add(parts, leg, plate, side * 0.6f, 0.8f, 0, 0.5f, 1.2f, 0.55f, 0, side * 4);
            add(parts, leg, glass, side * 0.65f, 0.17f, 0.2f, 0.65f, 0.34f, 1.1f, 0, 0);
            glow(parts, leg, side * 0.6f, 0.95f, 0.3f, 0.07f, 0.75f, side * 16);
            glow(parts, leg, side * 0.48f, 2.1f, 0.27f, 0.06f, 0.6f, side * -22);
        }
        add(parts, Limb.BODY, plate, 0, 2.55f, 0, 1.15f, 0.35f, 0.75f, 0, 0);
        // The long tabard hanging in front.
        add(parts, Limb.BODY, black, 0, 1.9f, 0.4f, 0.55f, 1.2f, 0.08f, 0, 0);
        add(parts, Limb.BODY, black, 0, 1.25f, 0.4f, 0.36f, 0.36f, 0.08f, 0, 45);
        // A narrow waist rising to broad, sharp shoulders.
        add(parts, Limb.UPPER, black, 0, 2.95f, 0, 0.9f, 0.55f, 0.65f, 0, 0);
        add(parts, Limb.UPPER, glass, 0, 3.55f, 0, 1.45f, 0.75f, 0.9f, 0, 0);
        add(parts, Limb.UPPER, plate, 0, 4.1f, 0, 1.9f, 0.6f, 1.0f, 0, 0);
        add(parts, Limb.UPPER, glass, 0, 3.75f, 0.45f, 0.7f, 0.7f, 0.16f, 0, 45);
        glow(parts, Limb.UPPER, -0.3f, 3.95f, 0.56f, 0.07f, 0.8f, 42);
        glow(parts, Limb.UPPER, 0.3f, 3.95f, 0.56f, 0.07f, 0.8f, -42);
        glow(parts, Limb.UPPER, 0, 3.3f, 0.52f, 0.06f, 0.65f, 8);
        // The hood round its neck.
        add(parts, Limb.UPPER, black, 0, 4.5f, 0, 1.25f, 0.3f, 1.05f, 0, 0);
        for (int side : new int[] {1, -1}) {
            add(parts, Limb.UPPER, glass, side * 1.15f, 4.4f, 0, 0.9f, 0.65f, 1.05f, 0, -side * 25);
            add(parts, Limb.UPPER, plate, side * 1.45f, 4.75f, 0, 0.35f, 0.75f, 0.4f, 0, -side * 42);
            add(parts, Limb.UPPER, plate, side * 1.05f, 4.9f, -0.2f, 0.22f, 0.55f, 0.25f, 0, -side * 18);
            glow(parts, Limb.UPPER, side * 1.2f, 4.35f, 0.55f, 0.06f, 0.55f, side * 50);
        }
        // The helm: a crest, two horns and a glowing Y of a visor.
        add(parts, Limb.UPPER, glass, 0, 5.0f, 0.05f, 0.75f, 0.8f, 0.75f, 0, 0);
        add(parts, Limb.UPPER, plate, 0, 5.5f, 0.05f, 0.5f, 0.3f, 0.55f, 0, 0);
        add(parts, Limb.UPPER, glass, 0, 5.8f, 0.05f, 0.2f, 0.5f, 0.3f, 0, 0);
        add(parts, Limb.UPPER, black, 0, 6.12f, 0.05f, 0.08f, 0.3f, 0.12f, 0, 0);
        for (int side : new int[] {1, -1}) {
            add(parts, Limb.UPPER, plate, side * 0.45f, 5.45f, 0, 0.15f, 0.7f, 0.2f, 0, -side * 24);
            glow(parts, Limb.UPPER, side * 0.14f, 5.1f, 0.44f, 0.09f, 0.34f, side * 55);
        }
        glow(parts, Limb.UPPER, 0, 4.86f, 0.44f, 0.09f, 0.32f, 0);
        // Arms. The right one holds the blade.
        for (int side : new int[] {1, -1}) {
            Limb arm = side > 0 ? Limb.LEFT_ARM : Limb.RIGHT_ARM;
            add(parts, arm, black, side * 1.4f, 3.75f, 0, 0.4f, 0.9f, 0.45f, 0, side * 10);
            add(parts, arm, glass, side * 1.52f, 3.0f, 0.15f, 0.55f, 0.9f, 0.6f, -12, 0);
            add(parts, arm, plate, side * 1.55f, 2.45f, 0.35f, 0.45f, 0.45f, 0.5f, 0, 0);
            add(parts, arm, glass, side * 1.75f, 3.35f, 0.05f, 0.18f, 0.5f, 0.25f, 0, -side * 35);
            glow(parts, arm, side * 1.52f, 3.0f, 0.47f, 0.06f, 0.65f, side * -18);
        }
        sword(parts);
        // The cape: ragged strips of different lengths.
        float[] lengths = {2.6f, 3.5f, 3.0f, 3.9f, 3.2f, 3.7f, 2.7f};
        for (int i = 0; i < lengths.length; i++) {
            float x = (i - 3) * 0.38f;
            float length = lengths[i];
            Part strip = new Part(Limb.UPPER, i % 2 == 0 ? Material.BLACK_WOOL : black, x, 4.4f - length / 2,
                    -0.62f - (i % 2) * 0.05f, 0.42f, length, 0.07f, 0, -x * 6);
            parts.add(strip);
            float loose = 0.8f + (i % 3) * 0.18f;
            CAPE.put(strip, loose);
            Part rag = new Part(Limb.UPPER, black, x * 1.12f, 4.4f - length - 0.12f, -0.64f, 0.22f, 0.4f, 0.06f, 0,
                    -x * 14 + (i % 2 == 0 ? 12 : -12));
            parts.add(rag);
            CAPE.put(rag, loose);
        }
        for (int i = 0; i < 9; i++) {
            Part shard = new Part(Limb.BODY, i % 3 == 0 ? Material.AMETHYST_BLOCK : glass, 0,
                    1.4f + (i * 7 % 9) * 0.55f, 2.3f + (i % 3) * 0.3f, 0.13f, 0.34f, 0.13f, 0, i % 2 == 0 ? 25 : -25);
            parts.add(shard);
            SHARDS.put(shard, i * 40f);
            if (i % 3 == 0) {
                GLOW.add(shard);
            }
        }
        // Not copied, so that each block keeps its own place in the maps above.
        return Collections.unmodifiableList(parts);
    }

    /** A long jagged blade running forwards and down from the right hand, lit along its edge. */
    private static void sword(List<Part> parts) {
        // distance from the hand, depth of the blade there, length of the piece
        float[][] pieces = {{0.9f, 0.62f, 0.85f}, {1.7f, 0.78f, 0.85f}, {2.5f, 0.68f, 0.85f},
                {3.25f, 0.52f, 0.75f}, {3.9f, 0.3f, 0.65f}};
        held(parts, Material.BLACK_CONCRETE, -0.25f, 0, 0.16f, 0.18f, 0.7f, 0, false);
        held(parts, Material.OBSIDIAN, 0.32f, 0, 0.24f, 0.95f, 0.22f, 0, false);
        for (int i = 0; i < pieces.length; i++) {
            float far = pieces[i][0];
            float deep = pieces[i][1];
            held(parts, Material.OBSIDIAN, far, 0, 0.14f, deep, pieces[i][2], 0, false);
            held(parts, Material.AMETHYST_BLOCK, far, -deep / 2, 0.08f, 0.12f, pieces[i][2], 0, true);
            // Teeth along the back.
            held(parts, Material.OBSIDIAN, far + 0.15f, deep / 2 + 0.08f, 0.1f, 0.16f, 0.45f, 28, false);
        }
        held(parts, Material.AMETHYST_BLOCK, 4.35f, -0.04f, 0.08f, 0.1f, 0.4f, -12, true);
    }

    /** A piece of the sword, so far along the blade and so far above its middle line. */
    private static void held(List<Part> parts, Material block, float far, float above, float wide, float tall,
                             float deep, float tooth, boolean lit) {
        double tilt = Math.toRadians(BLADE_TILT);
        float y = HAND.y - (float) Math.sin(tilt) * far + (float) Math.cos(tilt) * above;
        float z = HAND.z + (float) Math.cos(tilt) * far + (float) Math.sin(tilt) * above;
        Part part = new Part(Limb.RIGHT_ARM, block, HAND.x, y, z, wide, tall, deep, BLADE_TILT - tooth, 0);
        parts.add(part);
        SWORD.add(part);
        if (lit) {
            GLOW.add(part);
        }
    }

    private static void add(List<Part> parts, Limb limb, Material block, float x, float y, float z, float wide,
                            float tall, float deep, float tiltX, float tiltZ) {
        parts.add(new Part(limb, block, x, y, z, wide, tall, deep, tiltX, tiltZ));
    }

    /** A purple crack. */
    private static void glow(List<Part> parts, Limb limb, float x, float y, float z, float wide, float tall,
                             float tiltZ) {
        Part part = new Part(limb, Material.AMETHYST_BLOCK, x, y, z, wide, tall, 0.05f, 0, tiltZ);
        parts.add(part);
        GLOW.add(part);
    }

    @Override
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
        Knight knight = (Knight) body;
        Pose pose = body.pose;
        Float loose = CAPE.get(part);
        Float place = SHARDS.get(part);
        if (place != null) {
            Quaternionf round = new Quaternionf().rotateY((float) Math.toRadians(place + knight.orbit));
            round.transform(corner);
            turn.premul(round);
            return;
        }
        if (loose == null && !SWORD.contains(part)) {
            return;
        }
        Quaternionf lean = new Quaternionf().rotateY((float) Math.toRadians(pose.twist()))
                .rotateX((float) Math.toRadians(pose.lean()));
        Vector3f hips = new Vector3f(0, hipHeight() + 0.2f, 0);
        Vector3f pivot;
        Quaternionf frame = new Quaternionf(lean);
        float angle;
        if (loose != null) {
            pivot = new Vector3f(0, 4.4f, -0.55f);
            angle = knight.sway * loose;
        } else {
            // Where the hand has got to, after the arm has swung.
            Quaternionf arm = new Quaternionf().rotateY((float) Math.toRadians(pose.rightTurn()))
                    .rotateX((float) Math.toRadians(pose.rightPitch() + body.swing * 0.6f));
            Vector3f shoulder = new Vector3f(-armX(), shoulderHeight(), 0);
            pivot = arm.transform(new Vector3f(HAND).sub(shoulder)).add(shoulder);
            frame.mul(arm);
            angle = knight.grip;
        }
        lean.transform(pivot.sub(hips)).add(hips);
        Quaternionf by = new Quaternionf(frame).mul(new Quaternionf().rotateX((float) Math.toRadians(angle)))
                .mul(new Quaternionf(frame).conjugate());
        by.transform(corner.sub(pivot)).add(pivot);
        turn.premul(by);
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
        return 2.45f;
    }

    @Override
    float shoulderHeight() {
        return 4.15f;
    }

    @Override
    float armX() {
        return 1.3f;
    }

    @Override
    Body newBody(Mob mob) {
        Knight knight = new Knight(mob);
        int now = Bukkit.getCurrentTick();
        knight.nextDash = now + 60;
        knight.nextShards = now + 40;
        knight.nextRuin = now + 180;
        knights.add(knight);
        return knight;
    }

    @Override
    boolean choose(Body body, Player target) {
        Knight knight = (Knight) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(knight.mob.getLocation());
        boolean sees = knight.mob.hasLineOfSight(target);
        if (now < knight.rest) {
            return false;
        }
        if (distance <= 20 && now >= knight.nextRuin) {
            knight.attack = Attack.RUIN;
        } else if (distance <= SLASH_REACH - 0.5 && now >= knight.nextSlash) {
            knight.attack = Attack.SLASH;
        } else if (distance > 6 && distance <= 18 && sees && now >= knight.nextDash) {
            knight.attack = Attack.DASH;
        } else if (distance > 5 && distance <= 24 && sees && now >= knight.nextShards) {
            knight.attack = Attack.SHARDS;
        } else {
            return false;
        }
        knight.struck.clear();
        knight.aim = target.getLocation();
        knight.way = null;
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Knight knight = (Knight) body;
        switch (knight.attack) {
            case SLASH -> slash(knight, tick);
            case SHARDS -> throwShards(knight, tick);
            case DASH -> dash(knight, tick);
            case RUIN -> ruin(knight, tick);
        }
    }

    private void done(Knight knight) {
        knight.grip = 0;
        knight.rest = Bukkit.getCurrentTick() + 25;
        finish(knight);
    }

    /** Changes pose with the sword turned to the given angle in the hand. */
    private void move(Knight knight, float grip, Pose pose, int ticks) {
        knight.grip = grip;
        frame(knight, pose, ticks);
    }

    /** The grip that holds the blade level for an arm at this pitch. */
    private static float level(Pose pose) {
        return -BLADE_TILT - pose.rightPitch();
    }

    /** The grip that points the blade straight at the floor. */
    private static float down(Pose pose) {
        return 90 - BLADE_TILT - pose.rightPitch() - pose.lean();
    }

    /** A spot this far to the boss's left, up and forwards. */
    private static Location local(Knight knight, double left, double up, double forward) {
        double angle = Math.toRadians(knight.yaw);
        Location at = knight.mob.getLocation().add(Math.cos(angle) * left - Math.sin(angle) * forward, up,
                Math.sin(angle) * left + Math.cos(angle) * forward);
        // Level, so that displays spawned here are not turned twice.
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private void track(Knight knight) {
        if (knight.mob.getTarget() instanceof Player target && target.getWorld() == knight.mob.getWorld()) {
            knight.aim = target.getLocation();
            face(knight, knight.aim);
        }
    }

    /** Moves the cape and the glass round it, and flies every shard still out. */
    @Override
    void idle(Body body) {
        Knight knight = (Knight) body;
        int now = Bukkit.getCurrentTick();
        World world = knight.mob.getWorld();
        boolean dashing = knight.ticks >= 24 && knight.attack == Attack.DASH;
        float wanted = dashing ? 55 : 8 + (float) Math.sin(now * 0.1) * 6 + (knight.swing != 0 ? 12 : 0);
        knight.sway += Math.clamp(wanted - knight.sway, -8, 8);
        knight.orbit = (knight.orbit + 4) % 360;
        if (now % 2 == 0) {
            for (int i = 0; i < knight.parts.size() && i < PARTS.size(); i++) {
                Part part = PARTS.get(i);
                if (CAPE.containsKey(part) || SHARDS.containsKey(part)) {
                    glide(knight, i, 2);
                }
            }
        }
        if (now % 3 == 0) {
            world.spawnParticle(Particle.PORTAL, knight.mob.getLocation().add(0, 0.5, 0), 6, 0.6, 0.3, 0.6, 0.4);
            mote(local(knight, ThreadLocalRandom.current().nextDouble(-1.2, 1.2),
                    ThreadLocalRandom.current().nextDouble(0.5, 5), -0.8), VIOLET, 1.2f);
        }
        if (now < knight.rainEnds && now % 3 == 0) {
            drop(knight);
        }
        for (Iterator<Shard> it = knight.shards.iterator(); it.hasNext(); ) {
            Shard shard = it.next();
            if (shard.spot == null ? fly(knight, shard) : fall(knight, shard)) {
                shard.display.remove();
                it.remove();
            }
        }
    }

    /** One great sweep of the blade. */
    private void slash(Knight knight, int tick) {
        Mob mob = knight.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            move(knight, level(SLASH_BACK), SLASH_BACK, 14);
            world.playSound(mob.getLocation(), Sound.ITEM_TRIDENT_RETURN, 2, 0.5f);
        }
        if (tick <= 10) {
            track(knight);
        }
        if (tick < 18 && tick % 3 == 0) {
            Color colour = tick <= 10 ? AMBER : DANGER;
            Location feet = mob.getLocation().add(0, 0.15, 0);
            Location last = feet;
            for (int degrees = -90; degrees <= 90; degrees += 20) {
                double angle = Math.toRadians(knight.yaw + degrees);
                Location at = feet.clone().add(-Math.sin(angle) * SLASH_REACH, 0, Math.cos(angle) * SLASH_REACH);
                line(last, at, colour, 1.3f);
                last = at;
            }
            line(last, feet, colour, 1.3f);
        }
        if (tick == 18) {
            move(knight, level(SLASH_MID), SLASH_MID, 2);
        }
        if (tick == 20) {
            move(knight, level(SLASH_THROUGH), SLASH_THROUGH, 3);
            world.playSound(mob.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 3, 0.5f);
            world.playSound(mob.getLocation(), Sound.BLOCK_GLASS_BREAK, 2, 0.6f);
            // A crescent, thickest and brightest in its middle.
            for (int degrees = -90; degrees <= 90; degrees += 4) {
                double angle = Math.toRadians(knight.yaw + degrees);
                double thick = 2.2 * Math.cos(Math.toRadians(degrees * 0.95));
                for (double in = 0; in <= thick; in += 0.4) {
                    Location at = mob.getLocation().add(-Math.sin(angle) * (SLASH_REACH - in), 2.0 - degrees * 0.006,
                            Math.cos(angle) * (SLASH_REACH - in));
                    mote(at, in < 0.3 ? LILAC : in < 1.2 ? VIOLET : DEEP, 1.7f);
                }
                if (degrees % 36 == 0) {
                    world.spawnParticle(Particle.SWEEP_ATTACK, mob.getLocation().add(-Math.sin(angle) * 4, 2,
                            Math.cos(angle) * 4), 1);
                }
            }
            cone(knight, SLASH_REACH, 95, damage(mob, DAMAGE));
        }
        if (tick >= 40) {
            knight.nextSlash = Bukkit.getCurrentTick() + 50;
            done(knight);
        }
    }

    /** Hurts whoever is within reach and within so many degrees of straight ahead. */
    private void cone(Knight knight, double reach, double spread, double amount) {
        Mob mob = knight.mob;
        for (Player player : mob.getWorld().getPlayers()) {
            Vector to = player.getLocation().toVector().subtract(mob.getLocation().toVector());
            double up = to.getY();
            to.setY(0);
            double off = ((yawTo(mob.getLocation(), player.getLocation()) - knight.yaw) % 360 + 540) % 360 - 180;
            if (canHit(player) && to.length() <= reach + 0.2 && up > -2 && up < 4
                    && (to.length() < 1.8 || Math.abs(off) <= spread) && knight.struck.add(player.getUniqueId())) {
                hit(mob, player, amount);
                player.setVelocity(to.lengthSquared() > 0.01 ? to.normalize().multiply(0.9).setY(0.4)
                        : new Vector(0, 0.4, 0));
            }
        }
    }

    /** A fan of glass shards from its free hand, then a second, tighter one. */
    private void throwShards(Knight knight, int tick) {
        World world = knight.mob.getWorld();
        if (tick == 0) {
            move(knight, 0, AIM, 14);
            world.playSound(knight.mob.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 3, 0.5f);
        }
        if (tick <= 16 || tick > 20 && tick <= 30) {
            track(knight);
        }
        Location hand = local(knight, 1.3, 4.0, 2.0);
        if (tick < 18 && tick % 2 == 0) {
            for (int i = 0; i < 6; i++) {
                double angle = i * Math.PI / 3 + tick * 0.4;
                double reach = 1.6 - tick * 0.08;
                mote(hand.clone().add(Math.cos(angle) * reach, Math.sin(angle) * reach, 0), VIOLET, 1.5f);
            }
            line(hand, knight.aim.clone().add(0, 1, 0), tick <= 12 ? AMBER : DANGER, 0.9f);
        }
        if (tick == 18 || tick == 32) {
            move(knight, 0, FLING, 3);
            int count = tick == 18 ? 5 : 3;
            double spread = tick == 18 ? 14 : 8;
            Vector way = knight.aim.clone().add(0, 1, 0).toVector().subtract(hand.toVector()).normalize();
            for (int i = 0; i < count; i++) {
                shoot(knight, hand, way.clone().rotateAroundY(Math.toRadians((i - (count - 1) / 2.0) * spread)));
            }
            world.playSound(hand, Sound.ENTITY_BREEZE_SHOOT, 3, 0.7f);
            world.playSound(hand, Sound.BLOCK_GLASS_BREAK, 2, 1.4f);
        }
        if (tick == 24) {
            move(knight, 0, AIM, 6);
        }
        if (tick >= 46) {
            knight.nextShards = Bukkit.getCurrentTick() + 90;
            done(knight);
        }
    }

    private void shoot(Knight knight, Location from, Vector way) {
        Shard shard = new Shard();
        shard.at = from.clone();
        shard.way = way.clone().multiply(1.05);
        shard.display = crystal(from, way, 0.34f, 1.3f);
        knight.shards.add(shard);
    }

    /** A long diamond of amethyst pointing one way. The spot given must be level. */
    private static BlockDisplay crystal(Location at, Vector way, float thick, float length) {
        Quaternionf point = new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                new Vector3f((float) way.getX(), (float) way.getY(), (float) way.getZ())).rotateZ(0.785f);
        Vector3f size = new Vector3f(thick, thick, length);
        Vector3f corner = point.transform(new Vector3f(size).mul(-0.5f));
        return at.getWorld().spawn(at, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(Material.AMETHYST_BLOCK.createBlockData());
            display.setBrightness(new Display.Brightness(15, 15));
            display.setTeleportDuration(1);
            display.setTransformation(new Transformation(corner, point, size, new Quaternionf()));
        });
    }

    private boolean fly(Knight knight, Shard shard) {
        shard.at.add(shard.way);
        shard.display.teleport(shard.at);
        World world = shard.at.getWorld();
        mote(shard.at, VIOLET, 1.5f);
        mote(shard.at.clone().subtract(shard.way.clone().multiply(0.5)), DEEP, 1.2f);
        boolean done = ++shard.age > 28 || !shard.at.getBlock().isPassable();
        for (Player player : world.getPlayers()) {
            if (!done && canHit(player) && player.getBoundingBox().expand(0.45).contains(shard.at.toVector())) {
                hit(knight.mob, player, damage(knight.mob, DAMAGE) * 0.45);
                player.setNoDamageTicks(0);
                done = true;
            }
        }
        if (done) {
            burst(shard.at, Material.AMETHYST_BLOCK, 16, 0.2);
            world.playSound(shard.at, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1.5f, 1.2f);
        }
        return done;
    }

    /** Vanishes into a streak along a marked line, cutting everyone on the way. */
    private void dash(Knight knight, int tick) {
        Mob mob = knight.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            move(knight, 0, CROUCH, 14);
            world.playSound(mob.getLocation(), Sound.ENTITY_ENDERMAN_STARE, 1, 0.6f);
        }
        if (tick <= 14) {
            track(knight);
            knight.from = mob.getLocation();
            Vector way = knight.aim.toVector().subtract(knight.from.toVector()).setY(0);
            knight.way = way.lengthSquared() > 0.01 ? way.normalize() : new Vector(0, 0, 1);
        }
        if (tick < 24) {
            if (tick % 3 == 0) {
                Vector side = new Vector(-knight.way.getZ(), 0, knight.way.getX()).multiply(1.8);
                Location start = knight.from.clone().add(0, 0.15, 0);
                Location end = start.clone().add(knight.way.clone().multiply(16));
                Color colour = tick <= 14 ? AMBER : DANGER;
                line(start.clone().add(side), end.clone().add(side), colour, 1.4f);
                line(start.clone().subtract(side), end.clone().subtract(side), colour, 1.4f);
            }
            return;
        }
        if (tick == 24) {
            move(knight, level(LUNGE), LUNGE, 2);
            world.playSound(mob.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 3, 0.6f);
            world.playSound(mob.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_2, 2, 0.8f);
        }
        if (tick < 35) {
            mob.setVelocity(knight.way.clone().multiply(1.5).setY(Math.min(0.1, mob.getVelocity().getY())));
            for (double up = 0.8; up <= 5; up += 0.6) {
                mote(mob.getLocation().add(0, up, 0), up % 1.2 < 0.6 ? VIOLET : DEEP, 2.4f);
            }
            world.spawnParticle(Particle.PORTAL, mob.getLocation().add(0, 2, 0), 30, 0.6, 1.2, 0.6, 0.3);
            for (Player player : world.getPlayers()) {
                Vector to = player.getLocation().toVector().subtract(mob.getLocation().toVector());
                double up = to.getY();
                to.setY(0);
                if (canHit(player) && to.length() <= 2.8 && up > -2 && up < 4
                        && knight.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE) * 0.9);
                    player.setVelocity(new Vector(0, 0.5, 0));
                }
            }
        }
        // The finishing cut.
        if (tick == 35) {
            mob.setVelocity(new Vector());
            move(knight, level(CUT), CUT, 3);
            Location middle = mob.getLocation().add(0, 2.2, 0);
            Vector side = new Vector(-knight.way.getZ(), 0, knight.way.getX());
            for (double along = -5; along <= 5; along += 0.3) {
                Location at = middle.clone().add(side.clone().multiply(along)).add(0, along * 0.25, 0);
                mote(at, Math.abs(along) < 2.5 ? LILAC : VIOLET, 2.2f);
            }
            world.spawnParticle(Particle.SWEEP_ATTACK, middle, 8, 2, 0.6, 2);
            world.playSound(middle, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 3, 0.6f);
        }
        if (tick >= 50) {
            knight.nextDash = Bukkit.getCurrentTick() + 140;
            done(knight);
        }
    }

    /** Drives the blade into the floor: crystals burst round it and shards begin to fall. */
    private void ruin(Knight knight, int tick) {
        Mob mob = knight.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            move(knight, down(STAB_UP), STAB_UP, 18);
            world.playSound(mob.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 2, 0.6f);
        }
        if (tick <= 16) {
            track(knight);
            knight.from = mob.getLocation();
        }
        if (tick < 26 && tick % 3 == 0) {
            circle(knight.from, STAB_RADIUS, tick <= 16 ? AMBER : DANGER, 1.5f);
            for (int i = 0; i < 16; i++) {
                double angle = i * Math.PI / 8 + tick * 0.2;
                double reach = 3.5 * (1 - tick / 30.0);
                mote(local(knight, Math.cos(angle) * reach, 6, 1.5 + Math.sin(angle) * reach), VIOLET, 1.8f);
            }
        }
        if (tick == 24) {
            move(knight, down(STAB_DOWN), STAB_DOWN, 3);
        }
        if (tick == 27) {
            Location point = local(knight, -1.0, 0, 2.2);
            world.spawnParticle(Particle.EXPLOSION, point.clone().add(0, 0.5, 0), 5, 0.8, 0.2, 0.8, 0, null, true);
            world.spawnParticle(Particle.PORTAL, point.clone().add(0, 0.5, 0), 150, 0.3, 0.3, 0.3, 1.8);
            world.playSound(point, Sound.ENTITY_GENERIC_EXPLODE, 3, 0.6f);
            world.playSound(point, Sound.BLOCK_GLASS_BREAK, 3, 0.5f);
            circle(knight.from, STAB_RADIUS, LILAC, 2.5f);
            // A crown of crystals leaning outwards.
            for (int i = 0; i < 10; i++) {
                double angle = i * Math.PI / 5;
                Location at = knight.from.clone().add(Math.cos(angle) * 3.2, 0.7, Math.sin(angle) * 3.2);
                at.setYaw(0);
                at.setPitch(0);
                knight.crystals.add(crystal(at, new Vector(Math.cos(angle) * 0.5, 1, Math.sin(angle) * 0.5)
                        .normalize(), 0.5f, 2.2f));
            }
            for (Player player : world.getPlayers()) {
                Location at = player.getLocation();
                double far = Math.hypot(at.getX() - knight.from.getX(), at.getZ() - knight.from.getZ());
                if (canHit(player) && far <= STAB_RADIUS && Math.abs(at.getY() - knight.from.getY()) < 3) {
                    hit(mob, player, damage(mob, DAMAGE));
                    player.setVelocity(new Vector(0, 0.8, 0));
                }
            }
            knight.rainEnds = Bukkit.getCurrentTick() + RAIN;
        }
        if (tick == 50) {
            knight.crystals.forEach(shown -> burst(shown.getLocation(), Material.AMETHYST_BLOCK, 20, 0.4));
            clearCrystals(knight);
        }
        if (tick >= 58) {
            knight.nextRuin = Bukkit.getCurrentTick() + 360;
            done(knight);
        }
    }

    /** Marks spots for falling shards: one near each player, and one anywhere close by. */
    private void drop(Knight knight) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Location middle = knight.mob.getLocation();
        List<Location> spots = new ArrayList<>();
        for (Player player : middle.getWorld().getPlayers()) {
            if (canHit(player) && player.getLocation().distanceSquared(middle) < 24 * 24
                    && random.nextInt(2) == 0) {
                spots.add(player.getLocation().add(random.nextDouble(-2, 2), 0, random.nextDouble(-2, 2)));
            }
        }
        spots.add(middle.clone().add(random.nextDouble(-12, 12), 0, random.nextDouble(-12, 12)));
        for (Location spot : spots) {
            spot.setYaw(0);
            spot.setPitch(0);
            for (int i = 0; i < 5 && spot.clone().subtract(0, 0.1, 0).getBlock().isPassable(); i++) {
                spot.setY(Math.ceil(spot.getY()) - 1);
            }
            RayTraceResult roof = spot.getWorld().rayTraceBlocks(spot.clone().add(0, 1, 0), new Vector(0, 1, 0), 11,
                    FluidCollisionMode.NEVER, true);
            double height = roof == null ? 11 : Math.max(2, roof.getHitPosition().getY() - spot.getY() - 1);
            Shard shard = new Shard();
            shard.spot = spot;
            shard.at = spot.clone().add(0, height, 0);
            shard.way = new Vector(0, height, 0);
            shard.display = crystal(shard.at, new Vector(0, -1, 0), 0.4f, 1.5f);
            knight.shards.add(shard);
        }
    }

    /** Hangs while its spot is marked, then drops. */
    private boolean fall(Knight knight, Shard shard) {
        World world = shard.spot.getWorld();
        int age = ++shard.age;
        if (age < 16) {
            if (age % 3 == 1) {
                circle(shard.spot, 1.1, age < 10 ? VIOLET : DANGER, 1.2f);
            }
            return false;
        }
        double along = Math.min(1, (age - 15) / 6.0);
        shard.at = shard.spot.clone().add(shard.way.clone().multiply(1 - along * along));
        shard.display.teleport(shard.at);
        mote(shard.at.clone().add(0, 1.2, 0), VIOLET, 1.6f);
        mote(shard.at.clone().add(0, 2.2, 0), DEEP, 1.2f);
        if (along < 1) {
            return false;
        }
        burst(shard.spot.clone().add(0, 0.3, 0), Material.AMETHYST_BLOCK, 20, 0.3);
        circle(shard.spot, 1.0, LILAC, 1.6f);
        world.playSound(shard.spot, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1.5f, 0.8f);
        for (Player player : world.getPlayers()) {
            Location at = player.getLocation();
            if (canHit(player) && Math.hypot(at.getX() - shard.spot.getX(), at.getZ() - shard.spot.getZ()) <= 1.2
                    && at.getY() - shard.spot.getY() > -1.5 && at.getY() - shard.spot.getY() < 2.5) {
                hit(knight.mob, player, damage(knight.mob, DAMAGE) * 0.4);
            }
        }
        return true;
    }

    @Override
    public void run() {
        super.run();
        // Take away anything still out from a boss that has gone.
        knights.removeIf(knight -> {
            if (knight.mob.isValid() && !knight.mob.isDead()) {
                return false;
            }
            clear(knight);
            return true;
        });
    }

    @Override
    void cleanUp() {
        knights.forEach(NightglassKnight::clear);
        knights.clear();
    }

    private static void clear(Knight knight) {
        knight.shards.forEach(shard -> shard.display.remove());
        knight.shards.clear();
        clearCrystals(knight);
    }

    private static void clearCrystals(Knight knight) {
        knight.crystals.forEach(BlockDisplay::remove);
        knight.crystals.clear();
    }
}
