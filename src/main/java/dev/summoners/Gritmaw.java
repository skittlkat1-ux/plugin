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
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The fifth boss: a ball of granite that is mostly mouth, on two stubby legs, with glowing cracks. It spits
 * fire, leaps and comes down hard, and bites.
 */
final class Gritmaw extends BlockBoss {

    static final String NAME = "gritmaw";

    private static final double DAMAGE = 22;
    private static final double FIRE_RANGE = 24;
    private static final double BLAST = 3;
    private static final int FLIGHT = 20;
    private static final double WAVE = 7;
    private static final double BITE_REACH = 4.5;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color EMBER = Color.fromRGB(0xFF6D00);
    private static final Color FLAME = Color.fromRGB(0xFFD54F);
    private static final Color ROCK = Color.fromRGB(0x6D5F6B);

    /** How far the lower jaw swings, in degrees: open is above zero. */
    private static final float SHUT = -18;
    private static final float GAPE = 20;
    private static final float HINGE_Y = 2.9f;
    private static final float HINGE_Z = -0.6f;
    /** The middle of the ball. */
    private static final float MIDDLE = 3.0f;

    private static final Set<Part> JAW = new HashSet<>();
    private static final Set<Part> GLOW = new HashSet<>();
    private static final Set<Part> ORBIT = new HashSet<>();
    private static final List<Part> PARTS = build();

    // It has no arms, so the whole ball tips back and forth on its legs.
    private static final Pose REAR = new Pose(-14, 0, 0, 0, 0, 0);
    private static final Pose SPIT = new Pose(14, 0, 0, 0, 0, 0);
    private static final Pose SQUAT = new Pose(10, 0, 0, 0, 0, 0);
    private static final Pose SOAR = new Pose(-10, 0, 0, 0, 0, 0);
    private static final Pose SLAM = new Pose(8, 0, 0, 0, 0, 0);
    private static final Pose LUNGE = new Pose(22, 0, 0, 0, 0, 0);

    private enum Attack { FIRE, LEAP, BITE }

    private static final class Maw extends Body {
        Attack attack;
        int nextFire;
        int nextLeap;
        int nextBite;
        float jaw;
        float orbit;
        /** Where the fireball or the leap is aimed. */
        Location aim;
        /** The fireball's start, or where the leap landed. */
        Location from;
        int landed;
        final Set<UUID> struck = new HashSet<>();

        Maw(Mob mob) {
            super(mob);
        }
    }

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        Random random = new Random(11);
        Material[] stones = {Material.COBBLED_DEEPSLATE, Material.DEEPSLATE, Material.BLACKSTONE,
                Material.COBBLED_DEEPSLATE, Material.TUFF};
        // The shell: lumps of rock spread evenly over a ball, leaving the mouth open at the front.
        int lumps = 96;
        for (int i = 0; i < lumps; i++) {
            double y = 1 - 2 * (i + 0.5) / lumps;
            double round = Math.sqrt(1 - y * y);
            double angle = i * Math.PI * (3 - Math.sqrt(5));
            double x = Math.cos(angle) * round;
            double z = Math.sin(angle) * round;
            if (z > 0.4 && Math.abs(x) < 0.82 && y > -0.45 && y < 0.55) {
                continue;
            }
            float size = 0.82f + random.nextFloat() * 0.28f;
            Part part = new Part(Limb.UPPER, stones[random.nextInt(stones.length)], (float) x * 1.9f,
                    MIDDLE + (float) y * 1.75f, (float) z * 1.55f, size, size * 0.85f, size,
                    random.nextFloat() * 36 - 18, random.nextFloat() * 36 - 18);
            parts.add(part);
            if (y < -0.05 && z > -0.2) {
                JAW.add(part);
            }
        }
        // The dark throat, with fire at the back of it.
        parts.add(new Part(Limb.UPPER, Material.BLACK_CONCRETE, 0, MIDDLE, -0.1f, 3.0f, 2.4f, 0.3f));
        glow(parts, Material.MAGMA_BLOCK, 0, MIDDLE - 0.15f, 0.08f, 1.3f, 0.8f, 0.1f, 0);
        // Teeth along both edges of the mouth, a wide root and a thin tip.
        for (int i = -3; i <= 3; i++) {
            float x = i * 0.43f;
            float curve = i * i * 0.05f;
            float long_ = i % 2 == 0 ? 1.0f : 0.8f;
            tooth(parts, x, 4.02f - curve, 1.62f - curve, -long_, false);
            if (i > -3) {
                tooth(parts, x - 0.21f, 2.05f + curve, 1.68f - curve, long_, true);
            }
        }
        // Glowing cracks: crooked lines over the outside.
        float[][][] cracks = {
                {{-50, 62}, {-30, 48}, {-38, 36}, {-55, 30}, {-62, 10}},
                {{25, 70}, {45, 52}, {40, 38}, {58, 22}, {52, 5}},
                {{40, -28}, {52, -40}, {38, -52}, {44, -68}},
                {{-35, -35}, {-52, -44}, {-45, -60}},
                {{150, 40}, {165, 18}, {150, -2}, {162, -25}},
                {{-120, 45}, {-105, 22}, {-122, 5}, {-110, -20}}};
        for (float[][] crack : cracks) {
            for (int i = 0; i + 1 < crack.length; i++) {
                Vector3f a = surface(crack[i]);
                Vector3f b = surface(crack[i + 1]);
                boolean jaw = a.y < MIDDLE && a.z > -0.3f;
                for (float along = 0.17f; along < 1; along += 0.33f) {
                    Vector3f at = new Vector3f(a).lerp(b, along);
                    Part part = glow(parts, Material.SHROOMLIGHT, at.x, at.y, at.z, 0.2f, 0.26f, 0.2f,
                            along > 0.5f ? 30 : -30);
                    if (jaw) {
                        JAW.add(part);
                    }
                }
            }
        }
        // Two stubby legs.
        for (int side : new int[] {1, -1}) {
            Limb leg = side > 0 ? Limb.LEFT_LEG : Limb.RIGHT_LEG;
            parts.add(new Part(leg, Material.DEEPSLATE, side * 1.2f, 1.0f, -0.1f, 0.95f, 0.85f, 1.0f, 0, side * 12));
            parts.add(new Part(leg, Material.COBBLED_DEEPSLATE, side * 1.45f, 0.32f, 0.1f, 1.3f, 0.64f, 1.5f));
            parts.add(new Part(leg, Material.BLACKSTONE, side * 1.45f, 0.62f, 0.2f, 0.85f, 0.4f, 0.9f, 8,
                    side * 10));
        }
        // Loose stones circling it.
        for (int i = 0; i < 7; i++) {
            double angle = i * Math.PI * 2 / 7;
            float size = 0.18f + random.nextFloat() * 0.18f;
            Part part = new Part(Limb.BODY, stones[i % stones.length], (float) Math.cos(angle) * 3.1f,
                    1.6f + random.nextFloat() * 2.8f, (float) Math.sin(angle) * 3.1f, size, size, size, 30, 40);
            parts.add(part);
            ORBIT.add(part);
        }
        return List.copyOf(parts);
    }

    /** A spot on the outside of the ball, from degrees round from the front and degrees up. */
    private static Vector3f surface(float[] spot) {
        double round = Math.toRadians(spot[0]);
        double up = Math.toRadians(spot[1]);
        return new Vector3f((float) (Math.sin(round) * Math.cos(up)) * 2.38f,
                MIDDLE + (float) Math.sin(up) * 2.2f, (float) (Math.cos(round) * Math.cos(up)) * 2.0f);
    }

    private static Part glow(List<Part> parts, Material block, float x, float y, float z, float wide, float tall,
                             float deep, float tiltZ) {
        Part part = new Part(Limb.UPPER, block, x, y, z, wide, tall, deep, 0, tiltZ);
        parts.add(part);
        GLOW.add(part);
        return part;
    }

    /** A tooth rooted at (x, y, z), long upwards, or downwards if the length is below zero. */
    private static void tooth(List<Part> parts, float x, float y, float z, float length, boolean jaw) {
        float tall = Math.abs(length);
        float way = Math.signum(length);
        Part root = new Part(Limb.UPPER, Material.TUFF, x, y + way * tall * 0.22f, z, 0.34f, tall * 0.48f, 0.3f);
        Part middle = new Part(Limb.UPPER, Material.TUFF, x, y + way * tall * 0.56f, z, 0.22f, tall * 0.36f, 0.2f);
        Part tip = new Part(Limb.UPPER, Material.POLISHED_DIORITE, x, y + way * tall * 0.84f, z, 0.1f,
                tall * 0.3f, 0.1f);
        for (Part part : List.of(root, middle, tip)) {
            parts.add(part);
            if (jaw) {
                JAW.add(part);
            }
        }
    }

    @Override
    void style(BlockDisplay display, Part part) {
        if (GLOW.contains(part)) {
            display.setBrightness(new Display.Brightness(15, 15));
        }
    }

    @Override
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
        Maw maw = (Maw) body;
        if (ORBIT.contains(part)) {
            Quaternionf spin = new Quaternionf().rotateY((float) Math.toRadians(maw.orbit));
            spin.transform(corner);
            turn.premul(spin);
        } else if (JAW.contains(part)) {
            // Swings on a hinge at the back of the mouth, which tips with the rest of the ball.
            Quaternionf lean = new Quaternionf().rotateX((float) Math.toRadians(body.pose.lean()));
            Vector3f pivot = new Vector3f(0, hipHeight() + 0.2f, 0);
            Vector3f hinge = lean.transform(new Vector3f(0, HINGE_Y, HINGE_Z).sub(pivot)).add(pivot);
            Quaternionf swing = new Quaternionf().rotateX((float) Math.toRadians(maw.jaw));
            swing.transform(corner.sub(hinge)).add(hinge);
            turn.premul(swing);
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
        return 1.2f;
    }

    @Override
    float shoulderHeight() {
        return 3f;
    }

    @Override
    Body newBody(Mob mob) {
        Maw maw = new Maw(mob);
        maw.nextFire = Bukkit.getCurrentTick() + 50;
        maw.nextLeap = Bukkit.getCurrentTick() + 100;
        return maw;
    }

    @Override
    boolean choose(Body body, Player target) {
        Maw maw = (Maw) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(maw.mob.getLocation());
        boolean sees = maw.mob.hasLineOfSight(target);
        if (distance <= BITE_REACH && now >= maw.nextBite) {
            maw.attack = Attack.BITE;
        } else if (distance > 5 && distance <= 16 && sees && now >= maw.nextLeap) {
            maw.attack = Attack.LEAP;
        } else if (distance > 4 && distance <= FIRE_RANGE && sees && now >= maw.nextFire) {
            maw.attack = Attack.FIRE;
        } else {
            return false;
        }
        maw.struck.clear();
        maw.aim = target.getLocation();
        maw.from = null;
        maw.landed = 0;
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Maw maw = (Maw) body;
        switch (maw.attack) {
            case FIRE -> fire(maw, tick);
            case LEAP -> leap(maw, tick);
            case BITE -> bite(maw, tick);
        }
    }

    /** The circling stones, and embers out of its cracks and mouth. */
    @Override
    void idle(Body body) {
        Maw maw = (Maw) body;
        int now = Bukkit.getCurrentTick();
        if (now % 3 == 0) {
            maw.orbit = (maw.orbit + 9) % 360;
            for (int i = 0; i < PARTS.size() && i < maw.parts.size(); i++) {
                if (ORBIT.contains(PARTS.get(i))) {
                    glide(maw, i, 3);
                }
            }
        }
        if (now % 10 == 0) {
            World world = maw.mob.getWorld();
            world.spawnParticle(Particle.FLAME, local(maw, 2.6, 1.4), 3, 0.6, 0.3, 0.2, 0.01);
            world.spawnParticle(Particle.LAVA, local(maw, 3.0, 0), 1, 1.0, 0.8, 1.0);
        }
    }

    /** Opens or closes the jaw over some ticks, in whatever pose it is given. */
    private void move(Maw maw, float jaw, Pose pose, int ticks) {
        maw.jaw = jaw;
        frame(maw, pose, ticks);
    }

    /** A spot this far up and forwards of its feet. */
    private static Location local(Maw maw, double up, double forward) {
        double angle = Math.toRadians(maw.yaw);
        return maw.mob.getLocation().add(-Math.sin(angle) * forward, up, Math.cos(angle) * forward);
    }

    /** Draws fire into its mouth, then spits it in a great ball. */
    private void fire(Maw maw, int tick) {
        Mob mob = maw.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            move(maw, GAPE, REAR, 18);
            world.playSound(mob.getLocation(), Sound.ENTITY_BLAZE_AMBIENT, 2, 0.5f);
        }
        if (tick <= 20 && mob.getTarget() instanceof Player target && target.getWorld() == world) {
            maw.aim = target.getLocation();
            face(maw, maw.aim);
        }
        // Charging: two spirals closing in on the mouth, and a swelling glow.
        if (tick < 32) {
            Location mouth = local(maw, 3.0, 2.3);
            double reach = 2.4 * (1 - tick / 32.0);
            for (int arm = 0; arm < 3; arm++) {
                double angle = tick * 0.45 + arm * Math.PI * 2 / 3;
                double across = Math.toRadians(maw.yaw);
                Location at = mouth.clone().add(Math.cos(across) * Math.cos(angle) * reach,
                        Math.sin(angle) * reach, Math.sin(across) * Math.cos(angle) * reach);
                mote(at, arm == 0 ? FLAME : EMBER, 1.5f);
            }
            sphere(mouth, 0.15 + tick * 0.022, tick);
        }
        if (tick < 32 && tick % 3 == 0) {
            Color colour = tick <= 20 ? AMBER : DANGER;
            circle(maw.aim, BLAST, colour, 1.4f);
            circle(maw.aim, BLAST * (tick + 1) / 32, EMBER, 1.1f);
        }
        if (tick == 32) {
            move(maw, GAPE, SPIT, 3);
            maw.from = local(maw, 3.0, 2.6);
            world.playSound(maw.from, Sound.ENTITY_GHAST_SHOOT, 2, 0.6f);
            world.playSound(maw.from, Sound.ENTITY_BLAZE_SHOOT, 2, 0.5f);
        }
        if (maw.from != null && maw.landed == 0) {
            double along = Math.min(1, (tick - 32) / (double) FLIGHT);
            Location end = maw.aim.clone().add(0, 0.6, 0);
            Location at = maw.from.clone()
                    .add(end.toVector().subtract(maw.from.toVector()).multiply(along));
            sphere(at, 0.9, tick);
            world.spawnParticle(Particle.FLAME, at, 12, 0.35, 0.35, 0.35, 0.02, null, true);
            world.spawnParticle(Particle.LARGE_SMOKE, at, 3, 0.2, 0.2, 0.2, 0.01, null, true);
            if (tick % 4 == 0) {
                circle(maw.aim, BLAST, DANGER, 1.4f);
            }
            boolean touched = tick > 33 && world.getPlayers().stream().anyMatch(player -> canHit(player)
                    && player.getLocation().add(0, 1, 0).distanceSquared(at) < 1.6 * 1.6);
            if (along >= 1 || touched) {
                maw.landed = tick;
                explode(maw, at);
            }
        }
        if (maw.landed > 0 && tick == maw.landed + 4) {
            move(maw, 0, STAND, 10);
        }
        if (maw.landed > 0 && tick >= maw.landed + 16) {
            maw.nextFire = Bukkit.getCurrentTick() + 120;
            maw.jaw = 0;
            finish(maw);
        }
    }

    /** A ball of fire made of dots, turning as it goes. */
    private static void sphere(Location middle, double radius, int tick) {
        int dots = (int) (18 + radius * 40);
        for (int i = 0; i < dots; i++) {
            double y = 1 - 2 * (i + 0.5) / dots;
            double round = Math.sqrt(1 - y * y);
            double angle = i * Math.PI * (3 - Math.sqrt(5)) + tick * 0.4;
            Location at = middle.clone().add(Math.cos(angle) * round * radius, y * radius,
                    Math.sin(angle) * round * radius);
            mote(at, i % 3 == 0 ? FLAME : i % 3 == 1 ? EMBER : DANGER, 1.6f);
        }
    }

    private void explode(Maw maw, Location at) {
        World world = at.getWorld();
        world.spawnParticle(Particle.EXPLOSION, at, 5, 1, 0.6, 1, 0, null, true);
        world.spawnParticle(Particle.FLAME, at, 90, 0.4, 0.4, 0.4, 0.22, null, true);
        world.spawnParticle(Particle.LAVA, at, 25, 1, 0.4, 1);
        world.spawnParticle(Particle.LARGE_SMOKE, at, 30, 1, 0.5, 1, 0.04);
        sphere(at, BLAST * 0.8, 0);
        circle(at.clone().subtract(0, 0.5, 0), BLAST, EMBER, 2.0f);
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 2, 0.8f);
        for (Player player : world.getPlayers()) {
            if (canHit(player) && player.getLocation().add(0, 0.8, 0).distanceSquared(at) <= BLAST * BLAST) {
                hit(maw.mob, player, damage(maw.mob, DAMAGE));
                player.setFireTicks(60);
            }
        }
    }

    /** Squats, leaps at the player and sends a ring out from where it comes down. */
    private void leap(Maw maw, int tick) {
        Mob mob = maw.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            move(maw, SHUT / 2, SQUAT, 14);
            world.playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1.5f, 0.6f);
        }
        if (maw.landed == 0) {
            if (tick <= 16 && mob.getTarget() instanceof Player target && target.getWorld() == world) {
                maw.aim = target.getLocation();
                face(maw, maw.aim);
            }
            if (tick % 3 == 0) {
                Color colour = tick <= 16 ? AMBER : DANGER;
                circle(maw.aim, WAVE, colour, 1.3f);
                circle(maw.aim, 2.2, colour, 1.3f);
                burst(mob.getLocation().add(0, 0.2, 0), Material.COBBLED_DEEPSLATE, 8, 1.2);
            }
            if (tick == 24) {
                move(maw, GAPE / 2, SOAR, 5);
                Vector way = maw.aim.toVector().subtract(mob.getLocation().toVector()).setY(0);
                // A mob keeps a little under a tenth less of its speed each tick in the air.
                double speed = Math.min(1.5, way.length() / 9.5);
                Vector jump = way.lengthSquared() > 0.01 ? way.normalize().multiply(speed) : new Vector();
                mob.setVelocity(jump.setY(0.9));
                world.playSound(mob.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1, 1.5f);
            }
            if (tick > 24) {
                world.spawnParticle(Particle.FLAME, mob.getLocation().add(0, 0.8, 0), 8, 0.8, 0.3, 0.8, 0.01);
                burst(mob.getLocation().add(0, 1, 0), Material.BLACKSTONE, 5, 0.9);
            }
            // Down again, or given up waiting if it is caught on something.
            if (tick > 30 && mob.isOnGround() || tick >= 70) {
                maw.landed = tick;
                maw.from = mob.getLocation();
                mob.setVelocity(new Vector());
                move(maw, GAPE, SLAM, 2);
                world.spawnParticle(Particle.EXPLOSION, maw.from.clone().add(0, 0.5, 0), 6, 1.5, 0.2, 1.5);
                burst(maw.from.clone().add(0, 0.3, 0), Material.COBBLED_DEEPSLATE, 100, 1.8);
                world.playSound(maw.from, Sound.ENTITY_GENERIC_EXPLODE, 2, 0.5f);
                world.playSound(maw.from, Sound.BLOCK_ANVIL_LAND, 1.5f, 0.5f);
            }
            return;
        }
        int after = tick - maw.landed;
        // Outwards a block every two ticks.
        if (after % 2 == 0 && after / 2 < WAVE) {
            double radius = after / 2 + 1.5;
            circle(maw.from, radius, EMBER, 2.2f);
            circle(maw.from.clone().add(0, 0.4, 0), radius, ROCK, 1.8f);
            for (int degrees = 0; degrees < 360; degrees += 24) {
                double angle = Math.toRadians(degrees);
                burst(maw.from.clone().add(Math.cos(angle) * radius, 0.15, Math.sin(angle) * radius),
                        Material.COBBLED_DEEPSLATE, 4, 0.2);
            }
            for (Player player : world.getPlayers()) {
                Location at = player.getLocation();
                double far = Math.hypot(at.getX() - maw.from.getX(), at.getZ() - maw.from.getZ());
                double up = at.getY() - maw.from.getY();
                if (canHit(player) && far <= radius + 0.3 && far > radius - 1.3 && up > -1.5 && up < 0.8
                        && maw.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE));
                    Vector away = at.toVector().subtract(maw.from.toVector()).setY(0);
                    player.setVelocity((away.lengthSquared() > 0.01 ? away.normalize().multiply(0.8)
                            : new Vector()).setY(0.6));
                }
            }
        }
        if (after == 10) {
            move(maw, 0, STAND, 10);
        }
        if (after >= 28) {
            maw.nextLeap = Bukkit.getCurrentTick() + 180;
            maw.jaw = 0;
            finish(maw);
        }
    }

    /** Opens wide, then lunges and snaps shut. */
    private void bite(Maw maw, int tick) {
        Mob mob = maw.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            move(maw, GAPE, REAR, 12);
            world.playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_AMBIENT, 2, 0.7f);
        }
        if (tick <= 8 && mob.getTarget() instanceof Player target && target.getWorld() == world) {
            face(maw, target.getLocation());
        }
        if (tick < 16 && tick % 3 == 0) {
            Color colour = tick <= 8 ? AMBER : DANGER;
            Location feet = mob.getLocation().add(0, 0.15, 0);
            Location last = feet;
            for (int degrees = -50; degrees <= 50; degrees += 20) {
                double angle = Math.toRadians(maw.yaw + degrees);
                Location at = feet.clone().add(-Math.sin(angle) * BITE_REACH, 0, Math.cos(angle) * BITE_REACH);
                line(last, at, colour, 1.3f);
                last = at;
            }
            line(last, feet, colour, 1.3f);
        }
        if (tick == 16) {
            move(maw, SHUT, LUNGE, 3);
        }
        if (tick == 19) {
            Location mouth = local(maw, 2.4, 2.8);
            world.playSound(mouth, Sound.ENTITY_EVOKER_FANGS_ATTACK, 2, 0.6f);
            world.playSound(mouth, Sound.BLOCK_STONE_BREAK, 2, 0.5f);
            world.spawnParticle(Particle.CRIT, mouth, 50, 1, 0.6, 1, 0.3);
            burst(mouth, Material.TUFF, 30, 0.9);
            // Two rows of teeth flashing shut.
            for (double side = -1.6; side <= 1.6; side += 0.25) {
                double angle = Math.toRadians(maw.yaw);
                Location at = mouth.clone().add(Math.cos(angle) * side, 0, Math.sin(angle) * side);
                mote(at.clone().add(0, 0.25 + side * side * 0.12, 0), Color.WHITE, 1.8f);
                mote(at.clone().add(0, -0.25 - side * side * 0.12, 0), Color.WHITE, 1.8f);
            }
            for (Player player : world.getPlayers()) {
                Vector to = player.getLocation().toVector().subtract(mob.getLocation().toVector());
                double up = to.getY();
                to.setY(0);
                double off = ((yawTo(mob.getLocation(), player.getLocation()) - maw.yaw) % 360 + 540) % 360 - 180;
                if (canHit(player) && to.length() <= BITE_REACH + 0.2 && up > -1.5 && up < 3.5
                        && (to.length() < 1.5 || Math.abs(off) <= 55)) {
                    hit(mob, player, damage(mob, DAMAGE));
                    player.setVelocity(to.lengthSquared() > 0.01 ? to.normalize().multiply(0.5).setY(0.3)
                            : new Vector(0, 0.3, 0));
                }
            }
        }
        if (tick == 26) {
            move(maw, 0, STAND, 8);
        }
        if (tick >= 36) {
            maw.nextBite = Bukkit.getCurrentTick() + 50;
            maw.jaw = 0;
            finish(maw);
        }
    }
}
