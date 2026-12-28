package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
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
final class Enchants implements Listener {

    private static final String SWORD = "sword";
    private static final String AXE = "axe";
    private static final String HAMMER = "hammer";
    private static final String SPEAR = "spear";
    private static final String BOW = "bow";
    private static final List<String> ALL = List.of(SWORD, AXE, HAMMER, SPEAR, BOW);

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
        LINGERING("Lingering", List.of(BOW));

        final String label;
        private final List<String> weapons;
        private final NamespacedKey key;

        Type(String label, List<String> weapons) {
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
            };
        }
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

    /** The enchants that can go on an item; empty for anything but a particle weapon. */
    static List<Type> forItem(ItemStack stack) {
        String id = idOf(stack);
        int cut = id.indexOf('_');
        if (cut < 0) {
            return List.of();
        }
        String kind = id.substring(0, cut);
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
                .getOrDefault(type.key, PersistentDataType.INTEGER, 0), 0, 5);
    }

    /** The level on whatever the player is holding. */
    static int level(Player player, Type type) {
        return level(player.getInventory().getItemInMainHand(), type);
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

    Enchants(Economy economy) {
        this.economy = economy;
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
