package dev.summoners;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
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
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Container;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The particle swords, axes, hammers and spears. The game's own attack is replaced: left-click hits every
 * mob in the weapon's shape, and some weapons have more attacks on right-click and held right-click.
 */
final class Melee implements Listener, Runnable {

    enum Kind {
        SWORD("Sword", Material.NETHERITE_SWORD, null, 0.6),
        AXE("Axe", Material.NETHERITE_SWORD, "netherite_axe", 1.0),
        HAMMER("Hammer", Material.NETHERITE_SWORD, "mace", 2.0),
        SPEAR("Spear", Material.NETHERITE_SWORD, "netherite_spear", 0.8);

        final String label;
        /** A sword underneath, so that the game's own mace, axe and spear moves do not get in the way. */
        final Material material;
        final String model;
        final double seconds;

        Kind(String label, Material material, String model, double seconds) {
            this.label = label;
            this.material = material;
            this.model = model;
            this.seconds = seconds;
        }
    }

    /** A right-click or held right-click attack. */
    enum Move {
        NONE, STAB, DOUBLE_SLASH, STRIKE, THROW, SPIN, WAVE, ROCK, AXE_THROW, QUAKE, LEAP, CHARGE, RAIN
    }

    static final class Weapon {
        final String name;
        final Kind kind;
        final int tier;
        final double damage;
        final int colour;
        /** Reach of the left-click attack, or the radius of a hammer's slam. */
        double reach;
        Move tap = Move.NONE;
        Move hold = Move.NONE;
        /** Damage of the held attack. */
        double heavy;
        final List<Bows.OnHit> effects = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
        boolean knockback;
        boolean pull;
        boolean launch;
        boolean vortex;
        boolean rocks;
        boolean firePatch;
        boolean spark;
        boolean guard;
        double bleed;
        double stun;
        double extraChance;
        double extraFactor = 1;
        int everyNth;
        double twice;
        double heal;
        double healWait;
        double killHeal;
        int killCoins;
        double blast;
        double blastDamage;
        boolean lightning;
        double thrownBonus = 1;

        Weapon(String name, Kind kind, int tier, double damage, int colour) {
            this.name = name;
            this.kind = kind;
            this.tier = tier;
            this.damage = damage;
            this.colour = colour;
        }

        Weapon reach(double blocks) {
            reach = blocks;
            return this;
        }

        Weapon moves(Move tapped, Move held, double heavyDamage) {
            tap = tapped;
            hold = held;
            heavy = heavyDamage;
            return this;
        }

        Weapon on(Bows.Effect effect, double damagePerSecond, double seconds) {
            effects.add(new Bows.OnHit(effect, damagePerSecond, seconds));
            return this;
        }

        Weapon note(String text) {
            notes.add(text);
            return this;
        }
    }

    private static final Map<String, Weapon> WEAPONS = new LinkedHashMap<>();
    private static final int HOLD_TICKS = 16;
    /** Held right-clicks arrive every 4 ticks. A longer gap than this means the button was let go. */
    private static final int LET_GO = 6;
    private static final int SPECIAL_SECONDS = 20;

    private static Weapon add(Kind kind, String name, int tier, double damage, int colour) {
        Weapon weapon = new Weapon(name, kind, tier, damage, colour);
        WEAPONS.put(Catalogue.slug(kind.label) + "_" + Catalogue.slug(name), weapon);
        return weapon;
    }

    private static Weapon sword(String name, int tier, double damage, int colour) {
        Weapon weapon = add(Kind.SWORD, name, tier, damage, colour).reach(3);
        if (tier == 3 || tier == 4) {
            weapon.tap = Move.STAB;
        } else if (tier >= 5) {
            weapon.reach(5).tap = Move.DOUBLE_SLASH;
        }
        return weapon;
    }

    private static Weapon axe(String name, int tier, double damage, int colour) {
        Weapon weapon = add(Kind.AXE, name, tier, damage, colour).reach(3);
        if (tier >= 3) {
            weapon.tap = Move.STRIKE;
        }
        if (tier >= 5) {
            weapon.hold = Move.SPIN;
            weapon.heavy = damage * 3;
        }
        return weapon;
    }

    private static Weapon hammer(String name, int tier, double damage, int colour) {
        Weapon weapon = add(Kind.HAMMER, name, tier, damage, colour).reach(tier >= 5 ? 3.5 : 2.5);
        if (tier >= 3) {
            weapon.tap = Move.THROW;
        }
        if (tier == 5) {
            weapon.hold = Move.QUAKE;
            weapon.heavy = damage * 2;
        } else if (tier >= 6) {
            weapon.hold = Move.LEAP;
            weapon.heavy = damage * 3;
        }
        return weapon;
    }

    private static Weapon spear(String name, int tier, double damage, int colour) {
        Weapon weapon = add(Kind.SPEAR, name, tier, damage, colour).reach(5);
        if (tier >= 3) {
            weapon.tap = Move.THROW;
        }
        if (tier == 5 || tier == 6) {
            weapon.hold = Move.CHARGE;
            weapon.heavy = damage * 3;
        }
        return weapon;
    }

    static {
        Bows.Effect poison = Bows.Effect.POISON;
        Bows.Effect burning = Bows.Effect.BURNING;
        Bows.Effect wither = Bows.Effect.WITHERING;
        Bows.Effect freeze = Bows.Effect.FREEZING;
        Bows.Effect blind = Bows.Effect.BLINDNESS;
        Bows.Effect bleed = Bows.Effect.BLEEDING;
        Weapon w;

        sword("Mossy Shiv", 1, 5, 0x6A8F3C);
        w = sword("Cave Cutlass", 1, 6, 0x8A8A8A).reach(3.5).note("5% chance of bleeding, 3 a second for 4s");
        w.bleed = 5;
        w = sword("Goblin Cleaver", 2, 8, 0x5E7D35).reach(3.5).note("Kills with it drop 10 extra coins");
        w.killCoins = 10;
        sword("Bone Sabre", 2, 10, 0xDCD3BC).note("Knocks mobs back").knockback = true;
        sword("Venom Fang Blade", 3, 13, 0x4B2A63).on(poison, 5, 4);
        sword("Frostbite Edge", 3, 16, 0x9FD6E8).on(freeze, 0, 1.5);
        w = sword("Crypt Reaver", 4, 20, 0x3F4A5C).note("Heals half a heart on every kill");
        w.killHeal = 1;
        sword("Magma Brand", 4, 25, 0xB8400F).on(burning, 8, 4);
        sword("Dread Edge", 5, 32, 0x141217).moves(Move.DOUBLE_SLASH, Move.SPIN, 96)
                .on(blind, 0, 3).on(wither, 12, 4);
        w = sword("Wyrmslayer", 5, 40, 0x6E1423).moves(Move.DOUBLE_SLASH, Move.SPIN, 120).on(burning, 15, 4)
                .note("Heals half a heart on hit, at most every 2s");
        w.heal = 1;
        w.healWait = 2;
        sword("Void Render", 6, 50, 0x4B1680).moves(Move.DOUBLE_SLASH, Move.WAVE, 150)
                .on(blind, 0, 3).on(wither, 20, 5);
        w = sword("Titan's Oath", 6, 64, 0x596273).moves(Move.DOUBLE_SLASH, Move.WAVE, 192)
                .note("Knocks mobs back; 10% of hits deal double damage");
        w.knockback = true;
        w.extraChance = 10;
        w.extraFactor = 2;
        sword("Worldsplitter", 7, 80, 0x19D3C5).moves(Move.DOUBLE_SLASH, Move.ROCK, 400);

        axe("Flint Hatchet", 1, 8, 0x4A4A4A);
        w = axe("Rootchopper", 1, 9, 0x5B7A3A).note("15% chance of 50% extra damage");
        w.extraChance = 15;
        w.extraFactor = 1.5;
        w = axe("Raider's Axe", 2, 12, 0x7D3F2C).note("Heals half a heart on hit, at most every 3s");
        w.heal = 1;
        w.healWait = 3;
        axe("Crabclaw Axe", 2, 15, 0xC2603A).note("Pulls mobs towards you").pull = true;
        axe("Trollhide Splitter", 3, 20, 0x6F8F5A).on(blind, 0, 2);
        w = axe("Bloodbite", 3, 24, 0x8A0F14).note("Heals half a heart on hit, at most every 2s");
        w.heal = 1;
        w.healWait = 2;
        axe("Minotaur's Labrys", 4, 30, 0x5A321F).moves(Move.STRIKE, Move.AXE_THROW, 45);
        w = axe("Soulharvester", 4, 38, 0x16303D).on(blind, 0, 3)
                .note("Heals half a heart on hit, at most every 2s");
        w.heal = 1;
        w.healWait = 2;
        w = axe("Hydra's Bite", 5, 48, 0x0F5B53).note("15% chance to swipe twice; 10% chance of double damage");
        w.twice = 15;
        w.extraChance = 10;
        w.extraFactor = 2;
        axe("Dragonscale Axe", 5, 60, 0x7A1320).on(burning, 12, 4);
        w = axe("Abyss Headsman", 6, 75, 0x08112B).on(bleed, 18, 4).note("Every 5th swing deals double damage");
        w.everyNth = 5;
        w = axe("Infernal Greataxe", 6, 96, 0xC11B0C).on(burning, 20, 4)
                .note("10% chance of a small explosion for 96");
        w.blast = 10;
        w.blastDamage = 96;
        w = axe("Ragnarok's Edge", 7, 120, 0x19D3C5).on(burning, 28, 4)
                .note("10% chance of lightning and an explosion for 180");
        w.blast = 10;
        w.blastDamage = 180;
        w.lightning = true;

        hammer("Stone Mallet", 1, 15, 0x8A8A8A);
        hammer("Mudcrusher", 1, 18, 0x6B4A2F).on(Bows.Effect.SLOWNESS, 0, 3);
        hammer("Boulder Maul", 2, 24, 0x5C5F63).note("Knocks mobs back").knockback = true;
        w = hammer("Ogre Knocker", 2, 30, 0x9C7445).note("Stuns for 1s");
        w.stun = 100;
        hammer("Iron Pounder", 3, 39, 0xD8D3CB).note("Take 10% less damage while holding it").guard = true;
        hammer("Frostshatter", 3, 48, 0xA9DCF0).on(freeze, 0, 1.5);
        hammer("Cyclops Maul", 4, 60, 0xA8765A).on(blind, 0, 3);
        hammer("Tombquake", 4, 75, 0xB59B66).on(wither, 15, 4);
        w = hammer("Granite Sledge", 5, 96, 0x96665A).note("Stuns for 1s and knocks back");
        w.stun = 100;
        w.knockback = true;
        hammer("Behemoth's Fist", 5, 120, 0x4A4650).note("Launches mobs into the air").launch = true;
        w = hammer("Molten Warhammer", 6, 150, 0xD9360B).on(burning, 30, 4).note("Leaves fire where it lands");
        w.firePatch = true;
        hammer("Voidfall Maul", 6, 192, 0x160826).note("Pulls mobs inwards before hitting").vortex = true;
        hammer("Mountain's Wrath", 7, 240, 0x19D3C5).note("3 falling rocks around the slam, 60 each").rocks = true;

        spear("Sharpened Stick", 1, 6, 0x6B4A2F);
        w = spear("Bonetip Spear", 1, 7, 0xDCD3BC).note("10% chance of bleeding, 3 a second for 4s");
        w.bleed = 10;
        spear("Copper Pike", 2, 10, 0xB86B3C).note("10% chance to spark to a second mob for half damage").spark = true;
        w = spear("Stalactite Lance", 2, 12, 0x8A6A5A).note("15% chance to stun for 1s");
        w.stun = 15;
        spear("Serpent Fang", 3, 16, 0x2F8F3A).on(poison, 6, 4);
        spear("Crystal Javelin", 3, 19, 0x5FD3D8).note("Thrown hits deal 25% extra damage").thrownBonus = 1.25;
        spear("Basilisk Spine", 4, 24, 0x24583A).on(freeze, 0, 1.5);
        w = spear("Runic Glaive", 4, 30, 0x32377A).note("Every 4th attack deals double damage");
        w.everyNth = 4;
        w = spear("Thunderlance", 5, 38, 0xF0D12E).note("10% chance of a lightning strike for 38 extra");
        w.blast = 10;
        w.blastDamage = 38;
        w.lightning = true;
        w = spear("Lich's Pike", 5, 48, 0x1E2A55).on(wither, 14, 4)
                .note("Heals half a heart on hit, at most every 2s");
        w.heal = 1;
        w.healWait = 2;
        w = spear("Phoenix Lance", 6, 60, 0xF2661B).on(burning, 20, 4)
                .note("Heals half a heart on hit, at most every 2s");
        w.heal = 1;
        w.healWait = 2;
        spear("Umbral Trident", 6, 77, 0x2A0E3F).on(blind, 0, 3).on(wither, 22, 4);
        w = spear("Skyrender", 7, 96, 0x19D3C5).moves(Move.THROW, Move.RAIN, 400)
                .note("15% chance of a lightning strike for 96 extra");
        w.blast = 15;
        w.blastDamage = 96;
        w.lightning = true;
    }

    // Items.

    /** The rarity of a melee weapon, 1 to 7, or 0 if there is no such weapon. */
    static int tier(String id) {
        Weapon weapon = WEAPONS.get(id);
        return weapon == null ? 0 : weapon.tier;
    }

    /** The model this weapon's kind uses in place of its item's own, or null. */
    static String model(String id) {
        Weapon weapon = WEAPONS.get(id);
        return weapon == null ? null : weapon.kind.model;
    }

    static String name(String id) {
        return WEAPONS.get(id).name;
    }

    /** The weapons of one kind for /allgear, weakest first. */
    static List<ItemStack> items(Kind kind) {
        List<ItemStack> items = new ArrayList<>();
        WEAPONS.forEach((id, weapon) -> {
            if (weapon.kind != kind) {
                return;
            }
            ItemStack stack = new ItemStack(kind.material);
            ItemMeta meta = stack.getItemMeta();
            if (kind.model != null) {
                meta.setItemModel(NamespacedKey.minecraft(kind.model));
            }
            // Replaces the sword's own damage, and makes the recharge marker match the weapon's speed.
            meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                    new NamespacedKey("summoners", id + "_speed"), 1 / kind.seconds - 4,
                    AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
            List<String> lines = new ArrayList<>();
            lines.add(number(weapon.damage) + " damage, every " + number(kind.seconds) + "s");
            lines.add("Left-click: " + switch (kind) {
                case SWORD -> "swipe, " + number(weapon.reach) + " blocks";
                case AXE -> "wide swipe, 3 blocks";
                case HAMMER -> "ground slam, " + number(weapon.reach) + " block radius";
                case SPEAR -> "thrust, 5 blocks";
            });
            if (weapon.tap != Move.NONE) {
                lines.add("Right-click: " + describe(weapon, weapon.tap));
            }
            if (weapon.hold != Move.NONE) {
                lines.add("Hold right-click: " + describe(weapon, weapon.hold));
            }
            for (Bows.OnHit hit : weapon.effects) {
                lines.add(Bows.describe(hit));
            }
            lines.addAll(weapon.notes);
            Catalogue.finish(stack, meta, id, weapon.name, String.format("%06X", weapon.colour), weapon.tier,
                    lines.toArray(String[]::new));
            items.add(stack);
        });
        return items;
    }

    private static String describe(Weapon weapon, Move move) {
        return switch (move) {
            case STAB -> "stab, " + number(weapon.damage * 1.2);
            case DOUBLE_SLASH -> "double slash, 2 x " + number(Math.round(weapon.damage * 0.66));
            case STRIKE -> "vertical strike, " + number(weapon.damage * 1.5) + " (3s)";
            case THROW -> weapon.kind == Kind.HAMMER
                    ? "throw, " + number(Math.round(weapon.damage * 0.75)) + " out and back (4s)"
                    : "throw, " + number(weapon.damage * weapon.thrownBonus) + " (4s)";
            case SPIN -> "full circle, " + number(weapon.heavy) + " (20s)";
            case WAVE -> "wave, " + number(weapon.heavy) + " (20s)";
            case ROCK -> "giant rock on the closest mob, " + number(weapon.heavy) + " (20s)";
            case AXE_THROW -> "throw the axe, " + number(weapon.heavy) + " (6s)";
            case QUAKE -> "earthquake, " + number(weapon.heavy) + " (20s)";
            case LEAP -> "leap and crash, " + number(weapon.heavy) + " (20s)";
            case CHARGE -> "charge, " + number(weapon.heavy) + " (20s)";
            case RAIN -> "spear rain on the closest mob, " + number(weapon.heavy) + " (20s)";
            case NONE -> "";
        };
    }

    private static String number(double value) {
        double rounded = Math.round(value * 10) / 10.0;
        return rounded == Math.rint(rounded) ? Long.toString((long) rounded) : Double.toString(rounded);
    }

    // State.

    private static final class Press {
        String id;
        int first;
        int last;
        boolean done;
    }

    private static final class Thrown {
        Player owner;
        Weapon weapon;
        ItemDisplay display;
        Location at;
        Vector direction;
        double range;
        double flown;
        double damage;
        boolean comesBack;
        boolean returning;
        int age;
        final Set<UUID> hit = new HashSet<>();
    }

    private final DamageSets combat;
    private final Economy economy;
    private final Bows bows;
    private final Map<UUID, Double> basicReady = new HashMap<>();
    /** When each right-click attack is next ready, by move and player. */
    private final Map<String, Integer> ready = new HashMap<>();
    private final Map<UUID, Integer> healReady = new HashMap<>();
    private final Map<UUID, Press> presses = new HashMap<>();
    private final Map<UUID, Thrown> thrown = new HashMap<>();
    private final Map<UUID, Integer> swings = new HashMap<>();

    Melee(DamageSets combat, Economy economy, Bows bows) {
        this.combat = combat;
        this.economy = economy;
        this.bows = bows;
    }

    private static int now() {
        return Bukkit.getCurrentTick();
    }

    private static boolean chance(double percent) {
        return ThreadLocalRandom.current().nextDouble(100) < percent;
    }

    private static String idOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return "";
        }
        return stack.getItemMeta().getPersistentDataContainer()
                .getOrDefault(Catalogue.ID_KEY, PersistentDataType.STRING, "");
    }

    private static Weapon held(Player player) {
        return WEAPONS.get(idOf(player.getInventory().getItemInMainHand()));
    }

    private static boolean usable(Player player) {
        return DamageSets.playing(player) && player.getGameMode() != GameMode.SPECTATOR;
    }

    // Input.

    @EventHandler
    public void onSwingAir(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (event.getHand() != EquipmentSlot.HAND
                || action != Action.LEFT_CLICK_AIR && action != Action.LEFT_CLICK_BLOCK) {
            return;
        }
        Weapon weapon = held(event.getPlayer());
        if (weapon != null) {
            basic(event.getPlayer(), weapon);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(PrePlayerAttackEntityEvent event) {
        Weapon weapon = held(event.getPlayer());
        if (weapon != null && !(event.getAttacked() instanceof Player)) {
            event.setCancelled(true);
            // Item frames, paintings and the like are left alone; mobs are hit by the weapon's shape.
            basic(event.getPlayer(), weapon);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !event.getAction().isRightClick()
                || event.useItemInHand() == Event.Result.DENY) {
            return;
        }
        Player player = event.getPlayer();
        if (held(player) == null) {
            return;
        }
        if (event.getClickedBlock() != null && !player.isSneaking()
                && event.getClickedBlock().getState() instanceof Container) {
            return;
        }
        press(player);
    }

    /** Right-clicking a mob up close does not count as using the item, so it is handled too. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onUseOnMob(PlayerInteractEntityEvent event) {
        if (event.getHand() == EquipmentSlot.HAND && event.getRightClicked() instanceof Mob) {
            press(event.getPlayer());
        }
    }

    private void press(Player player) {
        Weapon weapon = held(player);
        // Sneaking with a full armour set is how set abilities are used.
        if (weapon == null || !usable(player) || player.isSneaking() && !Abilities.worn(player).isEmpty()) {
            return;
        }
        if (weapon.tap == Move.NONE && weapon.hold == Move.NONE) {
            return;
        }
        String id = idOf(player.getInventory().getItemInMainHand());
        int now = now();
        Press press = presses.get(player.getUniqueId());
        if (press == null || !press.id.equals(id) || now - press.last > LET_GO) {
            press = new Press();
            press.id = id;
            press.first = now;
            presses.put(player.getUniqueId(), press);
        }
        press.last = now;
        if (weapon.hold == Move.NONE) {
            // Nothing to hold for, so it happens at once and repeats while held.
            perform(player, weapon, weapon.tap);
            press.done = true;
        } else if (!press.done && now - press.first >= HOLD_TICKS) {
            press.done = true;
            perform(player, weapon, weapon.hold);
        }
    }

    @Override
    public void run() {
        int now = now();
        for (UUID id : List.copyOf(presses.keySet())) {
            Press press = presses.get(id);
            if (now - press.last <= LET_GO) {
                continue;
            }
            presses.remove(id);
            Player player = Bukkit.getPlayer(id);
            // Let go before the held attack started: it was a click.
            if (!press.done && player != null && usable(player)
                    && idOf(player.getInventory().getItemInMainHand()).equals(press.id)) {
                Weapon weapon = WEAPONS.get(press.id);
                perform(player, weapon, weapon.tap);
            }
        }
        for (UUID id : List.copyOf(thrown.keySet())) {
            fly(id, thrown.get(id));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        presses.remove(id);
        swings.remove(id);
        Thrown flying = thrown.remove(id);
        if (flying != null) {
            flying.display.remove();
        }
    }

    void shutdown() {
        thrown.values().forEach(flying -> flying.display.remove());
        thrown.clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            Weapon weapon = held(player);
            if (weapon != null && weapon.guard) {
                event.setDamage(event.getDamage() * 0.9);
            }
        }
    }

    // Attacks.

    private boolean away(Player player) {
        return thrown.containsKey(player.getUniqueId());
    }

    /** The armour's damage boost and Strength, as for an ordinary weapon. */
    private static double powered(Player player, double damage) {
        PotionEffect strength = player.getPotionEffect(PotionEffectType.STRENGTH);
        return damage * Bows.boost(player) * Enchants.keen(player) * Reforge.damage(player) + (strength == null ? 0 : 3 * (strength.getAmplifier() + 1));
    }

    private void basic(Player player, Weapon weapon) {
        if (!usable(player) || away(player)) {
            return;
        }
        int now = now();
        double next = basicReady.getOrDefault(player.getUniqueId(), 0.0);
        if (now < Math.floor(next)) {
            return;
        }
        double gap = weapon.kind.seconds * 20 / (SpeedSets.haste(player) * Enchants.speed(player) * Reforge.speed(player));
        basicReady.put(player.getUniqueId(), (now - next < 2 ? next : now) + gap);
        double damage = swung(player, weapon, weapon.damage);
        strikeBasic(player, weapon, damage);
        if (weapon.kind == Kind.HAMMER && chance(Reforge.smash(player))) {
            combat.later(8, () -> {
                if (usable(player) && held(player) == weapon) {
                    slam(player, weapon, damage);
                }
            });
        }
        if (weapon.kind == Kind.SPEAR && chance(Reforge.swipe(player))) {
            combat.later(4, () -> {
                if (usable(player) && held(player) == weapon) {
                    swipe(player, weapon, reach(player, 3.5), 110);
                    hitAll(player, weapon, inArc(player, reach(player, 3.5), 110), damage * 0.6);
                    sound(player, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.1f);
                }
            });
        }
        if (weapon.twice > 0 && chance(weapon.twice)) {
            combat.later(5, () -> {
                if (usable(player) && held(player) == weapon) {
                    strikeBasic(player, weapon, damage);
                }
            });
        }
    }

    /** Counts a swing and adds any bonus that goes with the whole swing. */
    private double swung(Player player, Weapon weapon, double damage) {
        if (weapon.everyNth > 0 && swings.merge(player.getUniqueId(), 1, Integer::sum) % weapon.everyNth == 0) {
            damage *= 2;
        }
        return damage;
    }

    private void strikeBasic(Player player, Weapon weapon, double damage) {
        switch (weapon.kind) {
            case SWORD -> {
                double range = reach(player, weapon.reach);
                double width = width(player, 90);
                swipe(player, weapon, range, width);
                hitAll(player, weapon, inArc(player, range, width), damage);
                sound(player, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.3f);
            }
            case AXE -> {
                double range = reach(player, weapon.reach);
                double width = width(player, 120);
                arc(player, weapon, range, width, 1.3, 1.5f);
                hitAll(player, weapon, inArc(player, range, width), damage);
                sound(player, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8f);
            }
            case SPEAR -> {
                double range = reach(player, weapon.reach);
                spearShape(player, weapon, range);
                hitAll(player, weapon, inLine(player, range, 1.0), damage);
                sound(player, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.3f);
            }
            case HAMMER -> slam(player, weapon, damage);
        }
    }

    private void slam(Player player, Weapon weapon, double damage) {
        Location centre = player.getLocation().add(DamageSets.flat(player.getLocation().getDirection()).multiply(2));
        double radius = weapon.reach + 0.3 * Enchants.level(player, Enchants.Type.SHOCKWAVE)
                + Reforge.reach(player);
        ring(centre, weapon.colour, radius, 2.0f);
        centre.getWorld().spawnParticle(Particle.EXPLOSION, centre.clone().add(0, 0.3, 0), 1);
        centre.getWorld().playSound(centre, Sound.ITEM_MACE_SMASH_GROUND, 1f, 0.9f);
        List<Mob> found = near(player, centre, radius);
        if (weapon.vortex) {
            for (Mob mob : found) {
                if (mob.hasAI()) {
                    mob.setVelocity(centre.toVector().subtract(mob.getLocation().toVector()).multiply(0.35).setY(0.2));
                }
            }
            ring(centre, weapon.colour, radius * 0.5, 1.5f);
        }
        combat.later(weapon.vortex ? 5 : 0, () -> {
            hitAll(player, weapon, weapon.vortex ? near(player, centre, radius) : found, damage);
            if (weapon.firePatch) {
                firePatch(player, centre, radius);
            }
            if (weapon.rocks) {
                for (int i = 0; i < 3; i++) {
                    Location spot = centre.clone().add(DamageSets.turn(new Vector(0, 0, radius), i * 120));
                    boulder(player, spot, weapon.colour, 0.8f,
                            () -> hurtAll(player, near(player, spot, 2), powered(player, 60)));
                }
            }
        });
    }

    private void perform(Player player, Weapon weapon, Move move) {
        if (move == Move.NONE || away(player)) {
            return;
        }
        boolean special = move == weapon.hold;
        // Stab and double slash share the left-click's wait.
        if (move == Move.STAB || move == Move.DOUBLE_SLASH) {
            int now = now();
            if (now < Math.floor(basicReady.getOrDefault(player.getUniqueId(), 0.0))) {
                return;
            }
            basicReady.put(player.getUniqueId(), now + weapon.kind.seconds * 20 / (SpeedSets.haste(player) * Enchants.speed(player) * Reforge.speed(player)));
        } else {
            int seconds = switch (move) {
                case STRIKE -> 3;
                case THROW -> 4;
                case AXE_THROW -> 6;
                default -> SPECIAL_SECONDS;
            };
            String key = (special ? "special " : move.name() + " ") + player.getUniqueId();
            int left = ready.getOrDefault(key, 0) - now();
            if (left > 0) {
                if (special) {
                    player.sendActionBar(Component.text("Ready in " + (left + 19) / 20 + "s.", NamedTextColor.YELLOW));
                }
                return;
            }
            // Attacks that need a mob are not used up if there is none.
            if ((move == Move.ROCK || move == Move.RAIN) && target(player) == null) {
                player.sendActionBar(Component.text("No mob in range.", NamedTextColor.YELLOW));
                return;
            }
            ready.put(key, now() + Enchants.cooldown(player, seconds * 20));
        }
        switch (move) {
            case STAB -> {
                double range = reach(player, 4.5);
                line(player, weapon, range, 1.2f);
                hitAll(player, weapon, inLine(player, range, 1.0), swung(player, weapon, weapon.damage * 1.2));
                sound(player, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.2f);
            }
            case DOUBLE_SLASH -> {
                slash(player, weapon, 1);
                combat.later(4, () -> {
                    if (usable(player) && held(player) == weapon) {
                        slash(player, weapon, -1);
                    }
                });
            }
            case STRIKE -> {
                Vector forward = DamageSets.flat(player.getLocation().getDirection());
                for (double angle = 80; angle >= -50; angle -= 8) {
                    double radians = Math.toRadians(angle);
                    Vector offset = forward.clone().multiply(Math.cos(radians) * 4).setY(Math.sin(radians) * 2.2);
                    dust(player.getLocation().add(0, 1.2, 0).add(offset), weapon.colour, 1.6f);
                }
                hitAll(player, weapon, inLine(player, reach(player, 4.5), 1.2), swung(player, weapon, weapon.damage * 1.5 * Enchants.overcharge(player)));
                sound(player, Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.7f);
            }
            case THROW -> {
                boolean hammer = weapon.kind == Kind.HAMMER;
                double bonus = 1 + 0.1 * Enchants.level(player,
                        hammer ? Enchants.Type.HEAVY_THROW : Enchants.Type.JAVELIN);
                throwWeapon(player, weapon, hammer ? 12 : 20,
                        weapon.damage * (hammer ? 0.75 : weapon.thrownBonus) * bonus * Enchants.overcharge(player),
                        hammer);
            }
            case AXE_THROW -> throwWeapon(player, weapon, 10, heavy(player, weapon), true);
            case SPIN -> {
                ring(player.getLocation().add(0, 1, 0), weapon.colour, 3.5, 1.6f);
                ring(player.getLocation().add(0, 1, 0), weapon.colour, 2.3, 1.2f);
                hitAll(player, weapon, near(player, player.getLocation(), 3.5), heavy(player, weapon));
                sound(player, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.5f);
            }
            case WAVE -> wave(player, weapon);
            case ROCK -> {
                Mob mob = target(player);
                Location spot = mob.getLocation();
                boulder(player, spot, weapon.colour, 3f, () -> {
                    hitAll(player, weapon, near(player, spot, 4), heavy(player, weapon));
                    ring(spot, weapon.colour, 4, 2.2f);
                });
            }
            case QUAKE -> {
                Location centre = player.getLocation();
                for (int i = 1; i <= 4; i++) {
                    double radius = i * 1.75;
                    combat.later((i - 1) * 3, () -> {
                        ring(centre, weapon.colour, radius, 2.0f);
                        centre.getWorld().playSound(centre, Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 0.6f);
                    });
                }
                hitAll(player, weapon, near(player, centre, 7), heavy(player, weapon));
            }
            case LEAP -> leap(player, weapon);
            case CHARGE -> charge(player, weapon);
            case RAIN -> rain(player, weapon);
            case NONE -> {
            }
        }
    }

    private static double reach(Player player, double range) {
        return range + 0.3 * Enchants.level(player, Enchants.Type.REACH) + Reforge.reach(player);
    }

    private static double width(Player player, double degrees) {
        return degrees + 12 * Enchants.level(player, Enchants.Type.WIDE_ARC);
    }

    /** The damage of a weapon's held attack, with Overcharge. */
    private static double heavy(Player player, Weapon weapon) {
        return weapon.heavy * Enchants.overcharge(player);
    }

    /** One half of the double slash. The two halves lean opposite ways, so they cross in an X. */
    private void slash(Player player, Weapon weapon, int side) {
        blade(player, weapon, 2.8, 100, side, side * 1.5);
        hitAll(player, weapon, inArc(player, reach(player, 3), width(player, 90)), swung(player, weapon, weapon.damage * 0.66));
        sound(player, Sound.ENTITY_PLAYER_ATTACK_SWEEP, side > 0 ? 1.5f : 1.7f);
    }

    private void wave(Player player, Weapon weapon) {
        Location start = player.getLocation().add(0, 1, 0);
        Vector forward = DamageSets.flat(player.getLocation().getDirection());
        Set<UUID> done = new HashSet<>();
        sound(player, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.4f);
        combat.repeat(8, tick -> {
            if (!usable(player) || player.getWorld() != start.getWorld()) {
                return false;
            }
            Location front = start.clone().add(forward.clone().multiply(tick + 1));
            if (front.getBlock().getType().isOccluding()) {
                return false;
            }
            for (double side = -2; side <= 2; side += 0.25) {
                Location at = front.clone().add(DamageSets.turn(forward, 90).multiply(side))
                        .subtract(forward.clone().multiply(side * side * 0.2));
                dust(at, weapon.colour, 1.8f);
            }
            List<Mob> found = new ArrayList<>();
            for (Mob mob : combat.mobs(front, 2)) {
                if (done.add(mob.getUniqueId())) {
                    found.add(mob);
                }
            }
            hitAll(player, weapon, found, heavy(player, weapon));
            return true;
        });
    }

    private void leap(Player player, Weapon weapon) {
        Vector up = DamageSets.flat(player.getLocation().getDirection()).multiply(0.7).setY(1.0);
        player.setVelocity(up);
        combat.noFall(player, 100);
        sound(player, Sound.ENTITY_BREEZE_SHOOT, 0.6f);
        combat.repeat(60, tick -> {
            if (!usable(player)) {
                return false;
            }
            dust(player.getLocation(), weapon.colour, 2.0f);
            if (tick < 6 || !grounded(player) && tick < 59) {
                return true;
            }
            Location centre = player.getLocation();
            ring(centre, weapon.colour, 5, 2.2f);
            ring(centre, weapon.colour, 3, 2.0f);
            centre.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, centre, 1);
            centre.getWorld().playSound(centre, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1f, 0.7f);
            hitAll(player, weapon, near(player, centre, 5), heavy(player, weapon));
            return false;
        });
    }

    private static boolean grounded(Player player) {
        return !player.getLocation().subtract(0, 0.15, 0).getBlock().isPassable();
    }

    private void charge(Player player, Weapon weapon) {
        Vector forward = DamageSets.flat(player.getLocation().getDirection());
        Set<UUID> done = new HashSet<>();
        combat.noFall(player, 40);
        sound(player, Sound.ENTITY_BREEZE_SHOOT, 1.4f);
        combat.repeat(8, tick -> {
            if (!usable(player)) {
                return false;
            }
            player.setVelocity(forward.clone().multiply(1.1).setY(0.05));
            Location here = player.getLocation().add(0, 1, 0);
            dust(here, weapon.colour, 2.0f);
            dust(here.clone().add(forward.clone().multiply(1.5)), weapon.colour, 1.5f);
            List<Mob> found = new ArrayList<>();
            for (Mob mob : near(player, player.getLocation().add(forward), 1.8)) {
                if (done.add(mob.getUniqueId())) {
                    found.add(mob);
                }
            }
            hitAll(player, weapon, found, heavy(player, weapon));
            return true;
        });
    }

    private void rain(Player player, Weapon weapon) {
        Location spot = target(player).getLocation();
        ring(spot, weapon.colour, 4, 1.8f);
        combat.repeat(10, tick -> {
            for (int i = 0; i < 4; i++) {
                Location at = spot.clone().add(ThreadLocalRandom.current().nextDouble(-4, 4), 0,
                        ThreadLocalRandom.current().nextDouble(-4, 4));
                for (double height = 0; height < 4; height += 0.4) {
                    dust(at.clone().add(0, height, 0), weapon.colour, 1.0f);
                }
            }
            spot.getWorld().playSound(spot, Sound.ITEM_TRIDENT_HIT_GROUND, 0.7f, 1f);
            return true;
        });
        combat.later(10, () -> {
            if (usable(player)) {
                hitAll(player, weapon, near(player, spot, 4), heavy(player, weapon));
            }
        });
    }

    /** A rock made of particles falling onto a spot. */
    private void boulder(Player player, Location spot, int colour, float size, Runnable landed) {
        combat.repeat(12, tick -> {
            Location middle = spot.clone().add(0, 9 - tick * 0.75, 0);
            middle.getWorld().spawnParticle(Particle.DUST, middle, (int) (20 * size), size * 0.35, size * 0.35,
                    size * 0.35, 0, new Particle.DustOptions(Color.fromRGB(0x5C5F63), Math.min(4f, size + 0.8f)));
            middle.getWorld().spawnParticle(Particle.DUST, middle, (int) (6 * size), size * 0.4, size * 0.4,
                    size * 0.4, 0, new Particle.DustOptions(Color.fromRGB(colour), 1.5f));
            if (tick < 11) {
                return true;
            }
            spot.getWorld().spawnParticle(Particle.EXPLOSION, spot.clone().add(0, 0.5, 0), (int) (3 * size),
                    size * 0.5, 0.3, size * 0.5, 0);
            spot.getWorld().playSound(spot, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 0.7f);
            if (player.isOnline() && player.getWorld() == spot.getWorld()) {
                landed.run();
            }
            return false;
        });
    }

    private void firePatch(Player player, Location centre, double radius) {
        double damage = powered(player, 30);
        combat.repeat(60, tick -> {
            if (!player.isOnline() || player.getWorld() != centre.getWorld()) {
                return false;
            }
            if (tick % 4 == 0) {
                centre.getWorld().spawnParticle(Particle.FLAME, centre.clone().add(0, 0.2, 0), 25,
                        radius * 0.5, 0.1, radius * 0.5, 0.01);
            }
            if (tick % 20 == 19) {
                hurtAll(player, near(player, centre, radius), damage);
            }
            return true;
        });
    }

    // Thrown weapons. A copy flies; the real one stays in the inventory.

    private void throwWeapon(Player player, Weapon weapon, double range, double damage, boolean comesBack) {
        Location start = player.getEyeLocation().subtract(0, 0.3, 0);
        ItemStack copy = player.getInventory().getItemInMainHand().clone();
        Thrown flying = new Thrown();
        flying.owner = player;
        flying.weapon = weapon;
        flying.at = start;
        flying.direction = player.getEyeLocation().getDirection().normalize();
        flying.range = range;
        flying.damage = damage;
        flying.comesBack = comesBack;
        flying.display = start.getWorld().spawn(start, ItemDisplay.class, display -> {
            display.setItemStack(copy);
            display.setPersistent(false);
            display.setTeleportDuration(1);
            if (weapon.kind == Kind.SPEAR) {
                // The flat picture of the spear has its tip in the top corner. Turn it to lie along the
                // way the display faces, so the tip leads.
                display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GUI);
                display.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),
                        new org.joml.Quaternionf().rotateY((float) Math.PI / 2).rotateZ((float) Math.PI / 4),
                        new org.joml.Vector3f(1.6f), new org.joml.Quaternionf()));
            }
        });
        thrown.put(player.getUniqueId(), flying);
        sound(player, Sound.ITEM_TRIDENT_THROW, 1f);
    }

    private void fly(UUID id, Thrown flying) {
        Player player = flying.owner;
        if (!usable(player) || player.getWorld() != flying.at.getWorld() || ++flying.age > 100) {
            flying.display.remove();
            thrown.remove(id);
            return;
        }
        double step = 1.1;
        if (flying.returning) {
            Vector home = player.getEyeLocation().subtract(0, 0.3, 0).toVector().subtract(flying.at.toVector());
            if (home.length() <= step) {
                flying.display.remove();
                thrown.remove(id);
                return;
            }
            flying.direction = home.normalize();
        }
        Location next = flying.at.clone().add(flying.direction.clone().multiply(step));
        boolean blocked = !flying.returning && next.getBlock().getType().isOccluding();
        if (!blocked) {
            flying.at = next;
            flying.flown += step;
        }
        Location shown = flying.at.clone();
        // Spears point where they go; hammers and axes spin.
        if (flying.weapon.kind == Kind.SPEAR) {
            shown.setDirection(flying.direction);
        } else {
            shown.setYaw(flying.age * 50f);
            shown.setPitch(0);
        }
        flying.display.teleport(shown);
        dust(flying.at, flying.weapon.colour, 1.4f);
        List<Mob> found = new ArrayList<>();
        for (Mob mob : combat.mobs(flying.at, 1.3)) {
            if (flying.hit.add(mob.getUniqueId())) {
                found.add(mob);
            }
        }
        hitAll(player, flying.weapon, found, flying.damage);
        if (!flying.returning && (blocked || flying.flown >= flying.range)) {
            if (flying.comesBack) {
                flying.returning = true;
                flying.hit.clear();
            } else {
                flying.display.remove();
                thrown.remove(id);
            }
        }
    }

    // Finding mobs.

    private static Vector middle(Mob mob) {
        return mob.getLocation().add(0, mob.getHeight() / 2, 0).toVector();
    }

    /** Mobs round a spot that the player can see. */
    private List<Mob> near(Player player, Location centre, double radius) {
        List<Mob> found = new ArrayList<>(combat.mobs(centre, radius));
        found.removeIf(mob -> !player.hasLineOfSight(mob));
        return found;
    }

    private List<Mob> inArc(Player player, double range, double degrees) {
        Vector forward = DamageSets.flat(player.getLocation().getDirection());
        List<Mob> found = near(player, player.getLocation(), range);
        found.removeIf(mob -> {
            Vector to = mob.getLocation().toVector().subtract(player.getLocation().toVector()).setY(0);
            double distance = to.length();
            // A mob right on top of the player is hit whichever way it lies.
            return distance > mob.getWidth() / 2 + 0.8
                    && Math.toDegrees(forward.angle(to)) > degrees / 2 + Math.toDegrees(
                    Math.atan(mob.getWidth() / 2 / distance));
        });
        return found;
    }

    private List<Mob> inLine(Player player, double range, double width) {
        Vector start = player.getEyeLocation().toVector();
        Vector direction = player.getEyeLocation().getDirection().normalize();
        List<Mob> found = near(player, player.getEyeLocation(), range + 1);
        found.removeIf(mob -> {
            Vector to = middle(mob).subtract(start);
            double along = to.dot(direction);
            if (along < -0.5 || along - mob.getWidth() / 2 > range) {
                return true;
            }
            Vector off = to.subtract(direction.clone().multiply(along));
            double sideways = Math.hypot(off.getX(), off.getZ());
            return sideways > width / 2 + mob.getWidth() / 2 || Math.abs(off.getY()) > mob.getHeight() / 2 + 0.6;
        });
        return found;
    }

    /** The mob closest to the player, for attacks that pick their own. */
    private Mob target(Player player) {
        Mob best = null;
        double distance = Double.MAX_VALUE;
        for (Mob mob : near(player, player.getLocation(), 20)) {
            double d = mob.getLocation().distanceSquared(player.getLocation());
            if (d < distance) {
                distance = d;
                best = mob;
            }
        }
        return best;
    }

    // Damage and effects.

    /**
     * Damage that counts as the player's own attack, so that armour bonuses on hits still apply.
     */
    private static void damage(Player player, Mob mob, double amount) {
        if (!mob.isValid() || mob.isDead() || !player.isOnline() || player.getWorld() != mob.getWorld()) {
            return;
        }
        mob.setNoDamageTicks(0);
        mob.damage(amount, player);
        mob.setNoDamageTicks(0);
    }

    /** Extra hits from explosions, sparks and the like, which do not set off anything else. */
    private void hurtAll(Player player, List<Mob> mobs, double amount) {
        mobs.forEach(mob -> combat.strike(player, mob, amount));
    }

    private void hitAll(Player player, Weapon weapon, List<Mob> mobs, double base) {
        for (Mob mob : mobs) {
            hit(player, weapon, mob, base);
        }
    }

    private void hit(Player player, Weapon weapon, Mob mob, double base) {
        if (!combat.isTarget(mob)) {
            return;
        }
        double amount = powered(player, base);
        if (weapon.extraChance > 0 && chance(weapon.extraChance)) {
            amount *= weapon.extraFactor;
            mob.getWorld().spawnParticle(Particle.CRIT, mob.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.1);
        }
        if (mob.getHealth() < 0.3 * maxHealth(mob)) {
            amount *= 1 + 0.1 * Enchants.level(player, Enchants.Type.EXECUTE);
        }
        if (Bows.boss(mob)) {
            amount *= 1 + 0.08 * Enchants.level(player, Enchants.Type.GIANT_SLAYER);
        }
        if (player.isSprinting()) {
            amount *= 1 + 0.08 * Enchants.level(player, Enchants.Type.MOMENTUM);
        }
        boolean crit = chance(Hits.critChance(player));
        if (crit) {
            amount *= Hits.CRIT_DAMAGE;
            mob.getWorld().spawnParticle(Particle.CRIT, mob.getLocation().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0.3);
        }
        Hits.critOn = crit ? mob.getUniqueId() : null;
        damage(player, mob, amount);
        Hits.critOn = null;
        Enchants.lifesteal(player);
        if (chance(Reforge.chain(player))) {
            Hits.chain(combat, player, mob, amount / 2);
        }
        if (mob.isValid() && !mob.isDead() && mob.getHealth() > 0) {
            int rend = Enchants.level(player, Enchants.Type.REND);
            if (rend > 0) {
                // Its own kind, so a weaker Rend does not replace the weapon's own bleeding.
                combat.dot(player, mob, "bow_rend", 4 * rend, 3, Bows.Effect.BLEEDING.particle);
            }
            if (Enchants.chance(4 * Enchants.level(player, Enchants.Type.CONCUSSION))) {
                bows.apply(player, mob, new Bows.OnHit(Bows.Effect.FREEZING, 0, 1));
            }
        }
        if (weapon.heal > 0 && now() >= healReady.getOrDefault(player.getUniqueId(), 0)) {
            healReady.put(player.getUniqueId(), now() + (int) (weapon.healWait * 20));
            DamageSets.heal(player, weapon.heal);
        }
        if (mob.isDead() || mob.getHealth() <= 0) {
            if (weapon.killCoins > 0) {
                economy.add(player.getUniqueId(), weapon.killCoins);
                player.sendActionBar(Component.text("+" + weapon.killCoins + " coins", NamedTextColor.GOLD));
            }
            if (weapon.killHeal > 0) {
                DamageSets.heal(player, weapon.killHeal);
            }
        } else {
            for (Bows.OnHit effect : weapon.effects) {
                bows.apply(player, mob, effect);
            }
            if (weapon.bleed > 0 && chance(weapon.bleed)) {
                bows.apply(player, mob, new Bows.OnHit(Bows.Effect.BLEEDING, 3, 4));
            }
            if (weapon.stun > 0 && chance(weapon.stun)) {
                bows.apply(player, mob, new Bows.OnHit(Bows.Effect.FREEZING, 0, 1));
            }
            move(player, weapon, mob);
        }
        if (weapon.spark && chance(10)) {
            for (Mob other : combat.mobs(mob.getLocation(), 4)) {
                if (other != mob) {
                    other.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, other.getLocation().add(0, 1, 0), 20,
                            0.3, 0.5, 0.3, 0.05);
                    combat.strike(player, other, amount / 2);
                    break;
                }
            }
        }
        if (weapon.blast > 0 && chance(weapon.blast)) {
            Location at = mob.getLocation();
            if (weapon.lightning) {
                at.getWorld().strikeLightningEffect(at);
            }
            at.getWorld().spawnParticle(Particle.EXPLOSION, at.clone().add(0, 1, 0), 4, 1, 0.5, 1, 0);
            at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.2f);
            // Thunderlance and Skyrender strike one mob; the axes' explosions catch those around it.
            double extra = powered(player, weapon.blastDamage);
            if (weapon.kind == Kind.SPEAR) {
                combat.strike(player, mob, extra);
            } else {
                hurtAll(player, combat.mobs(at, 3), extra);
            }
        }
    }

    private static double maxHealth(Mob mob) {
        AttributeInstance max = mob.getAttribute(Attribute.MAX_HEALTH);
        return max == null ? mob.getHealth() : max.getValue();
    }

    private void move(Player player, Weapon weapon, Mob mob) {
        if (!mob.hasAI() || !(weapon.knockback || weapon.pull || weapon.launch)) {
            return;
        }
        AttributeInstance resist = mob.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        double give = 1 - (resist == null ? 0 : Math.min(1, resist.getValue()));
        Vector away = DamageSets.flat(mob.getLocation().toVector().subtract(player.getLocation().toVector()));
        // A tick later, to replace the game's own knockback.
        combat.later(1, () -> {
            if (!mob.isValid() || mob.isDead()) {
                return;
            }
            if (weapon.pull) {
                double distance = mob.getLocation().toVector().subtract(player.getLocation().toVector()).length();
                mob.setVelocity(away.clone().multiply(-Math.max(0, Math.min(1.0, (distance - 1.5) * 0.3)) * give)
                        .setY(0.25 * give));
            } else if (weapon.launch) {
                mob.setVelocity(new Vector(0, 0.9 * give, 0));
            } else {
                mob.setVelocity(away.clone().multiply(1.1 * give).setY(0.35 * give));
            }
        });
    }

    // Looks.

    private static void dust(Location at, int colour, float size) {
        at.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0,
                new Particle.DustOptions(Color.fromRGB(colour), size));
    }

    private static void ring(Location centre, int colour, double radius, float size) {
        for (double angle = 0; angle < 360; angle += 360 / (radius * 14)) {
            dust(centre.clone().add(DamageSets.turn(new Vector(0, 0, radius), angle)).add(0, 0.2, 0), colour, size);
        }
    }

    private static void arc(Player player, Weapon weapon, double range, double degrees, double depth,
                            float size) {
        Vector forward = DamageSets.flat(player.getLocation().getDirection());
        // Tilted to follow where the player looks up or down.
        double slope = Math.clamp(player.getLocation().getDirection().getY(), -0.7, 0.7);
        for (double angle = -degrees / 2; angle <= degrees / 2; angle += 5) {
            Vector offset = DamageSets.turn(forward, angle);
            // The depth is how thick the band of the swipe is, from its outer edge inwards.
            for (double in = 0; in <= depth + 0.01; in += depth > 0.5 ? 0.26 : 0.5) {
                double reach = range - in;
                Vector out = offset.clone().multiply(reach).setY(slope * reach);
                dust(player.getLocation().add(0, 1.1, 0).add(out), weapon.colour, size);
            }
        }
    }

    /**
     * A sword's swipe: a curved blade shape, thick in the middle and pointed at both ends, that sweeps
     * across over a few ticks. It has a pale cutting edge and fades to the weapon's colour behind.
     * Swipes take turns going each way.
     */
    private void swipe(Player player, Weapon weapon, double range, double degrees) {
        int side = swipeSide.merge(player.getUniqueId(), 1, Integer::sum) % 2 == 0 ? 1 : -1;
        blade(player, weapon, range, degrees, side, 0.6);
        Vector look = player.getLocation().getDirection();
        double slope = Math.clamp(look.getY(), -0.7, 0.7);
        player.getWorld().spawnParticle(Particle.SWEEP_ATTACK, player.getLocation()
                .add(DamageSets.flat(look).multiply(range * 0.6)).add(0, 1.15 + slope * range * 0.6, 0), 1);
    }

    /**
     * Draws the blade shape. side is which way it sweeps, and lean is how far one side sits above the
     * other, in blocks.
     */
    private void blade(Player player, Weapon weapon, double range, double degrees, int side, double lean) {
        Location centre = player.getLocation().add(0, 1.15, 0);
        Vector look = player.getLocation().getDirection();
        Vector forward = DamageSets.flat(look);
        double slope = Math.clamp(look.getY(), -0.7, 0.7);
        int edge = blend(weapon.colour, 0xFFFFFF, 0.65);
        int middle = blend(weapon.colour, 0xFFFFFF, 0.2);
        int steps = (int) Math.ceil(degrees / 3);
        int parts = 3;
        for (int part = 0; part < parts; part++) {
            int from = steps * part / parts;
            int to = steps * (part + 1) / parts;
            boolean last = part == parts - 1;
            Runnable draw = () -> {
                for (int i = from; i < to || last && i == to; i++) {
                    double along = i / (double) steps;
                    // Nothing at the tips, fullest in the middle.
                    double body = Math.sin(Math.PI * along);
                    Vector out = DamageSets.turn(forward, side * (along - 0.5) * degrees);
                    double tilt = side * (along - 0.5) * lean;
                    swipeDot(centre, out, range, slope, tilt, edge, (float) (0.5 + 0.6 * body));
                    swipeDot(centre, out, range - 0.22 * body, slope, tilt, middle, (float) (0.5 + 0.5 * body));
                    swipeDot(centre, out, range - 0.48 * body, slope, tilt, weapon.colour,
                            (float) (0.4 + 0.5 * body));
                }
            };
            if (part == 0) {
                draw.run();
            } else {
                combat.later(part, draw);
            }
        }
    }

    private final Map<UUID, Integer> swipeSide = new HashMap<>();

    private static void swipeDot(Location centre, Vector out, double reach, double slope, double tilt, int colour,
                                 float size) {
        dust(centre.clone().add(out.getX() * reach, slope * reach + tilt, out.getZ() * reach), colour, size);
    }

    private static int blend(int colour, int with, double amount) {
        int result = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int from = colour >> shift & 0xFF;
            int to = with >> shift & 0xFF;
            result |= (int) Math.round(from + (to - from) * amount) << shift;
        }
        return result;
    }

    /** A thin shaft ending in a broad pointed head, so that a thrust looks like a spear. */
    private static void spearShape(Player player, Weapon weapon, double range) {
        Location eye = player.getEyeLocation().subtract(0, 0.35, 0);
        Vector direction = eye.getDirection().normalize();
        Vector side = direction.clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 0.001) {
            side = new Vector(1, 0, 0);
        }
        side.normalize();
        Vector up = side.clone().crossProduct(direction).normalize();
        double head = 1.4;
        for (double along = 0.8; along < range - head; along += 0.2) {
            dust(eye.clone().add(direction.clone().multiply(along)), weapon.colour, 0.7f);
        }
        for (double into = 0; into <= head; into += 0.1) {
            // Widens quickly from the shaft, then tapers to the point.
            double wide = 0.4 * (into < 0.45 ? into / 0.45 : (head - into) / (head - 0.45));
            Location middle = eye.clone().add(direction.clone().multiply(range - head + into));
            dust(middle, weapon.colour, 0.9f);
            for (Vector edge : new Vector[] {side, up}) {
                dust(middle.clone().add(edge.clone().multiply(wide)), weapon.colour, 0.8f);
                dust(middle.clone().subtract(edge.clone().multiply(wide)), weapon.colour, 0.8f);
            }
        }
    }

    private static void line(Player player, Weapon weapon, double range, float size) {
        Location eye = player.getEyeLocation().subtract(0, 0.25, 0);
        Vector direction = eye.getDirection().normalize();
        for (double along = 1; along <= range; along += 0.25) {
            dust(eye.clone().add(direction.clone().multiply(along)), weapon.colour, size);
        }
    }

    private static void sound(Player player, Sound sound, float pitch) {
        player.getWorld().playSound(player.getLocation(), sound, 0.8f, pitch);
    }
}
