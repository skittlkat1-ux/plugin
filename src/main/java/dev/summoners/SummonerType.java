package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.UUID;

/** The settings shared by every placed copy of one summoner. */
public final class SummonerType {

    /** Marks a sellable item. Only summoners add it, so ordinary items cannot be sold. */
    static final NamespacedKey PRICE_KEY = new NamespacedKey("summoners", "sell_price");

    final UUID id;
    final String name;

    /** Template for the spawned item (amount 1), or null until one is chosen. */
    ItemStack item;
    int amount = 1;
    int interval = 5;
    int offsetX = 0;
    int offsetY = 1;
    int offsetZ = 0;
    Material block = Material.SPAWNER;
    String customName;
    String colour;
    boolean bold;
    /** Coins paid for each spawned item, or 0 if it cannot be sold. */
    int price;

    SummonerType(UUID id, String name) {
        this.id = id;
        this.name = name;
    }

    boolean isStyled() {
        return customName != null || colour != null || bold;
    }

    /** The styled name of the spawned item, or null if it keeps its normal name. */
    Component displayName() {
        if (item == null || !isStyled()) {
            return null;
        }
        Component base = customName != null ? Component.text(customName) : item.effectiveName();
        base = base.decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, bold);
        if (colour != null) {
            base = base.color(TextColor.fromHexString(colour));
        }
        return base;
    }

    /** A fresh copy of the spawned item with name settings applied. */
    ItemStack createStack() {
        ItemStack stack = item.clone();
        ItemMeta meta = stack.getItemMeta();
        Component display = displayName();
        if (display != null) {
            meta.customName(display);
        }
        // The only description is the sell price: hide enchantments, attributes and the rest.
        meta.addItemFlags(ItemFlag.values());
        meta.lore(price == 0 ? null : List.of(
                Component.text("Sells for " + price + (price == 1 ? " coin" : " coins"), NamedTextColor.GOLD)
                        .decoration(TextDecoration.ITALIC, false)));
        if (price == 0) {
            meta.getPersistentDataContainer().remove(PRICE_KEY);
        } else {
            meta.getPersistentDataContainer().set(PRICE_KEY, PersistentDataType.INTEGER, price);
        }
        stack.setItemMeta(meta);
        return stack;
    }
}
