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

/** Brannoc, a deepslate golem hammering at his anvil. Right-clicking him opens the reforge menu. */
final class Blacksmith extends Stall {

    private enum Group { STALL, BODY, HEAD, HAMMER_ARM, OTHER_ARM }

    private static final float GOLEM_Z = -0.35f;
    /** Ticks from one hammer blow to the next, and when in that the blow lands. */
    private static final int BLOW = 80;
    private static final int LANDS = 26;
    private static final List<Part> PARTS = build();

    Blacksmith(SummonersPlugin plugin) {
        super(plugin, "blacksmith.yml");
    }

    @Override
    String title() {
        return "Brannoc Ironhand";
    }

    @Override
    NamedTextColor colour() {
        return NamedTextColor.GOLD;
    }

    @Override
    String hint() {
        return "Right-click to reforge";
    }

    @Override
    List<Part> parts() {
        return PARTS;
    }

    @Override
    double depth() {
        return 1.6;
    }

    @Override
    double characterZ() {
        return GOLEM_Z;
    }

    @Override
    double tagHeight() {
        return 4.7;
    }

    @Override
    void click(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_IRON_GOLEM_REPAIR, 1, 0.8f);
        player.performCommand("reforge");
    }

    @Override
    void animate(Location home, Player near) {
        if (near == null) {
            return;
        }
        if (time % BLOW == LANDS) {
            Location anvil = spot(home, -0.25, 1.55, 0.8);
            home.getWorld().spawnParticle(Particle.LAVA, anvil, 4, 0.1, 0.05, 0.1, 0);
            home.getWorld().spawnParticle(Particle.CRIT, anvil, 14, 0.15, 0.1, 0.15, 0.35);
            home.getWorld().playSound(anvil, Sound.BLOCK_ANVIL_LAND, 0.25f, 1.5f);
        }
        if (time % 6 == 0) {
            home.getWorld().spawnParticle(Particle.SMALL_FLAME, spot(home, 1.75, 1.85, 0.25), 3, 0.25, 0.15, 0.2,
                    0.005);
            home.getWorld().spawnParticle(Particle.SMOKE, spot(home, 1.75, 2.3, 0.15), 3, 0.2, 0.2, 0.2, 0.01);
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
        float breath = (float) Math.sin(time * 0.06);
        // How high the hammer is: eased up slowly, then brought down fast.
        int at = time % BLOW;
        float raised = at < 20 ? (float) (0.5 - 0.5 * Math.cos(Math.PI * at / 20))
                : at < LANDS ? 1 - (float) (at - 20) / (LANDS - 20) : 0;
        if (group == Group.HAMMER_ARM) {
            turn = turned(corner, turn, new Vector3f(-1.0f, 2.4f, GOLEM_Z),
                    new Quaternionf().rotateX(-raised * 1.5f));
        } else if (group == Group.OTHER_ARM) {
            turn = turned(corner, turn, new Vector3f(1.0f, 2.4f, GOLEM_Z),
                    new Quaternionf().rotateX(-0.02f - breath * 0.02f));
        } else if (group == Group.HEAD) {
            turn = turned(corner, turn, new Vector3f(0, 2.55f, GOLEM_Z),
                    new Quaternionf().rotateY(look * 0.7f).rotateX(0.1f - raised * 0.14f));
            corner.y += breath * 0.025f;
        } else if (group == Group.BODY) {
            corner.y += breath * 0.02f;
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
        stonework(parts);
        woodwork(parts);
        forge(parts);
        brannoc(parts);
        return List.copyOf(parts);
    }

    private static void stone(List<Part> parts, Random random, double x, double y, double z, double size) {
        Material[] stones = {Material.DEEPSLATE_BRICKS, Material.COBBLED_DEEPSLATE, Material.DEEPSLATE_TILES,
                Material.POLISHED_DEEPSLATE, Material.COBBLED_DEEPSLATE, Material.TUFF};
        add(parts, Group.STALL, stones[random.nextInt(stones.length)], x, y, z,
                size * (0.92 + random.nextDouble() * 0.16), size * (0.92 + random.nextDouble() * 0.1), size,
                random.nextDouble() * 8 - 4, random.nextDouble() * 8 - 4, false);
    }

    /** The stepped deep slate walls, floor and counter. */
    private static void stonework(List<Part> parts) {
        Random random = new Random(9);
        for (double x = -3.0; x <= 3.05; x += 0.6) {
            stone(parts, random, x, 0.14, 1.45 + random.nextDouble() * 0.15, 0.45);
        }
        for (int side : new int[] {1, -1}) {
            // Walls stepping up to the posts.
            for (int column = 0; column < 3; column++) {
                for (int row = 0; row < 4 - column; row++) {
                    stone(parts, random, side * (2.35 + column * 0.52), 0.28 + row * 0.5, -0.6 + column * 0.2, 0.55);
                }
            }
            // The top corners of the roof.
            stone(parts, random, side * 2.45, 4.1, 0.1, 0.55);
            stone(parts, random, side * 2.45, 4.1, -0.5, 0.55);
            stone(parts, random, side * 2.0, 4.35, -0.5, 0.5);
            // The counter either side of the anvil.
            for (double x = 1.0; x <= 2.05; x += 0.5) {
                stone(parts, random, side * x, 0.27, 0.9, 0.5);
                stone(parts, random, side * x, 0.75, 0.9, 0.48);
                stall(parts, Material.DEEPSLATE_TILES, side * x, 1.07, 0.9, 0.52, 0.18, 0.6);
            }
        }
        // Back wall, open in the middle behind him.
        for (double y = 0.3; y < 2.5; y += 0.5) {
            for (double x = -2.0; x <= 2.05; x += 0.5) {
                stone(parts, random, x, y, -1.35, 0.5);
            }
        }
    }

    /** Posts, beams, yellow cloth, lanterns, the anvil banner and the tools. */
    private static void woodwork(List<Part> parts) {
        Material wood = Material.STRIPPED_SPRUCE_LOG;
        Material dark = Material.DARK_OAK_PLANKS;
        Material cloth = Material.YELLOW_TERRACOTTA;
        for (int side : new int[] {1, -1}) {
            stall(parts, wood, side * 2.15, 1.95, 0.6, 0.3, 3.9, 0.3);
            stall(parts, wood, side * 2.15, 1.95, -1.05, 0.3, 3.9, 0.3);
            stall(parts, dark, side * 2.15, 3.8, -0.2, 0.22, 0.22, 1.9);
            add(parts, Group.STALL, wood, side * 1.88, 3.4, 0.6, 0.16, 0.8, 0.16, 0, side * 45, false);
            stall(parts, dark, side * 2.65, 3.65, 0.65, 0.9, 0.18, 0.18);
            // A lantern on a chain.
            double x = side * 2.9;
            stall(parts, Material.IRON_BARS, x, 3.3, 0.65, 0.18, 0.55, 0.18);
            stall(parts, Material.POLISHED_BLACKSTONE, x, 3.0, 0.65, 0.46, 0.1, 0.46);
            add(parts, Group.STALL, Material.SHROOMLIGHT, x, 2.72, 0.65, 0.34, 0.46, 0.34, 0, 0, true);
            stall(parts, Material.POLISHED_BLACKSTONE, x, 2.45, 0.65, 0.42, 0.09, 0.42);
            for (int a : new int[] {1, -1}) {
                for (int b : new int[] {1, -1}) {
                    stall(parts, dark, x + a * 0.19, 2.72, 0.65 + b * 0.19, 0.06, 0.48, 0.06);
                }
            }
        }
        stall(parts, wood, 0, 3.8, 0.65, 4.9, 0.28, 0.3);
        stall(parts, dark, 0, 3.8, -1.05, 4.5, 0.22, 0.22);
        // Cloth thrown over the front beam.
        stall(parts, cloth, 0, 4.0, 0.15, 3.1, 0.09, 1.25);
        add(parts, Group.STALL, cloth, 0, 3.9, -0.8, 2.9, 0.09, 0.85, -16, 0, false);
        double[] drops = {0.75, 0.5, 0.36, 0.3, 0.44, 0.26, 0.4, 0.62, 0.48};
        for (int i = 0; i < drops.length; i++) {
            stall(parts, cloth, -1.4 + i * 0.35, 4.02 - drops[i] / 2, 0.83, 0.36, drops[i], 0.07);
        }
        // The banner with an anvil on it.
        double x = -2.0;
        stall(parts, dark, x, 3.22, 0.83, 0.95, 0.09, 0.09);
        stall(parts, cloth, x, 2.45, 0.85, 0.8, 1.45, 0.06);
        stall(parts, cloth, x - 0.24, 1.62, 0.85, 0.3, 0.24, 0.05);
        stall(parts, cloth, x + 0.26, 1.66, 0.85, 0.26, 0.16, 0.05);
        Material ink = Material.BLACKSTONE;
        stall(parts, ink, x, 2.68, 0.89, 0.5, 0.16, 0.03);
        stall(parts, ink, x, 2.46, 0.89, 0.2, 0.3, 0.03);
        stall(parts, ink, x, 2.27, 0.89, 0.38, 0.12, 0.03);
        // Tongs and chisels hung behind the banner.
        for (int i = 0; i < 3; i++) {
            double at = -1.75 + i * 0.24;
            stall(parts, Material.IRON_BARS, at, 3.35, -0.95, 0.12, 0.5, 0.12);
            stall(parts, Material.POLISHED_BLACKSTONE, at, 2.75 - i * 0.08, -0.95, 0.07, 0.7, 0.07);
            stall(parts, Material.IRON_BLOCK, at, 2.35 - i * 0.12, -0.95, 0.18, 0.14, 0.08);
        }
        // A crate and a barrel out front.
        stall(parts, Material.BARREL, -1.25, 0.42, 1.28, 0.7, 0.66, 0.55);
        stall(parts, Material.BARREL, 1.45, 0.5, 1.28, 0.62, 0.86, 0.55);
        for (double y : new double[] {0.25, 0.72}) {
            stall(parts, Material.POLISHED_BLACKSTONE, 1.45, y, 1.28, 0.66, 0.06, 0.59);
        }
    }

    /** The anvil in front of him and the fire beside it. */
    private static void forge(List<Part> parts) {
        Material iron = Material.NETHERITE_BLOCK;
        stall(parts, Material.POLISHED_DEEPSLATE, -0.15, 0.35, 0.82, 0.85, 0.7, 0.7);
        stall(parts, iron, -0.15, 0.79, 0.82, 0.72, 0.18, 0.52);
        stall(parts, iron, -0.15, 1.05, 0.82, 0.4, 0.36, 0.34);
        stall(parts, iron, -0.15, 1.33, 0.82, 1.15, 0.24, 0.55);
        stall(parts, iron, 0.54, 1.36, 0.82, 0.26, 0.15, 0.28);
        add(parts, Group.STALL, Material.SHROOMLIGHT, 0.12, 1.49, 0.82, 0.42, 0.07, 0.14, 0, 0, true);
        // The hearth.
        stall(parts, Material.DEEPSLATE_BRICKS, 1.75, 0.65, 0.15, 0.95, 1.3, 0.95);
        add(parts, Group.STALL, Material.MAGMA_BLOCK, 1.75, 1.33, 0.18, 0.75, 0.08, 0.75, 0, 0, true);
        add(parts, Group.STALL, Material.FIRE, 1.75, 1.75, 0.2, 0.72, 0.8, 0.72, 0, 0, true);
        for (int side : new int[] {1, -1}) {
            stall(parts, Material.COBBLED_DEEPSLATE, 1.75 + side * 0.48, 1.55, 0.15, 0.2, 0.5, 0.95);
        }
        stall(parts, Material.COBBLED_DEEPSLATE, 1.75, 2.0, -0.35, 1.15, 1.3, 0.25);
        stall(parts, Material.DEEPSLATE_TILES, 1.75, 2.75, -0.5, 0.8, 0.35, 0.5);
    }

    private static void brannoc(List<Part> parts) {
        Material slate = Material.DEEPSLATE;
        Material smooth = Material.POLISHED_DEEPSLATE;
        Material rough = Material.COBBLED_DEEPSLATE;
        Material leather = Material.BROWN_TERRACOTTA;
        Material brass = Material.HONEYCOMB_BLOCK;
        double z = GOLEM_Z;
        Group body = Group.BODY;
        box(parts, body, rough, 0, 0.7, z - 0.1, 1.2, 1.1, 0.6);
        box(parts, body, slate, 0, 1.95, z - 0.1, 1.55, 1.25, 0.8);
        box(parts, body, smooth, 0, 2.35, z - 0.14, 1.8, 0.5, 0.75);
        // A leather apron held by two straps.
        box(parts, body, leather, 0, 1.62, z + 0.34, 1.05, 1.0, 0.08);
        box(parts, body, leather, 0, 2.2, z + 0.33, 0.8, 0.28, 0.07);
        box(parts, body, Material.BROWN_CONCRETE, 0, 1.85, z + 0.4, 0.6, 0.06, 0.03);
        for (int side : new int[] {1, -1}) {
            add(parts, body, Material.BROWN_CONCRETE, side * 0.43, 2.42, z + 0.28, 0.16, 0.48, 0.08, -10, 0, false);
            box(parts, body, brass, side * 0.42, 2.26, z + 0.4, 0.18, 0.18, 0.06);
            add(parts, body, rough, side * 0.95, 2.6, z - 0.08, 0.68, 0.48, 0.74, 0, side * -10, false);
        }
        Group head = Group.HEAD;
        box(parts, head, smooth, 0, 2.93, z + 0.06, 0.72, 0.62, 0.64);
        box(parts, head, slate, 0, 3.2, z + 0.1, 0.8, 0.14, 0.7);
        box(parts, head, rough, 0, 2.68, z + 0.22, 0.52, 0.18, 0.4);
        for (int side : new int[] {1, -1}) {
            add(parts, head, Material.SHROOMLIGHT, side * 0.17, 2.98, z + 0.385, 0.18, 0.09, 0.03, 0, side * 8, true);
        }
        // His right arm, with the hammer resting on the anvil.
        Group arm = Group.HAMMER_ARM;
        add(parts, arm, slate, -1.08, 2.1, z + 0.18, 0.46, 0.8, 0.48, -30, 0, false);
        add(parts, arm, smooth, -0.94, 1.72, z + 0.6, 0.46, 0.44, 0.78, 10, 14, false);
        box(parts, arm, rough, -0.78, 1.68, z + 1.04, 0.46, 0.42, 0.4);
        box(parts, arm, Material.STRIPPED_SPRUCE_LOG, -0.55, 1.68, 0.76, 0.6, 0.13, 0.13);
        box(parts, arm, Material.NETHERITE_BLOCK, -0.25, 1.69, 0.8, 0.34, 0.36, 0.56);
        box(parts, arm, brass, -0.25, 1.69, 0.8, 0.38, 0.09, 0.6);
        // His left arm, holding the work with a pair of tongs.
        arm = Group.OTHER_ARM;
        add(parts, arm, slate, 1.08, 2.1, z + 0.18, 0.46, 0.8, 0.48, -30, 0, false);
        add(parts, arm, smooth, 0.98, 1.72, z + 0.6, 0.46, 0.44, 0.78, 10, -14, false);
        box(parts, arm, rough, 0.86, 1.62, z + 1.04, 0.46, 0.42, 0.4);
        box(parts, arm, Material.POLISHED_BLACKSTONE, 0.52, 1.52, 0.8, 0.52, 0.06, 0.06);
    }
}
