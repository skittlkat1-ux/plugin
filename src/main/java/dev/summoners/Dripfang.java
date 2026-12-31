package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.PointedDripstone;
import org.bukkit.block.BlockFace;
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
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The eighth boss: a cave spider with dripstone legs, clinging to a wall. It drops stalactites, drives
 * dripstone up out of the floor and brings down one great stalactite.
 */
final class Dripfang extends BlockBoss {

    static final String NAME = "dripfang";

    private static final double DAMAGE = 28;
    /** How far above the floor the husk hangs: low enough to still be hit with a sword. */
    private static final double HANG = 2.2;
    private static final int DROPS = 7;
    private static final double WAVE = 7;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color VENOM = Color.fromRGB(0x9B3DF0);
    private static final Color STONE = Color.fromRGB(0xC3A590);
    private static final Color SILK = Color.fromRGB(0xE8E4F0);

    /** How a block of a leg is turned round the body, and which leg it belongs to. */
    private record Leg(float round, int number, int side) {
    }

    private static final Map<Part, Leg> LEGS = new IdentityHashMap<>();
    private static final Set<Part> EYES = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<Part> PARTS = build();

    private enum Attack { STALACTITES, SPIKES, BOULDER }

    /** Something falling or rising that this boss put in the world. */
    private static final class Spike {
        BlockDisplay display;
        /** The floor spot it is for. */
        Location spot;
        int start;
    }

    private static final class Spider extends Body {
        Location anchor;
        boolean wall;
        Attack attack;
        int nextStalactites;
        int nextSpikes;
        int nextBoulder;
        int rest;
        /** How far the front legs are raised, in degrees. */
        float raise;
        float wanted;
        int dropped;
        Location spot;
        final List<Spike> spikes = new ArrayList<>();
        final List<Location> marks = new ArrayList<>();
        final Set<UUID> struck = new HashSet<>();

        Spider(Mob mob) {
            super(mob);
        }
    }

    private final Set<Spider> spiders = new HashSet<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        Material hide = Material.BLACKSTONE;
        Material plate = Material.POLISHED_BLACKSTONE;
        // Head, and a fat abdomen behind it.
        parts.add(new Part(Limb.UPPER, hide, 0, 1.55f, 0.35f, 1.4f, 1.0f, 1.2f));
        parts.add(new Part(Limb.UPPER, plate, 0, 2.05f, 0.35f, 1.0f, 0.3f, 0.95f));
        parts.add(new Part(Limb.UPPER, Material.DEEPSLATE, 0, 1.95f, -1.0f, 2.0f, 1.55f, 1.7f, 14, 0));
        parts.add(new Part(Limb.UPPER, hide, 0, 1.95f, -1.0f, 1.55f, 1.55f, 1.6f, 14, 45));
        parts.add(new Part(Limb.UPPER, plate, 0, 2.8f, -0.9f, 1.35f, 0.35f, 1.3f, 14, 0));
        parts.add(new Part(Limb.UPPER, Material.PURPLE_TERRACOTTA, 0, 1.6f, -1.95f, 1.1f, 0.9f, 0.3f, 14, 0));
        // Dripstone growing out of its back.
        float[][] growths = {{0, 3.25f, -0.9f, 0.9f}, {0.55f, 3.0f, -1.3f, 0.65f}, {-0.55f, 3.0f, -1.3f, 0.65f},
                {0.35f, 2.95f, -0.45f, 0.5f}, {-0.35f, 2.95f, -0.45f, 0.5f}};
        for (float[] growth : growths) {
            parts.add(new Part(Limb.UPPER, Material.DRIPSTONE_BLOCK, growth[0], growth[1] - growth[3] * 0.2f,
                    growth[2], 0.32f, growth[3] * 0.6f, 0.32f, -12, -growth[0] * 30));
            parts.add(new Part(Limb.UPPER, Material.BROWN_TERRACOTTA, growth[0] * 1.12f,
                    growth[1] + growth[3] * 0.3f, growth[2] - 0.08f, 0.13f, growth[3] * 0.55f, 0.13f, -12,
                    -growth[0] * 30));
        }
        // Four glowing slits of eyes, and two fangs.
        for (float[] eye : new float[][] {{-0.48f, 1.45f, 30}, {-0.17f, 1.6f, 12}, {0.17f, 1.6f, -12},
                {0.48f, 1.45f, -30}}) {
            Part part = new Part(Limb.UPPER, Material.AMETHYST_BLOCK, eye[0], eye[1], 0.97f, 0.14f, 0.34f, 0.05f,
                    0, eye[2]);
            parts.add(part);
            EYES.add(part);
        }
        for (int side : new int[] {1, -1}) {
            parts.add(new Part(Limb.UPPER, Material.DRIPSTONE_BLOCK, side * 0.32f, 0.95f, 0.85f, 0.24f, 0.45f,
                    0.26f, -12, side * 8));
            parts.add(new Part(Limb.UPPER, Material.CALCITE, side * 0.28f, 0.55f, 0.92f, 0.11f, 0.45f, 0.11f, -12,
                    side * 8));
        }
        // Eight jointed legs: up from the body, out, then down to long dripstone points.
        float[] rounds = {-55, -20, 15, 50};
        for (int side : new int[] {1, -1}) {
            for (int i = 0; i < 4; i++) {
                Leg leg = new Leg(rounds[i] * side, i, side);
                float reach = i == 0 || i == 3 ? 1.08f : 1.0f;
                segment(parts, leg, Material.DEEPSLATE, 0.5f, 1.6f, 1.7f, 2.75f, 0.42f, reach);
                segment(parts, leg, Material.DRIPSTONE_BLOCK, 1.65f, 2.75f, 2.85f, 2.35f, 0.5f, reach);
                segment(parts, leg, Material.DRIPSTONE_BLOCK, 2.8f, 2.4f, 3.35f, 0.5f, 0.4f, reach);
                segment(parts, leg, Material.BROWN_TERRACOTTA, 3.32f, 0.6f, 3.5f, -0.45f, 0.24f, reach);
                segment(parts, leg, Material.CALCITE, 3.49f, -0.4f, 3.55f, -1.3f, 0.11f, reach);
            }
        }
        // Not copied, so that each block keeps its own place in the maps above.
        return java.util.Collections.unmodifiableList(parts);
    }

    /** A length of leg between two points, given for the left side and mirrored for the right. */
    private static void segment(List<Part> parts, Leg leg, Material block, float fromX, float fromY, float toX,
                                float toY, float thick, float reach) {
        float x = (fromX + toX) / 2 * reach * leg.side();
        float length = (float) Math.hypot(toX - fromX, toY - fromY) * reach;
        float angle = (float) Math.toDegrees(Math.atan2(toY - fromY, (toX - fromX) * leg.side()));
        Part part = new Part(Limb.UPPER, block, x, (fromY + toY) / 2, 0.1f, length, thick, thick, 0, angle);
        parts.add(part);
        LEGS.put(part, leg);
    }

    @Override
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
        Leg leg = LEGS.get(part);
        if (leg == null) {
            return;
        }
        Spider spider = (Spider) body;
        // Each leg twitches in its own time, and the front pair rear up to strike.
        float lift = (float) Math.sin(Bukkit.getCurrentTick() * 0.12 + leg.number() * 1.9 + leg.side()) * 4;
        if (leg.number() == 0) {
            lift += spider.raise;
        }
        Quaternionf up = new Quaternionf().rotateZ((float) Math.toRadians(lift * leg.side()));
        Vector3f hip = new Vector3f(0.5f * leg.side(), 1.6f, 0.1f);
        up.transform(corner.sub(hip)).add(hip);
        turn.premul(up);
        Quaternionf round = new Quaternionf().rotateY((float) Math.toRadians(leg.round()));
        round.transform(corner);
        turn.premul(round);
    }

    @Override
    void style(BlockDisplay display, Part part) {
        if (EYES.contains(part)) {
            display.setBrightness(new Display.Brightness(15, 15));
        }
    }

    @Override
    boolean footsteps() {
        return false;
    }

    @Override
    boolean walks() {
        return false;
    }

    @Override
    boolean turns(Body body) {
        return !((Spider) body).wall;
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
        return 1.4f;
    }

    @Override
    float shoulderHeight() {
        return 1.6f;
    }

    @Override
    Body newBody(Mob mob) {
        Spider spider = new Spider(mob);
        int now = Bukkit.getCurrentTick();
        spider.nextBoulder = now + 160;
        spider.nextSpikes = now + 80;
        spiders.add(spider);
        mob.setGravity(false);
        mob.setAware(false);
        cling(spider);
        return spider;
    }

    /** Moves to the nearest wall and faces away from it, or hangs where it is if there is none close. */
    private void cling(Spider spider) {
        Mob mob = spider.mob;
        Location floor = floor(mob.getLocation());
        World world = floor.getWorld();
        Location from = floor.clone().add(0, HANG + 1.5, 0);
        double best = 14;
        Vector towards = null;
        for (Vector way : new Vector[] {new Vector(1, 0, 0), new Vector(-1, 0, 0), new Vector(0, 0, 1),
                new Vector(0, 0, -1)}) {
            RayTraceResult found = world.rayTraceBlocks(from, way, best, FluidCollisionMode.NEVER, true);
            if (found != null) {
                double far = found.getHitPosition().distance(from.toVector());
                if (far < best) {
                    best = far;
                    towards = way;
                }
            }
        }
        Location anchor = floor.clone().add(0, HANG, 0);
        spider.wall = false;
        if (towards != null && best > 2) {
            // Far enough out for the abdomen to sit just clear of the stone.
            anchor.add(towards.clone().multiply(best - 2));
            spider.wall = true;
        } else if (towards != null) {
            spider.wall = true;
        }
        if (spider.wall) {
            spider.yaw = (float) Math.toDegrees(Math.atan2(towards.getX(), -towards.getZ()));
        }
        anchor.setYaw(spider.yaw);
        anchor.setPitch(0);
        spider.anchor = anchor;
        // Its blocks are riding it, so they are taken off to move and put back on the next tick.
        spider.parts.forEach(BlockDisplay::remove);
        mob.teleport(anchor);
        mob.setRotation(spider.yaw, 0);
        mob.setBodyYaw(spider.yaw);
    }

    /** The floor under a spot, looking some way down. */
    private static Location floor(Location at) {
        Location spot = at.clone();
        spot.setYaw(0);
        spot.setPitch(0);
        for (int i = 0; i < 14 && spot.clone().subtract(0, 0.1, 0).getBlock().isPassable(); i++) {
            spot.setY(Math.ceil(spot.getY()) - 1);
        }
        return spot;
    }

    /** How high above a floor spot the cave roof is, up to the height given. */
    private static double roof(Location spot, double most) {
        RayTraceResult found = spot.getWorld().rayTraceBlocks(spot.clone().add(0, 1, 0), new Vector(0, 1, 0),
                most - 1, FluidCollisionMode.NEVER, true);
        return found == null ? most : found.getHitPosition().getY() - spot.getY();
    }

    /** Keeps hold of its wall, watches for players and moves its legs. */
    @Override
    void idle(Body body) {
        Spider spider = (Spider) body;
        Mob mob = spider.mob;
        int now = Bukkit.getCurrentTick();
        mob.setVelocity(new Vector());
        // Something else moved it, so it takes hold where it has ended up.
        if (mob.getWorld() != spider.anchor.getWorld() || mob.getLocation().distanceSquared(spider.anchor) > 4) {
            cling(spider);
            return;
        }
        if (now % 10 == 0) {
            Player nearest = null;
            double best = 32 * 32;
            for (Player player : mob.getWorld().getPlayers()) {
                double far = player.getLocation().distanceSquared(mob.getLocation());
                if (canHit(player) && far < best) {
                    best = far;
                    nearest = player;
                }
            }
            mob.setTarget(nearest);
        }
        spider.raise += Math.clamp(spider.wanted - spider.raise, -9, 9);
        if (now % 2 == 0) {
            for (int i = 0; i < spider.parts.size() && i < PARTS.size(); i++) {
                if (LEGS.containsKey(PARTS.get(i))) {
                    glide(spider, i, 2);
                }
            }
        }
        if (now % 6 == 0) {
            World world = mob.getWorld();
            // A strand of silk up to the roof.
            Location top = mob.getLocation().add(0, 3, 0);
            RayTraceResult found = world.rayTraceBlocks(top, new Vector(0, 1, 0), 16, FluidCollisionMode.NEVER, true);
            if (found != null) {
                line(top, found.getHitPosition().toLocation(world), SILK, 0.8f);
            }
            world.spawnParticle(Particle.DRIPPING_DRIPSTONE_WATER, mob.getLocation().add(0, 1, 0), 2, 1.2, 0.3, 1.2);
        }
    }

    @Override
    boolean choose(Body body, Player target) {
        Spider spider = (Spider) body;
        int now = Bukkit.getCurrentTick();
        if (now < spider.rest || target.getLocation().distance(spider.mob.getLocation()) > 26) {
            return false;
        }
        if (now >= spider.nextBoulder) {
            spider.attack = Attack.BOULDER;
        } else if (now >= spider.nextSpikes) {
            spider.attack = Attack.SPIKES;
        } else if (now >= spider.nextStalactites) {
            spider.attack = Attack.STALACTITES;
        } else {
            return false;
        }
        spider.struck.clear();
        spider.marks.clear();
        spider.dropped = 0;
        spider.spot = floor(target.getLocation());
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Spider spider = (Spider) body;
        if (tick > 0 && spider.mob.getTarget() instanceof Player target
                && target.getWorld() == spider.mob.getWorld() && tick % 4 == 0) {
            face(spider, target.getLocation());
        }
        switch (spider.attack) {
            case STALACTITES -> stalactites(spider, tick);
            case SPIKES -> spikes(spider, tick);
            case BOULDER -> boulder(spider, tick);
        }
    }

    private void done(Spider spider) {
        spider.wanted = 0;
        spider.spikes.forEach(spike -> spike.display.remove());
        spider.spikes.clear();
        spider.rest = Bukkit.getCurrentTick() + 30;
        finish(spider);
    }

    /** Small stalactites, one after another, each over where the player is then. */
    private void stalactites(Spider spider, int tick) {
        World world = spider.mob.getWorld();
        if (tick == 0) {
            spider.wanted = 25;
            world.playSound(spider.mob.getLocation(), Sound.ENTITY_SPIDER_AMBIENT, 2, 0.5f);
        }
        if (tick % 7 == 0 && spider.dropped < DROPS && spider.mob.getTarget() instanceof Player target
                && target.getWorld() == world) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            Spike spike = new Spike();
            spike.start = tick;
            spike.spot = floor(target.getLocation());
            if (spider.dropped % 2 == 1) {
                spike.spot.add(random.nextDouble(-2.5, 2.5), 0, random.nextDouble(-2.5, 2.5));
            }
            spider.dropped++;
            double height = Math.max(3, roof(spike.spot, 10) - 1.6);
            BlockData point = point(BlockFace.DOWN);
            spike.display = spawn(spike.spot.clone().add(0, height, 0), point, 1.0f, 1.6f);
            spider.spikes.add(spike);
            world.playSound(spike.spot, Sound.BLOCK_POINTED_DRIPSTONE_DRIP_WATER, 2, 0.6f);
        }
        for (var it = spider.spikes.iterator(); it.hasNext(); ) {
            Spike spike = it.next();
            int age = tick - spike.start;
            if (age < 18) {
                if (age % 3 == 0) {
                    circle(spike.spot, 1.2, age < 12 ? AMBER : DANGER, 1.2f);
                }
                continue;
            }
            // Falls over eight ticks, gathering speed.
            double along = Math.min(1, (age - 17) / 8.0);
            double height = Math.max(3, roof(spike.spot, 10) - 1.6);
            Location at = spike.spot.clone().add(0, height * (1 - along * along), 0);
            spike.display.teleport(at);
            mote(at.clone().add(0, 1.6, 0), STONE, 1.2f);
            if (along >= 1) {
                burst(spike.spot.clone().add(0, 0.3, 0), Material.DRIPSTONE_BLOCK, 30, 0.4);
                world.playSound(spike.spot, Sound.BLOCK_POINTED_DRIPSTONE_LAND, 2, 0.8f);
                strike(spider, spike.spot, 1.2, 0.4, 0.2);
                spider.struck.clear();
                spike.display.remove();
                it.remove();
            }
        }
        if (spider.dropped >= DROPS && spider.spikes.isEmpty() || tick >= 110) {
            spider.nextStalactites = Bukkit.getCurrentTick() + 80;
            done(spider);
        }
    }

    /** Lines of dripstone bursting up out of the floor, one heading for the player and one each side. */
    private void spikes(Spider spider, int tick) {
        World world = spider.spot.getWorld();
        if (tick == 0) {
            spider.wanted = 60;
            Location start = floor(spider.mob.getLocation());
            Vector way = spider.spot.toVector().subtract(start.toVector()).setY(0);
            if (way.lengthSquared() < 0.01) {
                way = new Vector(0, 0, 1);
            }
            way.normalize();
            for (int far = 1; far <= 11; far++) {
                for (double degrees : new double[] {-28, 0, 28}) {
                    Vector turned = way.clone().rotateAroundY(Math.toRadians(degrees)).multiply(far * 1.5);
                    spider.marks.add(floor(start.clone().add(turned).add(0, 1.5, 0)));
                }
            }
            world.playSound(start, Sound.ENTITY_SPIDER_HURT, 2, 0.5f);
        }
        if (tick < 24 && tick % 4 == 0) {
            for (Location mark : spider.marks) {
                circle(mark, 0.6, tick < 16 ? AMBER : DANGER, 1.0f);
            }
        }
        if (tick == 24) {
            spider.wanted = -15;
        }
        // Outwards, a step of all three lines every two ticks.
        if (tick >= 24 && (tick - 24) % 2 == 0 && (tick - 24) / 2 < 11) {
            int step = (tick - 24) / 2;
            for (int line = 0; line < 3; line++) {
                Location mark = spider.marks.get(step * 3 + line);
                Spike spike = new Spike();
                spike.spot = mark;
                spike.start = tick;
                spike.display = spawn(mark.clone().add(0, -1.8, 0), point(BlockFace.UP), 1.3f, 1.9f);
                spider.spikes.add(spike);
                burst(mark.clone().add(0, 0.2, 0), Material.DRIPSTONE_BLOCK, 16, 0.4);
                strike(spider, mark, 1.1, 0.7, 0.8);
            }
            world.playSound(spider.marks.get(step * 3 + 1), Sound.BLOCK_DRIPSTONE_BLOCK_BREAK, 2, 0.6f);
        }
        for (var it = spider.spikes.iterator(); it.hasNext(); ) {
            Spike spike = it.next();
            int age = tick - spike.start;
            if (age == 1) {
                spike.display.setTeleportDuration(3);
                spike.display.teleport(spike.spot);
            } else if (age == 14) {
                burst(spike.spot.clone().add(0, 0.6, 0), Material.DRIPSTONE_BLOCK, 14, 0.3);
                spike.display.remove();
                it.remove();
            }
        }
        if (tick >= 62) {
            spider.nextSpikes = Bukkit.getCurrentTick() + 170;
            done(spider);
        }
    }

    /** One huge stalactite over the player, which sends out a ring when it lands. */
    private void boulder(Spider spider, int tick) {
        Location spot = spider.spot;
        World world = spot.getWorld();
        double height = Math.max(4, roof(spot, 14) - 4);
        if (tick == 0) {
            spider.wanted = 70;
            // Three pieces, each narrower than the one above.
            float[][] pieces = {{2.6f, 1.3f, 2.4f}, {1.7f, 1.3f, 1.1f}, {0.9f, 1.2f, 0}};
            for (float[] piece : pieces) {
                Spike spike = new Spike();
                spike.spot = spot.clone().add(0, piece[2], 0);
                BlockData block = piece[2] == 0 ? point(BlockFace.DOWN) : Material.DRIPSTONE_BLOCK.createBlockData();
                spike.display = spawn(spike.spot.clone().add(0, height, 0), block, piece[0], piece[1]);
                spider.spikes.add(spike);
            }
            world.playSound(spot, Sound.BLOCK_DRIPSTONE_BLOCK_BREAK, 3, 0.5f);
        }
        if (tick < 40 && tick % 3 == 0) {
            circle(spot, WAVE, tick < 26 ? AMBER : DANGER, 1.3f);
            circle(spot, 2.0, DANGER, 1.3f);
            circle(spot, WAVE * (tick + 1) / 40, STONE, 1.0f);
            burst(spot.clone().add(0, height + 2, 0), Material.DRIPSTONE_BLOCK, 14, 1.0);
        }
        // Held overhead, then it drops.
        if (tick >= 30 && tick <= 40) {
            double along = (tick - 30) / 10.0;
            for (Spike spike : spider.spikes) {
                spike.display.teleport(spike.spot.clone().add(0, height * (1 - along * along), 0));
            }
        }
        if (tick == 40) {
            world.spawnParticle(Particle.EXPLOSION, spot.clone().add(0, 0.6, 0), 8, 1.3, 0.3, 1.3, 0, null, true);
            burst(spot.clone().add(0, 0.8, 0), Material.DRIPSTONE_BLOCK, 180, 1.4);
            world.playSound(spot, Sound.ENTITY_GENERIC_EXPLODE, 3, 0.6f);
            world.playSound(spot, Sound.BLOCK_POINTED_DRIPSTONE_LAND, 3, 0.5f);
            strike(spider, spot, 2.0, 1.0, 0.7);
        }
        if (tick >= 40 && (tick - 40) % 2 == 0 && (tick - 40) / 2 < WAVE) {
            double radius = (tick - 40) / 2 + 1;
            circle(spot, radius, STONE, 2.2f);
            circle(spot.clone().add(0, 0.4, 0), radius, VENOM, 1.5f);
            for (int degrees = 0; degrees < 360; degrees += 30) {
                double angle = Math.toRadians(degrees);
                burst(spot.clone().add(Math.cos(angle) * radius, 0.15, Math.sin(angle) * radius),
                        Material.DRIPSTONE_BLOCK, 3, 0.15);
            }
            for (Player player : world.getPlayers()) {
                Location at = player.getLocation();
                double far = Math.hypot(at.getX() - spot.getX(), at.getZ() - spot.getZ());
                double up = at.getY() - spot.getY();
                if (canHit(player) && far <= radius + 0.3 && far > radius - 1.3 && up > -1.5 && up < 0.8
                        && spider.struck.add(player.getUniqueId())) {
                    hit(spider.mob, player, damage(spider.mob, DAMAGE) * 0.75);
                    Vector away = at.toVector().subtract(spot.toVector()).setY(0);
                    player.setVelocity((away.lengthSquared() > 0.01 ? away.normalize().multiply(0.8)
                            : new Vector()).setY(0.55));
                }
            }
        }
        if (tick == 56) {
            spider.spikes.forEach(spike -> burst(spike.spot.clone().add(0, 0.6, 0), Material.DRIPSTONE_BLOCK, 30,
                    0.7));
        }
        if (tick >= 56) {
            spider.nextBoulder = Bukkit.getCurrentTick() + 260;
            done(spider);
        }
    }

    /** Hurts whoever is over a floor spot, once until the struck list is cleared. */
    private void strike(Spider spider, Location spot, double radius, double share, double lift) {
        for (Player player : spot.getWorld().getPlayers()) {
            Location at = player.getLocation();
            double up = at.getY() - spot.getY();
            if (canHit(player) && Math.hypot(at.getX() - spot.getX(), at.getZ() - spot.getZ()) <= radius
                    && up > -1.5 && up < 3 && spider.struck.add(player.getUniqueId())) {
                hit(spider.mob, player, damage(spider.mob, DAMAGE) * share);
                player.setVelocity(new Vector(0, lift, 0));
            }
        }
    }

    private static BlockData point(BlockFace way) {
        BlockData data = Material.POINTED_DRIPSTONE.createBlockData();
        if (data instanceof PointedDripstone dripstone) {
            dripstone.setVerticalDirection(way);
            dripstone.setThickness(PointedDripstone.Thickness.TIP);
        }
        return data;
    }

    /** A block standing on a spot, centred on it. */
    private static BlockDisplay spawn(Location at, BlockData block, float wide, float tall) {
        return at.getWorld().spawn(at, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(block);
            display.setTeleportDuration(1);
            display.setTransformation(new Transformation(new Vector3f(-wide / 2, 0, -wide / 2), new Quaternionf(),
                    new Vector3f(wide, tall, wide), new Quaternionf()));
        });
    }

    @Override
    public void run() {
        super.run();
        spiders.removeIf(spider -> {
            if (spider.mob.isValid() && !spider.mob.isDead()) {
                return false;
            }
            spider.spikes.forEach(spike -> spike.display.remove());
            return true;
        });
    }

    @Override
    void cleanUp() {
        for (Spider spider : spiders) {
            spider.spikes.forEach(spike -> spike.display.remove());
            // Left unable to fall or think otherwise.
            spider.mob.setGravity(true);
        }
        spiders.clear();
    }
}
