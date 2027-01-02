package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** The settings shared by every placed copy of one summoner. */
public final class SummonerType {

    /** Marks a sellable item. Only summoners add it, so ordinary items cannot be sold. */
    static final NamespacedKey PRICE_KEY = new NamespacedKey("summoners", "sell_price");

    final UUID id;
    final String name;
    /** True for /spawners types, which spawn mobs; false for /summoner types, which drop items. */
    final boolean spawner;

    /** The mob a spawner spawns, or null until one is chosen. */
    EntityType mob;
    /** What the mob wears and holds. */
    final Map<EquipmentSlot, ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);
    /** The mob's health in half hearts, or 0 for its normal health. */
    int health;
    /** The most mobs one placed spawner can have alive at once. */
    int maxMobs = 10;
    /** True to tell everyone in chat when this spawner spawns. */
    boolean announce;
    /**
     * XP given, or -1 for normal. Spawners: when a player kills the mob. Block mode: when the placed
     * block is mined. Item mode: with every spawn.
     */
    int orbXp = -1;
    /** Combat experience for killing the mob, or -1 to go by its maximum health. */
    int combatXp = -1;
    /** Melee damage, or 0 for normal. */
    double damage;
    /** Size and speed as multiples of normal, or 0 for normal. */
    double size;
    double speed;
    /** How many blocks away the mob notices players, or 0 for normal. */
    int sight;
    /** True to show a health bar at the top of the screen to nearby players. */
    boolean bossBar;
    /** True to make the mob chase and hit players, even if it is normally harmless. */
    boolean aggressive;
    /** What the mob can drop. */
    final List<Loot> loot = new ArrayList<>();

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
    /** True to place real blocks in the world, false to drop items. */
    boolean placeBlock;
    /** The custom ore grown instead of a block, in block mode, or null for ordinary blocks. */
    OreKind ore;
    /** How often each size of ore grows: small, medium and large, out of their total. */
    int[] oreSizes = {60, 30, 10};
    /** How many times longer a placed block takes to mine; 1 is normal. */
    double toughness = 1;
    /** What a placed block gives when mined, or null for its normal drops. */
    ItemStack minedDrop;
    /** Coins paid for each spawned item, or 0 if it cannot be sold. */
    int price;

    SummonerType(UUID id, String name, boolean spawner) {
        this.spawner = spawner;
        this.id = id;
        this.name = name;
    }

    boolean growsOre() {
        return !spawner && placeBlock && ore != null;
    }

    /** "summoner" or "spawner", for messages. */
    String noun() {
        return spawner ? "spawner" : "summoner";
    }

    /** The styled name of the spawned mob, or null if it keeps its normal name. */
    Component mobName() {
        if (mob == null || !isStyled()) {
            return null;
        }
        Component base = customName != null ? Component.text(customName)
                : Component.translatable(mob.translationKey());
        base = base.decoration(TextDecoration.BOLD, bold);
        if (colour != null) {
            base = base.color(TextColor.fromHexString(colour));
        }
        return base;
    }

    /** Blocks that can be placed on their own: nothing two blocks big, such as doors, beds and tall plants. */
    static boolean canBePlaced(Material material) {
        if (material.isLegacy() || !material.isBlock() || !material.isItem() || material.isAir()) {
            return false;
        }
        String name = material.name();
        if (name.endsWith("_BED")) {
            return false;
        }
        return name.endsWith("_STAIRS") || name.endsWith("TRAPDOOR")
                || !(material.createBlockData() instanceof org.bukkit.block.data.Bisected);
    }

    boolean isStyled() {
        return customName != null || colour != null || bold;
    }

    /** The styled name of the spawned item, or null if it keeps its normal name. */
    Component displayName() {
        return item == null ? null : styledName(item);
    }

    private Component styledName(ItemStack of) {
        if (!isStyled()) {
            return null;
        }
        Component base = customName != null ? Component.text(customName) : of.effectiveName();
        base = base.decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, bold);
        if (colour != null) {
            base = base.color(TextColor.fromHexString(colour));
        }
        return base;
    }

    /** A fresh copy of the spawned item with name settings applied. */
    ItemStack createStack() {
        return finish(item);
    }

    /** The custom mined drop, with the same name and price settings. */
    ItemStack createMinedDrop() {
        ItemStack stack = finish(minedDrop);
        stack.setAmount(minedDrop.getAmount());
        return stack;
    }

    /**
     * Rolls the drop list, each entry on its own chance. An entry that comes up gives its stack this
     * many times over.
     */
    List<ItemStack> rollDrops(int times) {
        List<ItemStack> drops = new ArrayList<>();
        // The spawner's name only makes sense when there is one thing to give it to.
        boolean rename = isStyled() && loot.size() == 1;
        for (Loot entry : loot) {
            if (ThreadLocalRandom.current().nextDouble(100) >= entry.chance) {
                continue;
            }
            ItemStack stack = price == 0 && !rename ? entry.item.clone() : finish(entry.item, rename);
            for (int left = entry.item.getAmount() * times; left > 0; ) {
                ItemStack part = stack.clone();
                part.setAmount(Math.min(left, part.getMaxStackSize()));
                left -= part.getAmount();
                drops.add(part);
            }
        }
        return drops;
    }

    private ItemStack finish(ItemStack template) {
        return finish(template, true);
    }

    private ItemStack finish(ItemStack template, boolean rename) {
        ItemStack stack = template.clone();
        ItemMeta meta = stack.getItemMeta();
        Component display = rename ? styledName(template) : null;
        if (display != null) {
            meta.customName(display);
        }
        // The only description is the sell price: hide enchantments, attributes and the rest.
        meta.addItemFlags(ItemFlag.values());
        List<Component> lore = new ArrayList<>();
        if (meta.getPersistentDataContainer().has(GearDraft.GEAR_KEY, PersistentDataType.BYTE) && meta.hasLore()) {
            lore.addAll(meta.lore());
        }
        if (price > 0) {
            lore.add(Component.text("Sells for " + price + (price == 1 ? " coin" : " coins"), NamedTextColor.GOLD)
                    .decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(lore);
        if (price == 0) {
            meta.getPersistentDataContainer().remove(PRICE_KEY);
        } else {
            meta.getPersistentDataContainer().set(PRICE_KEY, PersistentDataType.INTEGER, price);
        }
        stack.setItemMeta(meta);
        return stack;
    }
}
