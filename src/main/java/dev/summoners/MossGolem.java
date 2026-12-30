package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The Moss Golem: an invisible husk that does the walking and takes the hits, dressed in block
 * displays. Needs no resource pack. Run every tick.
 */
final class MossGolem implements Listener, Runnable {

    /** Any spawner with this name spawns the golem. */
    static final String NAME = "mossgolem";

    private static final double SMASH_RADIUS = 5;
    private static final double SMASH_DAMAGE = 12;
    private static final double ROCK_RADIUS = 2.5;
    /** Ticks a thrown rock is in the air. */
    private static final int FLIGHT = 20;

    private static final int VINES = 5;
    private static final double VINE_RANGE = 10;
    private static final int VINE_HEIGHT = 3;

    private enum Group { BODY, UPPER, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG, ROCK }

    /** A block in the golem: x is to its left, y up and z forwards, from its feet to the block's middle. */
    private record Part(Group group, Material block, float x, float y, float z, float wide, float tall, float deep) {
    }

    private static final List<Part> PARTS = List.of(
            new Part(Group.LEFT_LEG, Material.MOSSY_COBBLESTONE, 0.48f, 0.7f, 0, 0.65f, 1.4f, 0.7f),
            new Part(Group.RIGHT_LEG, Material.MOSSY_COBBLESTONE, -0.48f, 0.7f, 0, 0.65f, 1.4f, 0.7f),
            new Part(Group.BODY, Material.MOSSY_STONE_BRICKS, 0, 1.55f, 0, 1.45f, 0.4f, 0.85f),
            new Part(Group.UPPER, Material.MOSS_BLOCK, 0, 2.5f, 0, 2.1f, 1.6f, 1.2f),
            new Part(Group.UPPER, Material.MOSS_BLOCK, 0.9f, 3.35f, -0.05f, 0.8f, 0.55f, 0.95f),
            new Part(Group.UPPER, Material.MOSS_BLOCK, -0.9f, 3.35f, -0.05f, 0.8f, 0.55f, 0.95f),
            new Part(Group.UPPER, Material.FLOWERING_AZALEA_LEAVES, 0.35f, 3.3f, -0.45f, 0.7f, 0.6f, 0.6f),
            new Part(Group.UPPER, Material.GREEN_TERRACOTTA, 0, 3.75f, 0.3f, 0.9f, 0.85f, 0.9f),
            new Part(Group.UPPER, Material.VERDANT_FROGLIGHT, 0.2f, 3.8f, 0.77f, 0.18f, 0.14f, 0.06f),
            new Part(Group.UPPER, Material.VERDANT_FROGLIGHT, -0.2f, 3.8f, 0.77f, 0.18f, 0.14f, 0.06f),
            new Part(Group.LEFT_ARM, Material.MOSS_BLOCK, 1.38f, 2.25f, 0, 0.55f, 2.0f, 0.65f),
            new Part(Group.RIGHT_ARM, Material.MOSS_BLOCK, -1.38f, 2.25f, 0, 0.55f, 2.0f, 0.65f),
            new Part(Group.LEFT_ARM, Material.MOSSY_COBBLESTONE, 1.38f, 1.05f, 0, 0.8f, 0.65f, 0.85f),
            new Part(Group.RIGHT_ARM, Material.MOSSY_COBBLESTONE, -1.38f, 1.05f, 0, 0.8f, 0.65f, 0.85f));

    /** The boulder in the golem's hands. It only exists while it is being held. */
    private static final Part HELD_ROCK =
            new Part(Group.ROCK, Material.MOSSY_COBBLESTONE, 0, 0.85f, 0, 1.2f, 1.2f, 1.2f);

    /** One frame: how far the chest leans forward and each arm is swung, in degrees. */
    private record Pose(float lean, float leftArm, float rightArm, boolean rock) {
    }

    private static final Pose STAND = new Pose(0, 0, 0, false);
    // Smash: two frames.
    private static final Pose SMASH_RAISE = new Pose(-12, -170, -170, false);
    private static final Pose SMASH_DOWN = new Pose(38, -48, -48, false);
    // Rock throw: three frames.
    private static final Pose ROCK_GRAB = new Pose(40, -40, -40, true);
    private static final Pose ROCK_LIFT = new Pose(-10, -170, -170, true);
    private static final Pose ROCK_THROW = new Pose(22, -80, -80, false);

    // Vines: one frame, hands to the ground.
    private static final Pose VINE_PLANT = new Pose(45, -55, -55, false);

    private static final class Golem {
        final Mob mob;
        final List<BlockDisplay> parts = new ArrayList<>();
        Pose pose = STAND;
        float swing;
        BlockDisplay held;
        /** How far above the mob's feet the blocks riding it sit. */
        float ride;
        boolean measured;
        boolean turning;
        /** Ticks into the current attack, or -1 while walking. */
        int ticks = -1;
        boolean throwing;
        boolean vining;
        int nextVines;
        /** Where the vines come up, the blocks of the ones that have, and who they have already hit. */
        final List<Location> vineSpots = new ArrayList<>();
        final List<BlockDisplay> vines = new ArrayList<>();
        final Set<UUID> vineHit = new HashSet<>();
        float yaw;
        /** Where the rock being thrown will land. */
        Location aim;
        BlockDisplay rock;
        Vector from;
        int rockTicks;
        int nextSmash;
        int nextThrow;
        /** How far through its stride it is, and how far the legs are swinging. */
        double walked;
        double reach;
        double pace;
        Location last;
        /** Walking does not take over until the last attack frame has finished gliding. */
        int settled;

        Golem(Mob mob) {
            this.mob = mob;
            this.yaw = mob.getLocation().getYaw();
            this.last = mob.getLocation();
        }
    }

    private final Map<UUID, Golem> golems = new HashMap<>();
    /** True while the golem's own attack is being dealt, so it is not mistaken for a plain husk hit. */
    private boolean striking;

    void attach(Mob mob) {
        if (golems.containsKey(mob.getUniqueId()) || mob.isDead()) {
            return;
        }
        mob.setInvisible(true);
        mob.setSilent(true);
        mob.setAware(true);
        base(mob, Attribute.KNOCKBACK_RESISTANCE, 1);
        base(mob, Attribute.SPAWN_REINFORCEMENTS, 0);
        Golem golem = new Golem(mob);
        golem.nextThrow = Bukkit.getCurrentTick() + 40;
        golem.nextVines = Bukkit.getCurrentTick() + 100;
        golems.put(mob.getUniqueId(), golem);
        dress(golem);
    }

    private static void base(Mob mob, Attribute attribute, double value) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    /**
     * The blocks ride on the mob, so the game moves them together with it. Moving them to it every tick
     * instead made the golem jitter.
     */
    private void dress(Golem golem) {
        golem.parts.forEach(BlockDisplay::remove);
        golem.parts.clear();
        if (golem.held != null) {
            golem.held.remove();
            golem.held = null;
        }
        // A husk's riders sit just above its head. The real figure is read once they are aboard.
        golem.ride = (float) (golem.mob.getHeight() + 0.125);
        golem.measured = false;
        for (Part part : PARTS) {
            golem.parts.add(wear(golem, part));
        }
    }

    private BlockDisplay wear(Golem golem, Part part) {
        Location at = golem.mob.getLocation();
        at.setYaw(golem.yaw);
        at.setPitch(0);
        BlockDisplay worn = at.getWorld().spawn(at, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(part.block().createBlockData());
            display.setTeleportDuration(2);
            if (part.block() == Material.VERDANT_FROGLIGHT) {
                display.setBrightness(new Display.Brightness(15, 15));
            }
            display.setTransformation(place(golem, part));
        });
        golem.mob.addPassenger(worn);
        return worn;
    }

    /** A block's place for the golem's current pose, measured from where it rides. */
    private static Transformation place(Golem golem, Part part) {
        Transformation at = place(part, golem.pose, golem.swing);
        at.getTranslation().y -= golem.ride;
        return at;
    }

    /** Where one block sits for a pose. swing is the walking swing of the left leg, in degrees. */
    private static Transformation place(Part part, Pose pose, float swing) {
        Quaternionf turn = new Quaternionf();
        Vector3f corner = new Vector3f(part.x() - part.wide() / 2, part.y() - part.tall() / 2,
                part.z() - part.deep() / 2);
        float limb = switch (part.group()) {
            case LEFT_ARM -> pose.leftArm() - swing * 0.6f;
            case RIGHT_ARM -> pose.rightArm() + swing * 0.6f;
            case ROCK -> pose.leftArm();
            case LEFT_LEG -> swing;
            case RIGHT_LEG -> -swing;
            default -> 0;
        };
        boolean leg = part.group() == Group.LEFT_LEG || part.group() == Group.RIGHT_LEG;
        if (limb != 0) {
            Vector3f pivot = new Vector3f(part.x(), leg ? 1.4f : 3.1f, 0);
            turn.rotateX((float) Math.toRadians(limb));
            turn.transform(corner.sub(pivot)).add(pivot);
        }
        if (!leg && part.group() != Group.BODY && pose.lean() != 0) {
            Vector3f hip = new Vector3f(0, 1.55f, 0);
            Quaternionf lean = new Quaternionf().rotateX((float) Math.toRadians(pose.lean()));
            lean.transform(corner.sub(hip)).add(hip);
            turn = lean.mul(turn);
        }
        Vector3f size = new Vector3f(part.wide(), part.tall(), part.deep());
        return new Transformation(corner, turn, size, new Quaternionf());
    }

    /** Moves to a new frame, gliding over the given number of ticks. */
    private void frame(Golem golem, Pose pose, int glide, float swing) {
        golem.pose = pose;
        golem.swing = swing;
        if (pose.rock() && golem.held == null) {
            golem.held = wear(golem, HELD_ROCK);
        } else if (!pose.rock() && golem.held != null) {
            golem.held.remove();
            golem.held = null;
        }
        for (int i = 0; i < golem.parts.size(); i++) {
            glide(golem, golem.parts.get(i), PARTS.get(i), glide);
        }
        if (golem.held != null) {
            glide(golem, golem.held, HELD_ROCK, glide);
        }
    }

    /** A walking frame: only the arms and legs move, and the rest is left alone. */
    private void stride(Golem golem, float swing) {
        golem.pose = STAND;
        golem.swing = swing;
        for (int i = 0; i < golem.parts.size(); i++) {
            Group group = PARTS.get(i).group();
            if (group != Group.BODY && group != Group.UPPER) {
                glide(golem, golem.parts.get(i), PARTS.get(i), 2);
            }
        }
    }

    private static void glide(Golem golem, BlockDisplay display, Part part, int ticks) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(place(golem, part));
    }

    @Override
    public void run() {
        for (Iterator<Golem> it = golems.values().iterator(); it.hasNext(); ) {
            Golem golem = it.next();
            Mob mob = golem.mob;
            if (!mob.isValid() || mob.isDead()) {
                if (mob.isDead()) {
                    burst(mob.getLocation().add(0, 2, 0), 150, 1.2);
                    mob.getWorld().playSound(mob.getLocation(), Sound.ENTITY_IRON_GOLEM_DEATH, 2, 0.7f);
                }
                remove(golem);
                it.remove();
                continue;
            }
            if (golem.parts.stream().anyMatch(part -> !part.isValid() || !mob.equals(part.getVehicle()))) {
                dress(golem);
            }
            fly(golem);
            if (golem.ticks >= 0) {
                if (golem.vining) {
                    vines(golem);
                } else if (golem.throwing) {
                    throwRock(golem);
                } else {
                    smash(golem);
                }
            } else {
                walk(golem);
                choose(golem);
            }
            follow(golem);
        }
    }

    /** The blocks move with the mob by themselves, so only the way they face has to be kept up to date. */
    private void follow(Golem golem) {
        for (BlockDisplay part : golem.parts) {
            aim(part, golem.yaw);
        }
        if (golem.held != null) {
            aim(golem.held, golem.yaw);
        }
        // Only once: reading it again while walking up or down moved the whole body about.
        float ride = (float) (golem.parts.get(0).getLocation().getY() - golem.mob.getLocation().getY());
        if (!golem.measured && golem.mob.isOnGround() && ride > 0.5f) {
            golem.measured = true;
            if (Math.abs(ride - golem.ride) > 0.05f) {
                golem.ride = ride;
                frame(golem, golem.pose, 0, golem.swing);
            }
        }
    }

    private static void aim(BlockDisplay display, float yaw) {
        if (Math.abs(display.getLocation().getYaw() - yaw) > 0.5f) {
            display.setRotation(yaw, 0);
        }
    }

    /**
     * Animates walking from how far the golem has really moved, and turns it a little at a time. The
     * game's own path and body direction stop and start too much next to a player to be used directly.
     */
    private void walk(Golem golem) {
        Mob mob = golem.mob;
        Location here = mob.getLocation();
        boolean same = here.getWorld() == golem.last.getWorld();
        double dx = same ? here.getX() - golem.last.getX() : 0;
        double dz = same ? here.getZ() - golem.last.getZ() : 0;
        golem.last = here;
        golem.pace = golem.pace * 0.8 + Math.min(0.4, Math.hypot(dx, dz)) * 0.2;
        turn(golem, here, dx, dz);
        // The swing grows and shrinks gradually, so a moment's pause does not snap the legs straight.
        double wanted = golem.pace > 0.025 ? 26 : 0;
        golem.reach += Math.clamp(wanted - golem.reach, -2.0, 2.0);
        double before = golem.walked;
        golem.walked += golem.pace * 2.2;
        // A footfall each time the legs cross.
        if (golem.reach > 15 && Math.floor(golem.walked / Math.PI) != Math.floor(before / Math.PI)) {
            mob.getWorld().playSound(here, Sound.ENTITY_IRON_GOLEM_STEP, 1, 0.6f);
        }
        // Every other tick, so that each glide finishes before the next one starts.
        if (Bukkit.getCurrentTick() < golem.settled || Bukkit.getCurrentTick() % 2 != 0) {
            return;
        }
        stride(golem, (float) (Math.sin(golem.walked) * golem.reach));
    }

    private void turn(Golem golem, Location here, double dx, double dz) {
        float wanted;
        if (golem.mob.getTarget() instanceof Player target && target.getWorld() == golem.mob.getWorld()) {
            wanted = yawTo(here, target.getLocation());
        } else if (golem.pace > 0.025 && (dx != 0 || dz != 0)) {
            wanted = (float) Math.toDegrees(Math.atan2(-dx, dz));
        } else {
            return;
        }
        // The shorter way round.
        float off = ((wanted - golem.yaw) % 360 + 540) % 360 - 180;
        if (Math.abs(off) > 20) {
            golem.turning = true;
        } else if (Math.abs(off) < 4) {
            golem.turning = false;
        }
        if (golem.turning) {
            golem.yaw += Math.clamp(off, -8f, 8f);
        }
    }

    /** Starts whichever attack suits how far away the target is. */
    private void choose(Golem golem) {
        Mob mob = golem.mob;
        if (!(mob.getTarget() instanceof Player target) || !canHit(target) || target.getWorld() != mob.getWorld()) {
            return;
        }
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(mob.getLocation());
        boolean smash = distance <= SMASH_RADIUS - 0.5 && now >= golem.nextSmash;
        boolean rock = distance > 6 && distance <= 30 && now >= golem.nextThrow && mob.hasLineOfSight(target);
        boolean vines = !smash && distance <= VINE_RANGE && now >= golem.nextVines;
        if (!smash && !rock && !vines) {
            return;
        }
        golem.vining = vines;
        golem.throwing = rock && !vines;
        golem.ticks = 0;
        golem.yaw = yawTo(mob.getLocation(), target.getLocation());
        mob.getPathfinder().stopPathfinding();
        mob.setAware(false);
        face(golem);
    }

    private static float yawTo(Location from, Location to) {
        return (float) Math.toDegrees(Math.atan2(-(to.getX() - from.getX()), to.getZ() - from.getZ()));
    }

    private void face(Golem golem) {
        golem.mob.setRotation(golem.yaw, 0);
        golem.mob.setBodyYaw(golem.yaw);
    }

    private void finish(Golem golem) {
        golem.ticks = -1;
        golem.mob.setAware(true);
        golem.walked = 0;
        golem.reach = 0;
        golem.pace = 0;
        golem.last = golem.mob.getLocation();
        golem.settled = Bukkit.getCurrentTick() + 8;
        frame(golem, STAND, 6, 0);
    }

    private void smash(Golem golem) {
        Mob mob = golem.mob;
        Location feet = mob.getLocation();
        int tick = golem.ticks++;
        if (tick == 0) {
            frame(golem, SMASH_RAISE, 6, 0);
            mob.getWorld().playSound(feet, Sound.ENTITY_IRON_GOLEM_REPAIR, 2, 0.5f);
        }
        // The warning: a ring showing how far the smash reaches.
        if (tick < 22 && tick % 4 == 0) {
            ring(feet, SMASH_RADIUS, Color.fromRGB(0x4CAF50));
        }
        if (tick == 22) {
            frame(golem, SMASH_DOWN, 3, 0);
        }
        if (tick == 25) {
            mob.getWorld().playSound(feet, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.6f);
            for (double radius = 1.5; radius <= SMASH_RADIUS; radius += 1.5) {
                for (int i = 0; i < 16; i++) {
                    double angle = Math.PI * 2 * i / 16;
                    burst(feet.clone().add(Math.cos(angle) * radius, 0.2, Math.sin(angle) * radius), 6, 0.2);
                }
            }
            for (Player player : mob.getWorld().getPlayers()) {
                double dx = player.getLocation().getX() - feet.getX();
                double dz = player.getLocation().getZ() - feet.getZ();
                double up = player.getLocation().getY() - feet.getY();
                // Jumping over the shockwave dodges it.
                if (canHit(player) && Math.hypot(dx, dz) <= SMASH_RADIUS && up < 0.6 && up > -3) {
                    hit(mob, player, damage(mob));
                    AttributeInstance held = player.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
                    double thrown = held == null ? 1 : Math.max(0, 1 - held.getValue());
                    player.setVelocity(new Vector(dx, 0, dz).normalize().multiply(0.6).setY(0.6).multiply(thrown));
                }
            }
        }
        if (tick >= 45) {
            golem.nextSmash = Bukkit.getCurrentTick() + 80;
            finish(golem);
        }
    }

    /** Five vines, a block wide, break out of the ground in front of the golem. */
    private void vines(Golem golem) {
        Mob mob = golem.mob;
        int tick = golem.ticks++;
        if (tick == 0) {
            removeVines(golem);
            pickVineSpots(golem);
            frame(golem, VINE_PLANT, 8, 0);
            mob.getWorld().playSound(mob.getLocation(), Sound.BLOCK_ROOTS_BREAK, 2, 0.5f);
        }
        // The warning: each spot churns before its vine comes up.
        if (tick < 24 && tick % 4 == 0) {
            for (Location spot : golem.vineSpots) {
                ring(spot, 0.7, Color.fromRGB(0x33691E));
                burst(spot.clone().add(0, 0.2, 0), 8, 0.3);
            }
        }
        // Green wisps wind tighter round each spot as the vine gets close.
        if (tick < 24) {
            for (Location spot : golem.vineSpots) {
                double radius = 1.1 - tick * 0.03;
                for (int i = 0; i < 2; i++) {
                    double angle = tick * 0.5 + Math.PI * i;
                    DamageSets.dust(spot.clone().add(Math.cos(angle) * radius, 0.15 + tick * 0.02,
                            Math.sin(angle) * radius), Color.fromRGB(0x7CB342), 1, 0);
                }
            }
        }
        // Earth and leaves fly as they break through.
        if (tick == 24) {
            for (Location spot : golem.vineSpots) {
                World world = spot.getWorld();
                world.spawnParticle(Particle.BLOCK, spot.clone().add(0, 0.2, 0), 40, 0.4, 0.2, 0.4, 0,
                        Material.ROOTED_DIRT.createBlockData());
                world.spawnParticle(Particle.HAPPY_VILLAGER, spot.clone().add(0, 0.6, 0), 15, 0.6, 0.5, 0.6);
                world.playSound(spot, Sound.BLOCK_ROOTED_DIRT_BREAK, 1.5f, 0.6f);
            }
        }
        // While they stand, two strands twist up each one and spores drift off the top.
        if (tick >= 30 && tick < 60 && tick % 2 == 0) {
            for (Location spot : golem.vineSpots) {
                for (double up = 0; up <= VINE_HEIGHT; up += 0.4) {
                    for (int i = 0; i < 2; i++) {
                        double angle = up * 2.5 + tick * 0.2 + Math.PI * i;
                        DamageSets.dust(spot.clone().add(Math.cos(angle) * 0.75, up, Math.sin(angle) * 0.75),
                                Color.fromRGB(i == 0 ? 0x558B2F : 0x9CCC65), 1, 0);
                    }
                }
                spot.getWorld().spawnParticle(Particle.SPORE_BLOSSOM_AIR,
                        spot.clone().add(0, VINE_HEIGHT + 0.3, 0), 3, 0.5, 0.3, 0.5);
            }
        }
        // They crumble away.
        if (tick == 59) {
            for (BlockDisplay vine : golem.vines) {
                vine.getWorld().spawnParticle(Particle.BLOCK, vine.getLocation().add(0, 0.5, 0), 20, 0.3, 0.3, 0.3, 0,
                        vine.getBlock());
            }
        }
        // They rise a block at a time, with leaves on the top one.
        if (tick >= 24 && tick < 24 + VINE_HEIGHT * 3 && (tick - 24) % 3 == 0) {
            int up = (tick - 24) / 3;
            Material block = up == VINE_HEIGHT - 1 ? Material.FLOWERING_AZALEA_LEAVES : Material.MANGROVE_ROOTS;
            for (Location spot : golem.vineSpots) {
                Location at = spot.clone().add(0, up, 0);
                golem.vines.add(at.getWorld().spawn(at, BlockDisplay.class, display -> {
                    display.setPersistent(false);
                    display.setBlock(block.createBlockData());
                    display.setTransformation(new Transformation(new Vector3f(-0.5f, 0, -0.5f), new Quaternionf(),
                            new Vector3f(1), new Quaternionf()));
                }));
                burst(at, 10, 0.4);
                at.getWorld().playSound(at, Sound.BLOCK_ROOTS_PLACE, 1.5f, 0.6f);
            }
        }
        if (tick >= 24 && tick < 55) {
            strikeVines(golem);
        }
        if (tick >= 60) {
            removeVines(golem);
            golem.nextVines = Bukkit.getCurrentTick() + 200;
            finish(golem);
        }
    }

    /**
     * Spots on the ground in front of the golem, towards its target: one where the player is standing and
     * the rest scattered around that direction.
     */
    private void pickVineSpots(Golem golem) {
        Location feet = golem.mob.getLocation();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        float facing = golem.yaw;
        if (golem.mob.getTarget() instanceof Player target && target.getWorld() == feet.getWorld()) {
            facing = yawTo(feet, target.getLocation());
            addVineSpot(golem, target.getLocation().getX(), target.getLocation().getZ());
        }
        for (int attempt = 0; attempt < 80 && golem.vineSpots.size() < VINES; attempt++) {
            // At most 45 degrees either side of the way to the player, so none come up behind.
            double angle = Math.toRadians(facing + random.nextDouble(-45, 45));
            double far = 2 + random.nextDouble(VINE_RANGE - 2);
            addVineSpot(golem, feet.getX() - Math.sin(angle) * far, feet.getZ() + Math.cos(angle) * far);
        }
    }

    /** Adds the ground under this point, if there is any near the golem's height and no vine there yet. */
    private static void addVineSpot(Golem golem, double atX, double atZ) {
        Location feet = golem.mob.getLocation();
        int x = (int) Math.floor(atX);
        int z = (int) Math.floor(atZ);
        for (int y = feet.getBlockY() + 3; y >= feet.getBlockY() - 4; y--) {
            if (!feet.getWorld().getBlockAt(x, y - 1, z).getType().isSolid()
                    || !feet.getWorld().getBlockAt(x, y, z).isPassable()) {
                continue;
            }
            Location spot = new Location(feet.getWorld(), x + 0.5, y, z + 0.5);
            if (golem.vineSpots.stream().noneMatch(other -> other.distanceSquared(spot) < 1)) {
                golem.vineSpots.add(spot);
            }
            return;
        }
    }

    /** Each player is hurt once an attack, and thrown upwards. */
    private void strikeVines(Golem golem) {
        for (Player player : golem.mob.getWorld().getPlayers()) {
            if (!canHit(player) || golem.vineHit.contains(player.getUniqueId())) {
                continue;
            }
            Location at = player.getLocation();
            for (Location spot : golem.vineSpots) {
                double up = at.getY() - spot.getY();
                // Half the block plus half a player's width.
                if (Math.abs(at.getX() - spot.getX()) < 0.8 && Math.abs(at.getZ() - spot.getZ()) < 0.8
                        && up > -1.5 && up < VINE_HEIGHT) {
                    golem.vineHit.add(player.getUniqueId());
                    hit(golem.mob, player, damage(golem.mob) * 0.75);
                    player.setVelocity(new Vector(0, 0.7, 0));
                    break;
                }
            }
        }
    }

    private static void removeVines(Golem golem) {
        golem.vines.forEach(BlockDisplay::remove);
        golem.vines.clear();
        golem.vineSpots.clear();
        golem.vineHit.clear();
    }

    private void throwRock(Golem golem) {
        Mob mob = golem.mob;
        int tick = golem.ticks++;
        if (tick == 0) {
            frame(golem, ROCK_GRAB, 6, 0);
            mob.getWorld().playSound(mob.getLocation(), Sound.BLOCK_STONE_BREAK, 2, 0.5f);
        }
        if (tick == 14) {
            frame(golem, ROCK_LIFT, 6, 0);
            // Aim is taken now, so moving off the marked circle dodges the rock.
            if (mob.getTarget() instanceof Player target && target.getWorld() == mob.getWorld()) {
                golem.aim = target.getLocation();
                golem.yaw = yawTo(mob.getLocation(), golem.aim);
                face(golem);
            }
        }
        if (golem.aim != null && tick >= 14 && tick % 4 == 0) {
            ring(golem.aim, ROCK_RADIUS, Color.fromRGB(0x8D6E63));
        }
        if (tick == 32) {
            frame(golem, ROCK_THROW, 3, 0);
            if (golem.aim != null) {
                launch(golem);
            }
        }
        if (tick >= 55) {
            golem.nextThrow = Bukkit.getCurrentTick() + 120;
            finish(golem);
        }
    }

    private void launch(Golem golem) {
        Location start = golem.mob.getLocation().add(0, 4.5, 0);
        golem.from = start.toVector();
        golem.rockTicks = 0;
        start.setYaw(0);
        start.setPitch(0);
        golem.rock = start.getWorld().spawn(start, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(Material.MOSSY_COBBLESTONE.createBlockData());
            display.setTeleportDuration(1);
            display.setTransformation(new Transformation(new Vector3f(-0.6f, -0.6f, -0.6f), new Quaternionf(),
                    new Vector3f(1.2f), new Quaternionf()));
        });
        golem.mob.getWorld().playSound(start, Sound.ENTITY_IRON_GOLEM_ATTACK, 2, 0.6f);
    }

    /** Moves a thrown rock along its arc, and breaks it where it lands. */
    private void fly(Golem golem) {
        BlockDisplay rock = golem.rock;
        if (rock == null) {
            return;
        }
        if (!rock.isValid()) {
            golem.rock = null;
            return;
        }
        double along = ++golem.rockTicks / (double) FLIGHT;
        Vector to = golem.aim.toVector().add(new Vector(0, 0.5, 0));
        Vector point = golem.from.clone().add(to.subtract(golem.from).multiply(along));
        point.setY(point.getY() + Math.sin(Math.PI * Math.min(1, along)) * 2.5);
        Location at = point.toLocation(rock.getWorld());
        rock.teleport(at);
        burst(at, 3, 0.3);
        boolean struck = golem.rockTicks > 3 && at.getBlock().getType().isSolid();
        for (Player player : rock.getWorld().getPlayers()) {
            struck |= canHit(player) && player.getLocation().add(0, 1, 0).distanceSquared(at) <= 1.7;
        }
        if (!struck && along < 1) {
            return;
        }
        for (Player player : rock.getWorld().getPlayers()) {
            if (canHit(player) && player.getLocation().add(0, 0.8, 0).distance(at) <= ROCK_RADIUS) {
                hit(golem.mob, player, damage(golem.mob) * 0.8);
            }
        }
        burst(at, 80, 0.9);
        rock.getWorld().spawnParticle(Particle.EXPLOSION, at, 1);
        rock.getWorld().playSound(at, Sound.BLOCK_STONE_BREAK, 2, 0.6f);
        rock.remove();
        golem.rock = null;
    }

    /** The smash does the spawner's damage setting, or 12 if none is set. */
    private static double damage(Mob mob) {
        AttributeInstance attack = mob.getAttribute(Attribute.ATTACK_DAMAGE);
        // A husk's own damage is 3, so anything else was set on the spawner.
        return attack != null && attack.getBaseValue() != 3 ? attack.getBaseValue() : SMASH_DAMAGE;
    }

    private void hit(Mob mob, Player player, double amount) {
        striking = true;
        try {
            player.damage(amount, mob);
        } finally {
            striking = false;
        }
    }

    private static boolean canHit(Player player) {
        return !player.isDead() && (player.getGameMode() == GameMode.SURVIVAL
                || player.getGameMode() == GameMode.ADVENTURE);
    }

    private static void ring(Location centre, double radius, Color colour) {
        for (int i = 0; i < 40; i++) {
            double angle = Math.PI * 2 * i / 40;
            DamageSets.dust(centre.clone().add(Math.cos(angle) * radius, 0.2, Math.sin(angle) * radius),
                    colour, 1, 0);
        }
    }

    private static void burst(Location at, int count, double spread) {
        World world = at.getWorld();
        world.spawnParticle(Particle.BLOCK, at, count, spread, spread, spread, 0,
                Material.MOSS_BLOCK.createBlockData());
    }

    private static void remove(Golem golem) {
        golem.parts.forEach(BlockDisplay::remove);
        removeVines(golem);
        if (golem.held != null) {
            golem.held.remove();
        }
        if (golem.rock != null) {
            golem.rock.remove();
        }
    }

    /** Call before teleporting a mob. The golem's blocks get back on afterwards. */
    static void letGo(Mob mob) {
        mob.getPassengers().stream().filter(rider -> rider instanceof BlockDisplay).toList()
                .forEach(mob::removePassenger);
    }

    void shutdown() {
        golems.values().forEach(golem -> {
            remove(golem);
            if (golem.mob.isValid()) {
                golem.mob.setAware(true);
            }
        });
        golems.clear();
    }

    /** The golem hurts with its attacks only, not by bumping into people. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBump(EntityDamageByEntityEvent event) {
        if (!striking && golems.containsKey(event.getDamager().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** An invisible mob does not flash red, so show the hit another way. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (event.getEntity() instanceof LivingEntity mob && golems.containsKey(mob.getUniqueId())) {
            burst(mob.getLocation().add(0, 2.5, 0), 20, 0.6);
            mob.getWorld().playSound(mob.getLocation(), Sound.ENTITY_IRON_GOLEM_HURT, 1, 0.8f);
        }
    }

    /** A husk left in water would turn into a zombie. */
    @EventHandler(ignoreCancelled = true)
    public void onDrown(EntityTransformEvent event) {
        if (golems.containsKey(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }
}
