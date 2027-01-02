package dev.summoners;

import org.bukkit.Material;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The sizes custom ores come in, and what each shape of ore looks like in them. */
final class OreModels {

    private OreModels() {
    }

    enum Size {
        // blocks each way, work to mine it, drops, mining XP, blocks counted, seconds to grow back
        SMALL(1, 1, 30, 2, 10, 1, 300),
        MEDIUM(2, 1, 80, 8, 35, 8, 300),
        LARGE(3, 2, 160, 24, 100, 27, 300);

        final int across;
        /** How many blocks of barrier tall it is. */
        final int high;
        final int work;
        /** How many it drops. */
        final int drops;
        final int xp;
        final int counts;
        final int regrow;

        Size(int across, int high, int work, int drops, int xp, int counts, int regrow) {
            this.across = across;
            this.high = high;
            this.work = work;
            this.drops = drops;
            this.xp = xp;
            this.counts = counts;
            this.regrow = regrow;
        }
    }

    /** One display of the model, measured from the middle of the ore's floor. */
    record Piece(Material block, Transformation shape, boolean rock) {
    }

    // The model.

    static List<Piece> build(OreKind kind, Size size) {
        return allRound(switch (kind.shape) {
            case CRYSTALS -> crystals(kind, size);
            case PEBBLES -> pile(OrePiles.PEBBLES[size.ordinal()]);
            case FLINT -> pile(OrePiles.FLINT[size.ordinal()]);
            case COAL -> pile(OrePiles.COAL[size.ordinal()]);
            case CLAY -> pile(OrePiles.CLAY[size.ordinal()]);
            case COPPER -> pile(OrePiles.COPPER[size.ordinal()]);
            case TIN -> pile(OrePiles.TIN[size.ordinal()]);
        }, size.across);
    }

    /**
     * Makes a model look full from every side: its front half, measured from its tallest piece, and that same half
     * turned round to make the back.
     */
    private static List<Piece> allRound(List<Piece> model, int across) {
        Quaternionf round = new Quaternionf().rotateY((float) Math.PI);
        float line = 0;
        float top = 0;
        for (Piece piece : model) {
            Vector3f middle = middle(piece.shape());
            if (middle.y > top) {
                top = middle.y;
                line = middle.z;
            }
        }
        List<Piece> pieces = new ArrayList<>();
        for (Piece piece : model) {
            Transformation shape = piece.shape();
            // Moved so the tallest piece is in the middle, and drawn in a little so the two halves fit.
            float from = middle(shape).z;
            float to = (from - line) * 0.85f;
            if (to < -0.07f * across) {
                continue;
            }
            Vector3f at = new Vector3f(shape.getTranslation()).add(0, 0, to - from);
            pieces.add(new Piece(piece.block(), new Transformation(at, shape.getLeftRotation(), shape.getScale(),
                    shape.getRightRotation()), piece.rock()));
            if (to > 0.07f * across) {
                Quaternionf turned = new Quaternionf(round).mul(shape.getLeftRotation());
                pieces.add(new Piece(piece.block(), new Transformation(round.transform(new Vector3f(at)), turned,
                        shape.getScale(), shape.getRightRotation()), piece.rock()));
            }
        }
        return pieces;
    }

    private static Vector3f middle(Transformation shape) {
        Vector3f half = shape.getRightRotation().transform(new Vector3f(0.5f)).mul(shape.getScale());
        return shape.getLeftRotation().transform(half).add(shape.getTranslation());
    }

    private static List<Piece> pile(OrePiles.Box[] boxes) {
        // A cube turned so that one corner points straight up.
        Quaternionf corner = new Quaternionf().rotationTo(new Vector3f(1, 1, 1).normalize(), new Vector3f(0, 1, 0));
        List<Piece> pieces = new ArrayList<>();
        for (OrePiles.Box box : boxes) {
            Quaternionf turn = new Quaternionf().rotateZ((float) Math.toRadians(box.tiltZ()))
                    .rotateX((float) Math.toRadians(box.tiltX())).rotateY((float) Math.toRadians(box.yaw()));
            Quaternionf first = box.corner() ? new Quaternionf(corner) : new Quaternionf();
            Vector3f size = new Vector3f((float) box.w(), (float) box.h(), (float) box.d());
            // A display starts at a cube's corner, so it is moved back by where its middle ends up.
            Vector3f half = turn.transform(first.transform(new Vector3f(0.5f)).mul(size));
            Vector3f from = new Vector3f((float) box.x(), (float) box.y(), (float) box.z()).sub(half);
            pieces.add(new Piece(box.block(), new Transformation(from, turn, size, first), box.rubble()));
        }
        return pieces;
    }

    private static List<Piece> crystals(OreKind kind, Size size) {
        // x, z, height, width, lean sideways, lean forwards
        double[][] crystals = switch (size) {
            case SMALL -> new double[][] {{0, 0, 1.25, 0.32, 0, 0}, {-0.24, 0.1, 0.65, 0.2, 22, 8},
                    {0.25, 0.08, 0.75, 0.2, -24, 6}};
            case MEDIUM -> new double[][] {{-0.05, -0.05, 2.25, 0.55, 2, 0}, {-0.45, 0.12, 1.45, 0.38, 19, 5},
                    {0.48, -0.15, 1.75, 0.34, -12, -4}, {0.22, 0.38, 1.15, 0.36, -6, 14},
                    {0.6, 0.35, 0.95, 0.3, -32, 10}, {-0.72, 0.4, 0.55, 0.22, 30, 12},
                    {-0.18, 0.62, 0.62, 0.26, 10, 24}, {0.05, -0.55, 1.3, 0.3, 6, -16}};
            case LARGE -> new double[][] {{0, -0.1, 3.45, 0.82, 0, 0}, {-0.7, 0.15, 2.4, 0.55, 21, 4},
                    {0.6, -0.35, 2.55, 0.48, -12, -6}, {0.85, 0.35, 1.95, 0.58, -31, 8},
                    {0.05, 0.65, 1.8, 0.52, 3, 13}, {-1.1, 0.6, 1.2, 0.36, 30, 14},
                    {-0.6, 1.0, 0.85, 0.36, 12, 22}, {0.65, 1.0, 0.95, 0.34, -18, 24},
                    {1.2, 0.75, 0.65, 0.28, -32, 18}, {-0.35, -0.85, 2.0, 0.45, 12, -16},
                    {0.85, -0.85, 1.35, 0.36, -24, -18}};
        };
        List<Piece> pieces = new ArrayList<>();
        // A cube stood on one corner makes the point of a crystal.
        Quaternionf corner = new Quaternionf().rotationTo(new Vector3f(1, 1, 1).normalize(), new Vector3f(0, 1, 0));
        for (double[] c : crystals) {
            float height = (float) c[2] * 0.82f;
            float width = (float) c[3];
            Quaternionf lean = new Quaternionf().rotateZ((float) Math.toRadians(c[4]))
                    .rotateX((float) Math.toRadians(c[5]));
            Vector3f base = new Vector3f((float) c[0], 0.05f, (float) c[1]);
            Vector3f up = lean.transform(new Vector3f(0, 1, 0));
            Quaternionf turned = new Quaternionf(lean).rotateY((float) Math.toRadians(45));
            pieces.add(piece(kind.shaft, new Vector3f(up).mul(height / 2).add(base), turned,
                    new Vector3f(width, height, width), false));
            // A lighter face running up one side.
            Vector3f face = turned.transform(new Vector3f(0, 0, width / 2));
            pieces.add(piece(kind.face, new Vector3f(up).mul(height / 2).add(base).add(face), turned,
                    new Vector3f(width * 0.55f, height * 0.94f, 0.02f), false));
            Quaternionf point = new Quaternionf(lean).mul(corner);
            pieces.add(piece(kind.point, new Vector3f(up).mul(height).add(base), point,
                    new Vector3f(width * 0.8f), false));
        }
        // Dark rubble round the foot.
        Random random = new Random(size.ordinal() + 4);
        Material[] rocks = {Material.DEEPSLATE, Material.COBBLED_DEEPSLATE, Material.BLACKSTONE,
                Material.POLISHED_BLACKSTONE};
        int count = 6 + size.across * 5;
        for (int i = 0; i < count; i++) {
            double angle = i * Math.PI * 2 / count;
            double reach = size.across * (0.34 + random.nextDouble() * 0.12);
            float edge = (float) (0.18 + size.across * 0.07 + random.nextDouble() * 0.14);
            Quaternionf turn = new Quaternionf().rotateY((float) (random.nextDouble() * 3))
                    .rotateX((float) (random.nextDouble() * 0.5 - 0.25));
            pieces.add(piece(rocks[random.nextInt(rocks.length)],
                    new Vector3f((float) (Math.cos(angle) * reach), edge * 0.32f, (float) (Math.sin(angle) * reach)),
                    turn, new Vector3f(edge * 1.2f, edge * 0.8f, edge), true));
        }
        return pieces;
    }

    private static Piece piece(Material block, Vector3f middle, Quaternionf turn, Vector3f size, boolean rock) {
        Vector3f from = turn.transform(new Vector3f(size).mul(-0.5f)).add(middle);
        return new Piece(block, new Transformation(from, new Quaternionf(turn), size, new Quaternionf()), rock);
    }
}
