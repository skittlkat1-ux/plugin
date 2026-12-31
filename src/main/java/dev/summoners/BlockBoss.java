package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.BlockDisplay;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A boss made of block displays riding an invisible husk, which does the walking and takes the hits.
 * A boss says what it is made of, how it moves and what it attacks with. Run every tick.
 */
abstract class BlockBoss implements Listener, Runnable {

    /** How a part moves. */
    enum Limb { BODY, UPPER, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG }

    /**
     * A block of the boss: x is to its left, y up and z forwards, from its feet to the block's middle.
     * tiltX and tiltZ lean the block, in degrees.
     */
    record Part(Limb limb, Material block, float x, float y, float z, float wide, float tall, float deep,
                float tiltX, float tiltZ) {
        Part(Limb limb, Material block, float x, float y, float z, float wide, float tall, float deep) {
            this(limb, block, x, y, z, wide, tall, deep, 0, 0);
        }
    }

    /**
     * One frame, in degrees. lean tips the upper body forwards and twist turns it. An arm's pitch swings it
     * forwards (below zero) or back, and its turn then swings it towards the boss's left (above zero).
     */
    record Pose(float lean, float twist, float leftPitch, float leftTurn, float rightPitch, float rightTurn) {
    }

    static final Pose STAND = new Pose(0, 0, 0, 0, 0, 0);

    static class Body {
        final Mob mob;
        final List<BlockDisplay> parts = new ArrayList<>();
        Pose pose = STAND;
        float swing;
        float yaw;
        float ride;
        boolean measured;
        boolean turning;
        /** Ticks into the current attack, or -1 while walking. */
        int ticks = -1;
        private double walked;
        private double reach;
        private double pace;
        private Location last;
        private int settled;

        Body(Mob mob) {
            this.mob = mob;
            this.yaw = mob.getLocation().getYaw();
            this.last = mob.getLocation();
        }
    }

    /** Bosses with a shield up that arrows cannot get through. */
    static final java.util.Set<UUID> ARROW_PROOF = new java.util.HashSet<>();

    /** Whether it is heard walking. A boss that floats is not. */
    boolean footsteps() {
        return true;
    }

    /** Whether its arms and legs swing as it moves. A floating boss holds still. */
    boolean swings() {
        return true;
    }

    /** Whether the husk thinks for itself between attacks. A boss that stays put does not. */
    boolean walks() {
        return true;
    }

    /** Whether it turns to face whoever it is fighting. */
    boolean turns(Body body) {
        return true;
    }

    /** How far out from the middle the arms swing from. */
    float armX() {
        return 1.25f;
    }

    /** A change to a block's size as it is drawn, for parts that throb. */
    void resize(Body body, Part part, Vector3f corner, Quaternionf turn, Vector3f size) {
    }

    private final Map<UUID, Body> bodies = new HashMap<>();
    /** True while the boss's own attack is being dealt, so it is not mistaken for a plain husk hit. */
    private boolean striking;

    /** The spawner name that makes this boss. */
    abstract String name();

    abstract List<Part> parts();

    /** The heights the legs and arms swing from. */
    abstract float hipHeight();

    abstract float shoulderHeight();

    /** How far forwards of the middle the arms and legs swing from, for a boss on all fours. */
    float shoulderZ() {
        return 0;
    }

    float hipZ() {
        return 0;
    }

    abstract Body newBody(Mob mob);

    /** Starts an attack if one is ready, by returning true. */
    abstract boolean choose(Body body, Player target);

    /** Runs one tick of the current attack. ticks has already been counted. */
    abstract void attack(Body body, int tick);

    /** Runs every tick for each boss, for anything it does all the time. */
    void idle(Body body) {
    }

    final void attach(Mob mob) {
        if (bodies.containsKey(mob.getUniqueId()) || mob.isDead()) {
            return;
        }
        mob.setInvisible(true);
        mob.setSilent(true);
        mob.setAware(true);
        base(mob, Attribute.KNOCKBACK_RESISTANCE, 1);
        base(mob, Attribute.SPAWN_REINFORCEMENTS, 0);
        Body body = newBody(mob);
        bodies.put(mob.getUniqueId(), body);
        dress(body);
    }

    private static void base(Mob mob, Attribute attribute, double value) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    private void dress(Body body) {
        body.parts.forEach(BlockDisplay::remove);
        body.parts.clear();
        body.ride = (float) (body.mob.getHeight() + 0.125);
        body.measured = false;
        Location at = body.mob.getLocation();
        at.setYaw(body.yaw);
        at.setPitch(0);
        for (Part part : parts()) {
            BlockDisplay worn = at.getWorld().spawn(at, BlockDisplay.class, display -> {
                display.setPersistent(false);
                display.setBlock(part.block().createBlockData());
                display.setTeleportDuration(2);
                display.setTransformation(place(body, part));
                style(display, part);
            });
            body.mob.addPassenger(worn);
            body.parts.add(worn);
        }
    }

    private Transformation place(Body body, Part part) {
        Pose pose = body.pose;
        Quaternionf turn = new Quaternionf()
                .rotateX((float) Math.toRadians(part.tiltX()))
                .rotateZ((float) Math.toRadians(part.tiltZ()));
        Vector3f middle = new Vector3f(part.x(), part.y(), part.z());
        Vector3f corner = turn.transform(new Vector3f(-part.wide() / 2, -part.tall() / 2, -part.deep() / 2))
                .add(middle);
        boolean leg = part.limb() == Limb.LEFT_LEG || part.limb() == Limb.RIGHT_LEG;
        boolean leftArm = part.limb() == Limb.LEFT_ARM;
        if (leg) {
            float swing = part.limb() == Limb.LEFT_LEG ? body.swing : -body.swing;
            turn = about(corner, turn, new Vector3f(part.x(), hipHeight(), hipZ()),
                    new Quaternionf().rotateX((float) Math.toRadians(swing)));
        } else if (leftArm || part.limb() == Limb.RIGHT_ARM) {
            float pitch = leftArm ? pose.leftPitch() - body.swing * 0.6f : pose.rightPitch() + body.swing * 0.6f;
            float round = leftArm ? pose.leftTurn() : pose.rightTurn();
            // Every block of an arm swings from the same shoulder.
            turn = about(corner, turn, new Vector3f(leftArm ? armX() : -armX(), shoulderHeight(), shoulderZ()),
                    new Quaternionf().rotateY((float) Math.toRadians(round))
                            .rotateX((float) Math.toRadians(pitch)));
        }
        if (!leg && part.limb() != Limb.BODY) {
            turn = about(corner, turn, new Vector3f(0, hipHeight() + 0.2f, hipZ()),
                    new Quaternionf().rotateY((float) Math.toRadians(pose.twist()))
                            .rotateX((float) Math.toRadians(pose.lean())));
        }
        adjust(body, part, corner, turn);
        Vector3f size = new Vector3f(part.wide(), part.tall(), part.deep());
        resize(body, part, corner, turn, size);
        corner.y -= body.ride;
        return new Transformation(corner, turn, size,
                new Quaternionf());
    }

    /** Anything else about how one block looks, such as making it glow. */
    void style(BlockDisplay display, Part part) {
    }

    /** A last change to where one block goes, for parts that move on their own. */
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
    }

    private static Quaternionf about(Vector3f corner, Quaternionf turn, Vector3f pivot, Quaternionf by) {
        by.transform(corner.sub(pivot)).add(pivot);
        return new Quaternionf(by).mul(turn);
    }

    final void glide(Body body, int index, int ticks) {
        BlockDisplay display = body.parts.get(index);
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(place(body, parts().get(index)));
    }

    /** Moves to a new pose, gliding over the given number of ticks. */
    final void frame(Body body, Pose pose, int ticks) {
        body.pose = pose;
        body.swing = 0;
        for (int i = 0; i < body.parts.size(); i++) {
            glide(body, i, ticks);
        }
    }

    @Override
    public void run() {
        for (Iterator<Body> it = bodies.values().iterator(); it.hasNext(); ) {
            Body body = it.next();
            Mob mob = body.mob;
            if (!mob.isValid() || mob.isDead()) {
                if (mob.isDead()) {
                    burst(mob.getLocation().add(0, 2, 0), parts().get(0).block(), 150, 1.2);
                    mob.getWorld().playSound(mob.getLocation(), Sound.ENTITY_IRON_GOLEM_DEATH, 2, 0.8f);
                }
                body.parts.forEach(BlockDisplay::remove);
                it.remove();
                continue;
            }
            if (body.parts.stream().anyMatch(part -> !part.isValid() || !mob.equals(part.getVehicle()))) {
                dress(body);
            }
            if (body.ticks >= 0) {
                attack(body, body.ticks++);
            } else {
                walk(body);
                if (mob.getTarget() instanceof Player target && canHit(target)
                        && target.getWorld() == mob.getWorld() && choose(body, target)) {
                    body.ticks = 0;
                    face(body, target.getLocation());
                    mob.getPathfinder().stopPathfinding();
                    mob.setAware(false);
                }
            }
            follow(body);
            idle(body);
        }
    }

    /** Turns the boss and its husk towards a spot at once. */
    final void face(Body body, Location to) {
        if (!turns(body)) {
            return;
        }
        body.yaw = yawTo(body.mob.getLocation(), to);
        body.mob.setRotation(body.yaw, 0);
        body.mob.setBodyYaw(body.yaw);
    }

    final void finish(Body body) {
        body.ticks = -1;
        body.mob.setAware(walks());
        body.walked = 0;
        body.reach = 0;
        body.pace = 0;
        body.last = body.mob.getLocation();
        body.settled = Bukkit.getCurrentTick() + 8;
        frame(body, STAND, 6);
    }

    private void follow(Body body) {
        for (BlockDisplay part : body.parts) {
            if (Math.abs(part.getLocation().getYaw() - body.yaw) > 0.5f) {
                part.setRotation(body.yaw, 0);
            }
        }
        // Read once, standing still on the ground, so walking never moves the body about.
        float ride = (float) (body.parts.get(0).getLocation().getY() - body.mob.getLocation().getY());
        if (!body.measured && (body.mob.isOnGround() || !body.mob.hasGravity()) && ride > 0.5f) {
            body.measured = true;
            if (Math.abs(ride - body.ride) > 0.05f) {
                body.ride = ride;
                frame(body, body.pose, 0);
            }
        }
    }

    /** Swings the arms and legs by how far the boss has really moved, and turns it a little at a time. */
    private void walk(Body body) {
        Mob mob = body.mob;
        Location here = mob.getLocation();
        boolean same = here.getWorld() == body.last.getWorld();
        double dx = same ? here.getX() - body.last.getX() : 0;
        double dz = same ? here.getZ() - body.last.getZ() : 0;
        body.last = here;
        body.pace = body.pace * 0.8 + Math.min(0.4, Math.hypot(dx, dz)) * 0.2;
        Float wanted = null;
        if (mob.getTarget() instanceof Player target && target.getWorld() == mob.getWorld()) {
            wanted = yawTo(here, target.getLocation());
        } else if (body.pace > 0.025 && (dx != 0 || dz != 0)) {
            wanted = (float) Math.toDegrees(Math.atan2(-dx, dz));
        }
        if (wanted != null && turns(body)) {
            float off = ((wanted - body.yaw) % 360 + 540) % 360 - 180;
            if (Math.abs(off) > 20) {
                body.turning = true;
            } else if (Math.abs(off) < 4) {
                body.turning = false;
            }
            if (body.turning) {
                body.yaw += Math.clamp(off, -8f, 8f);
            }
        }
        body.reach += Math.clamp((body.pace > 0.025 ? 30 : 0) - body.reach, -2.5, 2.5);
        double before = body.walked;
        body.walked += body.pace * 3;
        if (footsteps() && body.reach > 15 && Math.floor(body.walked / Math.PI) != Math.floor(before / Math.PI)) {
            mob.getWorld().playSound(here, Sound.ENTITY_IRON_GOLEM_STEP, 1, 0.8f);
        }
        if (Bukkit.getCurrentTick() < body.settled || Bukkit.getCurrentTick() % 2 != 0) {
            return;
        }
        body.swing = swings() ? (float) (Math.sin(body.walked) * body.reach) : 0;
        for (int i = 0; i < body.parts.size(); i++) {
            Limb limb = parts().get(i).limb();
            if (limb != Limb.BODY && limb != Limb.UPPER) {
                glide(body, i, 2);
            }
        }
    }

    static float yawTo(Location from, Location to) {
        return (float) Math.toDegrees(Math.atan2(-(to.getX() - from.getX()), to.getZ() - from.getZ()));
    }

    static boolean canHit(Player player) {
        return !player.isDead() && (player.getGameMode() == GameMode.SURVIVAL
                || player.getGameMode() == GameMode.ADVENTURE);
    }

    /** The spawner's damage setting, or the fallback if none is set. */
    static double damage(Mob mob, double fallback) {
        AttributeInstance attack = mob.getAttribute(Attribute.ATTACK_DAMAGE);
        // A husk's own damage is 3, so anything else was set on the spawner.
        return attack != null && attack.getBaseValue() != 3 ? attack.getBaseValue() : fallback;
    }

    final void hit(Mob mob, Player player, double amount) {
        striking = true;
        try {
            player.damage(amount, mob);
        } finally {
            striking = false;
        }
    }

    /** A dot of a warning or an effect, shown even with particles turned down. */
    static void mote(Location at, org.bukkit.Color colour, float size) {
        at.getWorld().spawnParticle(org.bukkit.Particle.DUST, at, 1, 0, 0, 0, 0,
                new org.bukkit.Particle.DustOptions(colour, size), true);
    }

    /** A smooth circle on the ground. */
    static void circle(Location middle, double radius, org.bukkit.Color colour, float size) {
        int points = (int) Math.max(12, radius * 18);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            mote(middle.clone().add(Math.cos(angle) * radius, 0.15, Math.sin(angle) * radius), colour, size);
        }
    }

    /** A straight line of dots from one spot to another. */
    static void line(Location from, Location to, org.bukkit.Color colour, float size) {
        org.bukkit.util.Vector way = to.toVector().subtract(from.toVector());
        int points = (int) Math.max(1, way.length() / 0.35);
        for (int i = 0; i <= points; i++) {
            mote(from.clone().add(way.clone().multiply((double) i / points)), colour, size);
        }
    }

    static void burst(Location at, Material block, int count, double spread) {
        at.getWorld().spawnParticle(org.bukkit.Particle.BLOCK, at, count, spread, spread, spread, 0,
                block.createBlockData());
    }

    final void shutdown() {
        for (Body body : bodies.values()) {
            body.parts.forEach(BlockDisplay::remove);
            if (body.mob.isValid()) {
                body.mob.setAware(true);
            }
        }
        bodies.clear();
        cleanUp();
    }

    /** Takes away anything extra a boss has put in the world, when the plugin stops. */
    void cleanUp() {
    }

    /** The boss hurts with its attacks only, not by bumping into people. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBump(EntityDamageByEntityEvent event) {
        if (!striking && bodies.containsKey(event.getDamager().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** An invisible mob does not flash red, so show the hit another way. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (event.getEntity() instanceof LivingEntity mob && bodies.containsKey(mob.getUniqueId())) {
            burst(mob.getLocation().add(0, 2, 0), parts().get(0).block(), 20, 0.6);
            mob.getWorld().playSound(mob.getLocation(), Sound.ENTITY_IRON_GOLEM_HURT, 1, 0.9f);
        }
    }

    /** A boss that leaps is not hurt by coming down. */
    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                && bodies.containsKey(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** A husk left in water would turn into a zombie. */
    @EventHandler(ignoreCancelled = true)
    public void onDrown(EntityTransformEvent event) {
        if (bodies.containsKey(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }
}
