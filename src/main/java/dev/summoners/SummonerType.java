package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.UUID;

/** The settings shared by every placed copy of one summoner. */
public final class SummonerType {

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
        Component display = displayName();
        if (display != null) {
            ItemMeta meta = stack.getItemMeta();
            meta.customName(display);
            stack.setItemMeta(meta);
        }
        return stack;
    }
}
