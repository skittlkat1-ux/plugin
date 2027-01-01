package dev.summoners;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.util.TriState;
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
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vex;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** The speed armour sets: their speed boost and what each full set can do. */
final class SpeedSets implements Listener, Runnable {
    private enum Trigger {
        NONE,
        /** Sneak and right-click with something in hand. */
        CLICK,
        /** Sneak and hold on. */
        HOLD,
        /** Sneak while off the ground. */
        AIR,
        /** Any press of sneak. */
        PRESS,
        /** Sneak and left-click. */
        LEFT,
        /** Jump again in mid-air. */
        JUMP
    }

    private record Kit(Trigger trigger, int cooldownTicks, int holdTicks, String name, String text) {
    }

    private static final Map<String, Kit> SETS = new HashMap<>();
    /** Speed boost of each set, in percent of normal walking speed. */
    private static final Map<String, Integer> SPEEDS = new HashMap<>();

    private static void set(String id, Trigger trigger, int seconds, int holdTicks, String name, String text) {
        SETS.put("speed_" + id, new Kit(trigger, seconds * 20, holdTicks, name, text));
    }

    static {
        set("scurrier", Trigger.NONE, 0, 0, "", "None");
        set("moth_wing", Trigger.HOLD, 60, 30, "Moth Leap",
                "Sneak for 1.5s: leap 10 blocks up and glide down slowly");
        set("lurker", Trigger.CLICK, 90, 0, "Lurk",
                "Sneak + right-click: unseen by mobs for 10s, +10% speed and bow damage");
        set("cave_cricket", Trigger.AIR, 20, 0, "Cricket Hop", "Sneak in the air: boost up and forward");
        set("bat_wing", Trigger.AIR, 35, 0, "Bat Flap",
                "Sneak in the air: boost and fall slowly. Sneak again 2s later for a second boost");
        set("skitter", Trigger.CLICK, 60, 0, "Skitter",
                "Sneak + right-click: 40% smaller, +15% speed and +10% attack speed for 10s");
        set("gloom_runner", Trigger.LEFT, 60, 0, "Froglight Shot",
                "Sneak + left-click: froglight particles for 160 damage");
        set("tunnel_stalker", Trigger.HOLD, 90, 30, "Stalker's Shield",
                "Sneak for 1.5s: a 3s shield and 5 homing particles for 36 damage each");
        set("quickfang", Trigger.CLICK, 60, 0, "Quickfang",
                "Sneak + right-click: +15% attack speed for 10s and two double shots");
        set("shadow_crawler", Trigger.CLICK, 60, 0, "Shadow Barrage",
                "Sneak + right-click: 10 shadow arrows for 34 damage each");
        set("echo_hunter", Trigger.PRESS, 90, 0, "Echo Arrows",
                "Press sneak: for 15s your arrows echo where they land for 30 damage");
        set("viper", Trigger.CLICK, 90, 0, "Viper Snap",
                "Sneak + right-click: snap 10 blocks ahead for 380 damage");
        set("frost_wisp", Trigger.HOLD, 90, 40, "Frost Vexes",
                "Sneak for 2s: 3 vexes for 10s that hit for 14 and freeze for 5s");
        set("nightglider", Trigger.HOLD, 60, 30, "Night Glide",
                "Sneak for 1.5s: leap and make a long glide, +15% damage while gliding");
        set("phantom", Trigger.CLICK, 90, 0, "Phantom Step",
                "Sneak + right-click: unseen for 10s, +20% speed and bow damage, and a sweep that knocks back");
        set("storm_harpy", Trigger.HOLD, 90, 40, "Harpy Dive",
                "Sneak for 2s: leap, dive at a mob with lightning for 600 damage, leap away");
        set("widow_silk", Trigger.CLICK, 90, 0, "Widow Silk",
                "Sneak + right-click: speed and wall climbing for 5s while firing 5 balls for 128 each");
        set("spectre_step", Trigger.JUMP, 90, 0, "Spectre Step",
                "Jump up to 4 times in mid-air. Sneaking as you do hides you from mobs and heals 10%");
        set("shade_assassin", Trigger.HOLD, 90, 30, "Shade Strike",
                "Sneak for 1.5s: strike behind the closest mob for 680 damage and return");
        set("thunder_drake", Trigger.HOLD, 90, 30, "Drake Crash",
                "Sneak for 1.5s: leap and smash onto the closest mob, lightning for 1000 in 5 blocks");
        set("wraith_lord", Trigger.HOLD, 90, 30, "Wraith Strike",
                "Sneak for 1.5s: strike behind the closest mob for 1040 damage, freeze it and return");
        set("mirage_serpent", Trigger.CLICK, 90, 0, "Mirage",
                "Sneak + right-click: a decoy that explodes after 4s for 1080 damage");
        set("tempest", Trigger.HOLD, 90, 30, "Tornado",
                "Sneak for 1.5s: a tornado lifts mobs within 10 blocks for 5s, 224 damage a second");
        set("eclipse_stalker", Trigger.HOLD, 90, 30, "Eclipse Beam",
                "Sneak for 1.5s: dash back and fire a laser for 5s, 232 damage a second");
        set("void_dancer", Trigger.HOLD, 90, 30, "Void Crack",
                "Sneak for 1.5s: smash down and send 5 void shots for 360 damage each");
        set("astral_wyvern", Trigger.CLICK, 90, 0, "Astral Fire",
                "Sneak + right-click: purple fire for 5s, 380 damage a second");
        set("riftwalker", Trigger.HOLD, 90, 30, "Rift Shard",
                "Sneak for 1.5s: leap, crack the sky and loose a shard for 2000 damage");
        set("umbral_monarch", Trigger.HOLD, 90, 30, "Umbral Shards",
                "Sneak for 1.5s: 20 shards for 104 damage each");
        set("phoenix", Trigger.HOLD, 90, 30, "Phoenix Dive",
                "Sneak for 1.5s: fire wings, dive at a mob and burst for 3600 damage");
    }

    static void speed(String id, int percent) {
        SPEEDS.put(id, percent);
    }

    static String describe(String id) {
        Kit kit = SETS.get(id);
        return kit == null ? "None" : kit.text();
    }

    /** A short-lived boost from an ability. */
    private static final class Buff {
        int expires;
        /** Extra walking speed in percent. */
        int speed;
        /** Extra arrow damage, as a fraction. */
        double bow;
        /** Extra attack speed, as a fraction. */
        double haste;
        boolean small;
    }

    private static final Map<UUID, Double> HASTE = new HashMap<>();

    /** How much faster than normal this player attacks with a bow. */
    static double haste(Player player) {
        return 1 + HASTE.getOrDefault(player.getUniqueId(), 0.0);
    }

    private static final NamespacedKey WALK = new NamespacedKey("summoners", "speed_set_walk");
    private static final NamespacedKey SCALE = new NamespacedKey("summoners", "speed_set_scale");
    private static final NamespacedKey ATTACK = new NamespacedKey("summoners", "speed_set_attack");
    /** Set once the plugin starts. */
    Bows bows;

    private static final NamespacedKey EXTRA = new NamespacedKey("summoners", "speed_set_arrow");

    private final SummonersPlugin plugin;
    private final DamageSets combat;
    private final Map<String, Integer> readyAt = new HashMap<>();
    private final Map<UUID, Buff> buffs = new HashMap<>();
    private final Map<UUID, Integer> sneakingSince = new HashMap<>();
    private final Set<UUID> used = new HashSet<>();
    private final Set<UUID> counting = new HashSet<>();
    /** Players no mob may pick as a target, until this tick. */
    private final Map<UUID, Integer> unseen = new HashMap<>();
    private final Map<UUID, Integer> shielded = new HashMap<>();
    private final Map<UUID, Integer> echo = new HashMap<>();
    private final Map<UUID, Integer> doubleShots = new HashMap<>();
    private final Map<UUID, Integer> gliding = new HashMap<>();
    private final Map<UUID, Integer> glideStart = new HashMap<>();
    private final Map<UUID, Integer> climbing = new HashMap<>();
    /** When the second bat boost becomes usable. It runs out ten seconds later. */
    private final Map<UUID, Integer> secondHop = new HashMap<>();
    private final Map<UUID, Integer> jumps = new HashMap<>();
    /** Players this class has allowed to fly, so that it only takes back what it gave. */
    private final Set<UUID> flight = new HashSet<>();
    private final Map<UUID, Mob> decoys = new HashMap<>();
    private final Map<UUID, List<Location>> lights = new HashMap<>();
    /** True while a second Quickfang arrow is being fired, so that it does not fire a third. */
    private boolean copying;

    SpeedSets(SummonersPlugin plugin, DamageSets combat) {
        this.plugin = plugin;
        this.combat = combat;
    }

    private static int now() {
        return Bukkit.getCurrentTick();
    }

    private boolean wearing(Player player, String id) {
        return DamageSets.playing(player) && Abilities.worn(player).equals(id);
    }

    private static boolean grounded(Player player) {
        return !player.getLocation().subtract(0, 0.1, 0).getBlock().isPassable()
                || !player.getLocation().subtract(0, 0.6, 0).getBlock().isPassable();
    }

    private int waitLeft(Player player, String set) {
        return readyAt.getOrDefault(set + " " + player.getUniqueId(), 0) - now();
    }

    private void startWait(Player player, String set) {
        readyAt.put(set + " " + player.getUniqueId(), now() + Enchants.armourCooldown(player, SETS.get(set).cooldownTicks()));
    }

    // The tick.

    @Override
    public void run() {
        int now = now();
        for (Player player : Bukkit.getOnlinePlayers()) {
            tickPlayer(player, now);
        }
        for (UUID id : List.copyOf(sneakingSince.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || !player.isSneaking()) {
                sneakingSince.remove(id);
                used.remove(id);
                continue;
            }
            String worn = Abilities.worn(player);
            Kit kit = SETS.get(worn);
            if (kit != null && kit.trigger() == Trigger.HOLD && !used.contains(id)
                    && now - sneakingSince.get(id) >= kit.holdTicks() && DamageSets.playing(player)
                    && !player.isFlying() && !player.isInsideVehicle() && waitLeft(player, worn) <= 0) {
                used.add(id);
                cast(player, worn);
            }
        }
    }

    private void tickPlayer(Player player, int now) {
        UUID id = player.getUniqueId();
        String worn = Abilities.worn(player);
        Buff buff = buffs.get(id);
        if (buff != null && (now >= buff.expires || !wearing(player, worn) || !worn.startsWith("speed_"))) {
            buffs.remove(id);
            buff = null;
        }
        applyBuff(player, buff);
        applySpeed(player, worn, buff);

        if (gliding.containsKey(id)) {
            if (now >= gliding.get(id) || now - glideStart.getOrDefault(id, 0) > 10 && grounded(player)) {
                gliding.remove(id);
                player.removePotionEffect(PotionEffectType.SLOW_FALLING);
            } else if (player.getVelocity().getY() < -0.07) {
                // Nightglider sinks at about half the pace of slow falling.
                if (worn.equals("speed_nightglider")) {
                    player.setVelocity(player.getVelocity().setY(-0.07));
                    player.setFallDistance(0);
                }
            }
        }
        if (climbing.containsKey(id)) {
            if (now >= climbing.get(id)) {
                climbing.remove(id);
            } else {
                Vector ahead = DamageSets.flat(player.getLocation().getDirection()).multiply(0.45);
                if (!player.getLocation().add(ahead).getBlock().isPassable() && !player.isSneaking()) {
                    player.setVelocity(player.getVelocity().setY(0.25));
                    player.setFallDistance(0);
                }
            }
        }
        tickFlight(player, worn);

        if (now % 10 == 0) {
            Kit kit = SETS.get(worn);
            if (kit == null || kit.trigger() == Trigger.NONE) {
                counting.remove(id);
                return;
            }
            int left = waitLeft(player, worn);
            if (left > 0) {
                counting.add(id);
                Hud.cooldown(player, Component.text(kit.name() + " ready in " + ((left + 19) / 20) + "s",
                        NamedTextColor.GRAY));
            } else if (counting.remove(id)) {
                Hud.cooldown(player, Component.text(kit.name() + " ready!", NamedTextColor.GREEN));
            } else {
                Hud.cooldown(player, null);
            }
        }
    }

    /**
     * Speed is given as walking speed, not as an attribute modifier. The game measures the field of view
     * against walking speed, so changing that leaves the view alone. It can go no higher than 1, or +400%.
     */
    private void applySpeed(Player player, String worn, Buff buff) {
        var data = player.getPersistentDataContainer();
        if (worn.startsWith("speed_") && SPEEDS.containsKey(worn)) {
            int percent = SPEEDS.get(worn) + (buff == null ? 0 : buff.speed);
            float speed = (float) Math.min(1.0, 0.2 * (1 + percent / 100.0));
            setSpeed(player, speed);
            data.set(WALK, PersistentDataType.BYTE, (byte) 1);
        } else if (data.has(WALK)) {
            resetSpeed(player);
        }
    }

    /**
     * The movement attribute is what moves the player, and walking speed is what the view is compared
     * against. Both are set, in step, so that the player is faster and the view stays as it was.
     */
    private static void setSpeed(Player player, float speed) {
        if (Math.abs(player.getWalkSpeed() - speed) > 0.001f) {
            player.setWalkSpeed(speed);
        }
        AttributeInstance move = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (move != null && Math.abs(move.getBaseValue() - speed / 2) > 0.0005) {
            move.setBaseValue(speed / 2);
        }
    }

    private static void resetSpeed(Player player) {
        setSpeed(player, 0.2f);
        player.getPersistentDataContainer().remove(WALK);
    }

    private static void modify(Player player, Attribute attribute, NamespacedKey key, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier old = instance.getModifier(key);
        if (old != null && old.getAmount() == amount) {
            return;
        }
        if (old != null) {
            instance.removeModifier(old);
        }
        if (amount != 0) {
            instance.addTransientModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_SCALAR));
        }
    }

    private void applyBuff(Player player, Buff buff) {
        modify(player, Attribute.SCALE, SCALE, buff != null && buff.small ? -0.4 : 0);
        modify(player, Attribute.ATTACK_SPEED, ATTACK, buff == null ? 0 : buff.haste);
        if (buff == null || buff.haste == 0) {
            HASTE.remove(player.getUniqueId());
        } else {
            HASTE.put(player.getUniqueId(), buff.haste);
        }
    }

    private Buff buff(Player player, int ticks) {
        Buff buff = new Buff();
        buff.expires = now() + ticks;
        buffs.put(player.getUniqueId(), buff);
        return buff;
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
        Kit kit = SETS.get(worn);
        if (kit == null || player.isInsideVehicle() || player.isFlying() || !DamageSets.playing(player)) {
            return;
        }
        boolean air = !grounded(player);
        if (kit.trigger() == Trigger.AIR && air && worn.equals("speed_bat_wing") && secondHop.containsKey(id)) {
            int since = now() - secondHop.get(id);
            if (since >= 0 && since < 200) {
                secondHop.remove(id);
                hop(player, true);
                return;
            }
        }
        if (waitLeft(player, worn) <= 0
                && (kit.trigger() == Trigger.AIR && air || kit.trigger() == Trigger.PRESS)) {
            cast(player, worn);
        }
    }

    @EventHandler
    public void onClick(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || !player.isSneaking() || !DamageSets.playing(player)) {
            return;
        }
        String worn = Abilities.worn(player);
        Kit kit = SETS.get(worn);
        if (kit == null) {
            return;
        }
        Action action = event.getAction();
        if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
            if (kit.trigger() == Trigger.LEFT && waitLeft(player, worn) <= 0) {
                cast(player, worn);
            }
            return;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK
                || kit.trigger() != Trigger.CLICK || held.isEmpty()) {
            return;
        }
        int left = waitLeft(player, worn);
        if (left <= 0) {
            // The click is used up, so a bow does not fire with it.
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            cast(player, worn);
        } else if (!held.getType().name().endsWith("BOW") && left < kit.cooldownTicks() - 10) {
            player.sendActionBar(Component.text(kit.name() + " is ready in " + ((left + 19) / 20) + "s.",
                    NamedTextColor.YELLOW));
        }
    }

    @EventHandler
    public void onPunch(PrePlayerAttackEntityEvent event) {
        Player player = event.getPlayer();
        String worn = Abilities.worn(player);
        if (player.isSneaking() && worn.equals("speed_gloom_runner") && DamageSets.playing(player)
                && waitLeft(player, worn) <= 0) {
            cast(player, worn);
        }
    }

    private void cast(Player player, String worn) {
        Kit kit = SETS.get(worn);
        // These two have nothing to do without a mob, so they are not used up.
        if ((worn.equals("speed_shade_assassin") || worn.equals("speed_wraith_lord"))
                && combat.closest(player.getLocation(), 24) == null) {
            player.sendActionBar(Component.text(kit.name() + ": no mob nearby", NamedTextColor.YELLOW));
            return;
        }
        startWait(player, worn);
        player.sendActionBar(Component.text(kit.name() + "!", NamedTextColor.GOLD));
        switch (worn.substring("speed_".length())) {
            case "moth_wing" -> glide(player, 160);
            case "lurker" -> lurk(player, 10, 0.10);
            case "cave_cricket" -> hop(player, false);
            case "bat_wing" -> {
                hop(player, true);
                secondHop.put(player.getUniqueId(), now() + 40);
            }
            case "skitter" -> {
                Buff buff = buff(player, 200);
                buff.small = true;
                buff.speed = 15;
                buff.haste = 0.10;
                sound(player, Sound.ENTITY_SPIDER_AMBIENT, 1.8f);
            }
            case "gloom_runner" -> froglight(player);
            case "tunnel_stalker" -> stalkerShield(player);
            case "quickfang" -> {
                buff(player, 200).haste = 0.15;
                doubleShots.put(player.getUniqueId(), 2);
                sound(player, Sound.ENTITY_EVOKER_PREPARE_ATTACK, 1.6f);
            }
            case "shadow_crawler" -> barrage(player);
            case "echo_hunter" -> {
                echo.put(player.getUniqueId(), now() + 300);
                sound(player, Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 1.4f);
            }
            case "viper" -> viperSnap(player);
            case "frost_wisp" -> vexes(player);
            case "nightglider" -> glide(player, 300);
            case "phantom" -> {
                lurk(player, 20, 0.20);
                phantomSweep(player);
            }
            case "storm_harpy" -> harpy(player);
            case "widow_silk" -> widow(player);
            case "spectre_step" -> {
                // Set off by jumping.
            }
            case "shade_assassin" -> shade(player, 340, 0);
            case "thunder_drake" -> drake(player);
            case "wraith_lord" -> shade(player, 520, 80);
            case "mirage_serpent" -> mirage(player);
            case "tempest" -> tornado(player);
            case "eclipse_stalker" -> eclipse(player);
            case "void_dancer" -> voidCrack(player);
            case "astral_wyvern" -> astralFire(player);
            case "riftwalker" -> rift(player);
            case "umbral_monarch" -> umbral(player);
            case "phoenix" -> phoenix(player);
            default -> {
            }
        }
    }

    // Shared pieces.

    private static void sound(Player player, Sound sound, float pitch) {
        player.getWorld().playSound(player.getLocation(), sound, 1f, pitch);
    }

    private static Color rgb(int colour) {
        return Color.fromRGB(colour);
    }

    /** Throws the player upwards. A speed of 1.35 rises about ten blocks. */
    private void launch(Player player, double up) {
        combat.noFall(player, 300);
        player.setVelocity(player.getVelocity().setY(up));
        sound(player, Sound.ENTITY_BREEZE_SHOOT, 0.8f);
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 40, 0.6, 0.1, 0.6, 0.08);
    }

    private void slowFall(Player player, int ticks) {
        combat.noFall(player, ticks);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, ticks, 0, true, false, true));
        gliding.put(player.getUniqueId(), now() + ticks);
        glideStart.put(player.getUniqueId(), now());
    }

    private void glide(Player player, int ticks) {
        launch(player, 1.35);
        combat.repeat(16, tick -> {
            dust(player.getLocation(), rgb(0xE9E4D4), 8, 0.3);
            return DamageSets.playing(player);
        });
        combat.later(16, () -> {
            if (DamageSets.playing(player)) {
                slowFall(player, ticks);
            }
        });
    }

    private static void dust(Location at, Color colour, int count, double spread) {
        DamageSets.dust(at, colour, count, spread);
    }

    private void lurk(Player player, int speed, double bow) {
        Buff buff = buff(player, 200);
        buff.speed = speed;
        buff.bow = bow;
        hide(player, 200);
        combat.repeat(200, tick -> {
            if (!DamageSets.playing(player) || !unseen.containsKey(player.getUniqueId())) {
                return false;
            }
            if (tick % 4 == 0) {
                dust(player.getLocation().add(0, 1, 0), rgb(0x101010), 10, 0.4);
            }
            return true;
        });
        sound(player, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 0.8f);
    }

    private void hide(Player player, int ticks) {
        unseen.put(player.getUniqueId(), now() + ticks);
        for (Entity entity : player.getNearbyEntities(64, 32, 64)) {
            if (entity instanceof Mob mob && player.equals(mob.getTarget())) {
                mob.setTarget(null);
            }
        }
    }

    private void hop(Player player, boolean soft) {
        combat.noFall(player, 200);
        player.setVelocity(DamageSets.flat(player.getLocation().getDirection()).multiply(0.65).setY(0.6));
        sound(player, Sound.ENTITY_GOAT_LONG_JUMP, 1.5f);
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 20, 0.3, 0.1, 0.3, 0.05);
        if (soft) {
            slowFall(player, 140);
        }
    }

    /** Fires a homing shot at a mob, or straight ahead if there is none. */
    private void bolt(Player player, Location from, Mob seek, Color colour, double damage) {
        Vector heading = seek == null ? player.getEyeLocation().getDirection()
                : seek.getBoundingBox().getCenter().subtract(from.toVector());
        combat.shot(player, from, heading, seek, 40, at -> dust(at, colour, 3, 0.08), (at, mob) -> {
            if (mob != null) {
                combat.hurt(player, mob, damage);
            }
        });
    }

    /** A volley of homing shots, one every few ticks, from around the player. */
    private void volley(Player player, int count, int gap, double damage, Color first, Color second) {
        combat.repeat(count * gap, tick -> {
            if (!DamageSets.playing(player)) {
                return false;
            }
            if (tick % gap == 0) {
                int i = tick / gap;
                Location from = player.getLocation().add(DamageSets.turn(new Vector(0, 0, 1), i * 73)
                        .multiply(1.3)).add(0, 1.6, 0);
                bolt(player, from, combat.closest(player.getLocation(), 30), i % 2 == 0 ? first : second, damage);
                sound(player, Sound.ENTITY_SHULKER_SHOOT, 1.6f);
            }
            return true;
        });
    }

    // The abilities.

    private void froglight(Player player) {
        sound(player, Sound.ENTITY_FROG_TONGUE, 0.8f);
        combat.shot(player, player.getEyeLocation(), player.getEyeLocation().getDirection(), null, 30, at -> {
            dust(at, rgb(0xE9F59A), 4, 0.15);
            dust(at, rgb(0x9CE5A8), 3, 0.2);
        }, (at, mob) -> {
            if (mob != null) {
                combat.hurt(player, mob, 80);
            }
        });
    }

    private void stalkerShield(Player player) {
        shielded.put(player.getUniqueId(), now() + 60);
        sound(player, Sound.ITEM_SHIELD_BLOCK, 0.7f);
        combat.repeat(60, tick -> {
            if (!DamageSets.playing(player)) {
                return false;
            }
            if (tick % 3 == 0) {
                for (double angle = 0; angle < 360; angle += 30) {
                    Location at = player.getLocation()
                            .add(DamageSets.turn(new Vector(0, 0, 1.3), angle + tick * 6));
                    dust(at.add(0, 0.3 + tick % 18 / 12.0, 0), rgb(0x8A6A4A), 1, 0.02);
                }
            }
            return true;
        });
        volley(player, 5, 3, 18, rgb(0xB58B5A), rgb(0x6B4A30));
    }

    private void barrage(Player player) {
        combat.repeat(20, tick -> {
            if (!DamageSets.playing(player)) {
                return false;
            }
            if (tick % 2 == 0) {
                Vector look = player.getEyeLocation().getDirection().add(new Vector(
                        ThreadLocalRandom.current().nextDouble(-0.04, 0.04),
                        ThreadLocalRandom.current().nextDouble(-0.03, 0.03),
                        ThreadLocalRandom.current().nextDouble(-0.04, 0.04)));
                sound(player, Sound.ENTITY_ARROW_SHOOT, 1.4f);
                combat.shot(player, player.getEyeLocation(), look, null, 40, at -> {
                    at.getWorld().spawnParticle(Particle.CRIT, at, 1, 0, 0, 0, 0);
                    dust(at, rgb(0x141414), 2, 0.04);
                }, (at, mob) -> {
                    if (mob != null) {
                        combat.hurt(player, mob, 17);
                    }
                });
            }
            return true;
        });
    }

    /** Two jaws closing: one swipe from above and one from below, 30 degrees each. */
    private void viperSnap(Player player) {
        sound(player, Sound.ENTITY_SPIDER_HURT, 1.8f);
        Vector look = player.getEyeLocation().getDirection();
        Vector side = DamageSets.turn(DamageSets.flat(look), 90);
        Set<UUID> done = new HashSet<>();
        combat.repeat(6, tick -> {
            if (!DamageSets.playing(player)) {
                return false;
            }
            Location eye = player.getEyeLocation();
            for (int jaw : new int[] {-1, 1}) {
                double angle = Math.toRadians(jaw * 30.0 * (1 - tick / 5.0));
                Vector ray = look.clone().rotateAroundAxis(side, angle);
                List<Mob> near = combat.mobs(eye, 11);
                for (double d = 1.5; d <= 10; d += 0.5) {
                    Location at = eye.clone().add(ray.clone().multiply(d));
                    dust(at, rgb(0x3FBF3F), 1, 0.02);
                    for (Mob mob : near) {
                        if (mob.getBoundingBox().clone().expand(0.3).contains(at.toVector())
                                && done.add(mob.getUniqueId())) {
                            combat.hurt(player, mob, 190);
                        }
                    }
                }
            }
            return true;
        });
    }

    private void vexes(Player player) {
        sound(player, Sound.ENTITY_EVOKER_PREPARE_SUMMON, 1.5f);
        for (int i = 0; i < 3; i++) {
            Location at = DamageSets.beside(player, i, 3).add(0, 1, 0);
            at.getWorld().spawn(at, Vex.class, false, mob -> {
                DamageSets.Minion minion = new DamageSets.Minion(player.getUniqueId(), 7, 0, now() + 200);
                minion.freeze = 100;
                combat.adopt(mob, player, minion, 14);
            });
        }
    }

    private void phantomSweep(Player player) {
        Set<UUID> done = new HashSet<>();
        Vector forward = DamageSets.flat(player.getLocation().getDirection());
        combat.repeat(6, tick -> {
            if (!DamageSets.playing(player)) {
                return false;
            }
            Location centre = player.getLocation();
            double angle = -90 + 36.0 * tick;
            for (double r = 0.8; r <= 2; r += 0.3) {
                dust(centre.clone().add(DamageSets.turn(forward, angle).multiply(r)).add(0, 1, 0),
                        rgb(0xB4C4DC), 3, 0.1);
            }
            for (Mob mob : combat.mobs(centre, 2.5)) {
                Vector away = DamageSets.flat(mob.getLocation().toVector().subtract(centre.toVector()));
                if (away.dot(forward) >= -0.1 && done.add(mob.getUniqueId())) {
                    mob.setVelocity(away.multiply(0.9).setY(0.3));
                }
            }
            return true;
        });
    }

    /** Flies the player towards a point until close, on the ground or out of time, then runs the landing. */
    private void dive(Player player, Mob seek, Color trail, Runnable landing) {
        combat.repeat(40, tick -> {
            if (!DamageSets.playing(player)) {
                return false;
            }
            Vector to;
            boolean aimed = seek != null && seek.isValid() && !seek.isDead() && seek.getWorld() == player.getWorld();
            if (aimed) {
                to = seek.getLocation().toVector().subtract(player.getLocation().toVector());
            } else {
                to = DamageSets.flat(player.getLocation().getDirection()).setY(-1.4);
            }
            if (tick == 39 || aimed && to.length() < 2 || tick > 1 && grounded(player)) {
                player.setVelocity(new Vector(0, 0, 0));
                player.setFallDistance(0);
                landing.run();
                return false;
            }
            player.setVelocity(to.normalize().multiply(1.4));
            player.setFallDistance(0);
            dust(player.getLocation().add(0, 0.5, 0), trail, 8, 0.3);
            return true;
        });
    }

    /** Runs the next step once the player has had time to rise. */
    private void afterRise(Player player, double up, int ticks, Runnable next) {
        launch(player, up);
        combat.later(ticks, () -> {
            if (DamageSets.playing(player)) {
                next.run();
            }
        });
    }

    private void leapAway(Player player) {
        launch(player, 1.35);
        combat.later(16, () -> {
            if (DamageSets.playing(player)) {
                slowFall(player, 160);
            }
        });
    }

    private void harpy(Player player) {
        afterRise(player, 1.35, 16, () -> dive(player, combat.closest(player.getLocation(), 32), rgb(0x6FA8E8), () -> {
            Location at = player.getLocation();
            at.getWorld().strikeLightningEffect(at);
            combat.mobs(at, 3.5).forEach(mob -> combat.hurt(player, mob, 300));
            leapAway(player);
        }));
    }

    private void widow(Player player) {
        buff(player, 100).speed = 30;
        climbing.put(player.getUniqueId(), now() + 100);
        sound(player, Sound.ENTITY_SPIDER_AMBIENT, 0.7f);
        volley(player, 5, 20, 64, rgb(0xFFFFFF), rgb(0xE8E8E8));
    }

    private void shade(Player player, double damage, int freeze) {
        Mob mob = combat.closest(player.getLocation(), 24);
        if (mob == null) {
            return;
        }
        Location home = player.getLocation();
        hide(player, 60);
        Vector behind = DamageSets.flat(mob.getLocation().getDirection()).multiply(-(mob.getWidth() / 2 + 1));
        Location to = mob.getLocation().add(behind);
        if (!to.getBlock().isPassable() || !to.clone().add(0, 1, 0).getBlock().isPassable()) {
            to = mob.getLocation();
        }
        to.setDirection(DamageSets.flat(behind.clone().multiply(-1)));
        player.teleport(to);
        sound(player, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f);
        combat.later(5, () -> {
            if (!DamageSets.playing(player) || !mob.isValid() || mob.isDead()) {
                return;
            }
            Location centre = mob.getBoundingBox().getCenter().toLocation(mob.getWorld());
            Vector side = DamageSets.turn(DamageSets.flat(player.getLocation().getDirection()), 90);
            for (double t = -1.6; t <= 1.6; t += 0.15) {
                dust(centre.clone().add(side.clone().multiply(t)).add(0, t, 0), rgb(0x0A0A0A), 2, 0.02);
                dust(centre.clone().add(side.clone().multiply(t)).add(0, -t, 0), rgb(0x0A0A0A), 2, 0.02);
            }
            sound(player, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.5f);
            combat.hurt(player, mob, damage);
            if (freeze > 0) {
                combat.freeze(mob, freeze);
            }
        });
        combat.later(14, () -> {
            if (DamageSets.playing(player) && player.getWorld() == home.getWorld()) {
                player.teleport(home);
                player.setFallDistance(0);
            }
        });
    }

    private void drake(Player player) {
        afterRise(player, 1.35, 16, () -> dive(player, combat.closest(player.getLocation(), 32), rgb(0xF0D12E), () -> {
            Location at = player.getLocation();
            ring(at, 5, rgb(0xF0D12E));
            for (Mob mob : combat.mobs(at, 5)) {
                mob.getWorld().strikeLightningEffect(mob.getLocation());
                combat.hurt(player, mob, 500);
            }
            // A moment on the ground, so that the smash can be seen before rising again.
            combat.later(10, () -> {
                if (DamageSets.playing(player)) {
                    leapAway(player);
                }
            });
        }));
    }

    /** A shockwave that spreads out along the ground. */
    private void ring(Location centre, double radius, Color colour) {
        centre.getWorld().playSound(centre, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.7f);
        combat.repeat((int) radius, tick -> {
            double r = tick + 1;
            for (double angle = 0; angle < 360; angle += 60 / r) {
                dust(centre.clone().add(DamageSets.turn(new Vector(0, 0, 1), angle).multiply(r)).add(0, 0.2, 0),
                        colour, 2, 0.1);
            }
            return true;
        });
    }

    private void mirage(Player player) {
        Location at = player.getLocation();
        Husk decoy = at.getWorld().spawn(at, Husk.class, false, mob -> {
            EntityEquipment equipment = mob.getEquipment();
            equipment.clear();
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            if (head.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta skull) {
                skull.setOwningPlayer(player);
                head.setItemMeta(skull);
            }
            equipment.setHelmet(head);
            equipment.setChestplate(copy(player.getInventory().getChestplate()));
            equipment.setLeggings(copy(player.getInventory().getLeggings()));
            equipment.setBoots(copy(player.getInventory().getBoots()));
            mob.setAdult();
            mob.setAI(false);
            mob.setSilent(true);
            mob.setPersistent(false);
            mob.setCanPickupItems(false);
            mob.getPersistentDataContainer()
                    .set(DamageSets.MINION, PersistentDataType.STRING, player.getUniqueId().toString());
            mob.customName(Component.text(player.getName()));
            mob.setCustomNameVisible(true);
        });
        decoys.put(player.getUniqueId(), decoy);
        sound(player, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.2f);
        combat.repeat(80, tick -> {
            if (!decoy.isValid()) {
                return false;
            }
            if (tick % 5 == 0) {
                for (Mob mob : combat.mobs(decoy.getLocation(), 16)) {
                    mob.setTarget(decoy);
                }
            }
            return true;
        });
        combat.later(80, () -> {
            decoys.remove(player.getUniqueId(), decoy);
            if (!decoy.isValid()) {
                return;
            }
            Location centre = decoy.getLocation();
            decoy.remove();
            centre.getWorld().spawnParticle(Particle.EXPLOSION, centre.clone().add(0, 1, 0), 8, 1.5, 0.8, 1.5);
            sphere(centre.clone().add(0, 1, 0), 5);
            for (Mob mob : combat.mobs(centre, 5)) {
                combat.hurt(player, mob, 540);
            }
        });
    }

    private static ItemStack copy(ItemStack item) {
        return item == null ? null : item.clone();
    }

    /** A ball of flame spreading out. */
    private void sphere(Location centre, double radius) {
        centre.getWorld().playSound(centre, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.6f);
        combat.repeat((int) radius, tick -> {
            double r = tick + 1;
            int points = (int) (30 * r);
            for (int i = 0; i < points; i++) {
                double y = 1 - 2.0 * (i + 0.5) / points;
                double flat = Math.sqrt(1 - y * y);
                double angle = i * 2.39996;
                centre.getWorld().spawnParticle(Particle.FLAME, centre.clone()
                        .add(Math.cos(angle) * flat * r, y * r, Math.sin(angle) * flat * r), 1, 0, 0, 0, 0.01);
            }
            return true;
        });
    }

    private void tornado(Player player) {
        Location base = player.getLocation();
        sound(player, Sound.ITEM_ELYTRA_FLYING, 1.6f);
        combat.repeat(100, tick -> {
            if (!DamageSets.playing(player) || player.getWorld() != base.getWorld()) {
                return false;
            }
            for (double h = 0; h < 5; h += 0.35) {
                Vector arm = DamageSets.turn(new Vector(0, 0, 0.5 + h * 0.45), tick * 25 + h * 110);
                dust(base.clone().add(arm).add(0, h, 0), rgb(0xBFE6EE), 2, 0.1);
            }
            Location top = player.getLocation().add(0, 5, 0);
            for (Mob mob : combat.mobs(base, 10)) {
                Vector to = top.toVector().subtract(mob.getLocation().toVector());
                Vector swirl = DamageSets.turn(DamageSets.flat(to), 90).multiply(0.25);
                Vector pull = to.multiply(0.12).add(swirl);
                if (pull.length() > 0.9) {
                    pull.normalize().multiply(0.9);
                }
                mob.setVelocity(pull);
                mob.setFallDistance(0);
                if (tick % 20 == 0) {
                    combat.hurt(player, mob, 112);
                }
            }
            return true;
        });
    }

    private void eclipse(Player player) {
        Mob near = combat.closest(player.getLocation(), 24);
        Vector away = near == null ? player.getLocation().getDirection().multiply(-1)
                : player.getLocation().toVector().subtract(near.getLocation().toVector());
        combat.noFall(player, 100);
        player.setVelocity(DamageSets.flat(away).multiply(1.2).setY(0.45));
        sound(player, Sound.BLOCK_BEACON_ACTIVATE, 1.6f);
        int[] colours = {0xFFE23A, 0xFF9A1F, 0xE8B83A};
        combat.repeat(101, tick -> {
            if (tick >= 100 || !wearing(player, "speed_eclipse_stalker")) {
                unlight(player);
                return false;
            }
            Location at = player.getEyeLocation().subtract(0, 0.3, 0);
            Vector step = player.getEyeLocation().getDirection().multiply(0.5);
            List<Mob> near2 = combat.mobs(at, 22);
            List<Location> lit = new ArrayList<>();
            for (int i = 1; i <= 40; i++) {
                at.add(step);
                if (!at.getBlock().isPassable()) {
                    break;
                }
                if (tick % 2 == 0) {
                    dust(at, rgb(colours[(i + tick / 2) % 3]), 1, 0.03);
                }
                if (i % 5 == 2 && at.getBlock().getType().isAir()) {
                    lit.add(at.getBlock().getLocation());
                }
                if (tick % 20 == 0) {
                    for (Mob mob : List.copyOf(near2)) {
                        if (mob.getBoundingBox().clone().expand(0.5).contains(at.toVector())) {
                            combat.hurt(player, mob, 116);
                            near2.remove(mob);
                        }
                    }
                }
            }
            if (tick % 4 == 0) {
                light(player, lit);
            }
            return true;
        });
    }

    /** Light that only the clients see, so no block in the world is changed. */
    private void light(Player owner, List<Location> spots) {
        List<Location> old = lights.put(owner.getUniqueId(), spots);
        BlockData light = Material.LIGHT.createBlockData();
        for (Player viewer : owner.getWorld().getPlayers()) {
            if (viewer.getLocation().distanceSquared(owner.getLocation()) > 4096) {
                continue;
            }
            if (old != null) {
                old.stream().filter(spot -> !spots.contains(spot) && spot.getWorld() == viewer.getWorld())
                        .forEach(spot -> viewer.sendBlockChange(spot, spot.getBlock().getBlockData()));
            }
            spots.forEach(spot -> viewer.sendBlockChange(spot, light));
        }
    }

    private void unlight(Player owner) {
        List<Location> old = lights.remove(owner.getUniqueId());
        if (old == null) {
            return;
        }
        for (Location spot : old) {
            for (Player viewer : spot.getWorld().getPlayers()) {
                viewer.sendBlockChange(spot, spot.getBlock().getBlockData());
            }
        }
    }

    private void voidCrack(Player player) {
        afterRise(player, 0.95, 10, () -> dive(player, null, rgb(0x14061F), () -> {
            Location at = player.getLocation();
            at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.5f);
            for (int i = 0; i < 5; i++) {
                Vector crack = DamageSets.turn(new Vector(0, 0, 1), 72 * i);
                for (double d = 0.5; d < 4; d += 0.3) {
                    Vector jag = DamageSets.turn(crack, ThreadLocalRandom.current().nextDouble(-12, 12));
                    dust(at.clone().add(jag.multiply(d)).add(0, 0.1, 0), rgb(0x0B0B0B), 2, 0.05);
                }
                Location end = at.clone().add(crack.multiply(3)).add(0, 0.3, 0);
                combat.later(10, () -> {
                    if (DamageSets.playing(player)) {
                        bolt(player, end, combat.closest(player.getLocation(), 30), rgb(0x0B0B0B), 180);
                    }
                });
            }
        }));
    }

    private void astralFire(Player player) {
        sound(player, Sound.ENTITY_ENDER_DRAGON_SHOOT, 0.8f);
        Map<UUID, Integer> burnt = new HashMap<>();
        combat.repeat(100, tick -> {
            if (!wearing(player, "speed_astral_wyvern")) {
                return false;
            }
            Location eye = player.getEyeLocation().subtract(0, 0.3, 0);
            Vector look = eye.getDirection();
            for (int i = 0; i < 10; i++) {
                Vector spread = look.clone().add(new Vector(ThreadLocalRandom.current().nextDouble(-0.08, 0.08),
                        ThreadLocalRandom.current().nextDouble(-0.08, 0.08),
                        ThreadLocalRandom.current().nextDouble(-0.08, 0.08))).normalize();
                dust(eye.clone().add(spread.multiply(ThreadLocalRandom.current().nextDouble(1, 10))),
                        rgb(0xA43CFF), 1, 0.05);
            }
            for (Mob mob : combat.mobs(player.getLocation(), 10)) {
                Vector to = mob.getBoundingBox().getCenter().subtract(eye.toVector());
                double room = Math.toDegrees(Math.atan((mob.getWidth() / 2) / Math.max(0.5, to.length())));
                if (Math.toDegrees(look.angle(to)) <= 5 + room
                        && tick - burnt.getOrDefault(mob.getUniqueId(), -20) >= 20) {
                    burnt.put(mob.getUniqueId(), tick);
                    combat.hurt(player, mob, 190);
                }
            }
            return true;
        });
    }

    private void rift(Player player) {
        afterRise(player, 1.35, 16, () -> {
            slowFall(player, 160);
            Location sky = player.getLocation().add(0, 4, 0);
            sound(player, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.6f);
            combat.repeat(21, tick -> {
                if (!DamageSets.playing(player)) {
                    return false;
                }
                // Cracks across the sky that draw together.
                double reach = 7 * (1 - tick / 20.0);
                for (int i = 0; i < 6; i++) {
                    Vector arm = DamageSets.turn(new Vector(0, 0, 1), 60 * i);
                    for (double d = reach; d < reach + 2; d += 0.25) {
                        dust(sky.clone().add(arm.clone().multiply(d)).add(0, Math.sin(d * 3) * 0.3, 0),
                                rgb(0x8FD8FF), 1, 0.05);
                    }
                }
                if (tick == 20) {
                    Mob seek = combat.closest(sky, 40);
                    Vector heading = seek == null ? player.getEyeLocation().getDirection()
                            : seek.getBoundingBox().getCenter().subtract(sky.toVector());
                    combat.shot(player, sky, heading, seek, 50, at -> dust(at, rgb(0x8FD8FF), 20, 0.3),
                            (at, mob) -> {
                                if (mob != null) {
                                    at.getWorld().strikeLightningEffect(mob.getLocation());
                                    combat.hurt(player, mob, 1000);
                                }
                            });
                }
                return true;
            });
        });
    }

    private void umbral(Player player) {
        volley(player, 20, 2, 52, rgb(0x7B2FBF), rgb(0xF2D13A));
    }

    private void phoenix(Player player) {
        afterRise(player, 1.35, 16, () -> {
            Mob seek = combat.closest(player.getLocation(), 32);
            combat.repeat(30, tick -> {
                if (!DamageSets.playing(player)) {
                    return false;
                }
                Location back = player.getLocation().add(0, 1.2, 0);
                Vector forward = DamageSets.flat(back.getDirection());
                Vector side = DamageSets.turn(forward, 90);
                for (int wing : new int[] {-1, 1}) {
                    for (double d = 0.3; d < 2.6; d += 0.25) {
                        back.getWorld().spawnParticle(Particle.FLAME, back.clone()
                                .add(side.clone().multiply(wing * d))
                                .add(forward.clone().multiply(-0.4))
                                .add(0, Math.sin(d * 1.3) * 0.9, 0), 1, 0.02, 0.02, 0.02, 0);
                    }
                }
                return true;
            });
            dive(player, seek, rgb(0xFF8A1F), () -> {
                Location at = player.getLocation().add(0, 1, 0);
                sphere(at, 4);
                for (Mob mob : combat.mobs(player.getLocation(), 4)) {
                    combat.hurt(player, mob, 1800);
                }
            });
        });
    }

    // Spectre Step's jumps.

    private void tickFlight(Player player, String worn) {
        UUID id = player.getUniqueId();
        boolean survival = player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE;
        boolean wants = survival && worn.equals("speed_spectre_step")
                && (grounded(player) ? waitLeft(player, worn) <= 0 : jumps.getOrDefault(id, 0) < 4
                        && (jumps.containsKey(id) || waitLeft(player, worn) <= 0));
        if (grounded(player) && !player.isFlying() && player.getVelocity().getY() <= 0) {
            jumps.remove(id);
        }
        if (wants && !player.getAllowFlight()) {
            player.setAllowFlight(true);
            // Being allowed to fly would otherwise take away all fall damage.
            player.setFlyingFallDamage(TriState.TRUE);
            flight.add(id);
        } else if (!wants && flight.remove(id) && survival) {
            player.setFlying(false);
            endFlight(player);
        }
    }

    private static void endFlight(Player player) {
        player.setAllowFlight(false);
        player.setFlyingFallDamage(TriState.NOT_SET);
    }

    @EventHandler
    public void onFly(PlayerToggleFlightEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (!event.isFlying() || !flight.contains(id) || !wearing(player, "speed_spectre_step")) {
            return;
        }
        event.setCancelled(true);
        int done = jumps.getOrDefault(id, 0);
        if (done == 0) {
            startWait(player, "speed_spectre_step");
        }
        jumps.put(id, done + 1);
        combat.noFall(player, 200);
        player.setVelocity(DamageSets.flat(player.getLocation().getDirection()).multiply(0.45).setY(0.75));
        dust(player.getLocation(), rgb(0x8FE3C8), 25, 0.4);
        sound(player, Sound.ENTITY_PHANTOM_FLAP, 1.4f);
        if (player.isSneaking() && !unseen.containsKey(id)) {
            hide(player, 200);
            var max = player.getAttribute(Attribute.MAX_HEALTH);
            if (max != null) {
                combat.heal(player, max.getValue() * 0.1);
            }
            player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 200, 0, true, false, true));
        }
        if (done + 1 >= 4) {
            flight.remove(id);
            endFlight(player);
            slowFall(player, 100);
        }
    }

    // Arrows.

    @EventHandler(ignoreCancelled = true)
    public void onShoot(ProjectileLaunchEvent event) {
        if (copying || !(event.getEntity() instanceof Arrow arrow) || !(arrow.getShooter() instanceof Player player)) {
            return;
        }
        int left = doubleShots.getOrDefault(player.getUniqueId(), 0);
        if (left <= 0 || !wearing(player, "speed_quickfang")) {
            return;
        }
        doubleShots.put(player.getUniqueId(), left - 1);
        Vector velocity = arrow.getVelocity().clone();
        // A tenth of a second behind, along the same line.
        combat.later(2, () -> {
            if (!DamageSets.playing(player)) {
                return;
            }
            copying = true;
            try {
                if (bows.again(player, arrow, velocity)) {
                    return;
                }
                Arrow second = player.launchProjectile(Arrow.class, velocity);
                second.setDamage(arrow.getDamage());
                second.setCritical(arrow.isCritical());
                second.setFireTicks(arrow.getFireTicks());
                second.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                second.getPersistentDataContainer().set(EXTRA, PersistentDataType.BYTE, (byte) 1);
            } finally {
                copying = false;
            }
        });
    }

    @EventHandler
    public void onLand(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow arrow) || !(arrow.getShooter() instanceof Player player)) {
            return;
        }
        // The second arrow would otherwise bounce off a mob that was hit a moment ago.
        if (arrow.getPersistentDataContainer().has(EXTRA) && event.getHitEntity() instanceof Mob mob) {
            mob.setNoDamageTicks(0);
        }
        if (now() < echo.getOrDefault(player.getUniqueId(), 0) && wearing(player, "speed_echo_hunter")) {
            Location at = event.getHitEntity() != null ? event.getHitEntity().getLocation() : arrow.getLocation();
            at.getWorld().playSound(at, Sound.BLOCK_SCULK_SENSOR_CLICKING, 1f, 0.8f);
            for (double angle = 0; angle < 360; angle += 15) {
                dust(at.clone().add(DamageSets.turn(new Vector(0, 0, 2), angle)).add(0, 0.3, 0),
                        rgb(0x19B5C9), 2, 0.05);
            }
            combat.later(1, () -> combat.mobs(at, 2).forEach(mob -> combat.hurt(player, mob, 15)));
        }
    }

    /** Extra damage from a lurk or a glide. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        boolean arrow = event.getDamager() instanceof Projectile;
        Entity source = event.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Entity shooter
                ? shooter : event.getDamager();
        if (!(source instanceof Player player) || !(event.getEntity() instanceof Mob)) {
            return;
        }
        Buff buff = buffs.get(player.getUniqueId());
        if (arrow && buff != null && buff.bow > 0) {
            event.setDamage(event.getDamage() * (1 + buff.bow));
        }
        if (gliding.containsKey(player.getUniqueId()) && wearing(player, "speed_nightglider")) {
            event.setDamage(event.getDamage() * 1.15);
        }
    }

    // Being left alone.

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player player)) {
            return;
        }
        Mob decoy = decoys.get(player.getUniqueId());
        if (now() < unseen.getOrDefault(player.getUniqueId(), 0)) {
            event.setCancelled(true);
        } else if (decoy != null && decoy.isValid() && decoy.getWorld() == event.getEntity().getWorld()
                && decoy.getLocation().distanceSquared(event.getEntity().getLocation()) < 256) {
            event.setTarget(decoy);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onStruck(EntityDamageByEntityEvent event) {
        if (decoys.containsValue(event.getEntity())) {
            event.setCancelled(true);
            return;
        }
        Entity source = event.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Entity shooter
                ? shooter : event.getDamager();
        if (event.getEntity() instanceof Player player && source != player
                && now() < shielded.getOrDefault(player.getUniqueId(), 0)) {
            event.setCancelled(true);
        }
    }

    // Tidying up.

    private void clear(Player player) {
        UUID id = player.getUniqueId();
        buffs.remove(id);
        applyBuff(player, null);
        sneakingSince.remove(id);
        used.remove(id);
        counting.remove(id);
        unseen.remove(id);
        shielded.remove(id);
        echo.remove(id);
        doubleShots.remove(id);
        climbing.remove(id);
        secondHop.remove(id);
        jumps.remove(id);
        if (gliding.remove(id) != null) {
            player.removePotionEffect(PotionEffectType.SLOW_FALLING);
        }
        if (flight.remove(id) && player.getGameMode() != GameMode.CREATIVE) {
            endFlight(player);
        }
        Mob decoy = decoys.remove(id);
        if (decoy != null) {
            decoy.remove();
        }
        unlight(player);
        if (player.getPersistentDataContainer().has(WALK)) {
            resetSpeed(player);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clear(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        clear(event.getEntity());
    }

    /** Puts speed back to normal if the server stopped without doing so. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (event.getPlayer().getPersistentDataContainer().has(WALK)) {
            resetSpeed(event.getPlayer());
        }
    }

    void shutdown() {
        Bukkit.getOnlinePlayers().forEach(this::clear);
    }
}
