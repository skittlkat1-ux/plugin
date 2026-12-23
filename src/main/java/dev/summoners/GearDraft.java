package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The item an admin is building in /gear. */
final class GearDraft {

    /** Marks an item made with /gear. */
    static final NamespacedKey GEAR_KEY = new NamespacedKey("summoners", "gear");
    static final NamespacedKey LEVEL_KEY = new NamespacedKey("summoners", "level_required");

    private ItemStack base;
    String name;
    String colour;
    boolean bold;
    int level;
    final Map<Enchantment, Integer> enchants = new LinkedHashMap<>();

    ItemStack base() {
        return base;
    }

    /** Sets the item to build from, taking over any enchantments it already has. */
    void setBase(ItemStack stack) {
        base = stack.asOne();
        enchants.clear();
        enchants.putAll(base.getEnchantments());
        if (base.getItemMeta() instanceof EnchantmentStorageMeta book) {
            enchants.putAll(book.getStoredEnchants());
        }
        level = base.getItemMeta().getPersistentDataContainer()
                .getOrDefault(LEVEL_KEY, PersistentDataType.INTEGER, 0);
    }

    /** The finished item. Only call once a base item is set. */
    ItemStack build() {
        ItemStack stack = base.clone();
        ItemMeta meta = stack.getItemMeta();
        List.copyOf(meta.getEnchants().keySet()).forEach(meta::removeEnchant);
        if (meta instanceof EnchantmentStorageMeta book) {
            List.copyOf(book.getStoredEnchants().keySet()).forEach(book::removeStoredEnchant);
            enchants.forEach((enchant, power) -> book.addStoredEnchant(enchant, power, true));
        } else {
            enchants.forEach((enchant, power) -> meta.addEnchant(enchant, power, true));
        }

        if (name != null || colour != null || bold) {
            Component title = name != null ? Component.text(name) : base.effectiveName();
            title = title.decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, bold);
            if (colour != null) {
                title = title.color(TextColor.fromHexString(colour));
            }
            meta.customName(title);
        }

        // The game cannot display high enchantment levels, so the tooltip is written here instead.
        List<Component> lore = new ArrayList<>();
        enchants.forEach((enchant, power) -> lore.add(enchant.description()
                .append(Component.text(" " + power))
                .color(NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)));
        if (level > 0) {
            lore.add(Component.text("Requires combat level " + level, NamedTextColor.RED)
                    .decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.values());

        meta.getPersistentDataContainer().set(GEAR_KEY, PersistentDataType.BYTE, (byte) 1);
        if (level > 0) {
            meta.getPersistentDataContainer().set(LEVEL_KEY, PersistentDataType.INTEGER, level);
        } else {
            meta.getPersistentDataContainer().remove(LEVEL_KEY);
        }
        stack.setItemMeta(meta);
        return stack;
    }
}
