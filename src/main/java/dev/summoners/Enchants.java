package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The custom enchants for the particle weapons, levels 1 to 5, bought in /etable with shards. Each one's
 * level is kept on the item, and applies while the weapon is in the main hand.
 */
final class Enchants implements Listener, Runnable {

    private static final String SWORD = "sword";
    private static final String AXE = "axe";
    private static final String HAMMER = "hammer";
    private static final String SPEAR = "spear";
    private static final String BOW = "bow";
    private static final List<String> ALL = List.of(SWORD, AXE, HAMMER, SPEAR, BOW);
    /** The first part of the ids of the pickaxes and drills. */
    private static final List<String> MINING = List.of("pickaxe", "drill", "newpick", "newdrill");

    private static final int[] PROSPERITY_COINS = {0, 2, 5, 10, 18, 30};

    enum Type {
        KEEN("Keen", ALL),
        SWIFTNESS("Swiftness", ALL),
        OVERCHARGE("Overcharge", ALL),
        QUICKCAST("Quickcast", ALL),
        LIFESTEAL("Lifesteal", ALL),
        PROSPERITY("Prosperity", ALL),
        CRITICAL("Critical", ALL),
        WIDE_ARC("Wide Arc", List.of(SWORD, AXE)),
        REACH("Reach", List.of(SWORD, SPEAR)),
        EXECUTE("Execute", List.of(SWORD)),
        REND("Rend", List.of(AXE)),
        GIANT_SLAYER("Giant Slayer", List.of(AXE)),
        SHOCKWAVE("Shockwave", List.of(HAMMER)),
        CONCUSSION("Concussion", List.of(HAMMER)),
        HEAVY_THROW("Heavy Throw", List.of(HAMMER)),
        MOMENTUM("Momentum", List.of(SPEAR)),
        JAVELIN("Javelin", List.of(SPEAR)),
        MULTISHOT("Multishot", List.of(BOW)),
        RICOCHET("Ricochet", List.of(BOW)),
        LINGERING("Lingering", List.of(BOW)),
        // Armour. Each worn piece adds its own level.
        PROTECTION("Protection", List.of("helmet", "chestplate", "leggings", "boots")),
        VITALITY("Vitality", List.of("chestplate", "leggings")),
        RECOVERY("Recovery", List.of("chestplate")),
        THORNED("Thorned", List.of("helmet", "chestplate", "leggings", "boots")),
        EVASION("Evasion", List.of("leggings", "boots"), 1),
        ANCHORED("Anchored", List.of("leggings", "boots")),
        FLEET("Fleet", List.of("boots")),
        FOCUS("Focus", List.of("helmet")),
        LAST_STAND("Last Stand", List.of("chestplate")),
        PROSPECTOR("Prospector", List.of("helmet")),
        // Pickaxes and drills.
        FORTUNE("Fortune", MINING),
        EFFICIENCY("Efficiency", MINING),
        PROSPECTING("Prospecting", MINING);

        final String label;
        private final List<String> weapons;
        private final NamespacedKey key;
        /** The highest level. */
        final int max;

        Type(String label, List<String> weapons) {
            this(label, weapons, 5);
        }

        Type(String label, List<String> weapons, int max) {
            this.max = max;
            this.label = label;
            this.weapons = weapons;
            this.key = new NamespacedKey("summoners", "enchant_" + name().toLowerCase(Locale.ROOT));
        }

        /** What this enchant does at a level, for the item and the table. */
        String describe(int level) {
            return switch (this) {
                case KEEN -> "+" + 8 * level + "% damage";
                case SWIFTNESS -> "Attack or shoot " + 5 * level + "% faster";
                case OVERCHARGE -> "+" + 8 * level + "% ability damage";
                case QUICKCAST -> 5 * level + "% shorter cooldowns";
                case LIFESTEAL -> "Heal half a heart on hit, every " + trim(3.5 - 0.5 * level) + "s";
                case CRITICAL -> "+" + 3 * level + "% critical hit chance";
                case PROSPERITY -> "+" + PROSPERITY_COINS[level] + " coins per kill";
                case WIDE_ARC -> "+" + 12 * level + " degrees swipe";
                case REACH -> "+" + trim(0.3 * level) + " block range";
                case EXECUTE -> "+" + 10 * level + "% damage below 30% health";
                case REND -> "Bleeding, " + 4 * level + " a second for 3s";
                case GIANT_SLAYER -> "+" + 8 * level + "% damage to bosses";
                case SHOCKWAVE -> "+" + trim(0.3 * level) + " block slam radius";
                case CONCUSSION -> 4 * level + "% chance to stun";
                case HEAVY_THROW, JAVELIN -> "+" + 10 * level + "% throw damage";
                case MOMENTUM -> "+" + 8 * level + "% damage while sprinting";
                case MULTISHOT -> 6 * level + "% chance of a second arrow";
                case RICOCHET -> 10 * level + "% chance to bounce for half damage";
                case LINGERING -> "Arrow effects last " + 10 * level + "% longer";
                case PROTECTION -> 2 * level + "% less damage";
                case VITALITY -> "+" + trim(0.4 * level) + " hearts";
                case RECOVERY -> "Heal half a heart every " + (8 - level) + "s when not hit for 5s";
                case THORNED -> 3 * level + "% chance to deal " + 2 * level + " damage back";
                case EVASION -> "2% chance to dodge a hit";
                case ANCHORED -> 15 * level + "% less knockback";
                case FLEET -> "+" + 2 * level + "% movement speed";
                case FOCUS -> 3 * level + "% shorter armour ability cooldowns";
                case LAST_STAND -> 5 * level + "% less damage below 30% health";
                case PROSPECTOR -> 2 * level + "% chance of 40 coins when mining";
                case FORTUNE -> "+" + 20 * level + "% chance of double drops";
                case EFFICIENCY -> "Mine " + 20 * level + "% faster";
                case PROSPECTING -> level + "% chance when mining of " + FIND_COINS + " coins, rarely a shard";
            };
        }
    }

    private static final int FIND_COINS = 50;

    /** Whether this is one of the pickaxes or drills, which have our own Fortune and Efficiency. */
    static boolean miningTool(ItemStack stack) {
        String id = idOf(stack);
        int cut = id.indexOf('_');
        return cut > 0 && MINING.contains(id.substring(0, cut));
    }

    private static String trim(double value) {
        double rounded = Math.round(value * 10) / 10.0;
        return rounded == Math.rint(rounded) ? Long.toString((long) rounded) : Double.toString(rounded);
    }

    private static final String MARK = "\u2726 ";
    private static final String[] NUMERALS = {"", "I", "II", "III", "IV", "V"};

    private static String idOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return "";
        }
        return stack.getItemMeta().getPersistentDataContainer()
                .getOrDefault(Catalogue.ID_KEY, PersistentDataType.STRING, "");
    }

    /** Which piece of armour this is, such as "boots", or null. */
    static String armour(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        String name = stack.getType().name();
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            if (name.endsWith("_" + piece.toUpperCase(Locale.ROOT))) {
                return piece;
            }
        }
        return null;
    }

    /** The custom enchants that can go on an item; empty for anything but particle weapons and armour. */
    static List<Type> forItem(ItemStack stack) {
        String id = idOf(stack);
        int cut = id.indexOf('_');
        String piece = armour(stack);
        if (piece == null && cut < 0) {
            return List.of();
        }
        String kind = piece != null ? piece : id.substring(0, cut);
        List<Type> found = new ArrayList<>();
        for (Type type : Type.values()) {
            if (type.weapons.contains(kind)) {
                found.add(type);
            }
        }
        return found;
    }

    static int level(ItemStack stack, Type type) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return 0;
        }
        return Math.clamp(stack.getItemMeta().getPersistentDataContainer()
                .getOrDefault(type.key, PersistentDataType.INTEGER, 0), 0, type.max);
    }

    /** The level on whatever the player is holding. */
    static int level(Player player, Type type) {
        return level(player.getInventory().getItemInMainHand(), type);
    }

    /** The levels of an armour enchant added up over everything worn. */
    static int worn(Player player, Type type) {
        int total = 0;
        for (ItemStack piece : player.getInventory().getArmorContents()) {
            total += level(piece, type);
        }
        return total;
    }

    static String name(Type type, int level) {
        return type.label + " " + NUMERALS[level];
    }

    /** A copy of the item with the enchant at this level, listed in its description. */
    static ItemStack with(ItemStack stack, Type type, int level) {
        ItemStack result = stack.clone();
        ItemMeta meta = result.getItemMeta();
        meta.getPersistentDataContainer().set(type.key, PersistentDataType.INTEGER, level);
        List<Component> lore = new ArrayList<>();
        if (meta.hasLore()) {
            for (Component line : meta.lore()) {
                if (!PlainTextComponentSerializer.plainText().serialize(line).startsWith(MARK)) {
                    lore.add(line);
                }
            }
        }
        for (Type each : Type.values()) {
            int has = meta.getPersistentDataContainer().getOrDefault(each.key, PersistentDataType.INTEGER, 0);
            if (has > 0) {
                lore.add(Component.text(MARK + name(each, has) + ": " + each.describe(has), NamedTextColor.AQUA)
                        .decoration(TextDecoration.ITALIC, false));
            }
        }
        meta.lore(lore);
        meta.setEnchantmentGlintOverride(true);
        result.setItemMeta(meta);
        return result;
    }

    // Effects shared by more than one part of the plugin.

    static double keen(Player player) {
        return 1 + 0.08 * level(player, Type.KEEN);
    }

    static double overcharge(Player player) {
        return 1 + 0.08 * level(player, Type.OVERCHARGE);
    }

    /** A cooldown in ticks, shortened by Quickcast. */
    static int cooldown(Player player, int ticks) {
        return (int) Math.round(ticks * (1 - 0.05 * level(player, Type.QUICKCAST)));
    }

    /** A cooldown for an armour ability, which Focus shortens too. */
    static int armourCooldown(Player player, int ticks) {
        return (int) Math.round(cooldown(player, ticks) * (1 - 0.03 * worn(player, Type.FOCUS)));
    }

    /** How many times faster the held weapon attacks. */
    static double speed(Player player) {
        return 1 + 0.05 * level(player, Type.SWIFTNESS);
    }

    private static final Map<UUID, Integer> stealAgain = new HashMap<>();

    /** Heals for a hit, if Lifesteal is ready. */
    static void lifesteal(Player player) {
        int level = level(player, Type.LIFESTEAL);
        int now = Bukkit.getCurrentTick();
        if (level > 0 && now >= stealAgain.getOrDefault(player.getUniqueId(), 0)) {
            stealAgain.put(player.getUniqueId(), now + 70 - 10 * level);
            DamageSets.heal(player, 1);
        }
    }

    static boolean chance(double percent) {
        return ThreadLocalRandom.current().nextDouble(100) < percent;
    }

    // Prosperity.

    private final Economy economy;

    private final Store store;

    Enchants(Economy economy, Store store) {
        this.economy = economy;
        this.store = store;
    }

    // Armour.

    private static final NamespacedKey VITALITY_KEY = new NamespacedKey("summoners", "vitality");
    private static final NamespacedKey FLEET_KEY = new NamespacedKey("summoners", "fleet");
    private static final NamespacedKey ANCHORED_KEY = new NamespacedKey("summoners", "anchored");
    private static final NamespacedKey EFFICIENCY_KEY = new NamespacedKey("summoners", "efficiency");
    private static final int PROSPECT_COINS = 40;

    private final Map<UUID, Integer> hurtAt = new HashMap<>();
    private final Map<UUID, Integer> healAt = new HashMap<>();
    private boolean thorning;

    /** Runs twice a second. */
    @Override
    public void run() {
        int now = Bukkit.getCurrentTick();
        for (Player player : Bukkit.getOnlinePlayers()) {
            convertProtection(player);
            boost(player, Attribute.BLOCK_BREAK_SPEED, EFFICIENCY_KEY, 0.2 * level(player, Type.EFFICIENCY),
                    AttributeModifier.Operation.MULTIPLY_SCALAR_1);
            boost(player, Attribute.MAX_HEALTH, VITALITY_KEY, 0.8 * worn(player, Type.VITALITY),
                    AttributeModifier.Operation.ADD_NUMBER);
            boost(player, Attribute.MOVEMENT_SPEED, FLEET_KEY, 0.02 * worn(player, Type.FLEET),
                    AttributeModifier.Operation.MULTIPLY_SCALAR_1);
            boost(player, Attribute.KNOCKBACK_RESISTANCE, ANCHORED_KEY,
                    Math.min(1, 0.15 * worn(player, Type.ANCHORED)), AttributeModifier.Operation.ADD_NUMBER);
            int recovery = worn(player, Type.RECOVERY);
            UUID id = player.getUniqueId();
            if (recovery > 0 && !player.isDead() && now - hurtAt.getOrDefault(id, -1000) >= 100
                    && now >= healAt.getOrDefault(id, 0)) {
                healAt.put(id, now + 20 * (8 - Math.min(5, recovery)));
                DamageSets.heal(player, 1);
            }
        }
    }

    /** Swaps the game's Protection on worn armour for ours, keeping its level. */
    private static void convertProtection(Player player) {
        ItemStack[] pieces = player.getInventory().getArmorContents();
        boolean changed = false;
        for (int i = 0; i < pieces.length; i++) {
            if (pieces[i] == null || armour(pieces[i]) == null) {
                continue;
            }
            int has = pieces[i].getEnchantmentLevel(Enchantment.PROTECTION);
            if (has > 0) {
                ItemStack swapped = with(pieces[i], Type.PROTECTION,
                        Math.min(Type.PROTECTION.max, Math.max(has, level(pieces[i], Type.PROTECTION))));
                ItemMeta meta = swapped.getItemMeta();
                meta.removeEnchant(Enchantment.PROTECTION);
                swapped.setItemMeta(meta);
                pieces[i] = swapped;
                changed = true;
            }
        }
        if (changed) {
            player.getInventory().setArmorContents(pieces);
        }
    }

    private static void boost(Player player, Attribute attribute, NamespacedKey key, double amount,
                              AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier has = instance.getModifiers().stream().filter(m -> key.equals(m.getKey()))
                .findFirst().orElse(null);
        if (has != null && Math.abs(has.getAmount() - amount) < 1e-9) {
            return;
        }
        if (has != null) {
            instance.removeModifier(has);
        }
        if (amount > 0) {
            instance.addTransientModifier(new AttributeModifier(key, amount, operation));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmour(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (event instanceof EntityDamageByEntityEvent && chance(2 * worn(player, Type.EVASION))) {
            event.setCancelled(true);
            player.sendActionBar(Component.text("Dodged!", NamedTextColor.AQUA));
            return;
        }
        int protection = worn(player, Type.PROTECTION);
        EntityDamageEvent.DamageCause cause = event.getCause();
        // Nothing wards off the void, /kill or hunger.
        if (protection > 0 && cause != EntityDamageEvent.DamageCause.VOID
                && cause != EntityDamageEvent.DamageCause.KILL
                && cause != EntityDamageEvent.DamageCause.STARVATION
                && cause != EntityDamageEvent.DamageCause.SUICIDE) {
            event.setDamage(event.getDamage() * (1 - 0.02 * Math.min(20, protection)));
        }
        int stand = worn(player, Type.LAST_STAND);
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        if (stand > 0 && max != null && player.getHealth() < max.getValue() * 0.3) {
            event.setDamage(event.getDamage() * (1 - 0.05 * Math.min(5, stand)));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        hurtAt.put(player.getUniqueId(), Bukkit.getCurrentTick());
        if (thorning || !(event instanceof EntityDamageByEntityEvent hit)) {
            return;
        }
        Object source = hit.getDamager() instanceof Projectile shot ? shot.getShooter() : hit.getDamager();
        int thorns = worn(player, Type.THORNED);
        // Each piece rolls as one: the chance is added up, and the damage is that of an average piece.
        if (source instanceof Mob mob && thorns > 0 && chance(3 * thorns)) {
            int pieces = 0;
            for (ItemStack piece : player.getInventory().getArmorContents()) {
                pieces += level(piece, Type.THORNED) > 0 ? 1 : 0;
            }
            double back = 2.0 * thorns / pieces;
            // After this hit has finished, so that one damage event is not dealt inside another.
            Bukkit.getScheduler().runTask(SummonersPlugin.getPlugin(SummonersPlugin.class), () -> {
                if (mob.isValid() && !mob.isDead() && player.isOnline()) {
                    thorning = true;
                    try {
                        mob.damage(back, player);
                    } finally {
                        thorning = false;
                    }
                }
            });
        }
    }

    /** Before the block's own record is used up. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onProspect(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE
                || !store.generated.containsKey(BlockKey.of(event.getBlock()))) {
            return;
        }
        if (chance(2 * worn(player, Type.PROSPECTOR))) {
            economy.add(player.getUniqueId(), PROSPECT_COINS);
            player.sendActionBar(Component.text("+" + PROSPECT_COINS + " coins", NamedTextColor.GOLD));
        }
        prospect(player);
    }

    /** A chance of a find from the Prospecting enchant, for each thing mined. */
    void prospect(Player player) {
        if (chance(level(player, Type.PROSPECTING))) {
            // One find in 25 is a shard.
            if (chance(4)) {
                player.getInventory().addItem(Shards.create(1)).values()
                        .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
                player.sendActionBar(Component.text("You prospected an enchant shard!", NamedTextColor.AQUA));
            } else {
                economy.add(player.getUniqueId(), FIND_COINS);
                player.sendActionBar(Component.text("Prospected +" + FIND_COINS + " coins", NamedTextColor.GOLD));
            }
        }
    }

    @EventHandler
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || !(event.getEntity() instanceof Mob)) {
            return;
        }
        int level = level(killer, Type.PROSPERITY);
        if (level > 0) {
            economy.add(killer.getUniqueId(), PROSPERITY_COINS[level]);
            killer.sendActionBar(Component.text("+" + PROSPERITY_COINS[level] + " coins", NamedTextColor.GOLD));
        }
    }
}
