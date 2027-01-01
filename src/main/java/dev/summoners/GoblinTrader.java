package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Grubbin, a friendly goblin behind a yellow-roofed stall of cave goods. Right-clicking him opens the shop. */
final class GoblinTrader extends Stall {

    private enum Group { STALL, BODY, HEAD, LEFT_EAR, RIGHT_EAR, OFFER_ARM, REST_ARM }

    private static final float GOBLIN_Z = -0.15f;
    private static final float[][] LANTERNS = {{-2.05f, 2.5f, 1.2f}, {1.3f, 2.55f, 1.15f}, {2.3f, 2.25f, 1.15f}};
    private static final List<Part> PARTS = build();

    /** 0 minding his wares and 1 holding out a hand to a customer. */
    private float greet;

    GoblinTrader(SummonersPlugin plugin) {
        super(plugin, "goblin.yml");
    }

    @Override
    String title() {
        return "Grubbin Goldtooth";
    }

    @Override
    NamedTextColor colour() {
        return NamedTextColor.GOLD;
    }

    @Override
    String hint() {
        return "Right-click to trade";
    }

    @Override
    List<Part> parts() {
        return PARTS;
    }

    @Override
    double depth() {
        return 1.2;
    }

    @Override
    double characterZ() {
        return GOBLIN_Z;
    }

    @Override
    double tagHeight() {
        return 4.2;
    }

    @Override
    void click(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_TRADE, 1, 1.35f);
        player.performCommand("shop");
    }

    @Override
    void animate(Location home, Player near) {
        boolean close = near != null && near.getLocation().distanceSquared(home) < 6 * 6;
        greet = Math.clamp(greet + (close ? 0.07f : -0.07f), 0, 1);
        if (near != null && time % 10 == 0) {
            for (float[] lantern : LANTERNS) {
                home.getWorld().spawnParticle(Particle.SMALL_FLAME,
                        spot(home, lantern[0], lantern[1], lantern[2] + 0.2), 1, 0.05, 0.05, 0.05, 0);
            }
            home.getWorld().spawnParticle(Particle.WITCH, spot(home, -1.5, 1.9, 0.55), 1, 0.2, 0.15, 0.15, 0);
        }
    }

    @Override
    Transformation pose(Part part) {
        Quaternionf turn = new Quaternionf()
                .rotateX((float) Math.toRadians(part.tiltX()))
                .rotateZ((float) Math.toRadians(part.tiltZ()));
        Vector3f size = new Vector3f(part.wide(), part.tall(), part.deep());
        Vector3f corner = turn.transform(new Vector3f(size).mul(-0.5f)).add(part.x(), part.y(), part.z());
        Group group = (Group) part.group();
        float breath = (float) Math.sin(time * 0.07);
        if (group == Group.HEAD || group == Group.LEFT_EAR || group == Group.RIGHT_EAR) {
            if (group != Group.HEAD) {
                // An ear flicks now and then.
                int side = group == Group.LEFT_EAR ? 1 : -1;
                int at = (time + (side > 0 ? 0 : 70)) % 140;
                float flick = at < 16 ? (float) Math.sin(at * Math.PI / 8) * 0.22f : 0;
                turn = turned(corner, turn, new Vector3f(side * 0.34f, 2.07f, GOBLIN_Z),
                        new Quaternionf().rotateZ(side * flick));
            }
            turn = turned(corner, turn, new Vector3f(0, 1.75f, GOBLIN_Z),
                    new Quaternionf().rotateY(look * 0.7f).rotateX(breath * 0.04f));
            corner.y += breath * 0.02f;
        } else if (group == Group.BODY) {
            corner.y += breath * 0.015f;
        } else if (group == Group.OFFER_ARM) {
            // Lies on the counter until someone comes, then is held out, palm up.
            float lift = -greet * (0.45f + (float) Math.sin(time * 0.1) * 0.1f);
            turn = turned(corner, turn, new Vector3f(0.5f, 1.6f, GOBLIN_Z),
                    new Quaternionf().rotateY(greet * 0.25f).rotateX(lift));
        } else if (group == Group.REST_ARM) {
            // Drums on the counter.
            int at = time % 120;
            float tap = at < 30 ? (float) Math.abs(Math.sin(at * Math.PI / 10)) * 0.09f : 0;
            turn = turned(corner, turn, new Vector3f(-0.5f, 1.6f, GOBLIN_Z), new Quaternionf().rotateX(-tap));
        }
        return new Transformation(corner, turn, size, new Quaternionf());
    }

    private static Quaternionf turned(Vector3f corner, Quaternionf turn, Vector3f pivot, Quaternionf by) {
        corner.sub(pivot);
        by.transform(corner);
        corner.add(pivot);
        return new Quaternionf(by).mul(turn);
    }

    // The model.

    private static void add(List<Part> parts, Group group, Material block, double x, double y, double z,
                            double wide, double tall, double deep, double tiltX, double tiltZ, boolean lit) {
        parts.add(new Part(group, block, (float) x, (float) y, (float) z, (float) wide, (float) tall, (float) deep,
                (float) tiltX, (float) tiltZ, lit));
    }

    private static void box(List<Part> parts, Group group, Material block, double x, double y, double z,
                            double wide, double tall, double deep) {
        add(parts, group, block, x, y, z, wide, tall, deep, 0, 0, false);
    }

    private static void stall(List<Part> parts, Material block, double x, double y, double z, double wide,
                              double tall, double deep) {
        box(parts, Group.STALL, block, x, y, z, wide, tall, deep);
    }

    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        frame(parts);
        roof(parts);
        goods(parts);
        grubbin(parts);
        return List.copyOf(parts);
    }

    /** The counter, posts and the rubble round them. */
    private static void frame(List<Part> parts) {
        Random random = new Random(5);
        Material wood = Material.STRIPPED_SPRUCE_LOG;
        Material dark = Material.DARK_OAK_PLANKS;
        Material rope = Material.BROWN_WOOL;
        // Plank counter on a footing of stones.
        for (int row = 0; row < 3; row++) {
            stall(parts, row == 1 ? Material.SPRUCE_PLANKS : dark, 0, 0.35 + row * 0.25, 0.65, 3.8, 0.23, 0.22);
        }
        stall(parts, Material.SPRUCE_PLANKS, 0, 1.06, 0.6, 4.0, 0.14, 0.75);
        for (double x : new double[] {-1.85, -0.95, 0.95, 1.85}) {
            stall(parts, wood, x, 0.6, 0.78, 0.22, 1.15, 0.22);
            stall(parts, rope, x, 0.92, 0.78, 0.26, 0.09, 0.26);
        }
        for (int side : new int[] {1, -1}) {
            stall(parts, wood, side * 2.1, 1.65, 0.75, 0.3, 3.3, 0.3);
            stall(parts, wood, side * 2.1, 1.65, -0.95, 0.3, 3.3, 0.3);
            for (double y : new double[] {2.05, 2.16, 3.05}) {
                stall(parts, rope, side * 2.1, y, 0.75, 0.36, 0.09, 0.36);
            }
            stall(parts, dark, side * 2.1, 3.15, -0.1, 0.22, 0.22, 2.2);
            stall(parts, Material.MUD_BRICKS, side * 2.1, 3.42, 0.75, 0.42, 0.26, 0.42);
        }
        stall(parts, dark, 0, 3.15, 0.75, 4.5, 0.2, 0.2);
        stall(parts, dark, 0, 3.15, -0.95, 4.5, 0.2, 0.2);
        stall(parts, dark, 0, 1.75, -1.1, 4.0, 2.6, 0.12);
        Material[] stones = {Material.MUD_BRICKS, Material.PACKED_MUD, Material.DRIPSTONE_BLOCK,
                Material.BROWN_TERRACOTTA, Material.TUFF};
        for (double x = -2.8; x <= 2.85; x += 0.47) {
            double size = 0.3 + random.nextDouble() * 0.22;
            add(parts, Group.STALL, stones[random.nextInt(stones.length)], x + random.nextDouble() * 0.1,
                    size * 0.4, 1.05 + random.nextDouble() * 0.25, size * 1.2, size, size,
                    random.nextDouble() * 24 - 12, random.nextDouble() * 24 - 12, false);
        }
        // Barrels and crates to either side.
        for (int side : new int[] {1, -1}) {
            stall(parts, Material.BARREL, side * 2.65, 0.45, 0.35, 0.7, 0.9, 0.7);
            stall(parts, Material.SPRUCE_PLANKS, side * 2.75, 0.3, -0.45, 0.7, 0.6, 0.7);
            stall(parts, Material.BARREL, side * 2.7, 0.88, -0.45, 0.55, 0.55, 0.55);
        }
    }

    /** A peaked roof of yellow cloth with a ragged front, and the cloth over the counter. */
    private static void roof(List<Part> parts) {
        Material cloth = Material.YELLOW_TERRACOTTA;
        for (int side : new int[] {1, -1}) {
            add(parts, Group.STALL, cloth, side * 1.2, 3.58, -0.1, 2.55, 0.1, 2.35, 0, side * -14, false);
        }
        stall(parts, Material.STRIPPED_SPRUCE_LOG, 0, 3.86, -0.1, 0.22, 0.14, 2.45);
        double[] drops = {0.62, 0.4, 0.3, 0.46, 0.24, 0.34, 0.2, 0.28, 0.42, 0.32, 0.78, 0.9, 0.55};
        for (int i = 0; i < drops.length; i++) {
            double x = -2.28 + i * 0.38;
            double top = 3.88 - Math.abs(x) * 0.25;
            stall(parts, cloth, x, top - drops[i] / 2, 1.08, 0.39, drops[i], 0.07);
        }
        emblem(parts, 1.52, 3.12, 1.13, 0.3);
        // Over the counter.
        stall(parts, cloth, 0, 1.15, 0.62, 1.7, 0.05, 0.82);
        stall(parts, cloth, 0, 0.86, 1.01, 1.7, 0.56, 0.05);
        double[] hem = {0.34, 0.2, 0.28, 0.4, 0.26, 0.16, 0.3};
        for (int i = 0; i < hem.length; i++) {
            stall(parts, cloth, -0.73 + i * 0.243, 0.58 - hem[i] / 2, 1.01, 0.25, hem[i], 0.045);
        }
        emblem(parts, 0, 0.72, 1.05, 0.36);
    }

    /** A brown diamond with four nubs and a yellow middle. */
    private static void emblem(List<Part> parts, double x, double y, double z, double size) {
        Material brown = Material.BROWN_CONCRETE;
        add(parts, Group.STALL, brown, x, y, z, size, size, 0.03, 0, 45, false);
        add(parts, Group.STALL, Material.YELLOW_TERRACOTTA, x, y, z + 0.01, size * 0.4, size * 0.4, 0.03, 0, 45,
                false);
        for (int side : new int[] {1, -1}) {
            stall(parts, brown, x + side * size * 0.75, y, z, size * 0.22, size * 0.22, 0.03);
            stall(parts, brown, x, y + side * size * 0.75, z, size * 0.22, size * 0.22, 0.03);
        }
    }

    private static void goods(List<Part> parts) {
        // A crate of crystals, on his right.
        stall(parts, Material.SPRUCE_PLANKS, -1.5, 1.38, 0.5, 0.74, 0.44, 0.6);
        stall(parts, Material.DARK_OAK_PLANKS, -1.5, 1.6, 0.5, 0.8, 0.07, 0.66);
        double[][] crystals = {{-1.5, 2.0, 0.17, 0.75, 0}, {-1.72, 1.85, 0.13, 0.46, 24},
                {-1.28, 1.86, 0.13, 0.5, -22}, {-1.62, 1.8, 0.11, 0.36, 8}, {-1.38, 1.78, 0.1, 0.32, -6}};
        for (double[] c : crystals) {
            add(parts, Group.STALL, Material.AMETHYST_BLOCK, c[0], c[1], 0.5, c[2], c[3], c[2], 0, c[4], true);
        }
        // Skull, pots, a sack and loose trinkets.
        Material bone = Material.BONE_BLOCK;
        stall(parts, bone, 1.55, 1.38, 0.68, 0.4, 0.32, 0.36);
        stall(parts, bone, 1.55, 1.2, 0.72, 0.26, 0.12, 0.28);
        for (int side : new int[] {1, -1}) {
            stall(parts, Material.BLACK_CONCRETE, 1.55 + side * 0.09, 1.37, 0.865, 0.1, 0.1, 0.02);
        }
        stall(parts, Material.BLACK_CONCRETE, 1.55, 1.27, 0.865, 0.05, 0.07, 0.02);
        for (double[] pot : new double[][] {{1.12, 0.4, 1.0}, {1.75, 0.34, 1.35}}) {
            double x = pot[0];
            double z = pot[1];
            double s = pot[2];
            stall(parts, Material.TERRACOTTA, x, 1.13 + 0.18 * s, z, 0.34 * s, 0.34 * s, 0.34 * s);
            stall(parts, Material.TERRACOTTA, x, 1.13 + 0.42 * s, z, 0.18 * s, 0.14 * s, 0.18 * s);
            stall(parts, Material.BROWN_TERRACOTTA, x, 1.13 + 0.52 * s, z, 0.25 * s, 0.06 * s, 0.25 * s);
        }
        stall(parts, Material.BROWN_WOOL, -0.98, 1.3, 0.45, 0.34, 0.32, 0.32);
        stall(parts, Material.BROWN_WOOL, -0.98, 1.52, 0.45, 0.16, 0.14, 0.16);
        stall(parts, Material.HAY_BLOCK, -0.98, 1.47, 0.45, 0.2, 0.05, 0.2);
        for (double[] nugget : new double[][] {{-0.2, 0.82}, {0.05, 0.9}, {0.2, 0.76}, {-0.02, 0.7}}) {
            add(parts, Group.STALL, Material.GOLD_BLOCK, nugget[0], 1.22, nugget[1], 0.1, 0.08, 0.1, 0,
                    nugget[0] * 60, false);
        }
        // Lanterns on chains.
        for (float[] l : LANTERNS) {
            stall(parts, Material.IRON_BARS, l[0], l[1] + 0.5, l[2], 0.16, 0.45, 0.16);
            stall(parts, Material.DARK_OAK_PLANKS, l[0], l[1] + 0.25, l[2], 0.42, 0.08, 0.42);
            add(parts, Group.STALL, Material.SHROOMLIGHT, l[0], l[1], l[2], 0.3, 0.42, 0.3, 0, 0, true);
            stall(parts, Material.DARK_OAK_PLANKS, l[0], l[1] - 0.25, l[2], 0.38, 0.08, 0.38);
            for (int a : new int[] {1, -1}) {
                for (int b : new int[] {1, -1}) {
                    stall(parts, Material.DARK_OAK_PLANKS, l[0] + a * 0.17, l[1], l[2] + b * 0.17, 0.05, 0.44, 0.05);
                }
            }
        }
    }

    private static void grubbin(List<Part> parts) {
        Material skin = Material.LIME_TERRACOTTA;
        Material hood = Material.BROWN_TERRACOTTA;
        Material shirt = Material.TERRACOTTA;
        double z = GOBLIN_Z;
        Group body = Group.BODY;
        box(parts, body, Material.BROWN_WOOL, 0, 1.25, z, 1.05, 0.65, 0.6);
        box(parts, body, shirt, 0, 1.62, z, 0.94, 0.34, 0.56);
        box(parts, body, hood, 0, 1.5, z - 0.22, 1.18, 0.75, 0.28);
        for (int side : new int[] {1, -1}) {
            add(parts, body, hood, side * 0.26, 1.58, z + 0.29, 0.2, 0.52, 0.06, 0, side * 28, false);
        }
        box(parts, body, Material.GOLD_BLOCK, 0, 1.4, z + 0.33, 0.12, 0.12, 0.05);
        // Round face, big nose and a toothy grin.
        Group head = Group.HEAD;
        box(parts, head, skin, 0, 2.06, z, 0.68, 0.58, 0.56);
        box(parts, head, skin, 0, 1.96, z + 0.02, 0.76, 0.34, 0.5);
        box(parts, head, skin, 0, 2.02, z + 0.36, 0.2, 0.24, 0.24);
        box(parts, head, skin, 0, 1.96, z + 0.47, 0.25, 0.14, 0.1);
        box(parts, head, Material.BLACK_CONCRETE, 0, 1.86, z + 0.285, 0.38, 0.045, 0.02);
        for (int side : new int[] {1, -1}) {
            box(parts, head, Material.BLACK_CONCRETE, side * 0.2, 1.885, z + 0.285, 0.06, 0.05, 0.022);
            box(parts, head, side > 0 ? Material.GOLD_BLOCK : Material.BONE_BLOCK, side * 0.13, 1.9, z + 0.3, 0.05,
                    0.08, 0.03);
            box(parts, head, Material.WHITE_CONCRETE, side * 0.18, 2.15, z + 0.285, 0.12, 0.08, 0.02);
            box(parts, head, Material.BLACK_CONCRETE, side * 0.165, 2.145, z + 0.297, 0.06, 0.07, 0.015);
            add(parts, head, Material.GREEN_TERRACOTTA, side * 0.18, 2.23, z + 0.3, 0.2, 0.05, 0.05, 0, side * 10,
                    false);
            // The hood frames the face.
            box(parts, head, hood, side * 0.4, 2.1, z - 0.06, 0.12, 0.68, 0.56);
            Group ear = side > 0 ? Group.LEFT_EAR : Group.RIGHT_EAR;
            add(parts, ear, skin, side * 0.55, 2.12, z, 0.34, 0.2, 0.09, 0, side * 16, false);
            add(parts, ear, skin, side * 0.8, 2.21, z, 0.24, 0.11, 0.07, 0, side * 24, false);
            add(parts, ear, Material.PINK_TERRACOTTA, side * 0.56, 2.12, z + 0.05, 0.22, 0.09, 0.02, 0, side * 16,
                    false);
        }
        box(parts, head, hood, 0, 2.44, z - 0.02, 0.9, 0.18, 0.68);
        box(parts, head, hood, 0, 2.57, z - 0.12, 0.62, 0.12, 0.48);
        box(parts, head, hood, 0, 2.08, z - 0.34, 0.86, 0.72, 0.16);
        // Arms reaching to the counter.
        for (int side : new int[] {1, -1}) {
            Group arm = side > 0 ? Group.OFFER_ARM : Group.REST_ARM;
            add(parts, arm, shirt, side * 0.6, 1.5, z + 0.12, 0.28, 0.32, 0.46, 25, side * -10, false);
            add(parts, arm, skin, side * 0.62, 1.29, z + 0.46, 0.22, 0.2, 0.46, 8, 0, false);
            add(parts, arm, hood, side * 0.62, 1.32, z + 0.33, 0.25, 0.23, 0.1, 8, 0, false);
            box(parts, arm, skin, side * 0.58, 1.23, z + 0.74, 0.27, 0.1, 0.2);
            for (int finger = -1; finger <= 1; finger++) {
                box(parts, arm, skin, side * 0.58 + finger * 0.09, 1.22, z + 0.89, 0.07, 0.07, 0.13);
            }
        }
    }
}
