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
 * The fourteenth boss: a towering crowned warlord in dark plate, with a torn red tabard and chains trailing
 * from both fists. It whips with the chains, drags players in and throws them, and stomps the ground.
 */
final class AshenWarlord extends BlockBoss {

    static final String NAME = "warlord";

    private static final double DAMAGE = 40;
    private static final double WHIP = 10;
    private static final double GRAB = 18;
    private static final double WAVE = 11;
    private static final int LINKS = 22;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color EMBER = Color.fromRGB(0xFF5A1F);
    private static final Color ASH = Color.fromRGB(0x5A5560);
    private static final Color PALE = Color.fromRGB(0xFFC9A0);

    private static final Set<Part> GLOW = Collections.newSetFromMap(new IdentityHashMap<>());
    /** The hanging chains: put away while that hand's chain is in use. */
    private static final Set<Part> RIGHT_CHAIN = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<Part> LEFT_CHAIN = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<Part> PARTS = build();

    private static final Pose RIGHT_BACK = new Pose(6, -40, -20, 15, -80, -95);
    private static final Pose RIGHT_LASH = new Pose(16, 40, 0, 20, -75, 70);
    private static final Pose LEFT_BACK = new Pose(6, 40, -80, 95, -20, -15);
    private static final Pose LEFT_LASH = new Pose(16, -40, -75, -70, 0, -20);
    private static final Pose AIM = new Pose(-6, 30, -40, 40, 10, -20);
    private static final Pose REACH = new Pose(16, -10, -90, -5, 15, -20);
    private static final Pose HOIST = new Pose(-14, 0, -140, -10, 10, -25);
    private static final Pose FLING = new Pose(28, 10, -40, -20, 20, -25);
    private static final Pose RAISE = new Pose(-14, 0, -30, 45, -30, -45);
    private static final Pose STAMP = new Pose(24, 0, -15, 30, -15, -30);

    private enum Attack { WHIP, GRAB, STOMP }

    private static final class Warlord extends Body {
        Attack attack;
        int nextWhip;
        int nextGrab;
        int nextStomp;
        int rest;
        /** Which hand's chain is out: 1 left, -1 right, 0 neither. */
        int loose;
        /** The leg lifted for a stomp, in degrees. */
        float raised;
        Location aim;
        Location from;
        Vector way;
        Player caught;
        int caughtAt;
        final List<BlockDisplay> chain = new ArrayList<>();
        final Set<UUID> struck = new HashSet<>();

        Warlord(Mob mob) {
            super(mob);
        }
    }

    private final Set<Warlord> warlords = new HashSet<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        Material plate = Material.DEEPSLATE_TILES;
        Material edge = Material.POLISHED_DEEPSLATE;
        Material dark = Material.POLISHED_BLACKSTONE;
        Material black = Material.BLACK_CONCRETE;
        // Long armoured legs, set wide.
        for (int side : new int[] {1, -1}) {
            Limb leg = side > 0 ? Limb.LEFT_LEG : Limb.RIGHT_LEG;
            add(parts, leg, dark, side * 0.75f, 2.7f, 0, 0.75f, 1.4f, 0.8f, 0, side * 8);
            add(parts, leg, plate, side * 0.82f, 2.95f, 0.2f, 0.95f, 0.75f, 0.75f, 0, side * 8);
            add(parts, leg, edge, side * 0.92f, 2.15f, 0.12f, 1.0f, 0.5f, 1.0f, 0, side * 6);
            add(parts, leg, plate, side * 1.05f, 1.35f, 0, 0.8f, 1.2f, 0.85f, 0, side * 6);
            add(parts, leg, edge, side * 1.12f, 0.7f, 0.05f, 1.05f, 0.4f, 1.1f, 0, 0);
            add(parts, leg, dark, side * 1.15f, 0.28f, 0.25f, 1.15f, 0.56f, 1.55f, 0, 0);
        }
        add(parts, Limb.BODY, dark, 0, 3.55f, 0, 1.75f, 0.5f, 1.05f, 0, 0);
        add(parts, Limb.BODY, edge, 0, 3.75f, 0.05f, 1.9f, 0.22f, 1.15f, 0, 0);
        add(parts, Limb.BODY, edge, 0, 3.4f, 0.6f, 0.75f, 0.75f, 0.14f, 0, 45);
        // The torn red tabard.
        float[] lengths = {1.7f, 2.4f, 2.9f, 2.0f, 2.6f};
        for (int i = 0; i < lengths.length; i++) {
            float x = (i - 2) * 0.22f;
            add(parts, Limb.BODY, i % 2 == 0 ? Material.NETHER_WART_BLOCK : Material.RED_NETHER_BRICKS, x,
                    3.4f - lengths[i] / 2, 0.5f, 0.23f, lengths[i], 0.07f, 0, 0);
            add(parts, Limb.BODY, Material.NETHER_WART_BLOCK, x * 1.5f, 3.4f - lengths[i] * 0.55f, -0.55f, 0.32f,
                    lengths[i] * 1.1f, 0.07f, 0, 0);
        }
        // A narrow waist and a deep, broad chest.
        add(parts, Limb.UPPER, black, 0, 4.15f, 0, 1.25f, 0.65f, 0.85f, 0, 0);
        add(parts, Limb.UPPER, dark, 0, 4.75f, 0, 1.75f, 0.65f, 1.15f, 0, 0);
        add(parts, Limb.UPPER, plate, 0, 5.5f, 0, 2.5f, 1.0f, 1.45f, 0, 0);
        add(parts, Limb.UPPER, edge, 0, 6.08f, 0, 2.3f, 0.24f, 1.35f, 0, 0);
        add(parts, Limb.UPPER, edge, 0, 5.5f, 0.75f, 1.2f, 0.75f, 0.14f, 0, 0);
        // A heavy chain slung across it.
        for (int i = 0; i < 12; i++) {
            float t = i / 11f;
            add(parts, Limb.UPPER, Material.LIGHT_GRAY_TERRACOTTA, -0.95f + t * 1.95f, 6.25f - t * 1.65f,
                    0.86f + (i % 2) * 0.04f, i % 2 == 0 ? 0.36f : 0.14f, i % 2 == 0 ? 0.22f : 0.3f, 0.12f, 0, -40);
        }
        // Layered, spiked shoulders.
        for (int side : new int[] {1, -1}) {
            add(parts, Limb.UPPER, plate, side * 1.6f, 6.05f, 0, 1.3f, 0.55f, 1.55f, 0, side * -14);
            add(parts, Limb.UPPER, edge, side * 1.75f, 6.45f, 0, 1.15f, 0.35f, 1.35f, 0, side * -18);
            add(parts, Limb.UPPER, dark, side * 2.05f, 6.95f, 0.15f, 0.3f, 0.85f, 0.4f, 0, side * -30);
            add(parts, Limb.UPPER, dark, side * 1.55f, 7.0f, -0.25f, 0.26f, 0.75f, 0.35f, 0, side * -14);
        }
        // A closed helm, burning eyes and a crown of iron.
        add(parts, Limb.UPPER, black, 0, 6.35f, 0.05f, 0.7f, 0.3f, 0.7f, 0, 0);
        add(parts, Limb.UPPER, plate, 0, 6.9f, 0.1f, 1.05f, 0.95f, 1.0f, 0, 0);
        add(parts, Limb.UPPER, black, 0, 7.02f, 0.61f, 0.85f, 0.26f, 0.04f, 0, 0);
        add(parts, Limb.UPPER, edge, 0, 6.65f, 0.63f, 0.2f, 0.5f, 0.1f, 0, 0);
        for (int side : new int[] {1, -1}) {
            lit(parts, Limb.UPPER, Material.SHROOMLIGHT, side * 0.25f, 7.03f, 0.65f, 0.28f, 0.13f, 0.04f, 0,
                    side * 14);
        }
        add(parts, Limb.UPPER, dark, 0, 7.46f, 0.1f, 1.15f, 0.22f, 1.1f, 0, 0);
        for (int i = -2; i <= 2; i++) {
            add(parts, Limb.UPPER, edge, i * 0.26f, 7.75f + (i % 2 == 0 ? 0.1f : -0.06f), 0.56f, 0.15f,
                    i % 2 == 0 ? 0.55f : 0.32f, 0.14f, 0, i * -5);
        }
        for (int side : new int[] {1, -1}) {
            add(parts, Limb.UPPER, edge, side * 0.5f, 7.78f, -0.4f, 0.16f, 0.5f, 0.16f, 0, side * -8);
        }
        // Arms in bands of plate, heavy fists and the chains that hang from them.
        for (int side : new int[] {1, -1}) {
            Limb arm = side > 0 ? Limb.LEFT_ARM : Limb.RIGHT_ARM;
            add(parts, arm, dark, side * 1.95f, 5.35f, 0, 0.7f, 1.0f, 0.75f, 0, side * 14);
            add(parts, arm, plate, side * 2.15f, 4.75f, 0, 0.95f, 0.45f, 1.0f, 0, side * 14);
            add(parts, arm, dark, side * 2.3f, 4.25f, 0.08f, 0.65f, 0.75f, 0.7f, 0, side * 8);
            add(parts, arm, edge, side * 2.4f, 3.75f, 0.14f, 1.0f, 0.45f, 1.05f, 0, side * 6);
            add(parts, arm, plate, side * 2.45f, 3.3f, 0.18f, 0.85f, 0.55f, 0.9f, 0, side * 4);
            add(parts, arm, dark, side * 2.5f, 2.75f, 0.25f, 0.8f, 0.6f, 0.85f, 0, 0);
            Set<Part> chain = side > 0 ? LEFT_CHAIN : RIGHT_CHAIN;
            // Two lengths from each fist, trailing out to the floor.
            for (int strand : new int[] {0, 1}) {
                for (int i = 0; i < 8; i++) {
                    float t = i / 7f;
                    float x = side * (2.35f + strand * 0.35f + t * (0.45f + strand * 0.65f));
                    chain.add(add(parts, arm, Material.LIGHT_GRAY_TERRACOTTA, x, 2.35f - t * 2.2f,
                            0.25f + t * (strand == 0 ? 0.55f : -0.3f), i % 2 == 0 ? 0.24f : 0.09f, 0.38f,
                            i % 2 == 0 ? 0.09f : 0.24f, 0, side * (14 + strand * 16)));
                }
            }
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

    @Override
    void style(BlockDisplay display, Part part) {
        if (GLOW.contains(part)) {
            display.setBrightness(new Display.Brightness(15, 15));
        }
    }

    @Override
    void resize(Body body, Part part, Vector3f corner, Quaternionf turn, Vector3f size) {
        int loose = ((Warlord) body).loose;
        if (loose > 0 && LEFT_CHAIN.contains(part) || loose < 0 && RIGHT_CHAIN.contains(part)) {
            size.mul(0);
        }
    }

    /** The left leg lifts for a stomp. */
    @Override
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
        float raised = ((Warlord) body).raised;
        if (raised != 0 && part.limb() == Limb.LEFT_LEG) {
            Quaternionf lift = new Quaternionf().rotateX((float) Math.toRadians(-raised));
            Vector3f hip = new Vector3f(0, hipHeight(), 0);
            lift.transform(corner.sub(hip)).add(hip);
            turn.premul(lift);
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
        return 3.4f;
    }

    @Override
    float shoulderHeight() {
        return 5.9f;
    }

    @Override
    float armX() {
        return 1.7f;
    }

    @Override
    Body newBody(Mob mob) {
        Warlord warlord = new Warlord(mob);
        int now = Bukkit.getCurrentTick();
        warlord.nextWhip = now + 30;
        warlord.nextGrab = now + 70;
        warlord.nextStomp = now + 120;
        warlords.add(warlord);
        return warlord;
    }

    @Override
    boolean choose(Body body, Player target) {
        Warlord warlord = (Warlord) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(warlord.mob.getLocation());
        boolean sees = warlord.mob.hasLineOfSight(target);
        if (now < warlord.rest) {
            return false;
        }
        if (distance <= 9 && now >= warlord.nextStomp) {
            warlord.attack = Attack.STOMP;
        } else if (distance > 6 && distance <= GRAB && sees && now >= warlord.nextGrab) {
            warlord.attack = Attack.GRAB;
        } else if (distance <= WHIP - 0.5 && now >= warlord.nextWhip) {
            warlord.attack = Attack.WHIP;
        } else {
            return false;
        }
        warlord.struck.clear();
        warlord.aim = target.getLocation();
        warlord.way = null;
        warlord.caught = null;
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Warlord warlord = (Warlord) body;
        switch (warlord.attack) {
            case WHIP -> whip(warlord, tick);
            case GRAB -> grab(warlord, tick);
            case STOMP -> stomp(warlord, tick);
        }
    }

    private void done(Warlord warlord) {
        putAway(warlord);
        warlord.raised = 0;
        warlord.caught = null;
        warlord.rest = Bukkit.getCurrentTick() + 25;
        finish(warlord);
    }

    @Override
    void idle(Body body) {
        Warlord warlord = (Warlord) body;
        if (Bukkit.getCurrentTick() % 3 == 0) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            mote(local(warlord, random.nextDouble(-2.5, 2.5), random.nextDouble(0.5, 7),
                    random.nextDouble(-1, 1)), random.nextBoolean() ? EMBER : ASH, 1.3f);
            warlord.mob.getWorld().spawnParticle(Particle.ASH, warlord.mob.getLocation().add(0, 4, 0), 10, 2, 2, 2);
        }
    }

    /** A spot this far to the boss's left, up and forwards, level so displays there are not turned. */
    private static Location local(Warlord warlord, double left, double up, double forward) {
        double angle = Math.toRadians(warlord.yaw);
        Location at = warlord.mob.getLocation().add(Math.cos(angle) * left - Math.sin(angle) * forward, up,
                Math.sin(angle) * left + Math.cos(angle) * forward);
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private void track(Warlord warlord) {
        if (warlord.mob.getTarget() instanceof Player target && target.getWorld() == warlord.mob.getWorld()) {
            warlord.aim = target.getLocation();
            face(warlord, warlord.aim);
        }
    }

    /** Draws the loose chain from one spot to another, sagging in the middle. */
    private static void chain(Warlord warlord, Location from, Location to, double sag) {
        World world = from.getWorld();
        while (warlord.chain.size() < LINKS) {
            warlord.chain.add(world.spawn(from, BlockDisplay.class, display -> {
                display.setPersistent(false);
                display.setBlock(Material.LIGHT_GRAY_TERRACOTTA.createBlockData());
                display.setBrightness(new Display.Brightness(11, 11));
                display.setTeleportDuration(1);
            }));
        }
        Vector span = to.toVector().subtract(from.toVector());
        Vector3f way = new Vector3f((float) span.getX(), (float) span.getY(), (float) span.getZ());
        float length = Math.max(0.1f, way.length());
        way.normalize();
        for (int i = 0; i < LINKS; i++) {
            double t = (i + 0.5) / LINKS;
            Location at = from.clone().add(span.clone().multiply(t));
            at.add(0, -Math.sin(Math.PI * t) * sag, 0);
            Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), way)
                    .rotateZ(i % 2 == 0 ? 0 : (float) Math.PI / 2);
            Vector3f size = new Vector3f(0.5f, 0.16f, length / LINKS * 1.25f);
            BlockDisplay link = warlord.chain.get(i);
            link.setInterpolationDelay(0);
            link.setInterpolationDuration(1);
            link.setTransformation(new Transformation(turn.transform(new Vector3f(size).mul(-0.5f)), turn, size,
                    new Quaternionf()));
            link.teleport(at);
        }
    }

    private static void putAway(Warlord warlord) {
        warlord.loose = 0;
        warlord.chain.forEach(BlockDisplay::remove);
        warlord.chain.clear();
    }

    /** Two great lashes, one from each side. */
    private void whip(Warlord warlord, int tick) {
        Mob mob = warlord.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            warlord.loose = -1;
            frame(warlord, RIGHT_BACK, 14);
            world.playSound(mob.getLocation(), Sound.BLOCK_CHAIN_PLACE, 3, 0.5f);
        }
        if (tick <= 12) {
            track(warlord);
        }
        if (tick < 20) {
            // Dragged out along the floor behind it.
            chain(warlord, local(warlord, -4, 4.5, 0), local(warlord, -8, 0.3, -3), 1.0);
        }
        if (tick == 30) {
            putAway(warlord);
            warlord.loose = 1;
            warlord.struck.clear();
            frame(warlord, LEFT_BACK, 10);
            world.playSound(mob.getLocation(), Sound.BLOCK_CHAIN_PLACE, 3, 0.5f);
        }
        if (tick >= 30 && tick < 44) {
            track(warlord);
            chain(warlord, local(warlord, 4, 4.5, 0), local(warlord, 8, 0.3, -3), 1.0);
        }
        if (tick < 20 && tick % 3 == 0 || tick >= 30 && tick < 44 && tick % 3 == 0) {
            Color colour = tick < 10 || tick >= 30 && tick < 36 ? AMBER : DANGER;
            Location feet = mob.getLocation().add(0, 0.15, 0);
            Location last = feet;
            for (int degrees = -100; degrees <= 100; degrees += 20) {
                double angle = Math.toRadians(warlord.yaw + degrees);
                Location at = feet.clone().add(-Math.sin(angle) * WHIP, 0, Math.cos(angle) * WHIP);
                line(last, at, colour, 1.3f);
                last = at;
            }
            line(last, feet, colour, 1.3f);
        }
        if (tick == 20) {
            frame(warlord, RIGHT_LASH, 6);
            world.playSound(mob.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 3, 0.5f);
        }
        if (tick == 44) {
            frame(warlord, LEFT_LASH, 6);
            world.playSound(mob.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 3, 0.5f);
        }
        if (tick >= 20 && tick < 26) {
            lash(warlord, -1, tick - 20);
        }
        if (tick >= 44 && tick < 50) {
            lash(warlord, 1, tick - 44);
        }
        if (tick >= 62) {
            warlord.nextWhip = Bukkit.getCurrentTick() + 60;
            done(warlord);
        }
    }

    /** One step of a lash sweeping from one side (1 left, -1 right) to the other. */
    private void lash(Warlord warlord, int side, int step) {
        Mob mob = warlord.mob;
        World world = mob.getWorld();
        // Degrees of yaw: below zero is the boss's left.
        double from = -side * 100 + side * step * 200 / 6.0;
        double to = from + side * 200 / 6.0;
        double angle = Math.toRadians(warlord.yaw + to);
        Location tip = mob.getLocation().add(-Math.sin(angle) * WHIP, 1.0, Math.cos(angle) * WHIP);
        tip.setYaw(0);
        tip.setPitch(0);
        chain(warlord, local(warlord, side * 2.5, 4.0, 1.2), tip, 1.2);
        for (double degrees = Math.min(from, to); degrees <= Math.max(from, to); degrees += 4) {
            double a = Math.toRadians(warlord.yaw + degrees);
            for (double reach = WHIP - 2.5; reach <= WHIP; reach += 0.5) {
                mote(mob.getLocation().add(-Math.sin(a) * reach, 1.0, Math.cos(a) * reach),
                        reach > WHIP - 0.5 ? PALE : reach > WHIP - 1.5 ? EMBER : ASH, 1.6f);
            }
        }
        world.spawnParticle(Particle.SWEEP_ATTACK, tip, 2, 0.5, 0.2, 0.5);
        world.playSound(tip, Sound.BLOCK_CHAIN_HIT, 3, 0.6f);
        for (Player player : world.getPlayers()) {
            Vector off = player.getLocation().toVector().subtract(mob.getLocation().toVector());
            double up = off.getY();
            off.setY(0);
            double degrees = ((yawTo(mob.getLocation(), player.getLocation()) - warlord.yaw) % 360 + 540) % 360
                    - 180;
            // Low enough to jump over.
            if (canHit(player) && off.length() <= WHIP + 0.3 && up > -2 && up < 0.9
                    && degrees >= Math.min(from, to) - 3 && degrees <= Math.max(from, to) + 3
                    && warlord.struck.add(player.getUniqueId())) {
                hit(mob, player, damage(mob, DAMAGE) * 0.8);
                player.setVelocity(off.lengthSquared() > 0.01 ? off.normalize().multiply(0.8).setY(0.5)
                        : new Vector(0, 0.5, 0));
            }
        }
    }

    /** Hooks a player with a thrown chain, drags them in, lifts them and hurls them away. */
    private void grab(Warlord warlord, int tick) {
        Mob mob = warlord.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            frame(warlord, AIM, 12);
            world.playSound(mob.getLocation(), Sound.BLOCK_CHAIN_PLACE, 3, 0.5f);
        }
        if (tick <= 16) {
            track(warlord);
            warlord.from = local(warlord, 1.8, 3.5, 1.5);
            Vector way = warlord.aim.clone().add(0, 1, 0).toVector().subtract(warlord.from.toVector());
            warlord.way = way.lengthSquared() > 0.01 ? way.normalize() : new Vector(0, 0, 1);
        }
        Location end = warlord.from.clone().add(warlord.way.clone().multiply(GRAB));
        if (tick < 26 && tick % 3 == 0) {
            line(warlord.from, end, tick <= 16 ? AMBER : DANGER, 1.3f);
            circle(warlord.aim, 1.2, tick <= 16 ? AMBER : DANGER, 1.3f);
        }
        if (tick == 26) {
            warlord.loose = 1;
            frame(warlord, REACH, 3);
            world.playSound(mob.getLocation(), Sound.ITEM_TRIDENT_THROW, 3, 0.5f);
        }
        // Shoots out three blocks a tick until it catches someone.
        if (tick >= 26 && tick <= 32 && warlord.caught == null) {
            double far = Math.min(GRAB, (tick - 25) * 3);
            Location tip = warlord.from.clone().add(warlord.way.clone().multiply(far));
            chain(warlord, local(warlord, 2.0, 4.5, 1.5), tip, 0.2);
            mote(tip, EMBER, 2.5f);
            for (double along = Math.max(0, far - 3); along <= far && warlord.caught == null; along += 0.5) {
                Location at = warlord.from.clone().add(warlord.way.clone().multiply(along));
                for (Player player : world.getPlayers()) {
                    if (canHit(player) && player.getBoundingBox().expand(0.9).contains(at.toVector())) {
                        warlord.caught = player;
                        warlord.caughtAt = tick;
                        hit(mob, player, damage(mob, DAMAGE) * 0.3);
                        world.playSound(at, Sound.BLOCK_CHAIN_BREAK, 3, 0.6f);
                        break;
                    }
                }
            }
        }
        Player caught = warlord.caught;
        if (caught == null) {
            // Missed: hauls the chain back in.
            if (tick > 32 && tick < 40) {
                chain(warlord, local(warlord, 2.0, 4.5, 1.5),
                        warlord.from.clone().add(warlord.way.clone().multiply(GRAB * (40 - tick) / 8.0)), 0.8);
            }
            if (tick >= 46) {
                warlord.nextGrab = Bukkit.getCurrentTick() + 110;
                done(warlord);
            }
            return;
        }
        int held = tick - warlord.caughtAt;
        boolean gone = !caught.isOnline() || !canHit(caught) || caught.getWorld() != world;
        if (gone && held < 30) {
            warlord.nextGrab = Bukkit.getCurrentTick() + 110;
            done(warlord);
            return;
        }
        if (held < 30) {
            // Dragged to in front of it, then hoisted high.
            Location hold = local(warlord, 1.0, held < 16 ? 1.5 : 6.0, 3.5);
            Vector pull = hold.toVector().subtract(caught.getLocation().toVector()).multiply(0.3);
            if (pull.length() > 1.6) {
                pull.normalize().multiply(1.6);
            }
            caught.setVelocity(pull);
            caught.setFallDistance(0);
            chain(warlord, local(warlord, 2.0, held < 16 ? 4.5 : 7.5, 1.5), caught.getLocation().add(0, 1, 0), 0.1);
            if (held == 16) {
                frame(warlord, HOIST, 8);
                world.playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 3, 0.6f);
            }
            if (held % 4 == 0) {
                world.playSound(caught.getLocation(), Sound.BLOCK_CHAIN_STEP, 2, 0.5f);
            }
        } else if (held == 30) {
            frame(warlord, FLING, 3);
            putAway(warlord);
            if (!gone) {
                double angle = Math.toRadians(warlord.yaw);
                caught.setVelocity(new Vector(-Math.sin(angle) * 1.7, 0.55, Math.cos(angle) * 1.7));
                caught.setFallDistance(0);
                caught.setNoDamageTicks(0);
                hit(mob, caught, damage(mob, DAMAGE) * 0.7);
                world.spawnParticle(Particle.EXPLOSION, caught.getLocation(), 2);
            }
            world.playSound(mob.getLocation(), Sound.ENTITY_IRON_GOLEM_ATTACK, 3, 0.5f);
        } else if (held >= 48) {
            warlord.nextGrab = Bukkit.getCurrentTick() + 160;
            done(warlord);
        }
    }

    /** Lifts one boot high and drives it down. */
    private void stomp(Warlord warlord, int tick) {
        Mob mob = warlord.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            warlord.raised = 75;
            frame(warlord, RAISE, 18);
            world.playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 3, 0.5f);
        }
        if (tick < 24 && tick % 3 == 0) {
            Color colour = tick <= 12 ? AMBER : DANGER;
            circle(mob.getLocation(), 3.5, colour, 1.6f);
            circle(mob.getLocation(), WAVE, colour, 1.3f);
        }
        if (tick == 24) {
            warlord.raised = 0;
            frame(warlord, STAMP, 2);
        }
        if (tick == 26) {
            warlord.from = mob.getLocation();
            Location at = warlord.from.clone().add(0, 0.4, 0);
            world.spawnParticle(Particle.EXPLOSION, at, 10, 2.5, 0.2, 2.5, 0, null, true);
            burst(at, Material.DEEPSLATE, 140, 2.2);
            world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 3, 0.5f);
            world.playSound(at, Sound.BLOCK_ANVIL_LAND, 3, 0.5f);
        }
        int after = tick - 26;
        if (after >= 0 && after % 2 == 0 && after / 2 <= WAVE - 2) {
            double radius = after / 2 + 2;
            circle(warlord.from, radius, EMBER, 2.6f);
            circle(warlord.from.clone().add(0, 0.45, 0), radius, ASH, 2.2f);
            for (int degrees = 0; degrees < 360; degrees += 24) {
                double angle = Math.toRadians(degrees);
                burst(warlord.from.clone().add(Math.cos(angle) * radius, 0.2, Math.sin(angle) * radius),
                        Material.DEEPSLATE, 3, 0.15);
            }
            for (Player player : world.getPlayers()) {
                Location at = player.getLocation();
                double far = Math.hypot(at.getX() - warlord.from.getX(), at.getZ() - warlord.from.getZ());
                double up = at.getY() - warlord.from.getY();
                if (canHit(player) && far <= radius + 0.3 && far > radius - 1.3 && up > -1.5 && up < 0.8
                        && warlord.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE));
                    Vector away = at.toVector().subtract(warlord.from.toVector()).setY(0);
                    player.setVelocity((away.lengthSquared() > 0.01 ? away.normalize().multiply(0.8)
                            : new Vector()).setY(0.7));
                }
            }
        }
        if (tick >= 58) {
            warlord.nextStomp = Bukkit.getCurrentTick() + 130;
            done(warlord);
        }
    }

    @Override
    public void run() {
        super.run();
        // Take away anything still out from a boss that has gone.
        warlords.removeIf(warlord -> {
            if (warlord.mob.isValid() && !warlord.mob.isDead()) {
                return false;
            }
            putAway(warlord);
            return true;
        });
    }

    @Override
    void cleanUp() {
        warlords.forEach(AshenWarlord::putAway);
        warlords.clear();
    }
}
