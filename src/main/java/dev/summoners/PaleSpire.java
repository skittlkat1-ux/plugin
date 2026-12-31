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
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The seventh boss: a floating column of quartz inside turning rings of splinters. It shoots splinters,
 * drags players through the air, slams down, and sometimes shields itself from arrows.
 */
final class PaleSpire extends BlockBoss {

    static final String NAME = "palespire";

    private static final double DAMAGE = 26;
    private static final int SPLINTERS = 8;
    private static final double PULL_RADIUS = 3.5;
    private static final double WAVE = 8;
    private static final int SHIELD = 200;

    private static final Color AMBER = Color.fromRGB(0xFFB300);
    private static final Color DANGER = Color.fromRGB(0xE53935);
    private static final Color VOID = Color.fromRGB(0x8E3CFF);
    private static final Color PALE = Color.fromRGB(0xF3EEFF);

    /** How one block circles the middle: where it starts, how fast it goes and how its ring is tipped. */
    private record Orbit(float angle, float speed, float tilt, float height) {
    }

    private static final Map<Part, Orbit> ORBITS = new IdentityHashMap<>();
    /** The blocks of the column itself, which rise and slam. */
    private static final Set<Part> COLUMN = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<Part> PARTS = build();

    private enum Attack { SPLINTERS, PULL, SMASH }

    private static final class Splinter {
        BlockDisplay display;
        Location at;
        Vector way;
        int age;
    }

    private static final class Spire extends Body {
        Attack attack;
        int nextSplinters;
        int nextPull;
        int nextSmash;
        int nextShield;
        int shieldEnds;
        float spin;
        float bob;
        float lift;
        int shot;
        Location spot;
        final List<Splinter> splinters = new ArrayList<>();
        /** Players being dragged, and where each was picked up. */
        final Map<UUID, Location> held = new HashMap<>();
        final Set<UUID> struck = new HashSet<>();

        Spire(Mob mob) {
            super(mob);
        }
    }

    private final Set<Spire> spires = new HashSet<>();

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        // The crystal: thickest in the middle, a long point above and below, each piece turned a little.
        float[][] column = {
                // height, width, tall
                {0.75f, 0.14f, 0.45f}, {1.15f, 0.35f, 0.5f}, {1.7f, 0.65f, 0.7f}, {2.8f, 1.05f, 1.7f},
                {4.2f, 0.9f, 1.3f}, {5.15f, 0.65f, 0.75f}, {5.8f, 0.4f, 0.6f}, {6.3f, 0.17f, 0.45f}};
        for (float[] piece : column) {
            column(parts, Material.SMOOTH_QUARTZ, 0, piece[0], 0, piece[1], piece[2], 0, 0);
            column(parts, Material.CALCITE, 0, piece[0], 0, piece[1] * 0.96f, piece[2] * 0.92f, 45, 0);
        }
        column(parts, Material.QUARTZ_BLOCK, 0.45f, 4.6f, 0.2f, 0.28f, 1.1f, 20, -20);
        column(parts, Material.QUARTZ_BLOCK, -0.5f, 4.3f, -0.15f, 0.25f, 0.9f, 60, 25);
        column(parts, Material.QUARTZ_BLOCK, 0.5f, 2.0f, -0.25f, 0.22f, 0.8f, 10, 28);
        // Three rings, each tipped and turning its own way, bristling with splinters.
        Random random = new Random(5);
        ring(parts, random, 1.7f, 1.7f, 10, 1.3f, 9);
        ring(parts, random, 3.3f, 2.6f, 15, -1.0f, -11);
        ring(parts, random, 4.9f, 1.45f, 9, 1.7f, 6);
        // Loose shards drifting further out.
        for (int i = 0; i < 12; i++) {
            float y = 1.0f + random.nextFloat() * 4.6f;
            Part shard = new Part(Limb.UPPER, Material.SMOOTH_QUARTZ, 0, y, 2.8f + random.nextFloat() * 0.9f, 0.16f,
                    0.55f + random.nextFloat() * 0.3f, 0.12f, random.nextFloat() * 30 - 15,
                    random.nextFloat() * 40 - 20);
            parts.add(shard);
            ORBITS.put(shard, new Orbit(i * 30, 0.5f, 0, y));
        }
        // Not copied, so that each block keeps its own place in the maps above.
        return java.util.Collections.unmodifiableList(parts);
    }

    private static void column(List<Part> parts, Material block, float x, float y, float z, float wide, float tall,
                               float turn, float tiltZ) {
        Part part = new Part(Limb.UPPER, block, x, y, z, wide, tall, wide, 0, tiltZ);
        parts.add(part);
        COLUMN.add(part);
        ORBITS.put(part, new Orbit(turn, 0.25f, 0, y));
    }

    private static void ring(List<Part> parts, Random random, float y, float radius, int pieces, float speed,
                             float tilt) {
        float length = (float) (Math.PI * 2 * radius / pieces);
        for (int i = 0; i < pieces; i++) {
            float angle = i * 360f / pieces;
            Part band = new Part(Limb.UPPER, i % 2 == 0 ? Material.QUARTZ_BRICKS : Material.CALCITE, 0, y, radius,
                    length * 0.92f, 0.2f, 0.26f);
            parts.add(band);
            ORBITS.put(band, new Orbit(angle, speed, tilt, y));
            Part spike = new Part(Limb.UPPER, Material.SMOOTH_QUARTZ, 0, y, radius + 0.15f, 0.18f,
                    0.55f + random.nextFloat() * 0.35f, 0.14f, 0, i % 2 == 0 ? 18 : -18);
            parts.add(spike);
            ORBITS.put(spike, new Orbit(angle + 180f / pieces, speed, tilt, y));
        }
    }

    @Override
    void adjust(Body body, Part part, Vector3f corner, Quaternionf turn) {
        Spire spire = (Spire) body;
        Orbit orbit = ORBITS.get(part);
        if (orbit != null) {
            Quaternionf round = new Quaternionf()
                    .rotateY((float) Math.toRadians(orbit.angle() + spire.spin * orbit.speed()));
            round.transform(corner);
            turn.premul(round);
            if (orbit.tilt() != 0) {
                Quaternionf tip = new Quaternionf().rotateZ((float) Math.toRadians(orbit.tilt()));
                Vector3f middle = new Vector3f(0, orbit.height(), 0);
                tip.transform(corner.sub(middle)).add(middle);
                turn.premul(tip);
            }
        }
        corner.y += spire.bob + (COLUMN.contains(part) ? spire.lift : 0);
    }

    @Override
    void style(BlockDisplay display, Part part) {
        display.setBrightness(new Display.Brightness(13, 13));
    }

    @Override
    boolean footsteps() {
        return false;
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
        return 1.5f;
    }

    @Override
    float shoulderHeight() {
        return 3.5f;
    }

    @Override
    Body newBody(Mob mob) {
        Spire spire = new Spire(mob);
        int now = Bukkit.getCurrentTick();
        spire.nextPull = now + 120;
        spire.nextShield = now + 200;
        spires.add(spire);
        return spire;
    }

    @Override
    boolean choose(Body body, Player target) {
        Spire spire = (Spire) body;
        int now = Bukkit.getCurrentTick();
        double distance = target.getLocation().distance(spire.mob.getLocation());
        boolean sees = spire.mob.hasLineOfSight(target);
        if (distance <= WAVE - 1 && now >= spire.nextSmash) {
            spire.attack = Attack.SMASH;
        } else if (distance > 5 && distance <= 18 && sees && now >= spire.nextPull) {
            spire.attack = Attack.PULL;
        } else if (distance <= 24 && sees && now >= spire.nextSplinters) {
            spire.attack = Attack.SPLINTERS;
        } else {
            return false;
        }
        spire.struck.clear();
        spire.held.clear();
        spire.shot = 0;
        spire.spot = null;
        return true;
    }

    @Override
    void attack(Body body, int tick) {
        Spire spire = (Spire) body;
        switch (spire.attack) {
            case SPLINTERS -> volley(spire, tick);
            case PULL -> pull(spire, tick);
            case SMASH -> smash(spire, tick);
        }
    }

    /** Keeps it turning and floating, runs the shield and flies the splinters. */
    @Override
    void idle(Body body) {
        Spire spire = (Spire) body;
        Mob mob = spire.mob;
        World world = mob.getWorld();
        int now = Bukkit.getCurrentTick();
        boolean shielded = now < spire.shieldEnds;
        spire.spin = (spire.spin + (shielded || spire.ticks >= 0 ? 7 : 3.5f)) % 36000;
        spire.bob = (float) Math.sin(now * 0.08) * 0.25f;
        if (now % 2 == 0) {
            for (int i = 0; i < spire.parts.size() && i < PARTS.size(); i++) {
                glide(spire, i, 2);
            }
        }
        // Void energy boiling under its point, and streaks wheeling round it.
        world.spawnParticle(Particle.PORTAL, mob.getLocation().add(0, 0.3, 0), 6, 0.5, 0.1, 0.5, 0.6);
        for (int i = 0; i < 2; i++) {
            double angle = now * 0.22 + i * Math.PI;
            mote(mob.getLocation().add(Math.cos(angle) * 2.9, 3 + Math.sin(angle * 0.5) * 1.6,
                    Math.sin(angle) * 2.9), VOID, 1.5f);
            mote(mob.getLocation().add(Math.cos(angle) * 1.2, 0.25, Math.sin(angle) * 1.2), VOID, 2.0f);
        }
        if (!shielded) {
            ARROW_PROOF.remove(mob.getUniqueId());
            if (now >= spire.nextShield && mob.getTarget() instanceof Player) {
                spire.shieldEnds = now + SHIELD;
                spire.nextShield = now + SHIELD + 400;
                ARROW_PROOF.add(mob.getUniqueId());
                world.playSound(mob.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 3, 1.4f);
            }
        } else {
            if (now % 4 == 0) {
                bubble(mob.getLocation().add(0, 3.3, 0), now);
            }
            if (spire.shieldEnds - now == 1) {
                world.playSound(mob.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 3, 1.4f);
            }
        }
        for (Iterator<Splinter> it = spire.splinters.iterator(); it.hasNext(); ) {
            if (fly(spire, it.next())) {
                it.remove();
            }
        }
    }

    /** The shield: a turning shell of dots. */
    private static void bubble(Location middle, int now) {
        int dots = 110;
        for (int i = 0; i < dots; i++) {
            double y = 1 - 2 * (i + 0.5) / dots;
            double round = Math.sqrt(1 - y * y);
            double angle = i * Math.PI * (3 - Math.sqrt(5)) + now * 0.05;
            mote(middle.clone().add(Math.cos(angle) * round * 3.3, y * 3.3, Math.sin(angle) * round * 3.3),
                    i % 3 == 0 ? VOID : PALE, 1.2f);
        }
    }

    /** Arrows glance off the shield. Before the bows' own handling, so they do nothing at all. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onArrow(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Projectile projectile
                && ARROW_PROOF.contains(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
            Location at = projectile.getLocation();
            at.getWorld().spawnParticle(Particle.CRIT, at, 12, 0.2, 0.2, 0.2, 0.2);
            at.getWorld().playSound(at, Sound.ITEM_SHIELD_BLOCK, 1.5f, 1.4f);
            if (projectile.getShooter() instanceof Player player) {
                player.sendActionBar(net.kyori.adventure.text.Component.text("The shield stops your arrow",
                        net.kyori.adventure.text.format.NamedTextColor.LIGHT_PURPLE));
            }
        }
    }

    /** Splinters fired one after another, each at where the player is as it leaves. */
    private void volley(Spire spire, int tick) {
        Mob mob = spire.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            world.playSound(mob.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 3, 0.5f);
        }
        if (!(mob.getTarget() instanceof Player target) || target.getWorld() != world) {
            finish(spire);
            return;
        }
        face(spire, target.getLocation());
        Location from = mob.getLocation().add(0, 3.8 + spire.bob, 0);
        Location aim = target.getLocation().add(0, 1, 0);
        if (tick < 20 && tick % 3 == 0) {
            line(from, aim, tick < 12 ? AMBER : DANGER, 0.9f);
            for (int i = 0; i < 12; i++) {
                double angle = i * Math.PI / 6 + tick * 0.2;
                double reach = 2.5 - tick * 0.1;
                mote(from.clone().add(Math.cos(angle) * reach, Math.sin(angle * 2) * 0.5, Math.sin(angle) * reach),
                        PALE, 1.3f);
            }
        }
        if (tick >= 20 && (tick - 20) % 4 == 0 && spire.shot < SPLINTERS) {
            shoot(spire, from, aim, spire.shot++);
        }
        if (tick >= 58) {
            spire.nextSplinters = Bukkit.getCurrentTick() + 70;
            finish(spire);
        }
    }

    private void shoot(Spire spire, Location from, Location aim, int number) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Splinter splinter = new Splinter();
        double side = number % 2 == 0 ? 1.4 : -1.4;
        double angle = Math.toRadians(spire.yaw);
        splinter.at = from.clone().add(Math.cos(angle) * side, 0, Math.sin(angle) * side);
        // Level, or the display is turned by the boss's facing as well as the splinter's own.
        splinter.at.setYaw(0);
        splinter.at.setPitch(0);
        Vector way = aim.toVector().subtract(splinter.at.toVector())
                .add(new Vector(random.nextDouble(-0.4, 0.4), random.nextDouble(-0.2, 0.2),
                        random.nextDouble(-0.4, 0.4)));
        splinter.way = way.normalize().multiply(1.1);
        Quaternionf point = new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                new Vector3f((float) way.getX(), (float) way.getY(), (float) way.getZ()));
        Vector3f size = new Vector3f(0.2f, 0.2f, 1.2f);
        Vector3f corner = point.transform(new Vector3f(size).mul(-0.5f));
        splinter.display = from.getWorld().spawn(splinter.at, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(Material.SMOOTH_QUARTZ.createBlockData());
            display.setBrightness(new Display.Brightness(15, 15));
            display.setTeleportDuration(1);
            display.setTransformation(new Transformation(corner, point, size, new Quaternionf()));
        });
        spire.splinters.add(splinter);
        from.getWorld().playSound(splinter.at, Sound.ENTITY_BREEZE_SHOOT, 1.5f, 1.4f);
    }

    /** True once it has hit something or gone too far. */
    private boolean fly(Spire spire, Splinter splinter) {
        splinter.at.add(splinter.way);
        splinter.display.teleport(splinter.at);
        World world = splinter.at.getWorld();
        mote(splinter.at, VOID, 1.4f);
        mote(splinter.at.clone().subtract(splinter.way.clone().multiply(0.5)), PALE, 1.0f);
        boolean done = ++splinter.age > 28 || !splinter.at.getBlock().isPassable();
        for (Player player : world.getPlayers()) {
            if (!done && canHit(player) && player.getBoundingBox().expand(0.45).contains(splinter.at.toVector())) {
                hit(spire.mob, player, damage(spire.mob, DAMAGE) * 0.4);
                // Several can land in a row.
                player.setNoDamageTicks(0);
                done = true;
            }
        }
        if (done) {
            burst(splinter.at, Material.QUARTZ_BLOCK, 14, 0.2);
            world.playSound(splinter.at, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1, 1.2f);
            splinter.display.remove();
        }
        return done;
    }

    /** Marks a circle, then lifts whoever is still in it and drags them in. */
    private void pull(Spire spire, int tick) {
        Mob mob = spire.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            world.playSound(mob.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, 1, 1.6f);
        }
        if (tick <= 16 && mob.getTarget() instanceof Player target && target.getWorld() == world) {
            spire.spot = target.getLocation();
            face(spire, spire.spot);
        }
        if (spire.spot == null) {
            finish(spire);
            return;
        }
        if (tick < 28 && tick % 3 == 0) {
            circle(spire.spot, PULL_RADIUS, tick <= 16 ? AMBER : DANGER, 1.3f);
            circle(spire.spot, PULL_RADIUS * (1 - tick / 30.0), VOID, 1.3f);
        }
        if (tick == 28) {
            for (Player player : world.getPlayers()) {
                Location at = player.getLocation();
                if (canHit(player) && Math.hypot(at.getX() - spire.spot.getX(), at.getZ() - spire.spot.getZ())
                        <= PULL_RADIUS && Math.abs(at.getY() - spire.spot.getY()) < 3) {
                    spire.held.put(player.getUniqueId(), at);
                    world.playSound(at, Sound.ENTITY_SHULKER_SHOOT, 2, 0.6f);
                }
            }
        }
        if (tick > 28 && tick < 60) {
            spire.held.forEach((id, start) -> {
                Player player = Bukkit.getPlayer(id);
                if (player == null || !canHit(player) || player.getWorld() != world) {
                    return;
                }
                // Straight up first, then across to just short of the column.
                Location goal = start.clone().add(0, 4, 0);
                if (tick > 40) {
                    Vector out = start.toVector().subtract(mob.getLocation().toVector()).setY(0);
                    if (out.lengthSquared() > 0.01) {
                        goal = mob.getLocation().add(out.normalize().multiply(3)).add(0, 3, 0);
                    }
                }
                Vector move = goal.toVector().subtract(player.getLocation().toVector()).multiply(0.22);
                if (move.length() > 1) {
                    move.normalize();
                }
                player.setVelocity(move);
                player.setFallDistance(0);
                if (tick % 2 == 0) {
                    line(mob.getLocation().add(0, 3.5, 0), player.getLocation().add(0, 1, 0), VOID, 1.3f);
                    world.spawnParticle(Particle.PORTAL, player.getLocation(), 12, 0.3, 0.3, 0.3, 0.5);
                }
            });
        }
        if (tick == 60) {
            spire.held.keySet().forEach(id -> {
                Player player = Bukkit.getPlayer(id);
                if (player != null && canHit(player) && player.getWorld() == world) {
                    // Set down gently: the drop is not meant to hurt.
                    player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 50, 0));
                    player.setFallDistance(0);
                    hit(mob, player, damage(mob, DAMAGE) * 0.5);
                }
            });
            spire.held.clear();
        }
        if (tick >= 70) {
            spire.nextPull = Bukkit.getCurrentTick() + 240;
            finish(spire);
        }
    }

    /** The column rises out of its rings and is driven into the ground. */
    private void smash(Spire spire, int tick) {
        Mob mob = spire.mob;
        World world = mob.getWorld();
        if (tick == 0) {
            spire.spot = mob.getLocation();
            world.playSound(spire.spot, Sound.BLOCK_BEACON_POWER_SELECT, 3, 0.5f);
        }
        if (tick < 22) {
            spire.lift = tick * 0.12f;
        } else if (tick >= 26 && tick < 29) {
            spire.lift = 2.6f - (tick - 25) * 1.2f;
        } else if (tick >= 40) {
            spire.lift = Math.min(0, -1 + (tick - 40) * 0.1f);
        }
        if (tick < 29 && tick % 3 == 0) {
            circle(spire.spot, WAVE, tick < 18 ? AMBER : DANGER, 1.3f);
            circle(spire.spot, WAVE * (tick + 1) / 29, VOID, 1.0f);
        }
        if (tick == 29) {
            world.spawnParticle(Particle.EXPLOSION, spire.spot.clone().add(0, 0.5, 0), 6, 1.2, 0.2, 1.2, 0, null,
                    true);
            world.spawnParticle(Particle.PORTAL, spire.spot.clone().add(0, 0.5, 0), 120, 0.3, 0.3, 0.3, 1.5);
            burst(spire.spot.clone().add(0, 0.3, 0), Material.QUARTZ_BLOCK, 90, 1.3);
            world.playSound(spire.spot, Sound.ENTITY_GENERIC_EXPLODE, 2, 0.7f);
            world.playSound(spire.spot, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 3, 0.5f);
        }
        if (tick >= 29 && (tick - 29) % 2 == 0 && (tick - 29) / 2 < WAVE) {
            double radius = (tick - 29) / 2 + 1;
            circle(spire.spot, radius, PALE, 2.2f);
            circle(spire.spot.clone().add(0, 0.4, 0), radius, VOID, 1.7f);
            for (int degrees = 0; degrees < 360; degrees += 30) {
                double angle = Math.toRadians(degrees);
                burst(spire.spot.clone().add(Math.cos(angle) * radius, 0.15, Math.sin(angle) * radius),
                        Material.QUARTZ_BLOCK, 3, 0.15);
            }
            for (Player player : world.getPlayers()) {
                Location at = player.getLocation();
                double far = Math.hypot(at.getX() - spire.spot.getX(), at.getZ() - spire.spot.getZ());
                double up = at.getY() - spire.spot.getY();
                if (canHit(player) && far <= radius + 0.3 && far > radius - 1.3 && up > -1.5 && up < 0.8
                        && spire.struck.add(player.getUniqueId())) {
                    hit(mob, player, damage(mob, DAMAGE));
                    Vector away = at.toVector().subtract(spire.spot.toVector()).setY(0);
                    player.setVelocity((away.lengthSquared() > 0.01 ? away.normalize().multiply(0.8)
                            : new Vector()).setY(0.55));
                }
            }
        }
        if (tick >= 52) {
            spire.lift = 0;
            spire.nextSmash = Bukkit.getCurrentTick() + 140;
            finish(spire);
        }
    }

    @Override
    public void run() {
        super.run();
        // Take away anything still out from a boss that has gone.
        spires.removeIf(spire -> {
            if (spire.mob.isValid() && !spire.mob.isDead()) {
                return false;
            }
            clear(spire);
            return true;
        });
    }

    @Override
    void cleanUp() {
        spires.forEach(PaleSpire::clear);
        spires.clear();
    }

    private static void clear(Spire spire) {
        spire.splinters.forEach(splinter -> splinter.display.remove());
        spire.splinters.clear();
        ARROW_PROOF.remove(spire.mob.getUniqueId());
    }
}
