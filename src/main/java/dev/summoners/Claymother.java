package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The third boss: a hunched, dripping mass of clay with a crowned mask. She flings mud balls and drives a
 * pillar of mud up from under players.
 */
final class Claymother extends BlockBoss {

    static final String NAME = "claymother";

    private static final double DAMAGE = 18;
    private static final double RANGE = 22;
    private static final int BALLS = 5;
    private static final int FLIGHT = 24;
    private static final int WIND_UP = 30;
    private static final Color CLAY = Color.fromRGB(0xD7895F);
    private static final Color WET = Color.fromRGB(0x5D4037);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final int PILLAR_HEIGHT = 5;

    private static final List<Part> PARTS = build();

    // Throwing: one arm back over the shoulder, then flung forward.
    private static final Pose RIGHT_BACK = new Pose(-5, 15, -20, 10, -170, -10);
    private static final Pose RIGHT_FLING = new Pose(20, -15, -100, 0, -60, 10);
    private static final Pose LEFT_BACK = new Pose(-5, -15, -170, 10, -20, -10);
    private static final Pose LEFT_FLING = new Pose(20, 15, -60, -10, -100, 0);
    // Pillar: hands driven into the ground, then heaved up.
    private static final Pose PLANT = new Pose(40, 0, -60, -10, -60, 10);
    private static final Pose HEAVE = new Pose(-15, 0, -165, 20, -165, -20);

    private enum Attack { MUD, PILLAR }

    /** A mud ball in the air. */
    private static final class Ball {
        BlockDisplay display;
        Location from;
        Location to;
        int age;
    }

    private static final class Mother extends Body {
        Attack attack;
        int nextMud;
        int nextPillar;
        int thrown;
        Location spot;
        final List<Ball> balls = new ArrayList<>();
        final List<BlockDisplay> pillar = new ArrayList<>();
        final Set<UUID> struck = new HashSet<>();

        Mother(Mob mob) {
            super(mob);
        }
    }

    private final Set<Mother> mothers = new HashSet<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        // A curved back: each block of the trunk leans further forwards than the one below.
        parts.add(new Part(Limb.BODY, Material.BROWN_TERRACOTTA, 0, 1.75f, -0.15f, 1.35f, 0.9f, 1.05f, 8, 0));
        parts.add(new Part(Limb.UPPER, Material.PACKED_MUD, 0, 2.45f, -0.1f, 1.6f, 0.9f, 1.2f, 16, 0));
        parts.add(new Part(Limb.UPPER, Material.PACKED_MUD, 0, 3.15f, 0.05f, 2.2f, 1.05f, 1.35f, 26, 0));
        parts.add(new Part(Limb.UPPER, Material.BROWN_TERRACOTTA, 0, 3.75f, -0.05f, 1.9f, 0.65f, 1.2f, 36, 0));
        // Blocks turned across the trunk round off its corners.
        parts.add(new Part(Limb.UPPER, Material.PACKED_MUD, 0, 3.15f, 0, 1.45f, 1.45f, 1.22f, 0, 45));
        parts.add(new Part(Limb.UPPER, Material.PACKED_MUD, 0, 2.5f, -0.12f, 1.15f, 1.15f, 1.08f, 0, 45));
        parts.add(new Part(Limb.BODY, Material.BROWN_TERRACOTTA, 0, 1.8f, -0.18f, 0.95f, 0.95f, 0.95f, 0, 45));
        parts.add(new Part(Limb.UPPER, Material.BROWN_TERRACOTTA, 0, 3.55f, -0.3f, 1.3f, 0.8f, 1.0f, 45, 0));
        // The mask, sunk into the shoulders, with slanted eye slits and a pointed chin.
        parts.add(new Part(Limb.UPPER, Material.PACKED_MUD, 0, 3.9f, 0.75f, 0.75f, 0.8f, 0.55f));
        parts.add(new Part(Limb.UPPER, Material.PACKED_MUD, 0, 3.42f, 0.85f, 0.32f, 0.45f, 0.3f, 0, 45));
        parts.add(new Part(Limb.UPPER, Material.BLACK_CONCRETE, 0.17f, 3.92f, 1.03f, 0.12f, 0.45f, 0.03f, 0, -25));
        parts.add(new Part(Limb.UPPER, Material.BLACK_CONCRETE, -0.17f, 3.92f, 1.03f, 0.12f, 0.45f, 0.03f, 0, 25));
        // The crown: five points, the tallest in the middle.
        point(parts, 0, 4.25f, 0.8f, 0.85f, 0);
        for (int side : new int[] {1, -1}) {
            point(parts, side * 0.22f, 4.22f, 0.75f, 0.6f, -side * 18);
            point(parts, side * 0.36f, 4.15f, 0.65f, 0.42f, -side * 38);
        }
        for (int side : new int[] {1, -1}) {
            Limb leg = side > 0 ? Limb.LEFT_LEG : Limb.RIGHT_LEG;
            Limb arm = side > 0 ? Limb.LEFT_ARM : Limb.RIGHT_ARM;
            // Legs that widen into the ground.
            parts.add(new Part(leg, Material.BROWN_TERRACOTTA, side * 0.55f, 1.15f, -0.05f, 0.75f, 0.9f, 0.8f, 0,
                    side * 7));
            parts.add(new Part(leg, Material.PACKED_MUD, side * 0.7f, 0.55f, 0, 0.85f, 0.75f, 0.9f));
            parts.add(new Part(leg, Material.MUD, side * 0.75f, 0.16f, 0.05f, 1.2f, 0.32f, 1.3f));
            // Shoulder, arm, forearm and a heavy blunt fist.
            parts.add(new Part(arm, Material.PACKED_MUD, side * 1.3f, 3.35f, 0, 0.95f, 0.9f, 1.0f, 15, side * 30));
            parts.add(new Part(arm, Material.BROWN_TERRACOTTA, side * 1.55f, 2.65f, 0.05f, 0.62f, 1.0f, 0.65f, 0,
                    side * 12));
            parts.add(new Part(arm, Material.PACKED_MUD, side * 1.68f, 1.85f, 0.2f, 0.72f, 0.95f, 0.75f, -14, 0));
            parts.add(new Part(arm, Material.BROWN_TERRACOTTA, side * 1.7f, 1.18f, 0.35f, 0.85f, 0.6f, 0.9f, 10,
                    side * 8));
            // Drips hanging off the arms.
            parts.add(new Part(arm, Material.MUD, side * 1.75f, 0.72f, 0.4f, 0.12f, 0.45f, 0.12f));
            parts.add(new Part(arm, Material.MUD, side * 1.55f, 1.35f, -0.1f, 0.1f, 0.55f, 0.1f));
        }
        // Splatters: lumps stuck over the back and shoulders at odd angles. The same every time.
        Random random = new Random(7);
        Material[] muds = {Material.MUD, Material.PACKED_MUD, Material.BROWN_TERRACOTTA};
        for (int i = 0; i < 14; i++) {
            float x = random.nextFloat() * 2.2f - 1.1f;
            float y = 1.8f + random.nextFloat() * 2.0f;
            float z = i % 3 == 0 ? 0.5f + random.nextFloat() * 0.15f : -0.55f - random.nextFloat() * 0.2f;
            float size = 0.22f + random.nextFloat() * 0.22f;
            // Keeps the face clear.
            if (z > 0 && y > 3.2f && Math.abs(x) < 0.6f) {
                y -= 1.2f;
            }
            parts.add(new Part(Limb.UPPER, muds[i % muds.length], x * (y > 2.8f ? 1 : 0.7f), y, z, size, size * 0.8f,
                    size * 0.7f, random.nextFloat() * 40 - 20, random.nextFloat() * 40 - 20));
        }
        // Mud hanging in strings from the chest.
        for (float x : new float[] {-0.75f, -0.3f, 0.45f, 0.85f}) {
            parts.add(new Part(Limb.UPPER, Material.MUD, x, 2.2f, 0.6f, 0.11f, 0.7f, 0.11f));
        }
        return List.copyOf(parts);
    }

    /** One point of the crown, standing on (x, y, z) and leaning by tiltZ. */
    private static void point(List<Part> parts, float x, float y, float z, float tall, float tiltZ) {
        double lean = Math.toRadians(tiltZ);
        float wayX = (float) -Math.sin(lean);
        float wayY = (float) Math.cos(lean);
        parts.add(new Part(Limb.UPPER, Material.PACKED_MUD, x + wayX * tall * 0.3f, y + wayY * tall * 0.3f, z,
                0.19f, tall * 0.65f, 0.19f, 0, tiltZ));
        parts.add(new Part(Limb.UPPER, Material.TERRACOTTA, x + wayX * tall * 0.75f, y + wayY * tall * 0.75f, z,
                0.09f, tall * 0.45f, 0.09f, 0, tiltZ));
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
        return 3.45f;
    }

    @Override
    Body newBody(Mob mob) {
        Mother mother = new Mother(mob);
        mother.nextMud = Bukkit.getCurrentTick() + 40;
        mother.nextPillar = Bukkit.getCurrentTick() + 90;
        mothers.add(mother);
        return mother;
    }

    @Override
    boolean choose(Body body, Player target) {
        Mother mother = (Mother) body;
        int now = Bukkit.getCurrentTick();
        if (target.getLocation().distance(mother.mob.getLocation()) > RANGE || !mother.mob.hasLineOfSight(target)) {
            return false;
        }
        if (now >= mother.nextPillar) {
            mother.attack = Attack.PILLAR;
        } else if (now >= mother.nextMud) {
            mother.attack = Attack.MUD;
        } else {
            return false;
        }
        mother.thrown = 0;
        mother.struck.clear();
        mother.spot = null;
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Mother mother = (Mother) body;
        if (mother.attack == Attack.MUD) {
            mud(mother, tick);
        } else {
            pillar(mother, tick);
        }
    }

    /** Mud dripping off her, and the mud balls still in the air. */
    @Override
    void idle(Body body) {
        Mother mother = (Mother) body;
        if (Bukkit.getCurrentTick() % 5 == 0) {
            Location at = mother.mob.getLocation().add(0, 2.4, 0);
            at.getWorld().spawnParticle(Particle.FALLING_DUST, at, 4, 1.2, 0.8, 0.8, 0,
                    Material.PACKED_MUD.createBlockData());
        }
        for (Iterator<Ball> it = mother.balls.iterator(); it.hasNext(); ) {
            if (fly(mother, it.next())) {
                it.remove();
            }
        }
    }

    @Override
    public void run() {
        super.run();
        // Take away anything still out from a boss that has gone.
        mothers.removeIf(mother -> {
            if (mother.mob.isValid() && !mother.mob.isDead()) {
                return false;
            }
            clear(mother);
            return true;
        });
    }

    @Override
    void cleanUp() {
        mothers.forEach(Claymother::clear);
        mothers.clear();
    }

    private static void clear(Mother mother) {
        mother.balls.forEach(ball -> ball.display.remove());
        mother.balls.clear();
        mother.pillar.forEach(BlockDisplay::remove);
        mother.pillar.clear();
    }

    /** Five mud balls in quick succession: one at the player and the rest around them. */
    private void mud(Mother mother, int tick) {
        Mob mob = mother.mob;
        if (mob.getTarget() instanceof Player target && target.getWorld() == mob.getWorld()) {
            face(mother, target.getLocation());
            // A throw every eight ticks, swapping arms.
            if (tick >= 12 && (tick - 12) % 8 == 0 && mother.thrown < BALLS) {
                lob(mother, target, mother.thrown++);
            }
        }
        if (tick >= 2 && (tick - 2) % 8 == 0 && (tick - 2) / 8 < BALLS) {
            frame(mother, (tick - 2) / 8 % 2 == 0 ? RIGHT_BACK : LEFT_BACK, 7);
        }
        if (tick >= 10 && (tick - 10) % 8 == 0 && (tick - 10) / 8 < BALLS) {
            frame(mother, (tick - 10) / 8 % 2 == 0 ? RIGHT_FLING : LEFT_FLING, 4);
        }
        if (tick >= 58) {
            mother.nextMud = Bukkit.getCurrentTick() + 100;
            finish(mother);
        }
    }

    private void lob(Mother mother, Player target, int number) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Ball ball = new Ball();
        double side = number % 2 == 0 ? -1.6 : 1.6;
        double angle = Math.toRadians(mother.yaw);
        ball.from = mother.mob.getLocation().add(Math.cos(angle) * side, 4, Math.sin(angle) * side);
        ball.from.setYaw(0);
        ball.from.setPitch(0);
        ball.to = target.getLocation().add(0, 0.3, 0);
        if (number > 0) {
            double round = random.nextDouble(Math.PI * 2);
            double far = random.nextDouble(1.5, 3.5);
            ball.to.add(Math.cos(round) * far, 0, Math.sin(round) * far);
        }
        ball.display = ball.from.getWorld().spawn(ball.from, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(Material.MUD.createBlockData());
            display.setTeleportDuration(1);
            display.setTransformation(new Transformation(new Vector3f(-0.35f, -0.35f, -0.35f), new Quaternionf(),
                    new Vector3f(0.7f), new Quaternionf()));
        });
        mother.balls.add(ball);
        ball.from.getWorld().playSound(ball.from, Sound.BLOCK_MUD_BREAK, 2, 0.7f);
    }

    /** Moves a ball along its arc. True once it has burst. */
    private boolean fly(Mother mother, Ball ball) {
        double along = (double) ++ball.age / FLIGHT;
        Location at = ball.from.clone().add(ball.to.toVector().subtract(ball.from.toVector()).multiply(along));
        at.add(0, Math.sin(Math.PI * Math.min(1, along)) * 3, 0);
        ball.display.teleport(at);
        burst(at, Material.MUD, 3, 0.15);
        mote(at, WET, 1.6f);
        // Where it will land, shown all the time it is in the air.
        if (ball.age % 3 == 1) {
            Location spot = ball.to.clone().subtract(0, 0.3, 0);
            circle(spot, 1.6, ball.age > FLIGHT * 2 / 3 ? DANGER : CLAY, 1.1f);
        }
        boolean touched = at.getWorld().getPlayers().stream().anyMatch(player -> canHit(player)
                && player.getLocation().add(0, 1, 0).distanceSquared(at) < 1.2);
        if (ball.age < FLIGHT && !touched) {
            return false;
        }
        burst(at, Material.MUD, 50, 0.8);
        circle(at, 0.9, CLAY, 1.6f);
        circle(at, 1.6, WET, 1.6f);
        at.getWorld().spawnParticle(Particle.CLOUD, at, 8, 0.3, 0.1, 0.3, 0.05);
        at.getWorld().playSound(at, Sound.BLOCK_MUD_PLACE, 2, 0.5f);
        for (Player player : at.getWorld().getPlayers()) {
            if (canHit(player) && player.getLocation().add(0, 0.8, 0).distanceSquared(at) < 1.8 * 1.8) {
                hit(mother.mob, player, damage(mother.mob, DAMAGE) * 0.6);
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1));
            }
        }
        ball.display.remove();
        return true;
    }

    /** The ground churns under a player, then a pillar of mud bursts up through it. */
    private void pillar(Mother mother, int tick) {
        Mob mob = mother.mob;
        if (tick == 0 && mob.getTarget() instanceof Player target && target.getWorld() == mob.getWorld()) {
            mother.spot = ground(target.getLocation());
            frame(mother, PLANT, 16);
            mob.getWorld().playSound(mob.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1.5f, 0.6f);
        }
        Location spot = mother.spot;
        if (spot == null) {
            finish(mother);
            return;
        }
        World world = spot.getWorld();
        // The warning, on a spot that no longer moves: it bursts when the inner circle reaches the outer.
        if (tick < WIND_UP && tick % 2 == 0) {
            circle(spot, 1.5, tick > WIND_UP * 2 / 3 ? DANGER : CLAY, 1.3f);
            circle(spot, 1.5 * (tick + 2) / WIND_UP, WET, 1.1f);
            burst(spot.clone().add(0, 0.2, 0), Material.MUD, 6, 0.5);
            if (tick % 6 == 0) {
                world.playSound(spot, Sound.BLOCK_MUD_STEP, 2, 0.5f + tick * 0.02f);
            }
        }
        if (tick == WIND_UP) {
            frame(mother, HEAVE, 5);
            for (int up = 0; up < PILLAR_HEIGHT; up++) {
                rise(mother, up);
            }
            world.spawnParticle(Particle.BLOCK, spot.clone().add(0, 1, 0), 150, 0.9, 1.2, 0.9, 0,
                    Material.PACKED_MUD.createBlockData());
            world.spawnParticle(Particle.CLOUD, spot.clone().add(0, 0.3, 0), 25, 0.9, 0.2, 0.9, 0.08);
            circle(spot, 2.0, CLAY, 1.8f);
            world.playSound(spot, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.7f);
        }
        if (tick >= WIND_UP && tick < WIND_UP + 8) {
            for (Player player : world.getPlayers()) {
                Location at = player.getLocation();
                if (canHit(player) && Math.hypot(at.getX() - spot.getX(), at.getZ() - spot.getZ()) <= 1.4
                        && at.getY() - spot.getY() > -1.5 && at.getY() - spot.getY() < PILLAR_HEIGHT
                        && mother.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE));
                    player.setVelocity(new Vector(0, 1.0, 0));
                }
            }
        }
        if (tick == 52) {
            for (BlockDisplay block : mother.pillar) {
                burst(block.getLocation().add(0, 1, 0), Material.MUD, 25, 0.5);
            }
            mother.pillar.forEach(BlockDisplay::remove);
            mother.pillar.clear();
        }
        if (tick >= 60) {
            mother.nextPillar = Bukkit.getCurrentTick() + 150;
            finish(mother);
        }
    }

    /** One block of the pillar, narrower and more twisted the higher it is, sliding up out of the ground. */
    private void rise(Mother mother, int up) {
        float wide = 1.7f - up * 0.27f;
        Quaternionf twist = new Quaternionf().rotateY((float) Math.toRadians(up * 29));
        Vector3f corner = twist.transform(new Vector3f(-wide / 2, 0, -wide / 2));
        Material block = up % 2 == 0 ? Material.MUD : Material.PACKED_MUD;
        BlockDisplay display = mother.spot.getWorld().spawn(mother.spot, BlockDisplay.class, made -> {
            made.setPersistent(false);
            made.setBlock(block.createBlockData());
            made.setTransformation(new Transformation(corner, twist, new Vector3f(wide, 0.05f, wide),
                    new Quaternionf()));
        });
        mother.pillar.add(display);
        // A tick later, so the client sees where it starts before it glides.
        Bukkit.getScheduler().runTaskLater(SummonersPlugin.getPlugin(SummonersPlugin.class), () -> {
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(4);
            display.setTransformation(new Transformation(new Vector3f(corner).add(0, up, 0), twist,
                    new Vector3f(wide, 1.1f, wide), new Quaternionf()));
        }, 1);
    }

    /** The floor under a spot, looking a few blocks down. */
    private static Location ground(Location at) {
        Location spot = at.clone();
        spot.setYaw(0);
        spot.setPitch(0);
        for (int i = 0; i < 6 && spot.clone().subtract(0, 0.1, 0).getBlock().isPassable(); i++) {
            spot.setY(Math.ceil(spot.getY()) - 1);
        }
        return spot;
    }
}
