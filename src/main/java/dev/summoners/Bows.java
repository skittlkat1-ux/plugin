package dev.summoners;

import org.bukkit.util.RayTraceResult;
import org.bukkit.block.Block;
import org.bukkit.World;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Container;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The particle bows. A real arrow does the flying, so that armour abilities which work on arrows still
 * do, but it is hidden and only its coloured trail is seen.
 */
final class Bows implements Listener, Runnable {

    /** Ticks between shots, arrow speed, particle size, particle spacing and knockback. */
    enum Pace {
        FAST(10, 3.0, 0.7f, 0.3, 0.2, "Fast"),
        MEDIUM(20, 2.8, 1.3f, 0.35, 0.6, "Medium"),
        SLOW(30, 2.5, 2.2f, 0.4, 1.2, "Slow");

        final int ticks;
        final double speed;
        final float size;
        final double spacing;
        final double knockback;
        final String label;

        Pace(int ticks, double speed, float size, double spacing, double knockback, String label) {
            this.ticks = ticks;
            this.speed = speed;
            this.size = size;
            this.spacing = spacing;
            this.knockback = knockback;
            this.label = label;
        }
    }

    enum Effect {
        POISON(Particle.ITEM_SLIME), BURNING(Particle.FLAME), WITHERING(Particle.SMOKE),
        FREEZING(null), BLINDNESS(null), BLEEDING(Particle.DAMAGE_INDICATOR), SLOWNESS(null);

        final Particle particle;

        Effect(Particle particle) {
            this.particle = particle;
        }
    }

    /** damage is per second, and is not used by freezing or blindness. */
    record OnHit(Effect effect, double damage, double seconds) {
    }

    record Bow(String name, int tier, double damage, Pace pace, Color colour, List<OnHit> effects) {
    }

    private static final Map<String, Bow> BOWS = new LinkedHashMap<>();
    /** Marks a particle bow's arrow with the bow's id, and with the damage it will do. */
    private static final NamespacedKey ARROW = new NamespacedKey("summoners", "bow_arrow");
    private static final NamespacedKey DAMAGE = new NamespacedKey("summoners", "bow_damage");
    /** How far an arrow flies, in blocks. */
    private static final double RANGE = 30;
    /** A mob this close to where the player looks, in degrees, is aimed at. */
    private static final double ASSIST = 8;
    /** How long after freezing or blindness wears off before a mob can get it again, in ticks. */
    private static final int REST = 100;

    static {
        bow("Twig Bow", 1, 8, Pace.MEDIUM, 0x6B4A2F, new OnHit(Effect.POISON, 2, 3));
        bow("Sinew Shortbow", 1, 5, Pace.FAST, 0xB89B6E, new OnHit(Effect.BURNING, 1, 3));
        bow("Bat Wing Bow", 2, 7, Pace.FAST, 0x4A3448, new OnHit(Effect.BLINDNESS, 0, 2));
        bow("Marauder's Longbow", 2, 23, Pace.SLOW, 0xB5B5AE, new OnHit(Effect.POISON, 4, 4));
        bow("Widow's Sting", 3, 11, Pace.FAST, 0x3B0A14, new OnHit(Effect.POISON, 5, 4));
        bow("Echo Bow", 3, 24, Pace.MEDIUM, 0x0E4A56, new OnHit(Effect.BLINDNESS, 0, 3));
        bow("Stormcaller", 4, 30, Pace.MEDIUM, 0x3E6FB0, new OnHit(Effect.FREEZING, 0, 1.5));
        bow("Emberstring", 4, 21, Pace.FAST, 0xD9581E, new OnHit(Effect.BURNING, 6, 4));
        bow("Wraithwood Bow", 5, 72, Pace.SLOW, 0x9DB89A, new OnHit(Effect.WITHERING, 14, 5));
        bow("Eclipse Arc", 5, 60, Pace.MEDIUM, 0xE8B83A, new OnHit(Effect.BLINDNESS, 0, 4));
        bow("Astral Longbow", 6, 113, Pace.SLOW, 0x2C3FA8, new OnHit(Effect.FREEZING, 0, 3));
        bow("Riftpiercer", 6, 53, Pace.FAST, 0xB0269E, new OnHit(Effect.WITHERING, 18, 4));
        bow("Sunfall", 7, 67, Pace.FAST, 0x19D3C5,
                new OnHit(Effect.BURNING, 25, 5), new OnHit(Effect.BLINDNESS, 0, 3));
    }

    private static void bow(String name, int tier, double damage, Pace pace, int colour, OnHit... effects) {
        BOWS.put("bow_" + Catalogue.slug(name),
                new Bow(name, tier, damage, pace, Color.fromRGB(colour), List.of(effects)));
    }

    /** The rarity of a bow, 1 to 7, or 0 if there is no such bow. */
    static int tier(String id) {
        Bow bow = BOWS.get(id);
        return bow == null ? 0 : bow.tier();
    }

    static String name(String id) {
        return BOWS.get(id).name();
    }

    /** The bows for /allgear, weakest first. */
    static List<ItemStack> items() {
        List<ItemStack> items = new ArrayList<>();
        BOWS.forEach((id, bow) -> {
            ItemStack stack = new ItemStack(Material.BOW);
            ItemMeta meta = stack.getItemMeta();
            List<String> lines = new ArrayList<>();
            lines.add(number(bow.damage()) + " damage, " + bow.pace().label.toLowerCase(java.util.Locale.ROOT)
                    + " (every " + number(bow.pace().ticks / 20.0) + "s), no arrows needed");
            for (OnHit hit : bow.effects()) {
                lines.add(describe(hit));
            }
            Catalogue.finish(stack, meta, id, bow.name(), String.format("%06X", bow.colour().asRGB()),
                    bow.tier(), lines.toArray(String[]::new));
            items.add(stack);
        });
        return items;
    }

    static String describe(OnHit hit) {
        String name = hit.effect().name().charAt(0)
                + hit.effect().name().substring(1).toLowerCase(java.util.Locale.ROOT);
        return "On hit: " + name + (hit.damage() > 0 ? ", " + number(hit.damage()) + " a second" : "")
                + " for " + number(hit.seconds()) + "s";
    }

    private static String number(double value) {
        return value == Math.rint(value) ? Integer.toString((int) value) : Double.toString(value);
    }

    /** One arrow in the air. */
    private static final class Flight {
        Bow bow;
        double damage;
        Location last;
        double travelled;
        int age;
        /** The enchant levels of the bow when it was fired. */
        int ricochet;
        int lingering;
        double critChance;
        double chain;
    }

    private final DamageSets combat;
    private final Map<Arrow, Flight> flights = new HashMap<>();
    private final Map<UUID, Double> nextShot = new HashMap<>();
    /** Mobs that cannot see, until this tick. */
    private final Map<Mob, Integer> blind = new HashMap<>();
    /** When each mob can next be frozen or blinded. */
    private final Map<UUID, Integer> freezeAgain = new HashMap<>();
    private final Map<UUID, Integer> blindAgain = new HashMap<>();

    Bows(DamageSets combat) {
        this.combat = combat;
    }

    private static Bow held(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return null;
        }
        String id = stack.getItemMeta().getPersistentDataContainer()
                .get(Catalogue.ID_KEY, PersistentDataType.STRING);
        return id == null ? null : BOWS.get(id);
    }

    // Shooting. Right-click shoots at once, and holding it keeps shooting.

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        Bow bow = held(event.getItem());
        // Already denied means the player's level is too low, or a set ability used the click.
        if (bow == null || !event.getAction().isRightClick() || event.useItemInHand() == Event.Result.DENY) {
            return;
        }
        event.setUseItemInHand(Event.Result.DENY);
        Player player = event.getPlayer();
        if (event.getClickedBlock() != null && !player.isSneaking()
                && event.getClickedBlock().getState() instanceof Container) {
            return;
        }
        shoot(player, bow);
    }

    /** Right-clicking a mob up close does not count as using the item, so it is handled too. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onUseOnMob(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !(event.getRightClicked() instanceof Mob)) {
            return;
        }
        Bow bow = held(event.getPlayer().getInventory().getItemInMainHand());
        if (bow != null) {
            shoot(event.getPlayer(), bow);
        }
    }

    private void shoot(Player player, Bow bow) {
        if (player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        int now = Bukkit.getCurrentTick();
        double next = nextShot.getOrDefault(player.getUniqueId(), 0.0);
        if (now < Math.floor(next)) {
            return;
        }
        // Held clicks arrive every 4 ticks, so part ticks carry over while the button stays held.
        double gap = bow.pace().ticks / (SpeedSets.haste(player) * Enchants.speed(player) * Reforge.speed(player));
        nextShot.put(player.getUniqueId(), (now - next < 4 ? next : now) + gap);

        Vector velocity = aim(player).multiply(bow.pace().speed);
        double damage = bow.damage() * boost(player) * Enchants.keen(player) * Reforge.damage(player);
        launch(player, bow, velocity, damage);
        if (Enchants.chance(6 * Enchants.level(player, Enchants.Type.MULTISHOT))) {
            combat.later(3, () -> {
                if (DamageSets.playing(player)) {
                    launch(player, bow, aim(player).multiply(bow.pace().speed), damage);
                }
            });
        }
        // Fletcher's armour has no arrows to save, so it sometimes fires a second one instead.
        if (Abilities.worn(player).equals("combat_fletchers") && Math.random() < 0.1) {
            combat.later(6, () -> {
                if (DamageSets.playing(player)) {
                    launch(player, bow, aim(player).multiply(bow.pace().speed), damage);
                }
            });
        }
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1f,
                bow.pace() == Pace.FAST ? 1.5f : bow.pace() == Pace.MEDIUM ? 1.1f : 0.7f);
    }

    /** The armour's damage boost, which the game would otherwise only give to melee hits. */
    static double boost(Player player) {
        double boost = 1;
        AttributeInstance attack = player.getAttribute(Attribute.ATTACK_DAMAGE);
        if (attack != null) {
            for (AttributeModifier modifier : attack.getModifiers()) {
                if (modifier.getOperation() != AttributeModifier.Operation.ADD_NUMBER) {
                    boost += modifier.getAmount();
                }
            }
        }
        return Math.max(0.1, boost);
    }

    /** Where to shoot: straight ahead, or at a mob that is very nearly in the sights. */
    private Vector aim(Player player) {
        Location eye = player.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        Vector best = look;
        double closest = Math.toRadians(ASSIST);
        for (Mob mob : combat.mobs(eye, RANGE)) {
            Vector to = mob.getLocation().add(0, mob.getHeight() / 2, 0).subtract(eye).toVector();
            if (to.lengthSquared() < 0.01) {
                continue;
            }
            double angle = look.angle(to);
            if (angle < closest && player.hasLineOfSight(mob)) {
                closest = angle;
                best = to.normalize();
            }
        }
        return best.clone();
    }

    private void launch(Player player, Bow bow, Vector velocity, double damage) {
        Arrow arrow = player.launchProjectile(Arrow.class, velocity, spawned -> {
            spawned.setVisibleByDefault(false);
            spawned.setGravity(false);
            spawned.setCritical(false);
            spawned.setPersistent(false);
            spawned.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            spawned.getPersistentDataContainer().set(ARROW, PersistentDataType.STRING,
                    "bow_" + Catalogue.slug(bow.name()));
            spawned.getPersistentDataContainer().set(DAMAGE, PersistentDataType.DOUBLE, damage);
        });
        if (!arrow.isValid()) {
            return;
        }
        Flight flight = new Flight();
        flight.bow = bow;
        flight.damage = damage;
        flight.ricochet = Enchants.level(player, Enchants.Type.RICOCHET);
        flight.lingering = Enchants.level(player, Enchants.Type.LINGERING);
        flight.critChance = Hits.critChance(player);
        flight.chain = Reforge.chain(player);
        flight.last = player.getEyeLocation().add(velocity.clone().normalize()).subtract(0, 0.15, 0);
        flights.put(arrow, flight);
    }

    /** Fires the same shot again, for Quickfang. False if the first arrow was not from a particle bow. */
    boolean again(Player player, Arrow first, Vector velocity) {
        Bow bow = of(first);
        if (bow == null) {
            return false;
        }
        launch(player, bow, velocity, first.getPersistentDataContainer()
                .getOrDefault(DAMAGE, PersistentDataType.DOUBLE, bow.damage()));
        return true;
    }

    private static void trail(Flight flight, Location to) {
        Vector step = to.toVector().subtract(flight.last.toVector());
        double length = step.length();
        if (length < 0.05 || flight.last.getWorld() != to.getWorld()) {
            return;
        }
        step.multiply(1 / length);
        Particle.DustOptions dust = new Particle.DustOptions(flight.bow.colour(), flight.bow.pace().size);
        for (double along = 0; along < length; along += flight.bow.pace().spacing) {
            Location at = flight.last.clone().add(step.clone().multiply(along));
            at.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, dust);
        }
        flight.travelled += length;
        flight.last = to;
    }

    @Override
    public void run() {
        int now = Bukkit.getCurrentTick();
        for (Arrow arrow : List.copyOf(flights.keySet())) {
            Flight flight = flights.get(arrow);
            if (!arrow.isValid()) {
                flights.remove(arrow);
                continue;
            }
            trail(flight, arrow.getLocation());
            if (arrow.isInBlock() || flight.travelled >= RANGE || ++flight.age > 30) {
                arrow.remove();
                flights.remove(arrow);
            }
        }
        for (Mob mob : List.copyOf(blind.keySet())) {
            if (!mob.isValid() || mob.isDead() || now >= blind.get(mob)) {
                blind.remove(mob);
            } else if (mob.getTarget() != null) {
                mob.setTarget(null);
            }
        }
        if (now % 1200 == 0) {
            freezeAgain.values().removeIf(tick -> tick <= now);
            blindAgain.values().removeIf(tick -> tick <= now);
        }
    }

    // Hitting.

    private Bow of(Entity entity) {
        if (!(entity instanceof Arrow arrow)) {
            return null;
        }
        String id = arrow.getPersistentDataContainer().get(ARROW, PersistentDataType.STRING);
        return id == null ? null : BOWS.get(id);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onLand(ProjectileHitEvent event) {
        Bow bow = of(event.getEntity());
        if (bow == null) {
            return;
        }
        Arrow arrow = (Arrow) event.getEntity();
        Flight flight = flights.get(arrow);
        Entity hit = event.getHitEntity();
        if (hit != null && !combat.isTarget(hit)) {
            // Arrows pass through players, pets and helpers.
            event.setCancelled(true);
            return;
        }
        Location landed = hit instanceof Mob mob ? mob.getLocation().add(0, mob.getHeight() / 2, 0)
                : landing(arrow);
        if (flight != null) {
            trail(flight, landed);
        }
        burst(bow, landed, event.getHitBlock());
        if (hit instanceof Mob mob) {
            mob.setNoDamageTicks(0);
            // Endermen dodge every arrow, so this one is dealt by hand.
            if (mob instanceof Enderman && flight != null && arrow.getShooter() instanceof Player player) {
                event.setCancelled(true);
                double dealt = critical(mob, flight);
                combat.strike(player, mob, dealt);
                Hits.critOn = null;
                afterHit(player, mob, bow, arrow.getVelocity(), flight);
                flights.remove(arrow);
                arrow.remove();
            }
            return;
        }
        flights.remove(arrow);
        combat.later(1, arrow::remove);
    }

    /** Where an arrow is about to strike a block; its own position is still short of it. */
    private static Location landing(Arrow arrow) {
        Location from = arrow.getLocation();
        Vector speed = arrow.getVelocity();
        if (speed.lengthSquared() < 0.01) {
            return from;
        }
        RayTraceResult found = from.getWorld().rayTraceBlocks(from, speed.clone().normalize(), speed.length() + 1);
        return found == null ? from : found.getHitPosition().toLocation(from.getWorld());
    }

    /** The splash where an arrow lands: bigger for the heavier bows, with chips off a block it hits. */
    private static void burst(Bow bow, Location at, Block block) {
        float size = bow.pace().size;
        World world = at.getWorld();
        world.spawnParticle(Particle.DUST, at, (int) (14 * size), 0.15 * size, 0.15 * size, 0.15 * size, 0,
                new Particle.DustOptions(bow.colour(), size * 1.2f));
        world.spawnParticle(Particle.CRIT, at, (int) (8 * size), 0.05, 0.05, 0.05, 0.3);
        if (block != null) {
            world.spawnParticle(Particle.BLOCK, at, (int) (12 * size), 0.1, 0.1, 0.1, 0, block.getBlockData());
        }
    }

    /** Before the armour bonuses, which multiply the bow's own damage. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        Bow bow = of(event.getDamager());
        if (bow == null || !(event.getDamager() instanceof Arrow arrow)) {
            return;
        }
        Flight flight = flights.get(arrow);
        if (!(arrow.getShooter() instanceof Player player) || !(event.getEntity() instanceof Mob mob)
                || !combat.isTarget(mob)) {
            event.setCancelled(true);
            return;
        }
        event.setDamage(flight != null ? critical(mob, flight) : bow.damage());
        Vector direction = arrow.getVelocity().clone();
        // A tick later, to replace the game's own arrow knockback.
        combat.later(1, () -> {
            afterHit(player, mob, bow, direction, flight);
            flights.remove(arrow);
            arrow.remove();
        });
    }

    /** The arrow's damage for this hit, rolling for a critical one. */
    private static double critical(Mob mob, Flight flight) {
        boolean crit = Enchants.chance(flight.critChance);
        Hits.critOn = crit ? mob.getUniqueId() : null;
        return crit ? flight.damage * Hits.CRIT_DAMAGE : flight.damage;
    }

    private void afterHit(Player player, Mob mob, Bow bow, Vector direction, Flight flight) {
        Enchants.lifesteal(player);
        if (flight != null && Enchants.chance(10 * flight.ricochet)) {
            ricochet(player, mob, bow, flight.damage / 2);
        }
        if (flight != null && Enchants.chance(flight.chain)) {
            Hits.chain(combat, player, mob, flight.damage / 2);
        }
        if (!mob.isValid() || mob.isDead()) {
            return;
        }
        AttributeInstance resist = mob.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        double push = bow.pace().knockback * (1 - (resist == null ? 0 : Math.min(1, resist.getValue())));
        if (mob.hasAI() && push > 0) {
            Vector away = DamageSets.flat(direction).multiply(push).setY(Math.min(0.45, 0.1 + push * 0.25));
            mob.setVelocity(away);
        }
        int lingering = flight == null ? 0 : flight.lingering;
        for (OnHit hit : bow.effects()) {
            double seconds = hit.seconds() * (1 + 0.1 * lingering);
            // Damage over time ticks once a second, so it rounds up to whole seconds.
            if (lingering > 0 && hit.damage() > 0) {
                seconds = Math.ceil(seconds - 0.001);
            }
            apply(player, mob, new OnHit(hit.effect(), hit.damage(), seconds));
        }
    }

    private void ricochet(Player player, Mob from, Bow bow, double damage) {
        Location start = from.getLocation().add(0, from.getHeight() / 2, 0);
        for (Mob other : combat.mobs(start, 6)) {
            if (other == from || BlockBoss.ARROW_PROOF.contains(other.getUniqueId()) || !from.hasLineOfSight(other)) {
                continue;
            }
            Vector step = other.getLocation().add(0, other.getHeight() / 2, 0).subtract(start).toVector();
            double length = step.length();
            step.normalize();
            for (double along = 0; along < length; along += 0.3) {
                start.getWorld().spawnParticle(Particle.DUST, start.clone().add(step.clone().multiply(along)), 1,
                        0, 0, 0, 0, new Particle.DustOptions(bow.colour(), bow.pace().size));
            }
            combat.strike(player, other, damage);
            return;
        }
    }

    /** Arena mobs and anything very tough. */
    static boolean boss(Mob mob) {
        AttributeInstance max = mob.getAttribute(Attribute.MAX_HEALTH);
        return mob.getWorld().getName().equals("summoners_arenas") || max != null && max.getValue() >= 200;
    }

    /** Puts a weapon's effect on a mob. Also used by the melee weapons. */
    void apply(Player player, Mob mob, OnHit hit) {
        int now = Bukkit.getCurrentTick();
        int ticks = (int) Math.round(hit.seconds() * 20);
        switch (hit.effect()) {
            case FREEZING -> {
                if (now < freezeAgain.getOrDefault(mob.getUniqueId(), 0)) {
                    return;
                }
                freezeAgain.put(mob.getUniqueId(), now + ticks + REST);
                mob.getWorld().spawnParticle(Particle.SNOWFLAKE, mob.getLocation().add(0, 1, 0), 25,
                        0.4, 0.6, 0.4, 0.02);
                if (boss(mob)) {
                    mob.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 2));
                } else {
                    // After the knockback has played out, so that mobs do not freeze in mid air.
                    combat.later(8, () -> combat.freeze(mob, ticks));
                }
            }
            case BLINDNESS -> {
                if (now < blindAgain.getOrDefault(mob.getUniqueId(), 0)) {
                    return;
                }
                blindAgain.put(mob.getUniqueId(), now + ticks + REST);
                blind.put(mob, now + ticks);
                mob.setTarget(null);
                mob.getPathfinder().stopPathfinding();
                mob.getWorld().spawnParticle(Particle.SQUID_INK, mob.getEyeLocation(), 15, 0.2, 0.2, 0.2, 0.02);
            }
            case SLOWNESS -> mob.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 1));
            default -> {
                if (hit.effect() == Effect.BURNING) {
                    mob.setFireTicks(ticks);
                }
                combat.dot(player, mob, "bow_" + hit.effect().name(), hit.damage(), (int) hit.seconds(),
                        hit.effect().particle);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (event.getTarget() != null && event.getEntity() instanceof Mob mob && blind.containsKey(mob)) {
            event.setCancelled(true);
        }
    }
}
