package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** The thirty tank sets' abilities. */
final class TankSets implements Listener, Runnable {

    private enum Trigger {
        /** Always on. */
        PASSIVE,
        /** Sneak and right-click with something in hand. */
        CLICK,
        /** Sneak and hold on. */
        HOLD,
        /** Sneak while off the ground. */
        AIR,
        /** Hold sneak to charge, then let go. */
        CHARGE
    }

    private record Kit(Trigger trigger, int cooldown, String name, String text) {
    }

    private static final Map<String, Kit> SETS = new HashMap<>();
    private static final int HOLD_TICKS = 30;
    private static final int SWIPES = 10;

    private static void set(String id, Trigger trigger, int seconds, String name, String text) {
        SETS.put("tank_" + id, new Kit(trigger, seconds, name, text));
    }

    static {
        set("mossback", Trigger.PASSIVE, 0, "Mossy Back", "Take 10% less damage");
        set("shellhide", Trigger.CLICK, 60, "Woodlouse Roll",
                "Sneak + right-click: a woodlouse rolls 10 blocks for 30 damage");
        set("mudguard", Trigger.HOLD, 60, "Mud Shield",
                "Sneak for 1.5s: a 5s shield keeps mobs off and heals a heart a second, but you cannot move");
        set("stonehide", Trigger.CLICK, 60, "Stone Lob",
                "Sneak + right-click: a homing stone ball for 60 damage");
        set("cave_crab", Trigger.HOLD, 90, "Crab Snap",
                "Sneak for 1.5s: dash back, leap, slam and fire a wide arrow for 90 damage");
        set("boulder", Trigger.HOLD, 90, "Boulder Dash",
                "Sneak for 1.5s: roll into the closest mob for 60, then 5 shards for 8 each");
        set("grotto_guard", Trigger.CLICK, 90, "Grotto Spear",
                "Sneak + right-click: a spear at the closest mob for 110 damage");
        set("thick_hide", Trigger.HOLD, 90, "Shield Bash",
                "Sneak for 1.5s: push a shield into the closest mob for 120 and stop it for 5s");
        set("burrower", Trigger.AIR, 90, "Burrow Burst",
                "Sneak in mid-air: boost up, then 5 dirt shards burst up for 26 damage each");
        set("troll_skin", Trigger.HOLD, 90, "Troll Ram",
                "Sneak for 1.5s: ram the closest mob up, stopped for 5s and taking 30% more damage");
        set("iron_golem", Trigger.CLICK, 90, "Golem Arms",
                "Sneak + right-click: golem arms swing up for 200 damage and launch mobs");
        set("rock_tortoise", Trigger.CLICK, 90, "Shell Discs",
                "Sneak + right-click: 2 discs at the closest mob for 110 damage each");
        set("crypt_sentinel", Trigger.HOLD, 90, "Crypt Spikes",
                "Sneak for 1.5s: leap, slam and raise spikes in front for 240 damage");
        set("frostshell", Trigger.CLICK, 90, "Ice Spikes",
                "Sneak + right-click: 10 ice spikes for 26 each that freeze for 3s");
        set("obsidian_guardian", Trigger.HOLD, 90, "Obsidian Pillars",
                "Sneak for 1.5s: pillars burst under mobs within 10 blocks for 360 damage");
        set("cyclops", Trigger.HOLD, 90, "Cyclops Gaze",
                "Sneak for 1.5s: a beam for 10s where you look, 38 damage a second");
        set("magma_carapace", Trigger.HOLD, 90, "Magma Wave",
                "Sneak for 1.5s: a fire shockwave, 8 blocks, 400 damage");
        set("tomb_colossus", Trigger.HOLD, 90, "Tomb Rocks",
                "Sneak for 1.5s: 3 massive rocks drop on the closest mob for 140 each");
        set("runebound", Trigger.CLICK, 90, "Rune Beams",
                "Sneak + right-click: 10 curving beams for 44 damage each");
        set("ancient_bulwark", Trigger.HOLD, 90, "Bulwark",
                "Sneak for 1.5s: heal half your health, then burst for 660 damage");
        set("deep_warden", Trigger.CLICK, 90, "Warden's Call",
                "Sneak + right-click: a sculk beam for 460, then a sonic boom for 240");
        set("granite_titan", Trigger.HOLD, 90, "Granite Crush",
                "Sneak for 1.5s: slabs slam together on nearby mobs for 740 damage");
        set("dragonscale", Trigger.HOLD, 90, "Dragon Breath",
                "Sneak for 1.5s: breathe fire for 10s, 10 blocks, 78 damage a second");
        set("crystal_behemoth", Trigger.CHARGE, 90, "Crystal Crash",
                "Hold sneak up to 5s and let go: a bigger smash the longer you charge, up to 800 damage");
        set("abyssal_fortress", Trigger.HOLD, 90, "Black Hole",
                "Sneak for 1.5s: a black hole pulls mobs in, 96 damage a second for 12.5s");
        set("molten_juggernaut", Trigger.HOLD, 90, "Molten Charge",
                "Sneak for 1.5s: dash into a wall or mob for 1000, leaving fire that deals 52 a second");
        set("void_colossus", Trigger.HOLD, 90, "Void Slam",
                "Sneak for 1.5s: leap 10 blocks and slam for 1320 damage, blinding mobs");
        set("eternal_sentinel", Trigger.CLICK, 90, "Eternal Blade",
                "Sneak + right-click: a huge swipe for 138, ten swipes before it recharges");
        set("world_turtle", Trigger.HOLD, 90, "Island Stomp",
                "Sneak for 1.5s: a giant foot stomps the closest mob for 1440 and slows mobs");
        set("mountain_king", Trigger.HOLD, 90, "Elemental Storm",
                "Sneak for 1.5s: a storm for 10s, 10 blocks, 240 damage a second");
    }

    static String describe(String id) {
        Kit kit = SETS.get(id);
        return kit == null ? "None" : kit.text();
    }

    private static final NamespacedKey ROOT = new NamespacedKey("summoners", "tank_set_root");

    private final DamageSets combat;
    private final Map<String, Integer> readyAt = new HashMap<>();
    private final Map<UUID, Integer> sneakingSince = new HashMap<>();
    private final Set<UUID> used = new HashSet<>();
    private final Set<UUID> counting = new HashSet<>();
    private final Map<UUID, Integer> swipes = new HashMap<>();
    private final Map<UUID, Integer> swipeReady = new HashMap<>();
    /** Players inside the mud shield, until this tick. */
    private final Map<UUID, Integer> rooted = new HashMap<>();
    /** Mobs that take extra damage, until this tick. */
    private final Map<UUID, Integer> exposed = new HashMap<>();

    TankSets(DamageSets combat) {
        this.combat = combat;
    }

    private static int now() {
        return Bukkit.getCurrentTick();
    }

    private static boolean playing(Player player) {
        return DamageSets.playing(player);
    }

    private int waitLeft(Player player, String set) {
        return readyAt.getOrDefault(set + " " + player.getUniqueId(), 0) - now();
    }

    // The tick.

    @Override
    public void run() {
        int now = now();
        for (UUID id : List.copyOf(sneakingSince.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || !player.isSneaking()) {
                sneakingSince.remove(id);
                used.remove(id);
                continue;
            }
            String worn = Abilities.worn(player);
            Kit kit = SETS.get(worn);
            if (kit == null || used.contains(id) || !playing(player) || player.isFlying()
                    || player.isInsideVehicle() || waitLeft(player, worn) > 0) {
                continue;
            }
            int held = now - sneakingSince.get(id);
            if (kit.trigger() == Trigger.HOLD && held >= HOLD_TICKS) {
                used.add(id);
                cast(player, worn);
            } else if (kit.trigger() == Trigger.CHARGE) {
                charging(player, held);
                if (held >= 100) {
                    used.add(id);
                    release(player, held);
                }
            }
        }
        for (UUID id : List.copyOf(rooted.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || now >= rooted.get(id) || !playing(player)) {
                rooted.remove(id);
                if (player != null) {
                    root(player, false);
                }
            }
        }
        if (now % 10 == 0) {
            Bukkit.getOnlinePlayers().forEach(this::showCooldown);
        }
        if (now % 1200 == 0) {
            exposed.values().removeIf(until -> until <= now);
        }
    }

    private void showCooldown(Player player) {
        UUID id = player.getUniqueId();
        String worn = Abilities.worn(player);
        Kit kit = SETS.get(worn);
        if (kit == null || kit.trigger() == Trigger.PASSIVE) {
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

    // Setting abilities off.

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        String worn = Abilities.worn(player);
        Kit kit = SETS.get(worn);
        if (!event.isSneaking()) {
            Integer since = sneakingSince.remove(id);
            boolean done = used.remove(id);
            // Letting go fires a charge, as long as it was held for a second.
            if (since != null && !done && kit != null && kit.trigger() == Trigger.CHARGE && playing(player)
                    && waitLeft(player, worn) <= 0 && now() - since >= 20) {
                release(player, now() - since);
            }
            return;
        }
        sneakingSince.put(id, now());
        if (kit != null && kit.trigger() == Trigger.AIR && !grounded(player) && playing(player)
                && !player.isFlying() && waitLeft(player, worn) <= 0) {
            cast(player, worn);
        }
    }

    @EventHandler
    public void onClick(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.HAND && event.getAction().isRightClick()
                && attempt(event.getPlayer())) {
            event.setUseItemInHand(Event.Result.DENY);
        }
    }

    @EventHandler
    public void onClickMob(PlayerInteractEntityEvent event) {
        if (event.getHand() == EquipmentSlot.HAND && event.getRightClicked() instanceof Mob) {
            attempt(event.getPlayer());
        }
    }

    private boolean attempt(Player player) {
        if (!player.isSneaking() || !playing(player) || player.getInventory().getItemInMainHand().isEmpty()) {
            return false;
        }
        String worn = Abilities.worn(player);
        Kit kit = SETS.get(worn);
        if (kit == null || kit.trigger() != Trigger.CLICK) {
            return false;
        }
        if (waitLeft(player, worn) <= 0) {
            cast(player, worn);
        }
        return true;
    }

    private void cast(Player player, String worn) {
        String set = worn.substring("tank_".length());
        // These need a mob to aim at, and are not used up without one.
        boolean needsMob = switch (set) {
            case "cave_crab", "boulder", "grotto_guard", "thick_hide", "troll_skin", "rock_tortoise",
                    "tomb_colossus", "granite_titan", "world_turtle", "stonehide", "frostshell" -> true;
            default -> false;
        };
        Mob mob = needsMob ? combat.closest(player.getLocation(), 20) : null;
        if (needsMob && (mob == null || !player.hasLineOfSight(mob))) {
            player.sendActionBar(Component.text("No mob in range.", NamedTextColor.YELLOW));
            return;
        }
        Kit kit = SETS.get(worn);
        player.sendActionBar(Component.text(kit.name() + "!", NamedTextColor.GOLD));
        if (set.equals("eternal_sentinel")) {
            sentinel(player, worn);
            return;
        }
        readyAt.put(worn + " " + player.getUniqueId(), now() + Enchants.armourCooldown(player, kit.cooldown() * 20));
        switch (set) {
            case "shellhide" -> woodlouse(player);
            case "mudguard" -> mudShield(player);
            case "stonehide" -> stone(player, mob);
            case "cave_crab" -> crab(player, mob);
            case "boulder" -> boulder(player, mob);
            case "grotto_guard" -> spear(player, mob);
            case "thick_hide" -> bash(player, mob);
            case "burrower" -> burrow(player);
            case "troll_skin" -> ram(player, mob);
            case "iron_golem" -> golem(player);
            case "rock_tortoise" -> discs(player, mob);
            case "crypt_sentinel" -> spikes(player);
            case "frostshell" -> ice(player);
            case "obsidian_guardian" -> pillars(player);
            case "cyclops" -> gaze(player);
            case "magma_carapace" -> magma(player);
            case "tomb_colossus" -> rocks(player, mob);
            case "runebound" -> runes(player);
            case "ancient_bulwark" -> bulwark(player);
            case "deep_warden" -> warden(player);
            case "granite_titan" -> crush(player);
            case "dragonscale" -> breath(player);
            case "abyssal_fortress" -> blackHole(player);
            case "molten_juggernaut" -> juggernaut(player);
            case "void_colossus" -> voidSlam(player);
            case "world_turtle" -> stomp(player, mob);
            case "mountain_king" -> storm(player);
            default -> {
            }
        }
    }

    // Passive protection and marked mobs.

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            if (Abilities.worn(player).equals("tank_mossback")
                    && event.getCause() != EntityDamageEvent.DamageCause.KILL
                    && event.getCause() != EntityDamageEvent.DamageCause.VOID) {
                event.setDamage(event.getDamage() * 0.9);
            }
        } else if (now() < exposed.getOrDefault(event.getEntity().getUniqueId(), 0)) {
            event.setDamage(event.getDamage() * 1.3);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        sneakingSince.remove(id);
        used.remove(id);
        counting.remove(id);
        swipeReady.remove(id);
        if (rooted.remove(id) != null) {
            root(event.getPlayer(), false);
        }
    }

    void shutdown() {
        for (UUID id : rooted.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                root(player, false);
            }
        }
        rooted.clear();
    }

    // Shared pieces.

    private static Color rgb(int colour) {
        return Color.fromRGB(colour);
    }

    private static void dust(Location at, int colour, int count, double spread) {
        DamageSets.dust(at, rgb(colour), count, spread);
    }

    private static void big(Location at, int colour, int count, double spread) {
        at.getWorld().spawnParticle(Particle.DUST, at, count, spread, spread, spread, 0,
                new Particle.DustOptions(rgb(colour), 2.5f));
    }

    private static void sound(Location at, Sound sound, float pitch) {
        at.getWorld().playSound(at, sound, 1f, pitch);
    }

    private static boolean grounded(Player player) {
        return !player.getLocation().subtract(0, 0.15, 0).getBlock().isPassable()
                || !player.getLocation().subtract(0, 0.6, 0).getBlock().isPassable();
    }

    private static Vector facing(Player player) {
        return DamageSets.flat(player.getLocation().getDirection());
    }

    private static Location middle(Mob mob) {
        return mob.getLocation().add(0, mob.getHeight() / 2, 0);
    }

    private void hurtAll(Player player, Location centre, double radius, double damage) {
        combat.mobs(centre, radius).forEach(mob -> combat.hurt(player, mob, damage));
    }

    /** Damages each mob near a spot only the first time, as something sweeps through. */
    private List<Mob> fresh(Location centre, double radius, Set<UUID> done) {
        List<Mob> found = new ArrayList<>();
        for (Mob mob : combat.mobs(centre, radius)) {
            if (done.add(mob.getUniqueId())) {
                found.add(mob);
            }
        }
        return found;
    }

    private static void ring(Location centre, double radius, int colour) {
        for (double angle = 0; angle < 360; angle += 360 / Math.max(8, radius * 10)) {
            big(centre.clone().add(DamageSets.turn(new Vector(0, 0, radius), angle)).add(0, 0.3, 0), colour, 1, 0);
        }
    }

    /** A ring that spreads out, one block a tick. */
    private void shockwave(Location centre, int radius, int... colours) {
        sound(centre, Sound.ENTITY_GENERIC_EXPLODE, 0.7f);
        combat.repeat(radius, tick -> {
            ring(centre, tick + 1, colours[tick % colours.length]);
            return true;
        });
    }

    private static void ball(Location centre, double radius, int colour) {
        for (int i = 0; i < 40; i++) {
            double y = 1 - 2 * (i + 0.5) / 40;
            double r = Math.sqrt(1 - y * y);
            double angle = i * 2.4;
            dust(centre.clone().add(Math.cos(angle) * r * radius, y * radius, Math.sin(angle) * r * radius),
                    colour, 1, 0);
        }
    }

    /** Throws the player up, then slams them back down and runs the landing. */
    private void leapSlam(Player player, double height, int colour, Runnable landed) {
        double up = 0.42 * Math.sqrt(height);
        player.setVelocity(player.getVelocity().setY(up));
        combat.noFall(player, 200);
        sound(player.getLocation(), Sound.ENTITY_BREEZE_SHOOT, 0.7f);
        int rise = (int) Math.round(6 + height);
        combat.repeat(rise + 40, tick -> {
            if (!playing(player)) {
                return false;
            }
            dust(player.getLocation(), colour, 4, 0.3);
            if (tick == rise) {
                player.setVelocity(new Vector(0, -1.6, 0));
            }
            if (tick > rise && (grounded(player) || tick >= rise + 39)) {
                landed.run();
                return false;
            }
            return true;
        });
    }

    // Common and uncommon.

    private void woodlouse(Player player) {
        Vector forward = facing(player);
        Vector side = DamageSets.turn(forward, 90);
        Location at = player.getLocation().add(forward);
        Set<UUID> done = new HashSet<>();
        combat.repeat(20, tick -> {
            if (!playing(player) || at.getWorld() != player.getWorld()) {
                return false;
            }
            at.add(forward.clone().multiply(0.5));
            // Rolls up a step and down a drop, and stops at a wall.
            if (!at.getBlock().isPassable()) {
                at.add(0, 1, 0);
                if (!at.getBlock().isPassable()) {
                    return false;
                }
            } else if (at.clone().add(0, -1, 0).getBlock().isPassable()) {
                at.add(0, -1, 0);
            }
            for (double along = -0.9; along <= 0.9; along += 0.45) {
                for (int i = 0; i < 6; i++) {
                    double angle = Math.toRadians(i * 60 + tick * 25);
                    Location point = at.clone().add(side.clone().multiply(along))
                            .add(forward.clone().multiply(Math.cos(angle) * 0.55))
                            .add(0, 0.55 + Math.sin(angle) * 0.55, 0);
                    dust(point, along % 0.9 == 0 ? 0x8A6F52 : 0xC8AD8A, 1, 0);
                }
            }
            fresh(at, 1.2, done).forEach(mob -> combat.hurt(player, mob, 15));
            return true;
        });
        sound(at, Sound.ENTITY_ARMADILLO_ROLL, 0.8f);
    }

    private static void root(Player player, boolean on) {
        for (Attribute attribute : new Attribute[] {Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH}) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance == null) {
                continue;
            }
            if (instance.getModifier(ROOT) != null) {
                instance.removeModifier(ROOT);
            }
            if (on) {
                instance.addTransientModifier(new AttributeModifier(ROOT, -1,
                        AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            }
        }
    }

    private void mudShield(Player player) {
        rooted.put(player.getUniqueId(), now() + 100);
        root(player, true);
        sound(player.getLocation(), Sound.BLOCK_MUD_PLACE, 0.7f);
        combat.repeat(100, tick -> {
            if (!playing(player)) {
                return false;
            }
            Location centre = player.getLocation().add(0, 1, 0);
            if (tick % 4 == 0) {
                ball(centre, 2.2, 0x6B4A2F);
            }
            for (Mob mob : combat.mobs(player.getLocation(), 2.5)) {
                Vector away = DamageSets.flat(mob.getLocation().toVector().subtract(player.getLocation().toVector()));
                mob.setVelocity(away.multiply(0.6).setY(0.15));
            }
            if (tick % 20 == 19) {
                DamageSets.heal(player, 2);
            }
            return true;
        });
    }

    private void stone(Player player, Mob mob) {
        Location from = player.getEyeLocation();
        sound(from, Sound.ENTITY_SNOWBALL_THROW, 0.5f);
        combat.repeat(16, tick -> {
            if (!playing(player) || !mob.isValid() || mob.isDead() || mob.getWorld() != from.getWorld()) {
                return false;
            }
            double t = (tick + 1) / 16.0;
            // Aimed afresh each tick, so that it follows the mob while it arcs.
            Vector to = middle(mob).toVector();
            Location at = from.clone().add(to.subtract(from.toVector()).multiply(t))
                    .add(0, Math.sin(t * Math.PI) * 3, 0);
            big(at, 0x8A8A8A, 8, 0.2);
            if (tick == 15) {
                combat.hurt(player, mob, 30);
                sound(at, Sound.BLOCK_STONE_BREAK, 0.7f);
            }
            return true;
        });
    }

    private void crab(Player player, Mob mob) {
        Vector away = DamageSets.flat(player.getLocation().toVector().subtract(mob.getLocation().toVector()));
        player.setVelocity(away.multiply(0.9).setY(0.2));
        combat.repeat(6, tick -> {
            dust(player.getLocation().add(0, 1, 0), 0xD1203A, 8, 0.3);
            return true;
        });
        combat.later(6, () -> {
            if (!playing(player)) {
                return;
            }
            leapSlam(player, 6, 0xD1203A, () -> {
                Location start = player.getLocation().add(0, 1, 0);
                Vector aim = mob.isValid() && !mob.isDead()
                        ? DamageSets.flat(mob.getLocation().toVector().subtract(start.toVector())) : facing(player);
                Vector side = DamageSets.turn(aim, 90);
                Set<UUID> done = new HashSet<>();
                for (double along = 0.5; along <= 4; along += 0.5) {
                    Location front = start.clone().add(aim.clone().multiply(along));
                    double half = along > 3 ? (4.2 - along) : 0.5;
                    for (double w = -half; w <= half; w += 0.25) {
                        dust(front.clone().add(side.clone().multiply(w)), 0xD1203A, 1, 0);
                    }
                    fresh(front, 1.2, done).forEach(hit -> combat.hurt(player, hit, 45));
                }
                sound(start, Sound.ENTITY_ARROW_SHOOT, 0.6f);
            });
        });
    }

    /** Drives the player at a mob, then runs the arrival. */
    private void rush(Player player, Mob mob, int colour, double cover, Runnable arrived) {
        combat.noFall(player, 60);
        combat.repeat(20, tick -> {
            if (!playing(player) || !mob.isValid() || mob.isDead() || mob.getWorld() != player.getWorld()) {
                return false;
            }
            Vector to = mob.getLocation().toVector().subtract(player.getLocation().toVector());
            if (cover > 0) {
                ball(player.getLocation().add(0, 1, 0), cover, colour);
            }
            dust(player.getLocation().add(0, 1, 0), colour, 6, 0.3);
            if (to.length() <= mob.getWidth() / 2 + 1.6 || tick == 19) {
                player.setVelocity(new Vector(0, 0.1, 0));
                if (to.length() <= mob.getWidth() / 2 + 4) {
                    arrived.run();
                }
                return false;
            }
            player.setVelocity(to.normalize().multiply(1.1).setY(Math.clamp(to.getY() * 0.3, -0.5, 0.5) + 0.05));
            return true;
        });
    }

    private void boulder(Player player, Mob mob) {
        sound(player.getLocation(), Sound.BLOCK_STONE_PLACE, 0.5f);
        rush(player, mob, 0x6E7075, 1.3, () -> {
            combat.hurt(player, mob, 30);
            sound(player.getLocation(), Sound.BLOCK_STONE_BREAK, 0.5f);
            for (int i = 0; i < 5; i++) {
                Location from = player.getLocation().add(DamageSets.turn(new Vector(0, 0, 1.5), i * 72))
                        .add(0, 1.8, 0);
                combat.later(4 + i * 2, () -> {
                    Mob next = combat.closest(player.getLocation(), 16);
                    if (next != null && playing(player)) {
                        homing(player, from, next, 0x6E7075, 4);
                    }
                });
            }
        });
    }

    private void homing(Player player, Location from, Mob seek, int colour, double damage) {
        combat.shot(player, from, middle(seek).toVector().subtract(from.toVector()), seek, 30,
                at -> dust(at, colour, 3, 0.08), (at, hit) -> {
                    if (hit != null) {
                        combat.hurt(player, hit, damage);
                    }
                });
    }

    private void spear(Player player, Mob mob) {
        Location from = player.getEyeLocation();
        sound(from, Sound.ITEM_TRIDENT_THROW, 0.8f);
        combat.shot(player, from, middle(mob).toVector().subtract(from.toVector()), mob, 30, at -> {
            dust(at, 0x7A4A22, 4, 0.05);
        }, (at, hit) -> {
            if (hit != null) {
                combat.hurt(player, hit, 55);
                ball(at, 1, 0x7A4A22);
                sound(at, Sound.ITEM_TRIDENT_HIT, 0.8f);
            }
        });
    }

    private void bash(Player player, Mob mob) {
        Location at = player.getLocation().add(0, 1, 0);
        sound(at, Sound.ITEM_SHIELD_BLOCK, 0.6f);
        combat.repeat(20, tick -> {
            if (!playing(player) || !mob.isValid() || mob.isDead() || mob.getWorld() != at.getWorld()) {
                return false;
            }
            Vector to = middle(mob).toVector().subtract(at.toVector());
            boolean there = to.length() <= mob.getWidth() / 2 + 1 || tick == 19;
            Vector heading = DamageSets.flat(to);
            if (!there) {
                at.add(to.normalize().multiply(0.9));
            }
            Vector side = DamageSets.turn(heading, 90);
            for (double w = -1.2; w <= 1.2; w += 0.3) {
                for (double h = -1; h <= 1; h += 0.4) {
                    dust(at.clone().add(side.clone().multiply(w)).add(0, h, 0), 0x9A9A8E, 1, 0);
                }
            }
            if (there) {
                combat.hurt(player, mob, 60);
                combat.freeze(mob, 100);
                sound(at, Sound.ITEM_SHIELD_BLOCK, 0.5f);
                return false;
            }
            return true;
        });
    }

    private void burrow(Player player) {
        player.setVelocity(player.getVelocity().setY(0.84));
        combat.noFall(player, 120);
        sound(player.getLocation(), Sound.BLOCK_ROOTED_DIRT_BREAK, 0.6f);
        combat.later(10, () -> {
            if (!playing(player)) {
                return;
            }
            Location centre = player.getLocation();
            for (int i = 0; i < 5; i++) {
                Location from = centre.clone().add(DamageSets.turn(new Vector(0, 0, 1.8), i * 72)).add(0, 1, 0);
                combat.later(i * 3, () -> dirtShard(player, from));
            }
        });
    }

    private void dirtShard(Player player, Location from) {
        Location down = from.clone();
        combat.repeat(12, tick -> {
            if (!playing(player)) {
                return false;
            }
            if (tick < 6 && down.getBlock().isPassable()) {
                down.add(0, -0.7, 0);
                big(down, 0x6B4A2F, 5, 0.1);
                return true;
            }
            if (tick < 10) {
                return true;
            }
            Mob mob = combat.closest(player.getLocation(), 16);
            if (mob != null && mob.getWorld() == down.getWorld()) {
                for (double h = -0.5; h <= mob.getHeight(); h += 0.3) {
                    big(mob.getLocation().add(0, h, 0), 0x6B4A2F, 3, 0.15);
                }
                combat.hurt(player, mob, 13);
                sound(mob.getLocation(), Sound.BLOCK_ROOTED_DIRT_BREAK, 1.2f);
            }
            return false;
        });
    }

    // Rare.

    private void ram(Player player, Mob mob) {
        sound(player.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1f);
        rush(player, mob, 0x6F8F5A, 0, () -> {
            exposed.put(mob.getUniqueId(), now() + 100);
            mob.setVelocity(new Vector(0, 0.8, 0));
            sound(mob.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 0.5f);
            // Held still once it is up in the air.
            combat.later(8, () -> combat.freeze(mob, 100));
        });
    }

    private void golem(Player player) {
        Vector forward = facing(player);
        Vector side = DamageSets.turn(forward, 90);
        sound(player.getLocation(), Sound.ENTITY_IRON_GOLEM_ATTACK, 0.8f);
        Set<UUID> done = new HashSet<>();
        combat.repeat(8, tick -> {
            if (!playing(player)) {
                return false;
            }
            double angle = Math.toRadians(-60 + tick * 20);
            for (int hand : new int[] {-1, 1}) {
                Location shoulder = player.getLocation().add(side.clone().multiply(hand * 1.6)).add(0, 1.6, 0);
                for (double reach = 0.4; reach <= 3; reach += 0.4) {
                    Location point = shoulder.clone().add(forward.clone().multiply(Math.cos(angle) * reach))
                            .add(0, Math.sin(angle) * reach, 0);
                    big(point, reach > 2.4 ? 0xB5B5AE : 0xD8D3CB, 4, 0.12);
                }
            }
            for (Mob mob : fresh(player.getLocation().add(forward.clone().multiply(2)), 2.8, done)) {
                combat.hurt(player, mob, 100);
                combat.later(1, () -> mob.setVelocity(new Vector(0, 1, 0)));
            }
            return true;
        });
    }

    private void discs(Player player, Mob mob) {
        for (int hand : new int[] {-1, 1}) {
            Location from = player.getLocation().add(DamageSets.turn(facing(player), 90).multiply(hand * 1.2))
                    .add(0, 1.4, 0);
            sound(from, Sound.ENTITY_SHULKER_SHOOT, 0.8f);
            combat.shot(player, from, middle(mob).toVector().subtract(from.toVector()), mob, 30, at -> {
                for (int angle = 0; angle < 360; angle += 60) {
                    dust(at.clone().add(DamageSets.turn(new Vector(0, 0, 0.5), angle)), 0x3F8F3A, 1, 0);
                }
            }, (at, hit) -> {
                if (hit != null) {
                    combat.hurt(player, hit, 55);
                }
            });
        }
    }

    private void spikes(Player player) {
        leapSlam(player, 5, 0x3F4A5C, () -> {
            Vector forward = facing(player);
            Vector side = DamageSets.turn(forward, 90);
            Location start = player.getLocation();
            Set<UUID> done = new HashSet<>();
            sound(start, Sound.ENTITY_EVOKER_FANGS_ATTACK, 0.6f);
            combat.repeat(5, tick -> {
                Location row = start.clone().add(forward.clone().multiply(1.5 + tick * 1.2));
                for (double w = -1.6; w <= 1.6; w += 0.8) {
                    Location base = row.clone().add(side.clone().multiply(w));
                    for (double h = 0; h < 2.2; h += 0.25) {
                        dust(base.clone().add(0, h, 0), 0x3F4A5C, 2, 0.18 * (1 - h / 2.2));
                    }
                }
                if (playing(player)) {
                    fresh(row, 2, done).forEach(mob -> combat.hurt(player, mob, 120));
                }
                return true;
            });
        });
    }

    private void ice(Player player) {
        combat.repeat(20, tick -> {
            if (!playing(player)) {
                return false;
            }
            if (tick % 2 == 0) {
                Mob mob = combat.closest(player.getLocation(), 20);
                if (mob == null) {
                    return true;
                }
                Location from = player.getLocation()
                        .add(DamageSets.turn(new Vector(0, 0, 1.3), tick * 36)).add(0, 1.8, 0);
                sound(from, Sound.BLOCK_GLASS_BREAK, 1.6f);
                combat.shot(player, from, middle(mob).toVector().subtract(from.toVector()), mob, 30,
                        at -> dust(at, 0x9FD6E8, 3, 0.05), (at, hit) -> {
                            if (hit != null) {
                                combat.hurt(player, hit, 13);
                                combat.freeze(hit, 60);
                            }
                        });
            }
            return true;
        });
    }

    // Epic.

    private void pillars(Player player) {
        for (Mob mob : combat.mobs(player.getLocation(), 10)) {
            Location base = mob.getLocation();
            combat.repeat(5, tick -> {
                for (double h = tick * 0.6; h < (tick + 1) * 0.6; h += 0.2) {
                    big(base.clone().add(0, h, 0), 0x1E1330, 8, 0.3);
                }
                return true;
            });
            combat.hurt(player, mob, 180);
            combat.later(1, () -> mob.setVelocity(new Vector(0, 1.1, 0)));
        }
        sound(player.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.5f);
    }

    /** A straight line of particles from a spot until a wall, and the mobs it passes through. */
    private List<Mob> beam(Location from, Vector direction, double range, int colour, double width) {
        Location at = from.clone();
        Set<UUID> done = new HashSet<>();
        List<Mob> found = new ArrayList<>();
        for (double along = 0; along < range; along += 0.5) {
            at.add(direction.clone().multiply(0.5));
            if (at.getBlock().getType().isOccluding()) {
                break;
            }
            dust(at, colour, 3, width / 8);
            for (Mob mob : combat.mobs(at, 2)) {
                if (mob.getBoundingBox().clone().expand(width / 2).contains(at.toVector())
                        && done.add(mob.getUniqueId())) {
                    found.add(mob);
                }
            }
        }
        return found;
    }

    private void gaze(Player player) {
        combat.repeat(200, tick -> {
            if (!playing(player) || !Abilities.worn(player).equals("tank_cyclops")) {
                return false;
            }
            if (tick % 2 == 0) {
                Location eye = player.getEyeLocation().subtract(0, 0.25, 0);
                List<Mob> found = beam(eye, eye.getDirection().normalize(), 20, 0xFF8A1F, 0.5);
                if (tick % 20 == 0) {
                    found.forEach(mob -> combat.hurt(player, mob, 19));
                    sound(eye, Sound.BLOCK_BEACON_AMBIENT, 1.8f);
                }
            }
            return true;
        });
    }

    private void magma(Player player) {
        Location centre = player.getLocation();
        shockwave(centre, 8, 0xD9360B, 0xFF8A1F, 0x141217);
        centre.getWorld().spawnParticle(Particle.FLAME, centre.clone().add(0, 0.5, 0), 120, 0.5, 0.2, 0.5, 0.25);
        hurtAll(player, centre, 8, 200);
    }

    private void rocks(Player player, Mob first) {
        combat.repeat(48, tick -> {
            if (!playing(player)) {
                return false;
            }
            if (tick % 16 == 0) {
                Mob mob = first.isValid() && !first.isDead() ? first : combat.closest(player.getLocation(), 20);
                if (mob != null) {
                    fallingRock(player, mob.getLocation(), 70);
                }
            }
            return true;
        });
    }

    private void fallingRock(Player player, Location spot, double damage) {
        combat.repeat(12, tick -> {
            Location middle = spot.clone().add(0, 10 - tick * 0.85, 0);
            big(middle, 0xB59B66, 40, 0.8);
            big(middle, 0x5C5F63, 40, 0.8);
            if (tick < 11) {
                return true;
            }
            spot.getWorld().spawnParticle(Particle.EXPLOSION, spot.clone().add(0, 0.5, 0), 5, 1, 0.3, 1, 0);
            sound(spot, Sound.ENTITY_GENERIC_EXPLODE, 0.6f);
            if (playing(player) && player.getWorld() == spot.getWorld()) {
                hurtAll(player, spot, 2.5, damage);
            }
            return false;
        });
    }

    private void runes(Player player) {
        int[] colours = {0xE0245E, 0xFF8A1F, 0xF0D12E, 0x3DDC5A, 0x19D3C5, 0x3E6FB0, 0x8A4FFF, 0xFF55FF,
                0xFFFFFF, 0x9FD6E8};
        sound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1.6f);
        for (int i = 0; i < 10; i++) {
            int index = i;
            combat.later(i, () -> {
                Mob mob = combat.closest(player.getLocation(), 20);
                if (mob == null || !playing(player)) {
                    return;
                }
                Vector out = DamageSets.turn(new Vector(0, 0.5, 1), index * 36);
                Location from = player.getLocation().add(0, 1.2, 0).add(out);
                // Starts off heading outwards and bends round to the mob.
                Vector heading = out.clone().normalize();
                Location at = from.clone();
                combat.repeat(40, tick -> {
                    if (!mob.isValid() || mob.isDead() || mob.getWorld() != at.getWorld() || !playing(player)) {
                        return false;
                    }
                    for (int step = 0; step < 3; step++) {
                        Vector to = middle(mob).toVector().subtract(at.toVector());
                        if (to.length() < mob.getWidth() / 2 + 0.6) {
                            combat.hurt(player, mob, 22);
                            return false;
                        }
                        double pull = 0.08 + tick * 0.02;
                        heading.add(to.normalize().multiply(pull)).normalize();
                        at.add(heading.clone().multiply(0.3));
                        dust(at, colours[index], 1, 0);
                    }
                    return true;
                });
            });
        }
    }

    // Legendary.

    private void bulwark(Player player) {
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        DamageSets.heal(player, (max == null ? 20 : max.getValue()) * 0.5);
        sound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 0.6f);
        combat.repeat(30, tick -> {
            if (!playing(player)) {
                return false;
            }
            if (tick % 3 == 0) {
                for (double h = 0; h <= 2.4; h += 0.6) {
                    ring(player.getLocation().add(0, h - 0.3, 0), 1.6, 0x9A9A9A);
                }
            }
            if (tick == 29) {
                shockwave(player.getLocation(), 6, 0x9A9A9A, 0xC9D1D9);
                hurtAll(player, player.getLocation(), 6, 330);
            }
            return true;
        });
    }

    private void warden(Player player) {
        Location eye = player.getEyeLocation().subtract(0, 0.25, 0);
        sound(eye, Sound.ENTITY_WARDEN_SONIC_CHARGE, 1.5f);
        beam(eye, eye.getDirection().normalize(), 20, 0x0E5A66, 1.2)
                .forEach(mob -> combat.hurt(player, mob, 230));
        combat.later(10, () -> {
            if (!playing(player)) {
                return;
            }
            Location at = player.getEyeLocation().subtract(0, 0.25, 0);
            Vector direction = at.getDirection().normalize();
            for (double along = 1; along < 20; along += 2) {
                at.getWorld().spawnParticle(Particle.SONIC_BOOM, at.clone().add(direction.clone().multiply(along)), 1);
            }
            sound(at, Sound.ENTITY_WARDEN_SONIC_BOOM, 1f);
            beam(at, direction, 20, 0x19D3C5, 1.6).forEach(mob -> combat.hurt(player, mob, 120));
        });
    }

    private void crush(Player player) {
        Vector side = DamageSets.turn(facing(player), 90);
        for (Mob mob : combat.mobs(player.getLocation(), 10)) {
            sound(mob.getLocation(), Sound.BLOCK_STONE_PLACE, 0.5f);
            combat.repeat(21, tick -> {
                if (!mob.isValid() || mob.isDead()) {
                    return false;
                }
                // They wait for a moment, then close in.
                double gap = mob.getWidth() / 2 + (tick < 14 ? 1.6 : 1.6 * (20 - tick) / 6.0);
                Vector along = DamageSets.turn(side, 90);
                double half = Math.max(0.5, mob.getWidth() / 2);
                if (tick % 2 == 0 || tick >= 14) {
                    for (int way : new int[] {-1, 1}) {
                        for (double w = -half; w <= half; w += 0.35) {
                            for (double h = 0; h <= mob.getHeight(); h += 0.35) {
                                dust(mob.getLocation().add(side.clone().multiply(way * gap))
                                        .add(along.clone().multiply(w)).add(0, h, 0), 0x96665A, 1, 0);
                            }
                        }
                    }
                }
                if (tick == 20) {
                    combat.hurt(player, mob, 370);
                    sound(mob.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.8f);
                }
                return true;
            });
        }
    }

    private void breath(Player player) {
        combat.repeat(200, tick -> {
            if (!playing(player) || !Abilities.worn(player).equals("tank_dragonscale")) {
                return false;
            }
            Location mouth = player.getEyeLocation().subtract(0, 0.3, 0);
            Vector look = mouth.getDirection().normalize();
            ThreadLocalRandom random = ThreadLocalRandom.current();
            for (int i = 0; i < 25; i++) {
                Vector way = DamageSets.turn(look, random.nextDouble(-45, 45));
                way.setY(way.getY() + random.nextDouble(-0.2, 0.2));
                mouth.getWorld().spawnParticle(Particle.FLAME, mouth.clone().add(look), 0,
                        way.getX(), way.getY(), way.getZ(), random.nextDouble(0.4, 0.8));
            }
            if (tick % 20 == 0) {
                sound(mouth, Sound.ENTITY_BLAZE_SHOOT, 0.5f);
                for (Mob mob : combat.mobs(player.getLocation(), 10)) {
                    Vector to = middle(mob).toVector().subtract(mouth.toVector());
                    Vector flat = to.clone().setY(0);
                    boolean inCone = flat.length() < 1.5 || facing(player).angle(flat) <= Math.toRadians(45);
                    if (inCone && player.hasLineOfSight(mob)) {
                        combat.hurt(player, mob, 39);
                    }
                }
            }
            return true;
        });
    }

    // The charged smash.

    private void charging(Player player, int held) {
        if (held % 4 != 0) {
            return;
        }
        double charge = Math.min(100, held) / 100.0;
        ring(player.getLocation(), 0.8 + charge * 1.5, held % 8 == 0 ? 0x9FD6E8 : 0xE58FD0);
        if (held % 20 == 0 && held > 0) {
            sound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f + held / 100f);
        }
    }

    private void release(Player player, int held) {
        double seconds = Math.min(100, held) / 20.0;
        String worn = Abilities.worn(player);
        readyAt.put(worn + " " + player.getUniqueId(), now() + Enchants.armourCooldown(player, SETS.get(worn).cooldown() * 20));
        player.sendActionBar(Component.text("Crystal Crash!", NamedTextColor.GOLD));
        double damage = 80 * seconds;
        int range = (int) Math.max(2, Math.round(2 * seconds));
        leapSlam(player, 2 * seconds, 0x5FD3D8, () -> {
            Location centre = player.getLocation();
            shockwave(centre, range, 0x9FD6E8, 0xE58FD0, 0x9B59D0);
            hurtAll(player, centre, range, damage);
            int[] colours = {0x9FD6E8, 0xE58FD0, 0x9B59D0};
            ThreadLocalRandom random = ThreadLocalRandom.current();
            List<Location> crystals = new ArrayList<>();
            for (int i = 0; i < range * 3; i++) {
                crystals.add(centre.clone().add(DamageSets.turn(new Vector(0, 0, random.nextDouble(1, range + 0.5)),
                        random.nextDouble(360))));
            }
            combat.repeat(12, tick -> {
                double height = Math.min(tick + 1, 8) * 0.25;
                for (int i = 0; i < crystals.size(); i++) {
                    for (double h = 0; h < height; h += 0.3) {
                        dust(crystals.get(i).clone().add(0, h, 0), colours[i % 3], 1, 0.05);
                    }
                }
                return true;
            });
        });
    }

    // Mythic and fabled.

    private void blackHole(Player player) {
        Location centre = player.getLocation().add(facing(player).multiply(4)).add(0, 2, 0);
        if (!centre.getBlock().isPassable()) {
            centre.setX(player.getLocation().getX());
            centre.setZ(player.getLocation().getZ());
        }
        sound(centre, Sound.BLOCK_PORTAL_TRIGGER, 0.6f);
        combat.repeat(250, tick -> {
            if (!playing(player) || player.getWorld() != centre.getWorld()) {
                return false;
            }
            if (tick % 2 == 0) {
                ball(centre, 1.2, 0x050308);
                big(centre, 0x08112B, 20, 0.4);
                for (int i = 0; i < 6; i++) {
                    double radius = 4 - (tick % 20) * 0.15;
                    dust(centre.clone().add(DamageSets.turn(new Vector(0, 0, radius), i * 60 + tick * 9)),
                            0x4B1680, 2, 0.1);
                }
            }
            List<Mob> caught = combat.mobs(centre, 20);
            for (Mob mob : caught) {
                Vector to = centre.toVector().subtract(middle(mob).toVector());
                if (to.length() > 1) {
                    mob.setVelocity(to.normalize().multiply(0.45));
                } else {
                    mob.setVelocity(new Vector(0, 0.02, 0));
                }
                // Twelve full seconds and a last half.
                if (tick % 20 == 19) {
                    combat.hurt(player, mob, 48);
                } else if (tick == 249) {
                    combat.hurt(player, mob, 24);
                }
            }
            return true;
        });
    }

    private void juggernaut(Player player) {
        Vector forward = facing(player);
        List<Location> trail = new ArrayList<>();
        combat.noFall(player, 80);
        sound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.6f);
        combat.repeat(30, tick -> {
            if (!playing(player)) {
                return false;
            }
            Location here = player.getLocation();
            trail.add(here);
            big(here.clone().add(0, 1, 0), 0xD9360B, 12, 0.4);
            Location ahead = here.clone().add(forward.clone().multiply(1.3));
            List<Mob> found = combat.mobs(ahead, 1.2);
            // A step up to the knees is not a wall.
            boolean wall = !ahead.clone().add(0, 1.2, 0).getBlock().isPassable();
            if (!found.isEmpty() || wall || tick == 29) {
                found.forEach(mob -> combat.hurt(player, mob, 500));
                player.setVelocity(new Vector(0, 0.15, 0));
                here.getWorld().spawnParticle(Particle.EXPLOSION, ahead.clone().add(0, 1, 0), 3, 0.5, 0.5, 0.5, 0);
                sound(here, Sound.ENTITY_GENERIC_EXPLODE, 0.8f);
                burningTrail(player, trail);
                return false;
            }
            player.setVelocity(forward.clone().multiply(1.1).setY(player.getVelocity().getY() * 0.5));
            return true;
        });
    }

    private void burningTrail(Player player, List<Location> trail) {
        combat.repeat(100, tick -> {
            if (!player.isOnline()) {
                return false;
            }
            if (tick % 4 == 0) {
                for (Location at : trail) {
                    at.getWorld().spawnParticle(Particle.FLAME, at.clone().add(0, 0.2, 0), 4, 0.4, 0.05, 0.4, 0.01);
                }
            }
            if (tick % 20 == 19) {
                Set<Mob> burning = new HashSet<>();
                trail.forEach(at -> burning.addAll(combat.mobs(at, 1.2)));
                burning.forEach(mob -> combat.hurt(player, mob, 26));
            }
            return true;
        });
    }

    private void voidSlam(Player player) {
        leapSlam(player, 10, 0x160826, () -> {
            Location centre = player.getLocation();
            shockwave(centre, 8, 0x160826, 0x050308, 0x2A0E3F);
            for (Mob mob : combat.mobs(centre, 8)) {
                combat.hurt(player, mob, 660);
                mob.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 100, 0));
                mob.setTarget(null);
                combat.repeat(100, tick -> {
                    if (!mob.isValid() || mob.isDead()) {
                        return false;
                    }
                    if (tick % 4 == 0) {
                        big(mob.getEyeLocation(), 0x050308, 10, 0.3);
                    }
                    return true;
                });
            }
        });
    }

    private void sentinel(Player player, String worn) {
        UUID id = player.getUniqueId();
        if (now() < swipeReady.getOrDefault(id, 0)) {
            return;
        }
        swipeReady.put(id, now() + 10);
        int count = swipes.merge(id, 1, Integer::sum);
        int side = count % 2 == 1 ? 1 : -1;
        Vector forward = facing(player);
        Set<UUID> done = new HashSet<>();
        sound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, side > 0 ? 0.6f : 0.75f);
        combat.repeat(6, tick -> {
            if (!playing(player)) {
                return false;
            }
            for (int part = 0; part < 5; part++) {
                double angle = side * (-90 + (tick + part / 5.0) * 30);
                Vector way = DamageSets.turn(forward, angle);
                for (double reach = 2; reach <= 6; reach += 0.5) {
                    dust(player.getLocation().add(0, 1.1, 0).add(way.clone().multiply(reach)), 0xE6CF7A, 1, 0.02);
                }
            }
            // The half circle in front, reached as the blade comes round.
            for (Mob mob : combat.mobs(player.getLocation(), 6)) {
                Vector to = mob.getLocation().toVector().subtract(player.getLocation().toVector()).setY(0);
                if ((to.length() < 1.2 || forward.angle(to) <= Math.toRadians(95)) && player.hasLineOfSight(mob)
                        && done.add(mob.getUniqueId())) {
                    combat.hurt(player, mob, 69);
                }
            }
            return true;
        });
        if (count >= SWIPES) {
            swipes.remove(id);
            readyAt.put(worn + " " + id, now() + Enchants.armourCooldown(player, SETS.get(worn).cooldown() * 20));
        } else {
            player.sendActionBar(Component.text("Swipe " + count + " of " + SWIPES, NamedTextColor.GOLD));
        }
    }

    private void stomp(Player player, Mob mob) {
        Location spot = mob.getLocation();
        sound(spot, Sound.ENTITY_RAVAGER_ROAR, 0.5f);
        combat.repeat(14, tick -> {
            double height = 11 - tick * 0.8;
            // The leg, then the foot with three claws.
            for (double h = 1; h <= 4; h += 0.6) {
                ring(spot.clone().add(0, height + h, 0), 1.3, 0x1F5C45);
            }
            for (double radius = 0.6; radius <= 2.6; radius += 0.7) {
                ring(spot.clone().add(0, height, 0), radius, radius > 2 ? 0x5B4A2F : 0x3F7A45);
            }
            for (int claw = -1; claw <= 1; claw++) {
                big(spot.clone().add(DamageSets.turn(new Vector(0, 0, 3), claw * 35)).add(0, height, 0),
                        0xC8AD8A, 6, 0.2);
            }
            if (tick < 13) {
                return true;
            }
            sound(spot, Sound.ENTITY_GENERIC_EXPLODE, 0.5f);
            shockwave(spot, 6, 0x3F7A45, 0x6B4A2F);
            cracks(spot);
            if (playing(player) && player.getWorld() == spot.getWorld()) {
                for (Mob hit : combat.mobs(spot, 6)) {
                    combat.hurt(player, hit, 720);
                    hit.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 2));
                }
            }
            return false;
        });
    }

    /** Jagged lines across the ground, which fade after five seconds. */
    private void cracks(Location centre) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<Location> points = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            Location at = centre.clone().add(0, 0.15, 0);
            Vector way = DamageSets.turn(new Vector(0, 0, 0.35), i * 51);
            for (int step = 0; step < 17; step++) {
                way = DamageSets.turn(way, random.nextDouble(-35, 35));
                points.add(at.add(way).clone());
            }
        }
        combat.repeat(100, tick -> {
            if (tick % 8 == 0) {
                points.forEach(point -> dust(point, 0x241A10, 1, 0.02));
            }
            return true;
        });
    }

    private void storm(Player player) {
        sound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f);
        combat.repeat(200, tick -> {
            if (!playing(player) || !Abilities.worn(player).equals("tank_mountain_king")) {
                return false;
            }
            Location centre = player.getLocation();
            // Ice, fire, earth and water, each a band spinning at its own height and width.
            int[] colours = {0x9FD6E8, 0xFF6A1F, 0x7A5A33, 0x2F6FE0};
            for (int element = 0; element < 4; element++) {
                double radius = 3 + element * 2.2;
                for (int i = 0; i < 5; i++) {
                    double angle = tick * (14 - element * 2) + i * 72 + element * 40;
                    Location at = centre.clone().add(DamageSets.turn(new Vector(0, 0, radius), angle))
                            .add(0, 0.5 + element * 0.6 + Math.sin((tick + i * 7) / 5.0), 0);
                    big(at, colours[element], 3, 0.25);
                }
            }
            if (tick % 3 == 0) {
                centre.getWorld().spawnParticle(Particle.FLAME, centre.clone().add(0, 1, 0), 15, 4, 1, 4, 0.02);
                centre.getWorld().spawnParticle(Particle.SNOWFLAKE, centre.clone().add(0, 1, 0), 15, 4, 1, 4, 0.02);
                centre.getWorld().spawnParticle(Particle.SPLASH, centre.clone().add(0, 1, 0), 20, 4, 1, 4);
            }
            List<Mob> caught = combat.mobs(centre, 10);
            if (tick % 4 == 0) {
                for (Mob mob : caught) {
                    Vector out = DamageSets.flat(mob.getLocation().toVector().subtract(centre.toVector()));
                    mob.setVelocity(DamageSets.turn(out, 90).multiply(0.45).setY(0.12));
                }
            }
            if (tick % 20 == 0) {
                sound(centre, Sound.ENTITY_BREEZE_WIND_BURST, 0.6f);
                caught.forEach(mob -> combat.hurt(player, mob, 120));
            }
            return true;
        });
    }
}
