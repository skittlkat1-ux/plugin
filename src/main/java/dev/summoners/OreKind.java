package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;

/**
 * Every custom ore. To add one, add a line here: the mining, sizes, command, saving and regrowing all come with it.
 * One that should not look like a cluster of crystals needs a new {@link Shape} too.
 */
enum OreKind {

    //   name     text colour         glow      item dropped      price  shaft                    face                    point                          shape             toughness  XP
    RUBY("Ruby", NamedTextColor.RED, 0xFF1E50, Material.RED_DYE, 25, Material.REDSTONE_BLOCK, Material.RED_CONCRETE, Material.RED_CONCRETE_POWDER, Shape.CRYSTALS, 1, 1);

    /** How an ore is modelled. Each one is built in {@link OreModels}. */
    enum Shape {
        CRYSTALS
    }

    final String label;
    final NamedTextColor colour;
    final Color glow;
    final Material drop;
    /** Coins /sell pays for one. */
    final int price;
    final Material shaft;
    final Material face;
    final Material point;
    final Shape shape;
    /** How many times as long as a ruby it takes to mine, and how many times the mining XP it gives. */
    final double toughness;
    final double xp;

    OreKind(String label, NamedTextColor colour, int glow, Material drop, int price, Material shaft, Material face,
            Material point, Shape shape, double toughness, double xp) {
        this.label = label;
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
