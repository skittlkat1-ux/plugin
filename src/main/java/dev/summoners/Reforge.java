package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** The titles a weapon can be reforged with, and the stats each one adds. */
final class Reforge {

    private static final NamespacedKey KEY = new NamespacedKey("summoners", "reforge");
    private static final String MARK = "\u2727 ";
    /** Coins to reforge a weapon, by rarity from common to fabled. */
    private static final long[] COSTS = {100, 250, 600, 1500, 4000, 10_000, 25_000};

    /**
     * Damage, speed, crit, chain, smash and swipe are percentages; reach is in blocks. A higher weight
     * comes up more often.
     */
    enum Title {
        SHARP("sword", "Sharp", 30, 10, 0, 0, 0, 0, 0, 0),
        SWIFT("sword", "Swift", 30, 0, 12, 0, 0, 0, 0, 0),
        LONG("sword", "Long", 20, 0, 0, 0.5, 0, 0, 0, 0),
        DEADLY("sword", "Deadly", 12, 3, 0, 0, 10, 0, 0, 0),
        CHAINING("sword", "Chaining", 6, 0, 0, 0, 0, 20, 0, 0),
        MASTERFUL("sword", "Masterful", 2, 12, 8, 0.3, 6, 10, 0, 0),

        HEAVY("axe", "Heavy", 30, 14, -5, 0, 0, 0, 0, 0),
        NIMBLE("axe", "Nimble", 30, 0, 12, 0, 0, 0, 0, 0),
        HOOKED("axe", "Hooked", 20, 0, 0, 0.5, 0, 0, 0, 0),
        SAVAGE("axe", "Savage", 12, 5, 0, 0, 10, 0, 0, 0),
        CLEAVING("axe", "Cleaving", 6, 0, 0, 0, 0, 25, 0, 0),
        WARLORDS("axe", "Warlord's", 2, 15, 6, 0.3, 8, 12, 0, 0),

        CRUSHING("hammer", "Crushing", 30, 12, 0, 0, 0, 0, 0, 0),
        BALANCED("hammer", "Balanced", 30, 0, 12, 0, 0, 0, 0, 0),
        WIDE("hammer", "Wide", 20, 0, 0, 0.5, 0, 0, 0, 0),
        BRUTAL("hammer", "Brutal", 12, 0, 0, 0, 12, 0, 0, 0),
        ECHOING("hammer", "Echoing", 6, 0, 0, 0, 0, 0, 25, 0),
        COLOSSAL("hammer", "Colossal", 2, 15, 0, 0.5, 8, 0, 20, 0),

        PIERCING("spear", "Piercing", 30, 10, 0, 0, 0, 0, 0, 0),
        DARTING("spear", "Darting", 30, 0, 12, 0, 0, 0, 0, 0),
        EXTENDED("spear", "Extended", 20, 0, 0, 1.0, 0, 0, 0, 0),
        PRECISE("spear", "Precise", 12, 0, 0, 0, 10, 0, 0, 0),
        SWEEPING("spear", "Sweeping", 6, 0, 0, 0, 0, 0, 0, 40),
        DRAGOONS("spear", "Dragoon's", 2, 12, 8, 0.5, 6, 0, 0, 35),

        POWERFUL("bow", "Powerful", 30, 10, 0, 0, 0, 0, 0, 0),
        RAPID("bow", "Rapid", 30, 0, 12, 0, 0, 0, 0, 0),
        DEADEYE("bow", "Deadeye", 18, 0, 0, 0, 10, 0, 0, 0),
        ARCING("bow", "Arcing", 8, 0, 0, 0, 0, 20, 0, 0),
        HAWKS("bow", "Hawk's", 2, 12, 8, 0, 8, 12, 0, 0);

        final String weapon;
        final String label;
        final int weight;
        final double damage;
        final double speed;
        final double reach;
        final double crit;
        final double chain;
        final double smash;
        final double swipe;

        Title(String weapon, String label, int weight, double damage, double speed, double reach, double crit,
              double chain, double smash, double swipe) {
            this.weapon = weapon;
            this.label = label;
            this.weight = weight;
            this.damage = damage;
            this.speed = speed;
            this.reach = reach;
            this.crit = crit;
            this.chain = chain;
            this.smash = smash;
            this.swipe = swipe;
        }

        /** The title's own rarity, from how often it comes up: 1 (common) to 5 (legendary). */
        int rarity() {
            return weight >= 30 ? 1 : weight >= 18 ? 2 : weight >= 12 ? 3 : weight >= 6 ? 4 : 5;
        }

        TextColor colour() {
            return Catalogue.rarityColour(rarity());
        }

        List<String> describe() {
            List<String> lines = new ArrayList<>();
            if (damage != 0) {
                lines.add(signed(damage) + "% damage");
            }
            if (speed != 0) {
                lines.add(signed(speed) + "% attack speed");
            }
            if (reach != 0) {
                lines.add(signed(reach) + (weapon.equals("hammer") ? " block slam radius" : " block reach"));
            }
            if (crit != 0) {
                lines.add(signed(crit) + "% critical hit chance");
            }
            if (chain != 0) {
                lines.add(number(chain) + "% chance to chain to another mob for half damage");
            }
            if (smash != 0) {
                lines.add(number(smash) + "% chance of a double smash");
            }
            if (swipe != 0) {
                lines.add(number(swipe) + "% chance to swipe after a thrust");
            }
            return lines;
        }
    }

    private static String number(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
    }

    private static String signed(double value) {
        return (value > 0 ? "+" : "") + number(value);
    }

    private static String idOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return "";
        }
        return stack.getItemMeta().getPersistentDataContainer()
                .getOrDefault(Catalogue.ID_KEY, PersistentDataType.STRING, "");
    }

    /** "sword", "bow" and so on for a particle weapon, or null for anything else. */
    static String kind(ItemStack stack) {
        String id = idOf(stack);
        return id.matches("(sword|bow|hammer|axe|spear)_.*") ? id.substring(0, id.indexOf('_')) : null;
    }

    private static int tier(ItemStack stack) {
        String id = idOf(stack);
        return id.startsWith("bow_") ? Bows.tier(id) : Melee.tier(id);
    }

    /** What reforging this item costs, or -1 if it cannot be reforged. */
    static long cost(ItemStack stack) {
        int tier = kind(stack) == null ? 0 : tier(stack);
        return tier < 1 ? -1 : COSTS[tier - 1];
    }

    static List<Title> titles(String kind) {
        List<Title> found = new ArrayList<>();
        for (Title title : Title.values()) {
            if (title.weapon.equals(kind)) {
                found.add(title);
            }
        }
        return found;
    }

    static Title of(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return null;
        }
        String saved = stack.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
        for (Title title : Title.values()) {
            if (title.name().equals(saved)) {
                return title;
            }
        }
        return null;
    }

    private static Title held(Player player) {
        return of(player.getInventory().getItemInMainHand());
    }

    static double damage(Player player) {
        Title title = held(player);
        return title == null ? 1 : 1 + title.damage / 100;
    }

    static double speed(Player player) {
        Title title = held(player);
        return title == null ? 1 : 1 + title.speed / 100;
    }

    static double reach(Player player) {
        Title title = held(player);
        return title == null ? 0 : title.reach;
    }

    static double crit(Player player) {
        Title title = held(player);
        return title == null ? 0 : title.crit;
    }

    static double chain(Player player) {
        Title title = held(player);
        return title == null ? 0 : title.chain;
    }

    static double smash(Player player) {
        Title title = held(player);
        return title == null ? 0 : title.smash;
    }

    static double swipe(Player player) {
        Title title = held(player);
        return title == null ? 0 : title.swipe;
    }

    /** A random title for this kind of weapon, never the one it has already. */
    static Title roll(ItemStack stack) {
        Title current = of(stack);
        List<Title> choices = titles(kind(stack));
        choices.remove(current);
        int total = choices.stream().mapToInt(title -> title.weight).sum();
        int pick = ThreadLocalRandom.current().nextInt(total);
        for (Title title : choices) {
            pick -= title.weight;
            if (pick < 0) {
                return title;
            }
        }
        return choices.get(0);
    }

    /** A copy of the weapon carrying this title: in its name, and its stats in its description. */
    static ItemStack with(ItemStack stack, Title title) {
        ItemStack result = stack.clone();
        ItemMeta meta = result.getItemMeta();
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, title.name());
        String id = idOf(stack);
        String base = id.startsWith("bow_") ? Bows.name(id) : Melee.name(id);
        TextColor colour = meta.customName() == null ? null : meta.customName().color();
        // The whole name keeps the weapon's own colour; only the title in front takes its rarity's colour.
        meta.customName(Component.text("", colour == null ? NamedTextColor.WHITE : colour)
                .decoration(TextDecoration.BOLD, true)
                .decoration(TextDecoration.ITALIC, false)
                .append(Component.text(title.label + " ", title.colour()))
                .append(Component.text(base)));
        List<Component> lore = new ArrayList<>();
        if (meta.hasLore()) {
            for (Component line : meta.lore()) {
                if (!PlainTextComponentSerializer.plainText().serialize(line).startsWith(MARK)) {
                    lore.add(line);
                }
            }
        }
        for (String stat : title.describe()) {
            lore.add(Component.text(MARK + stat, NamedTextColor.LIGHT_PURPLE)
                    .decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(lore);
        result.setItemMeta(meta);
        return result;
    }
}
