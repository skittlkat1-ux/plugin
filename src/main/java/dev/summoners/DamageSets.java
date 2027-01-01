package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Spider;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.IntPredicate;

/**
 * The abilities of the thirty damage sets. Abilities only ever hurt mobs: never players, tamed pets
 * or summoned helpers, and they never change blocks.
 */
final class DamageSets implements Listener, Runnable {

    /** How a set's ability is set off. */
    private enum Trigger {
        /** Nothing to press. */
        PASSIVE,
        /** Sneak and right-click. */
        CLICK,
        /** Sneak for two seconds. */
        HOLD,
        /** Sneak while off the ground. */
        AIR,
        /** Sneak while falling. */
        FALLING,
        /** Sneak and hold right-click. */
        CHANNEL
    }

    private record Kit(Trigger trigger, int cooldownSeconds, String name, String text) {
    }

    private static final Map<String, Kit> SETS = new HashMap<>();

    private static void set(String id, Trigger trigger, int cooldown, String name, String text) {
        SETS.put("damage_" + id, new Kit(trigger, cooldown, name, text));
    }

    static {
        set("cave_rat", Trigger.PASSIVE, 0, "", "None");
        set("bone_picker", Trigger.PASSIVE, 0, "", "+5% damage to undead mobs");
        set("rustblade", Trigger.PASSIVE, 0, "", "2% chance to poison for 10 seconds on hit");
        set("grub_hunter", Trigger.PASSIVE, 0, "", "1% chance of double drops from spawner mobs");
        set("cave_spider", Trigger.CLICK, 90, "Poison Cloud",
                "Sneak + right-click: a 4 block poison cloud for 8s, 26 damage a second");
        set("goblin_raider", Trigger.PASSIVE, 0, "", "5% chance of 100 coins when you kill a mob");
        set("skeleton_marauder", Trigger.CLICK, 60, "Marauder's Arrow",
                "Sneak + right-click: a great arrow for 260 damage");
        set("fang", Trigger.CLICK, 90, "Blood Swipe",
                "Sneak + right-click: Strength II for 10s and a sweeping 280 damage swipe");
        set("ember_bat", Trigger.CLICK, 60, "Ember Blast",
                "Sneak + right-click: a fireball for 300 damage in 3 blocks");
        set("venom_matriarch", Trigger.CLICK, 60, "Venom Arrow",
                "Sneak + right-click: a homing arrow for 340 damage, then 10 a second for 10s");
        set("ghoul_reaver", Trigger.CLICK, 180, "Wither Guard",
                "Sneak + right-click: summon 2-4 wither skeletons for 15s");
        set("ogre_slayer", Trigger.AIR, 90, "Ground Slam",
                "Sneak in the air: slam down for 520 damage in 6 blocks");
        set("blood_fang", Trigger.CLICK, 90, "Blood Feast",
                "Sneak + right-click: Strength II, a 560 damage swipe and a heart back per mob hit");
        set("cinder_brute", Trigger.FALLING, 90, "Flame Wave",
                "Sneak while falling: a flame wave for 440 damage, then 16 a second for 10s");
        set("minotaur", Trigger.HOLD, 90, "Bull Charge",
                "Sneak for 2s: charge 10 blocks for 720 damage, 840 head on");
        set("basilisk", Trigger.CLICK, 60, "Serpent Lunge",
                "Sneak + right-click: lunge and snap back for 480 damage, then 40 a second for 10s");
        set("flame_warden", Trigger.CLICK, 90, "Inferno Ring",
                "Sneak + right-click: a ring of fire for 720 damage that throws mobs back");
        set("soul_reaper", Trigger.CLICK, 180, "Soul Legion",
                "Sneak + right-click: summon 4-5 strong wither skeletons for 15s");
        set("broodmother", Trigger.CLICK, 90, "Brood Call",
                "Sneak + right-click: summon 6 poisonous spiders for 10s");
        set("magma_tyrant", Trigger.CLICK, 90, "Fire Hand",
                "Sneak + right-click: a hand of fire for 1200 damage, then 30 a second for 10s");
        set("lich_king", Trigger.HOLD, 90, "Frozen Realm",
                "Sneak for 2s: freeze mobs within 20 blocks, then frostbite them");
        set("hydra", Trigger.CLICK, 90, "Water Column",
                "Sneak + right-click: a water blast for 1640 damage. Also an extra life every 10 minutes");
        set("behemoth", Trigger.AIR, 90, "Titan Slam",
                "+15% damage. Sneak in the air: two slams for 1160 and 560 damage");
        set("dread_knight", Trigger.CLICK, 150, "Twin Reapers",
                "Sneak + right-click: twin swipes for 1500 damage that pull mobs in front");
        set("ancient_wyrm", Trigger.CHANNEL, 90, "Wyrm Breath",
                "Sneak + hold right-click: breathe fire for up to 10s, 230 damage a second");
        set("void_devourer", Trigger.HOLD, 80, "Void Spikes",
                "Sneak for 2s: ten spikes seek out mobs for 270 damage each");
        set("infernal_overlord", Trigger.HOLD, 90, "Hellstorm",
                "Sneak for 2s and keep sneaking: flames all round, 270 damage a second");
        set("abyss_executioner", Trigger.CLICK, 90, "Abyssal Execution",
                "Sneak + right-click: a 2000 damage sweep that heals you");
        set("titanbane", Trigger.AIR, 180, "Titan's Wrath",
                "+15% damage. Sneak in the air: three slams for 1200, 800 and 1200 damage");
        set("ragnarok", Trigger.HOLD, 90, "Cataclysm",
                "Sneak for 2s and keep sneaking: flames and lightning, 480 damage a second");
    }

    static String describe(String id) {
        Kit set = SETS.get(id);
        return set == null ? "None" : set.text();
    }

    static final NamespacedKey MINION = new NamespacedKey("summoners", "minion");
    private static final NamespacedKey FROZEN = new NamespacedKey("summoners", "frozen");
    private static final NamespacedKey SPAWNER_MOB = new NamespacedKey("summoners", "mob_source");

    static final class Minion {
        final UUID owner;
        final double damage;
        /** Poison a second for eight seconds after a hit, or 0. */
        final double poison;
        final int expires;
        /** How long, in ticks, a hit holds the mob still. */
        int freeze;

        Minion(UUID owner, double damage, double poison, int expires) {
            this.owner = owner;
            this.damage = damage;
            this.poison = poison;
            this.expires = expires;
        }
    }

    /** Damage over time on one mob. A fresh dose replaces the old one rather than adding to it. */
    private static final class Dot {
        Player source;
        double damage;
        int left;
        Particle particle;
    }

    private final SummonersPlugin plugin;
    private final Economy economy;
    private final Map<String, Integer> readyAt = new HashMap<>();
    private final Map<UUID, Integer> sneakingSince = new HashMap<>();
    /** Sneaks that have already set something off, so that holding on does not do it again. */
    private final Set<UUID> used = new HashSet<>();
    private final Map<UUID, Integer> lastClick = new HashMap<>();
    private final Map<UUID, Integer> lastTold = new HashMap<>();
    /** Players whose channelled ability is running. */
    private final Set<UUID> channelling = new HashSet<>();
    private final Map<Mob, Minion> minions = new HashMap<>();
    private final Map<String, Dot> dots = new HashMap<>();
    private final Map<Mob, Integer> frozen = new HashMap<>();
    /** Players mid-slam, who take no fall damage until this tick. */
    private final Map<UUID, Integer> noFall = new HashMap<>();
    /** The set last shown a countdown, by player. */
    private final Set<UUID> counting = new HashSet<>();
    /** True while an ability is dealing damage, so that it cannot set off passives. */
    private boolean dealing;
    /** True while damage over time is being dealt, which is not shown as a fresh hit. */
    boolean overTime;

    DamageSets(SummonersPlugin plugin, Economy economy) {
        this.plugin = plugin;
        this.economy = economy;
    }

    private static int now() {
        return Bukkit.getCurrentTick();
    }

    private static boolean chance(double percent) {
        return ThreadLocalRandom.current().nextDouble(100) < percent;
    }

    static boolean playing(Player player) {
        return player.isOnline() && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR;
    }

    /** True if the player can still be using this set's ability. */
    private static boolean wearing(Player player, String id) {
        return playing(player) && Abilities.worn(player).equals(id);
    }

    // Targets and damage.

    /** Every armour set ability deals this many times its base figure. */
    static final double ABILITY_SCALE = 2;

    boolean isTarget(Entity entity) {
        return entity instanceof Mob mob && !mob.isDead() && mob.isValid()
                && !mob.getPersistentDataContainer().has(MINION)
                && !(mob instanceof Tameable pet && pet.isTamed());
    }

    List<Mob> mobs(Location centre, double range) {
        List<Mob> found = new ArrayList<>();
        for (Entity entity : centre.getWorld().getNearbyEntities(centre, range + 2, range + 2, range + 2)) {
            if (isTarget(entity)) {
                Mob mob = (Mob) entity;
                // Measured to the nearest part of the mob's hitbox, so that big bosses are hit anywhere on
                // them and not only near their feet.
                org.bukkit.util.BoundingBox box = mob.getBoundingBox();
                org.bukkit.util.Vector from = centre.toVector();
                org.bukkit.util.Vector nearest = new org.bukkit.util.Vector(
                        Math.clamp(from.getX(), box.getMinX(), box.getMaxX()),
                        Math.clamp(from.getY(), box.getMinY(), box.getMaxY()),
                        Math.clamp(from.getZ(), box.getMinZ(), box.getMaxZ()));
                if (nearest.distance(from) <= range) {
                    found.add(mob);
                }
            }
        }
        return found;
    }

    Mob closest(Location centre, double range) {
        Mob best = null;
        double distance = Double.MAX_VALUE;
        for (Mob mob : mobs(centre, range)) {
            double d = mob.getLocation().distanceSquared(centre);
            if (d < distance) {
                distance = d;
                best = mob;
            }
        }
        return best;
    }

    /** Damage from an armour set ability, which Overcharge adds to. */
    void hurt(Player player, LivingEntity target, double amount) {
        strike(player, target, amount * ABILITY_SCALE * Enchants.overcharge(player));
    }

    /** Extra damage that is not an ability, such as a weapon's own effects. */
    void strike(Player player, LivingEntity target, double amount) {
        if (!target.isValid() || target.isDead() || !player.isOnline() || player.getWorld() != target.getWorld()) {
            return;
        }
        target.setNoDamageTicks(0);
        boolean before = dealing;
        dealing = true;
        try {
            target.damage(amount, player);
        } finally {
            dealing = before;
        }
        target.setNoDamageTicks(0);
    }

    void dot(Player player, Mob mob, String kind, double damage, int seconds, Particle particle) {
        Dot dot = dots.computeIfAbsent(mob.getUniqueId() + " " + kind, k -> new Dot());
        dot.source = player;
        dot.damage = damage;
        dot.left = seconds;
        dot.particle = particle;
    }

    private void burn(Player player, Mob mob, double damage, int seconds) {
        mob.setFireTicks(seconds * 20);
        dot(player, mob, "burn", damage, seconds, Particle.FLAME);
    }

    private void tickDots() {
        for (String key : List.copyOf(dots.keySet())) {
            Dot dot = dots.get(key);
            Entity entity = Bukkit.getEntity(UUID.fromString(key.substring(0, key.indexOf(' '))));
            if (!(entity instanceof Mob mob) || mob.isDead() || !dot.source.isOnline() || dot.left <= 0) {
                dots.remove(key);
                continue;
            }
            mob.getWorld().spawnParticle(dot.particle, mob.getLocation().add(0, 1, 0), 8, 0.3, 0.5, 0.3, 0.01);
            Vector motion = mob.getVelocity();
            overTime = true;
            // A shield against arrows stops what bows leave behind too.
            if (key.contains(" bow_") && BlockBoss.ARROW_PROOF.contains(mob.getUniqueId())) {
                continue;
            }
            if (key.contains(" bow_")) {
                strike(dot.source, mob, dot.damage);
            } else {
                hurt(dot.source, mob, dot.damage);
            }
            overTime = false;
            // Poison and burning do not knock mobs back.
            mob.setVelocity(motion);
            if (--dot.left <= 0) {
                dots.remove(key);
            }
        }
    }

    static void heal(Player player, double amount) {
        var max = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        if (max != null && !player.isDead()) {
            player.setHealth(Math.min(max.getValue(), player.getHealth() + amount));
        }
    }

    // Timing.

    /** Runs the body every tick with 0, 1, 2 and so on, until it returns false or the time is up. */
    void repeat(int ticks, IntPredicate body) {
        new BukkitRunnable() {
            private int tick;

            @Override
            public void run() {
                if (tick >= ticks || !body.test(tick)) {
                    cancel();
                    return;
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    void later(int ticks, Runnable task) {
        Bukkit.getScheduler().runTaskLater(plugin, task, ticks);
    }

    private int waitLeft(Player player, String what) {
        return readyAt.getOrDefault(what + " " + player.getUniqueId(), 0) - now();
    }

    private void startWait(Player player, String what, int seconds) {
        readyAt.put(what + " " + player.getUniqueId(), now() + Enchants.armourCooldown(player, seconds * 20));
    }

    /** Runs every tick. */
    @Override
    public void run() {
        int now = now();
        if (now % 20 == 0) {
            tickDots();
        }
        if (now % 10 == 0) {
            tickMinions();
            thaw();
            Bukkit.getOnlinePlayers().forEach(this::showCooldown);
        }
        for (UUID id : List.copyOf(sneakingSince.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || !player.isSneaking()) {
                sneakingSince.remove(id);
                used.remove(id);
                continue;
            }
            String worn = Abilities.worn(player);
            Kit set = SETS.get(worn);
            if (set != null && set.trigger() == Trigger.HOLD && !used.contains(id)
                    && now - sneakingSince.get(id) >= 40 && playing(player) && waitLeft(player, worn) <= 0) {
                used.add(id);
                cast(player, worn);
            }
        }
    }

    private void showCooldown(Player player) {
        String worn = Abilities.worn(player);
        Kit set = SETS.get(worn);
        if (set == null || set.trigger() == Trigger.PASSIVE) {
            counting.remove(player.getUniqueId());
            return;
        }
        int left = waitLeft(player, worn);
        if (left > 0) {
            counting.add(player.getUniqueId());
            Hud.cooldown(player, Component.text(set.name() + " ready in " + ((left + 19) / 20) + "s",
                    NamedTextColor.GRAY));
        } else if (counting.remove(player.getUniqueId())) {
            Hud.cooldown(player, Component.text(set.name() + " ready!", NamedTextColor.GREEN));
        } else {
            Hud.cooldown(player, null);
        }
    }

    // Setting abilities off.

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (!event.isSneaking()) {
            sneakingSince.remove(id);
            used.remove(id);
            return;
        }
        sneakingSince.put(id, now());
        String worn = Abilities.worn(player);
        Kit set = SETS.get(worn);
        if (set == null || player.isInsideVehicle() || player.isFlying() || !playing(player)
                || waitLeft(player, worn) > 0) {
            return;
        }
        boolean air = !player.getLocation().subtract(0, 0.6, 0).getBlock().getType().isSolid()
                && !player.getLocation().subtract(0, 0.1, 0).getBlock().getType().isSolid();
        if (set.trigger() == Trigger.AIR && air
                || set.trigger() == Trigger.FALLING && player.getFallDistance() > 0) {
            cast(player, worn);
        }
    }

    /** Right-clicking air with an empty hand is never reported, so an item must be held. */
    @EventHandler
    public void onClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (attempt(event.getPlayer())) {
            event.setUseItemInHand(Event.Result.DENY);
        }
    }

    /** Right-clicking straight at a mob is reported as this instead. */
    @EventHandler
    public void onClickMob(PlayerInteractEntityEvent event) {
        if (event.getHand() == EquipmentSlot.HAND && event.getRightClicked() instanceof Mob) {
            attempt(event.getPlayer());
        }
    }

    /** Uses a click ability, or says why it cannot be used. True if the click was taken by an ability. */
    private boolean attempt(Player player) {
        if (!player.isSneaking() || !playing(player) || player.getInventory().getItemInMainHand().isEmpty()) {
            return false;
        }
        String worn = Abilities.worn(player);
        Kit set = SETS.get(worn);
        if (set == null) {
            if (partDamageSet(player)) {
                tell(player, "Wear all four pieces of the same set to use its ability.");
            }
            return false;
        }
        if (set.trigger() == Trigger.PASSIVE) {
            return false;
        }
        if (set.trigger() != Trigger.CLICK && set.trigger() != Trigger.CHANNEL) {
            tell(player, set.name() + " is not a right-click ability. " + set.text());
            return false;
        }
        if (set.trigger() == Trigger.CHANNEL) {
            lastClick.put(player.getUniqueId(), now());
            if (channelling.contains(player.getUniqueId())) {
                return true;
            }
        }
        int left = waitLeft(player, worn);
        if (left > 0) {
            // One click can be reported twice, so say nothing straight after it has worked.
            if (left < set.cooldownSeconds() * 20 - 10) {
                tell(player, set.name() + " is ready in " + ((left + 19) / 20) + "s.");
            }
        } else {
            cast(player, worn);
        }
        return true;
    }

    private static boolean partDamageSet(Player player) {
        for (ItemStack piece : player.getInventory().getArmorContents()) {
            if (piece == null || !piece.hasItemMeta()) {
                continue;
            }
            String id = piece.getItemMeta().getPersistentDataContainer()
                    .get(Catalogue.ID_KEY, PersistentDataType.STRING);
            if (id != null && id.startsWith("damage_")) {
                return true;
            }
        }
        return false;
    }

    /** A chat line, at most once every two seconds. */
    private void tell(Player player, String message) {
        if (now() - lastTold.getOrDefault(player.getUniqueId(), -100) >= 40) {
            lastTold.put(player.getUniqueId(), now());
            player.sendMessage(Component.text(message, NamedTextColor.YELLOW));
        }
    }

    private void cast(Player player, String id) {
        Kit set = SETS.get(id);
        startWait(player, id, set.cooldownSeconds());
        player.sendActionBar(Component.text(set.name() + "!", NamedTextColor.GOLD));
        switch (id.substring("damage_".length())) {
            case "cave_spider" -> poisonCloud(player);
            case "skeleton_marauder" -> greatArrow(player);
            case "fang" -> bloodSwipe(player, 140, 0);
            case "ember_bat" -> emberBlast(player);
            case "venom_matriarch" -> venomArrow(player);
            case "ghoul_reaver" -> skeletons(player, random(2, 4), 5);
            case "ogre_slayer" -> slams(player, new double[][] {{0.55, 6, 260}});
            case "blood_fang" -> bloodSwipe(player, 280, 2);
            case "cinder_brute" -> flameWave(player);
            case "minotaur" -> charge(player);
            case "basilisk" -> lunge(player);
            case "flame_warden" -> infernoRing(player);
            case "soul_reaper" -> skeletons(player, random(4, 5), 7);
            case "broodmother" -> spiders(player);
            case "magma_tyrant" -> fireHand(player);
            case "lich_king" -> frozenRealm(player);
            case "hydra" -> waterColumn(player);
            case "behemoth" -> slams(player, new double[][] {{0.9, 8, 580}, {0.55, 4, 280}});
            case "dread_knight" -> twinReapers(player);
            case "ancient_wyrm" -> wyrmBreath(player);
            case "void_devourer" -> voidSpikes(player);
            case "infernal_overlord" -> storm(player, id, 135, 10, false);
            case "abyss_executioner" -> execution(player);
            case "titanbane" -> slams(player, new double[][] {{0.9, 8, 600}, {0.55, 4, 400}, {0.9, 8, 600}});
            case "ragnarok" -> storm(player, id, 160, 20, true);
            default -> {
            }
        }
    }

    private static int random(int from, int to) {
        return ThreadLocalRandom.current().nextInt(from, to + 1);
    }

    // Shared shapes.

    static Vector flat(Vector vector) {
        Vector level = vector.clone().setY(0);
        return level.lengthSquared() < 0.0001 ? new Vector(0, 0, 1) : level.normalize();
    }

    static Vector turn(Vector forward, double degrees) {
        return forward.clone().rotateAroundY(Math.toRadians(degrees));
    }

    static void dust(Location at, Color colour, int count, double spread) {
        at.getWorld().spawnParticle(Particle.DUST, at, count, spread, spread, spread, 0,
                new Particle.DustOptions(colour, 1.4f));
    }

    /**
     * A hand sweeping round from one angle to another, measured from the way the player faces.
     * Each mob it passes over is handed to hit once.
     */
    private void sweep(Player player, double radius, double from, double to, Consumer<Location> trail,
                       Set<UUID> done, Consumer<Mob> hit) {
        Vector forward = flat(player.getLocation().getDirection());
        int steps = 10;
        repeat(steps, tick -> {
            if (!playing(player)) {
                return false;
            }
            Location centre = player.getLocation().add(0, 1, 0);
            double start = from + (to - from) * tick / steps;
            double end = from + (to - from) * (tick + 1) / steps;
            for (double angle = 0; angle <= 1; angle += 0.25) {
                Vector arm = turn(forward, start + (end - start) * angle);
                for (double r = 1; r <= radius; r += 0.6) {
                    trail.accept(centre.clone().add(arm.clone().multiply(r)));
                }
            }
            for (Mob mob : mobs(player.getLocation(), radius)) {
                Vector toMob = mob.getLocation().toVector().subtract(player.getLocation().toVector());
                double bearing = Math.toDegrees(Math.atan2(forward.getZ(), forward.getX())
                        - Math.atan2(toMob.getZ(), toMob.getX()));
                // How far round from the start of this step the mob is, in the direction of travel.
                double along = ((bearing - start) * Math.signum(to - from) % 360 + 360) % 360;
                if ((along <= Math.abs(end - start) + 8 || flatDistance(mob, player.getLocation()) < 1)
                        && done.add(mob.getUniqueId())) {
                    hit.accept(mob);
                }
            }
            return true;
        });
    }

    private static double flatDistance(Mob mob, Location from) {
        return Math.hypot(mob.getLocation().getX() - from.getX(), mob.getLocation().getZ() - from.getZ());
    }

    /** A front spreading outwards from where the player stands, within halfAngle of the way they face. */
    private void wave(Player player, double radius, double halfAngle, Particle particle, Consumer<Mob> hit) {
        Location centre = player.getLocation();
        Vector forward = flat(centre.getDirection());
        Set<UUID> done = new HashSet<>();
        int steps = (int) radius;
        repeat(steps, tick -> {
            double r = tick + 1;
            for (double angle = -halfAngle; angle <= halfAngle; angle += Math.max(4, 40 / r)) {
                centre.getWorld().spawnParticle(particle,
                        centre.clone().add(turn(forward, angle).multiply(r)).add(0, 0.4, 0), 2, 0.1, 0.2, 0.1, 0.01);
            }
            for (Mob mob : mobs(centre, r)) {
                Vector toMob = mob.getLocation().toVector().subtract(centre.toVector()).setY(0);
                boolean inside = halfAngle >= 180 || toMob.lengthSquared() < 1
                        || Math.toDegrees(forward.angle(toMob)) <= halfAngle + 5;
                if (inside && done.add(mob.getUniqueId())) {
                    hit.accept(mob);
                }
            }
            return true;
        });
    }

    /** A shot made of particles. It seeks its mob if given one, and ends at a wall, a mob or its range. */
    void shot(Player player, Location from, Vector direction, Mob seek, double range,
                      Consumer<Location> trail, java.util.function.BiConsumer<Location, Mob> end) {
        Location at = from.clone();
        Vector heading = direction.clone().normalize();
        repeat((int) Math.ceil(range / 1.2) + 1, tick -> {
            if (seek != null && seek.isValid() && !seek.isDead() && seek.getWorld() == at.getWorld()) {
                Vector to = seek.getBoundingBox().getCenter().subtract(at.toVector());
                if (to.lengthSquared() > 0.01) {
                    heading.copy(to.normalize());
                }
            }
            for (int i = 0; i < 4; i++) {
                at.add(heading.clone().multiply(0.3));
                trail.accept(at);
                Mob touched = null;
                for (Mob mob : mobs(at, 3)) {
                    if (mob.getBoundingBox().clone().expand(0.35).contains(at.toVector())) {
                        touched = mob;
                        break;
                    }
                }
                if (touched != null || !at.getBlock().isPassable()) {
                    end.accept(at, touched);
                    return false;
                }
            }
            if (tick >= (int) Math.ceil(range / 1.2)) {
                end.accept(at, null);
                return false;
            }
            return true;
        });
    }

    // The abilities.

    private void poisonCloud(Player player) {
        Location centre = player.getLocation();
        centre.getWorld().playSound(centre, Sound.ENTITY_SPLASH_POTION_BREAK, 1f, 0.6f);
        repeat(161, tick -> {
            if (tick % 4 == 0) {
                dust(centre.clone().add(0, 0.8, 0), Color.fromRGB(0x4FA32B), 60, 2.0);
            }
            if (tick > 0 && tick % 20 == 0) {
                mobs(centre, 4).forEach(mob -> hurt(player, mob, 13));
            }
            return true;
        });
    }

    private void greatArrow(Player player) {
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1f, 0.5f);
        shot(player, player.getEyeLocation(), player.getEyeLocation().getDirection(), null, 40, at -> {
            dust(at, Color.fromRGB(0xE8E2CC), 3, 0.08);
            at.getWorld().spawnParticle(Particle.CRIT, at, 2, 0.1, 0.1, 0.1, 0.02);
        }, (at, mob) -> {
            if (mob != null) {
                hurt(player, mob, 130);
            }
        });
    }

    private void bloodSwipe(Player player, double damage, double healing) {
        player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 200, 1));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.6f);
        sweep(player, 4, 0, 360, at -> dust(at, Color.fromRGB(0x7A0A14), 1, 0.05), new HashSet<>(), mob -> {
            hurt(player, mob, damage);
            if (healing > 0) {
                heal(player, healing);
            }
        });
    }

    private void emberBlast(Player player) {
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 0.8f);
        shot(player, player.getEyeLocation(), player.getEyeLocation().getDirection(), null, 40,
                at -> at.getWorld().spawnParticle(Particle.FLAME, at, 6, 0.15, 0.15, 0.15, 0.01),
                (at, mob) -> {
                    at.getWorld().spawnParticle(Particle.EXPLOSION, at, 5, 1, 1, 1);
                    at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1f);
                    mobs(at, 3).forEach(hit -> hurt(player, hit, 150));
                });
    }

    private void venomArrow(Player player) {
        Mob seek = closest(player.getLocation(), 30);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1f, 1.4f);
        shot(player, player.getEyeLocation(), player.getEyeLocation().getDirection(), seek, 40,
                at -> dust(at, Color.fromRGB(0x5FD13A), 3, 0.08), (at, mob) -> {
                    if (mob != null) {
                        hurt(player, mob, 170);
                        dot(player, mob, "venom", 5, 10, Particle.ITEM_SLIME);
                    }
                });
    }

    private void flameWave(Player player) {
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1f, 0.7f);
        wave(player, 10, 45, Particle.FLAME, mob -> {
            hurt(player, mob, 220);
            burn(player, mob, 8, 10);
        });
    }

    /** Teleports one step if there is room, keeping the player's view. */
    private static boolean step(Player player, Vector move) {
        Location to = player.getLocation().add(move);
        if (!to.getBlock().isPassable() || !to.clone().add(0, 1, 0).getBlock().isPassable()) {
            // Try stepping up one block, as walking would.
            to.add(0, 1, 0);
            if (!to.getBlock().isPassable() || !to.clone().add(0, 1, 0).getBlock().isPassable()) {
                return false;
            }
        }
        return player.teleport(to);
    }

    private void charge(Player player) {
        Vector forward = flat(player.getLocation().getDirection());
        Set<UUID> done = new HashSet<>();
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1f, 1f);
        repeat(10, tick -> {
            if (!playing(player) || !step(player, forward)) {
                return false;
            }
            player.setFallDistance(0);
            Location here = player.getLocation();
            here.getWorld().spawnParticle(Particle.EXPLOSION, here.clone().add(0, 0.5, 0), 2, 0.8, 0.2, 0.8);
            for (Mob mob : mobs(here, 2)) {
                if (done.add(mob.getUniqueId())) {
                    hurt(player, mob, flatDistance(mob, here) - mob.getWidth() / 2 <= 0.7 ? 420 : 360);
                }
            }
            return true;
        });
    }

    private void lunge(Player player) {
        Location start = player.getLocation();
        Vector forward = flat(start.getDirection());
        Set<UUID> done = new HashSet<>();
        List<Location> path = new ArrayList<>();
        player.getWorld().playSound(start, Sound.ENTITY_SPIDER_AMBIENT, 1f, 1.6f);
        Consumer<Location> strike = here -> mobs(here, 1.5).forEach(mob -> {
            if (done.add(mob.getUniqueId())) {
                hurt(player, mob, 240);
                dot(player, mob, "serpent", 20, 10, Particle.ITEM_SLIME);
            }
        });
        repeat(8, tick -> {
            if (!playing(player)) {
                return false;
            }
            if (tick < 5) {
                step(player, forward);
                path.add(player.getLocation());
                strike.accept(player.getLocation());
            } else if (tick == 7) {
                Location back = start.clone();
                back.setYaw(player.getLocation().getYaw());
                back.setPitch(player.getLocation().getPitch());
                player.teleport(back);
                player.setFallDistance(0);
            }
            return true;
        });
        repeat(60, tick -> {
            if (tick % 5 == 0) {
                path.forEach(at -> dust(at.clone().add(0, 0.6, 0), Color.fromRGB(0x2F8F3A), 6, 0.3));
            }
            return true;
        });
    }

    private void infernoRing(Player player) {
        Location centre = player.getLocation();
        centre.getWorld().playSound(centre, Sound.ITEM_FIRECHARGE_USE, 1f, 0.5f);
        Set<Mob> struck = new HashSet<>();
        wave(player, 8, 180, Particle.FLAME, mob -> {
            struck.add(mob);
            hurt(player, mob, 360);
            burn(player, mob, 20, 5);
        });
        // Once the ring has reached its edge, everything it caught is put there.
        later(9, () -> struck.forEach(mob -> {
            if (!mob.isValid() || mob.isDead() || mob.getWorld() != centre.getWorld()) {
                return;
            }
            Vector away = flat(mob.getLocation().toVector().subtract(centre.toVector()));
            Location edge = centre.clone().add(away.clone().multiply(8)).add(0, 0.2, 0);
            if (edge.getBlock().isPassable() && edge.clone().add(0, 1, 0).getBlock().isPassable()) {
                edge.setYaw(mob.getLocation().getYaw());
                MossGolem.letGo(mob);
                mob.teleport(edge);
            } else {
                mob.setVelocity(away.multiply(1.2).setY(0.3));
            }
        }));
    }

    private void fireHand(Player player) {
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1f, 0.8f);
        sweep(player, 3, -90, 90, at -> at.getWorld().spawnParticle(Particle.FLAME, at, 1, 0.05, 0.1, 0.05, 0.01),
                new HashSet<>(), mob -> {
                    hurt(player, mob, 600);
                    burn(player, mob, 15, 10);
                });
    }

    private void frozenRealm(Player player) {
        Location centre = player.getLocation();
        centre.getWorld().playSound(centre, Sound.BLOCK_GLASS_BREAK, 1f, 0.5f);
        List<Mob> caught = mobs(centre, 20);
        for (Mob mob : caught) {
            if (mob.hasAI()) {
                mob.setAI(false);
                mob.getPersistentDataContainer().set(FROZEN, PersistentDataType.BYTE, (byte) 1);
                frozen.put(mob, now() + 100);
            }
        }
        repeat(100, tick -> {
            if (tick % 10 == 0) {
                caught.forEach(mob -> mob.getWorld().spawnParticle(Particle.SNOWFLAKE,
                        mob.getLocation().add(0, 1, 0), 20, 0.4, 0.8, 0.4, 0));
            }
            return true;
        });
        later(100, () -> caught.forEach(mob -> dot(player, mob, "frost", 39, 20, Particle.SNOWFLAKE)));
    }

    private void unfreeze(Mob mob) {
        if (mob.getPersistentDataContainer().has(FROZEN)) {
            mob.setAI(true);
            mob.getPersistentDataContainer().remove(FROZEN);
        }
    }

    private void thaw() {
        for (Mob mob : List.copyOf(frozen.keySet())) {
            if (!mob.isValid() || now() >= frozen.get(mob)) {
                unfreeze(mob);
                frozen.remove(mob);
            }
        }
    }

    private void waterColumn(Player player) {
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, 1f, 0.7f);
        Location at = player.getEyeLocation().subtract(0, 0.3, 0);
        Vector step = player.getEyeLocation().getDirection().multiply(0.5);
        Set<UUID> done = new HashSet<>();
        // Twenty blocks, passing through mobs but not walls.
        for (int i = 0; i < 40; i++) {
            at.add(step);
            if (!at.getBlock().isPassable()) {
                break;
            }
            at.getWorld().spawnParticle(Particle.SPLASH, at, 20, 0.4, 0.4, 0.4, 0);
            dust(at, Color.fromRGB(0x2F7BFF), 4, 0.3);
            for (Mob mob : mobs(at, 3)) {
                if (mob.getBoundingBox().clone().expand(0.9).contains(at.toVector()) && done.add(mob.getUniqueId())) {
                    hurt(player, mob, 820);
                }
            }
        }
    }

    private void twinReapers(Player player) {
        Vector forward = flat(player.getLocation().getDirection());
        Set<UUID> done = new HashSet<>();
        Consumer<Mob> hit = mob -> {
            hurt(player, mob, 750);
            dot(player, mob, "wither", 30, 5, Particle.SMOKE);
            Location front = player.getLocation().add(forward.clone().multiply(2));
            front.setYaw(mob.getLocation().getYaw());
            if (mob.isValid() && !mob.isDead() && front.getBlock().isPassable()) {
                MossGolem.letGo(mob);
                mob.teleport(front);
            }
        };
        Consumer<Location> trail = at -> dust(at, Color.fromRGB(0x141217), 1, 0.05);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.4f);
        sweep(player, 4, -180, 0, trail, done, hit);
        sweep(player, 4, 180, 0, trail, done, hit);
    }

    private void execution(Player player) {
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WITHER_SHOOT, 1f, 0.5f);
        sweep(player, 10, 0, 360, at -> dust(at, ThreadLocalRandom.current().nextBoolean()
                ? Color.fromRGB(0x777777) : Color.fromRGB(0x111111), 1, 0.05), new HashSet<>(), mob -> {
                    hurt(player, mob, 1000);
                    dot(player, mob, "wither", 50, 10, Particle.SMOKE);
                    heal(player, 4);
                });
    }

    private void slams(Player player, double[][] steps) {
        slam(player, steps, 0);
    }

    /** Each step is how hard to jump, the reach of the shockwave and its damage. */
    private void slam(Player player, double[][] steps, int index) {
        double[] step = steps[index];
        noFall.put(player.getUniqueId(), now() + 100);
        player.setVelocity(player.getVelocity().setY(step[0]));
        int rise = step[0] > 0.7 ? 9 : 6;
        repeat(80, tick -> {
            if (!playing(player)) {
                return false;
            }
            player.setFallDistance(0);
            if (tick < rise) {
                return true;
            }
            boolean landed = !player.getLocation().subtract(0, 0.2, 0).getBlock().isPassable();
            if (!landed && tick < 79) {
                player.setVelocity(player.getVelocity().setY(-1.4));
                return true;
            }
            shockwave(player, step[1], step[2]);
            if (index + 1 < steps.length) {
                // The next jump follows a second later.
                later(20, () -> {
                    if (playing(player)) {
                        slam(player, steps, index + 1);
                    }
                });
            }
            return false;
        });
    }

    private void shockwave(Player player, double radius, double damage) {
        Location centre = player.getLocation();
        centre.getWorld().playSound(centre, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.6f);
        for (double r = 1; r <= radius; r += 1) {
            for (double angle = 0; angle < 360; angle += Math.max(8, 60 / r)) {
                centre.getWorld().spawnParticle(Particle.CLOUD,
                        centre.clone().add(turn(new Vector(0, 0, 1), angle).multiply(r)).add(0, 0.2, 0),
                        1, 0.05, 0.05, 0.05, 0.02);
            }
        }
        centre.getWorld().spawnParticle(Particle.EXPLOSION, centre, 8, radius / 3, 0.3, radius / 3);
        mobs(centre, radius).forEach(mob -> hurt(player, mob, damage));
    }

    private void wyrmBreath(Player player) {
        UUID id = player.getUniqueId();
        channelling.add(id);
        Set<UUID> due = new HashSet<>();
        repeat(200, tick -> {
            // Held right-click repeats every few ticks; a gap means it was let go.
            if (!wearing(player, "damage_ancient_wyrm") || !player.isSneaking()
                    || now() - lastClick.getOrDefault(id, 0) > 8) {
                channelling.remove(id);
                return false;
            }
            Location eye = player.getEyeLocation().subtract(0, 0.3, 0);
            Vector look = eye.getDirection();
            for (int i = 0; i < 12; i++) {
                Vector spread = look.clone().add(new Vector(ThreadLocalRandom.current().nextDouble(-0.3, 0.3),
                        ThreadLocalRandom.current().nextDouble(-0.2, 0.2),
                        ThreadLocalRandom.current().nextDouble(-0.3, 0.3))).normalize();
                eye.getWorld().spawnParticle(Particle.FLAME, eye.clone().add(spread.clone().multiply(1.0)),
                        0, spread.getX(), spread.getY(), spread.getZ(), 0.45);
            }
            if (tick % 20 == 0) {
                due.clear();
            }
            for (Mob mob : mobs(player.getLocation(), 6)) {
                Vector to = mob.getBoundingBox().getCenter().subtract(eye.toVector());
                if ((to.lengthSquared() < 2 || Math.toDegrees(look.angle(to)) <= 30) && due.add(mob.getUniqueId())) {
                    hurt(player, mob, 115);
                    burn(player, mob, 30, 5);
                }
            }
            if (tick >= 199) {
                channelling.remove(id);
            }
            return true;
        });
    }

    private void voidSpikes(Player player) {
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_STARE, 0.6f, 1.6f);
        Color black = Color.fromRGB(0x0B0710);
        List<Vector> offsets = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            offsets.add(turn(new Vector(0, 0, 1), 36 * i).multiply(1.8).setY(1.2));
        }
        // The spikes form, hang for a moment, then fly one after another.
        repeat(20 + 10 * 3, tick -> {
            if (!playing(player)) {
                return false;
            }
            int fired = tick < 20 ? 0 : (tick - 20) / 3 + 1;
            if (tick % 2 == 0) {
                for (int i = fired; i < offsets.size(); i++) {
                    Location base = player.getLocation().add(offsets.get(i));
                    for (double h = 0; h < 0.8; h += 0.2) {
                        dust(base.clone().add(0, h, 0), black, 2, 0.04);
                    }
                }
            }
            if (tick >= 20 && (tick - 20) % 3 == 0 && fired <= offsets.size()) {
                Location from = player.getLocation().add(offsets.get(fired - 1));
                Mob seek = closest(player.getLocation(), 30);
                if (seek != null) {
                    shot(player, from, seek.getBoundingBox().getCenter().subtract(from.toVector()), seek, 40,
                            at -> dust(at, black, 3, 0.06), (at, mob) -> {
                                if (mob != null) {
                                    hurt(player, mob, 135);
                                }
                            });
                }
            }
            return true;
        });
    }

    /** Hellstorm and Cataclysm: flames all round for as long as the player keeps sneaking. */
    private void storm(Player player, String id, double damage, double burning, boolean lightning) {
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 0.4f);
        repeat(200, tick -> {
            if (!wearing(player, id) || !player.isSneaking()) {
                return false;
            }
            Location centre = player.getLocation();
            if (tick % 2 == 0) {
                double r = 1 + tick % 18 / 2.0;
                for (double angle = 0; angle < 360; angle += Math.max(10, 80 / r)) {
                    Vector out = turn(new Vector(0, 0, 1), angle);
                    centre.getWorld().spawnParticle(Particle.FLAME,
                            centre.clone().add(out.clone().multiply(r)).add(0, 0.6, 0), 2, 0.2, 0.3, 0.2, 0.02);
                }
            }
            if (tick % 20 == 0) {
                for (Mob mob : mobs(centre, 10)) {
                    hurt(player, mob, damage);
                    if (lightning) {
                        // A bolt on each mob caught, and nowhere else. Only the effect, so no fires start.
                        mob.getWorld().strikeLightningEffect(mob.getLocation());
                        hurt(player, mob, 80);
                    }
                    burn(player, mob, burning, 10);
                }
            }
            return true;
        });
    }

    // Summoned helpers.

    private void skeletons(Player player, int count, double damage) {
        for (int i = 0; i < count; i++) {
            Location at = beside(player, i, count);
            at.getWorld().spawn(at, WitherSkeleton.class, false, mob -> {
                EntityEquipment equipment = mob.getEquipment();
                equipment.clear();
                equipment.setItemInMainHand(new ItemStack(Material.STONE_SWORD));
                adopt(mob, player, new Minion(player.getUniqueId(), damage, 0, now() + 300), 20);
            });
        }
    }

    private void spiders(Player player) {
        for (int i = 0; i < 6; i++) {
            Location at = beside(player, i, 6);
            // Vanilla spiders have 16 health.
            at.getWorld().spawn(at, Spider.class, false, mob ->
                    adopt(mob, player, new Minion(player.getUniqueId(), 8, 5, now() + 200), 16));
        }
    }

    static Location beside(Player player, int index, int count) {
        Location at = player.getLocation().add(turn(new Vector(0, 0, 1), 360.0 * index / count).multiply(1.8));
        return at.getBlock().isPassable() && at.clone().add(0, 1, 0).getBlock().isPassable()
                ? at : player.getLocation();
    }

    void adopt(Mob mob, Player owner, Minion minion, double health) {
        mob.getPersistentDataContainer().set(MINION, PersistentDataType.STRING, owner.getUniqueId().toString());
        mob.setPersistent(false);
        mob.setRemoveWhenFarAway(false);
        mob.setCanPickupItems(false);
        var max = mob.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        if (max != null) {
            max.setBaseValue(health);
            mob.setHealth(health);
        }
        mob.customName(Component.text(owner.getName() + "'s guard", NamedTextColor.GRAY));
        mob.getWorld().spawnParticle(Particle.SOUL, mob.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.02);
        minions.put(mob, minion);
    }

    private void tickMinions() {
        for (Mob mob : List.copyOf(minions.keySet())) {
            Minion minion = minions.get(mob);
            Player owner = Bukkit.getPlayer(minion.owner);
            if (!mob.isValid() || mob.isDead() || owner == null || owner.isDead() || now() >= minion.expires
                    || owner.getWorld() != mob.getWorld()) {
                if (mob.isValid() && !mob.isDead()) {
                    mob.getWorld().spawnParticle(Particle.SMOKE, mob.getLocation().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0.02);
                    mob.remove();
                }
                minions.remove(mob);
                continue;
            }
            LivingEntity target = mob.getTarget();
            if (target == null || !isTarget(target)) {
                Mob next = closest(mob.getLocation(), 16);
                mob.setTarget(next);
                if (next == null && mob.getLocation().distanceSquared(owner.getLocation()) > 25) {
                    mob.getPathfinder().moveTo(owner.getLocation(), 1.2);
                }
            }
        }
    }

    /** Helpers only go after mobs, never a player or each other. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onTarget(EntityTargetEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(MINION) && event.getTarget() != null
                && !isTarget(event.getTarget())) {
            event.setCancelled(true);
        }
    }

    /** A helper's hit counts as its owner's, so kills give them the coins and XP. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onMinionFight(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Entity shooter
                ? shooter : event.getDamager();
        // Nobody can hurt a helper by hand, which would be an easy source of XP.
        if (event.getEntity().getPersistentDataContainer().has(MINION) && damager instanceof Player) {
            event.setCancelled(true);
            return;
        }
        Minion minion = damager instanceof Mob mob ? minions.get(mob) : null;
        if (minion == null) {
            return;
        }
        event.setCancelled(true);
        Player owner = Bukkit.getPlayer(minion.owner);
        if (owner != null && isTarget(event.getEntity())) {
            Mob target = (Mob) event.getEntity();
            later(1, () -> {
                hurt(owner, target, minion.damage);
                if (minion.freeze > 0) {
                    freeze(target, minion.freeze);
                }
                if (minion.poison > 0) {
                    dot(owner, target, "brood", minion.poison, 4, Particle.ITEM_SLIME);
                }
            });
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMinionDeath(EntityDeathEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(MINION)) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    /** Anything left behind by a restart or crash is put right when it loads. */
    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Mob mob) {
                if (mob.getPersistentDataContainer().has(MINION) && !minions.containsKey(mob)) {
                    mob.remove();
                } else if (!frozen.containsKey(mob)) {
                    unfreeze(mob);
                }
            }
        }
    }

    /** Holds a mob still for a while. */
    void freeze(Mob mob, int ticks) {
        if (mob.isValid() && !mob.isDead() && mob.hasAI()) {
            mob.setAI(false);
            mob.getPersistentDataContainer().set(FROZEN, PersistentDataType.BYTE, (byte) 1);
            frozen.put(mob, now() + ticks);
        } else if (frozen.containsKey(mob)) {
            frozen.put(mob, Math.max(frozen.get(mob), now() + ticks));
        }
    }

    /** No fall damage for this many ticks. */
    void noFall(Player player, int ticks) {
        noFall.put(player.getUniqueId(), Math.max(noFall.getOrDefault(player.getUniqueId(), 0), now() + ticks));
    }

    void shutdown() {
        minions.keySet().forEach(Entity::remove);
        minions.clear();
        frozen.keySet().forEach(this::unfreeze);
        frozen.clear();
    }

    // Passive abilities.

    private static boolean undead(Entity entity) {
        String type = entity.getType().name();
        return type.contains("ZOMBI") || type.contains("SKELETON")
                || Set.of("HUSK", "DROWNED", "STRAY", "BOGGED", "PARCHED", "WITHER", "PHANTOM", "ZOGLIN")
                .contains(type);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (dealing || !(event.getDamager() instanceof Player player) || !(event.getEntity() instanceof Mob mob)
                || !isTarget(mob)) {
            return;
        }
        switch (Abilities.worn(player)) {
            case "damage_bone_picker" -> {
                if (undead(mob)) {
                    event.setDamage(event.getDamage() * 1.05);
                }
            }
            case "damage_rustblade" -> {
                if (chance(2)) {
                    dot(player, mob, "rust", 1, 10, Particle.ITEM_SLIME);
                }
            }
            case "damage_behemoth", "damage_titanbane" -> {
                event.setDamage(event.getDamage() * 1.15);
                // The heavy hit.
                mob.getWorld().spawnParticle(Particle.CRIT, mob.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.1);
                Vector push = flat(mob.getLocation().toVector().subtract(player.getLocation().toVector()));
                later(1, () -> mob.setVelocity(mob.getVelocity().add(push.multiply(0.6).setY(0.15))));
            }
            default -> {
            }
        }
    }

    /** After the spawner has filled in the drops. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || !(event.getEntity() instanceof Mob mob)
                || mob.getPersistentDataContainer().has(MINION)) {
            return;
        }
        String worn = Abilities.worn(killer);
        if (worn.equals("damage_goblin_raider") && chance(5)) {
            economy.add(killer.getUniqueId(), 100);
            killer.sendActionBar(Component.text("Goblin Raider: +100 coins", NamedTextColor.GOLD));
        } else if (worn.equals("damage_grub_hunter") && mob.getPersistentDataContainer().has(SPAWNER_MOB)
                && chance(1)) {
            List<ItemStack> extra = event.getDrops().stream().map(ItemStack::clone).toList();
            event.getDrops().addAll(extra);
        }
    }

    /** Hydra's extra life, and no fall damage from a slam. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                && now() < noFall.getOrDefault(player.getUniqueId(), 0)) {
            event.setCancelled(true);
            return;
        }
        if (event.getFinalDamage() >= player.getHealth() && event.getCause() != EntityDamageEvent.DamageCause.KILL
                && event.getCause() != EntityDamageEvent.DamageCause.VOID
                && Abilities.worn(player).equals("damage_hydra") && waitLeft(player, "rebirth") <= 0) {
            startWait(player, "rebirth", 600);
            event.setCancelled(true);
            var max = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            player.setHealth(max == null ? 10 : max.getValue() / 2);
            player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 60, 2));
            player.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, player.getLocation().add(0, 1, 0), 60);
            player.playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, 1f, 1f);
            player.sendMessage(Component.text("Hydra's Rebirth saved you! It returns in 10 minutes.",
                    NamedTextColor.AQUA));
        }
    }

    /** Long waits are kept when a player leaves, so that rejoining does not reset them. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        sneakingSince.remove(id);
        used.remove(id);
        lastClick.remove(id);
        channelling.remove(id);
        counting.remove(id);
        for (Mob mob : List.copyOf(minions.keySet())) {
            if (minions.get(mob).owner.equals(id)) {
                mob.remove();
                minions.remove(mob);
            }
        }
    }
}
