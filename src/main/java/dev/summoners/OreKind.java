package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;

/**
 * Every custom ore. To add one, add a line here: the mining, sizes, command, saving and regrowing all come with it.
 * One that should not look like a cluster of crystals needs a new {@link Shape} too.
 */
enum OreKind {

    //  item name, ore name, text colour, glow, item dropped, price, shaft (also the mining particles), face, point,
    //  shape, toughness of the small, medium and large ore, XP
    PEBBLES("Pebbles", "Pebbles", NamedTextColor.GOLD, 0xD9906A, Material.BRICK, 2, Material.GRANITE, null, null,
            Shape.PEBBLES, new double[] {1, 1.2, 1.4}, 0.4),
    FLINT("Flint", "Flint", NamedTextColor.GRAY, 0x8A8A99, Material.FLINT, 4, Material.DEEPSLATE_TILES, null, null,
            Shape.FLINT, new double[] {2, 2.2, 2.4}, 0.6),
    COAL("Coal", "Coal ore", NamedTextColor.DARK_GRAY, 0x3A3A42, Material.COAL, 6, Material.COAL_BLOCK, null, null,
            Shape.COAL, new double[] {1.4, 1.5, 1.6}, 0.8),
    CLAY("Clay", "Clay", NamedTextColor.LIGHT_PURPLE, 0xB46E68, Material.CLAY_BALL, 8, Material.GRANITE, null, null,
            Shape.CLAY, new double[] {1.8, 2, 2.2}, 0.9),
    COPPER("Copper", "Copper ore", NamedTextColor.GOLD, 0xC06C50, Material.RAW_COPPER, 10, Material.COPPER_BLOCK, null,
            null, Shape.COPPER, new double[] {2.4, 2.6, 2.8}, 1),
    TIN("Tin", "Tin ore", NamedTextColor.WHITE, 0xC8D0C4, Material.IRON_NUGGET, 12, Material.IRON_BLOCK, null,
            null, Shape.TIN, new double[] {2.6, 2.8, 3}, 1.1),
    RUBY("Ruby", "Ruby ore", NamedTextColor.RED, 0xFF1E50, Material.RED_DYE, 25, Material.REDSTONE_BLOCK,
            Material.RED_CONCRETE, Material.RED_CONCRETE_POWDER, Shape.CRYSTALS, new double[] {1, 1, 1}, 1);

    /** How an ore is modelled. Each one is built in {@link OreModels}. */
    enum Shape {
        CRYSTALS,
        PEBBLES,
        FLINT,
        COAL,
        CLAY,
        COPPER,
        TIN
    }

    /** What the item it drops is called, and what the ore in the world is called. */
    final String label;
    final String title;
    final NamedTextColor colour;
    final Color glow;
    final Material drop;
    /** Coins /sell pays for one. */
    final int price;
    final Material shaft;
    final Material face;
    final Material point;
    final Shape shape;
    /**
     * For each size, how many times as long it takes to mine as a ruby of that size; and how many times the mining
     * XP of a ruby it gives.
     */
    final double[] toughness;
    final double xp;

    OreKind(String label, String title, NamedTextColor colour, int glow, Material drop, int price, Material shaft, Material face,
            Material point, Shape shape, double[] toughness, double xp) {
        this.label = label;
        this.title = title;
        this.colour = colour;
        this.glow = Color.fromRGB(glow);
        this.drop = drop;
        this.price = price;
        this.shaft = shaft;
        this.face = face;
        this.point = point;
        this.shape = shape;
        this.toughness = toughness;
        this.xp = xp;
    }
}
