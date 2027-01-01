package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Quillby, a tiny pillager with a book on his head, floating over the enchanting table in his stall. Anyone who
 * right-clicks him gets the enchant table. Run every few ticks.
 */
final class Enchanter implements Listener, Runnable {

    private static final String NAME = "Quillby the Enchanter";
    static final int STEP = 2;
    /** How far in front of the back of the stall its middle line is. */
    private static final double DEPTH = 1.35;
    /** Where he floats, above the table. */
    private static final float PERCH_Y = 2.0f;
    private static final float PERCH_Z = 0.4f;
    private static final float[][] CANDLES = {{1.35f, 3.0f, 0.5f}, {-1.35f, 2.85f, 0.5f}, {1.0f, 2.15f, 0.9f},
            {-1.05f, 2.35f, 0.85f}};
    private static final Color GLOW = Color.fromRGB(0xC44CFF);
    private static final Color PALE = Color.fromRGB(0xF0C2FF);

    private enum Group { STALL, BODY, ARM_LEFT, ARM_RIGHT, CANDLE_0, CANDLE_1, CANDLE_2, CANDLE_3 }

    private record Part(Group group, Material block, float x, float y, float z, float wide, float tall, float deep,
                        float tiltX, float tiltZ, boolean lit) {
    }

    private static final List<Part> PARTS = build();

    private final SummonersPlugin plugin;
    private final YamlFile file;
    private final List<BlockDisplay> blocks = new ArrayList<>();
    private final List<Entity> extras = new ArrayList<>();
    private int time;
    private int castUntil;
    private float cast;
    private float look;

    Enchanter(SummonersPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin.getDataFolder(), "enchanter.yml", plugin.getLogger());
        try {
            file.load();
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException e) {
            plugin.getLogger().warning("Could not read enchanter.yml: " + e.getMessage());
        }
    }

    void command(Player player, String[] args) {
        if (!player.hasPermission(SummonersPlugin.PERMISSION)) {
            player.sendMessage(Component.text("Only admins can move " + NAME + ".", NamedTextColor.RED));
        } else if (args.length == 1 && args[0].equalsIgnoreCase("remove")) {
            remove();
            player.sendMessage(Component.text(NAME + " has packed up his stall.", NamedTextColor.YELLOW));
        } else {
            place(player);
        }
    }

    /** On the floor being looked at, facing the player, or backed against the wall being looked at. */
    private void place(Player player) {
        RayTraceResult hit = player.rayTraceBlocks(12);
        BlockFace face = hit == null ? null : hit.getHitBlockFace();
        if (face == null || hit.getHitBlock() == null || face == BlockFace.DOWN) {
            player.sendMessage(Component.text("Look at the floor or a wall, within 12 blocks.", NamedTextColor.RED));
            return;
        }
        Block open = hit.getHitBlock().getRelative(face);
        Location at;
        float yaw;
        if (face == BlockFace.UP) {
            yaw = Math.round((player.getLocation().getYaw() + 180) / 90) * 90f;
            at = open.getLocation().add(0.5, 0, 0.5);
        } else {
            yaw = switch (face) {
                case WEST -> 90;
                case NORTH -> 180;
                case EAST -> -90;
                default -> 0;
            };
            for (int i = 0; i < 8 && open.getRelative(BlockFace.DOWN).isPassable(); i++) {
                open = open.getRelative(BlockFace.DOWN);
            }
            at = open.getLocation().add(0.5 + face.getModX() * (DEPTH - 0.5), 0,
                    0.5 + face.getModZ() * (DEPTH - 0.5));
        }
        remove();
        file.yaml.set("world", at.getWorld().getName());
        file.yaml.set("x", at.getX());
        file.yaml.set("y", at.getY());
        file.yaml.set("z", at.getZ());
        file.yaml.set("yaw", (double) yaw);
        // Warm light over the stall, where there is room for it.
        at.setYaw(yaw);
        Block lamp = at.clone().add(at.getDirection().multiply(1)).add(0, 3, 0).getBlock();
        if (lamp.getType() == Material.AIR) {
            lamp.setType(Material.LIGHT, false);
            file.yaml.set("lamp", List.of(lamp.getX(), lamp.getY(), lamp.getZ()));
        }
        file.unsaved = true;
        file.save();
        player.sendMessage(Component.text(NAME + " has set up shop. /enchanter moves him, /enchanter remove takes "
                + "him away.", NamedTextColor.GREEN));
    }

    private void remove() {
        despawn();
        World world = Bukkit.getWorld(file.yaml.getString("world", ""));
        List<Integer> lamp = file.yaml.getIntegerList("lamp");
        if (world != null && lamp.size() == 3) {
            Block block = world.getBlockAt(lamp.get(0), lamp.get(1), lamp.get(2));
            if (block.getType() == Material.LIGHT) {
                block.setType(Material.AIR, false);
            }
        }
        file.yaml.set("world", null);
        file.yaml.set("lamp", null);
        file.unsaved = true;
        file.save();
    }

    private Location home() {
        World world = Bukkit.getWorld(file.yaml.getString("world", ""));
        return world == null ? null : new Location(world, file.yaml.getDouble("x"), file.yaml.getDouble("y"),
                file.yaml.getDouble("z"), (float) file.yaml.getDouble("yaw"), 0);
    }

    /** A spot in the stall's own measurements: x to its left, y up and z to its front. */
    private static Location spot(Location home, double x, double y, double z) {
        double angle = Math.toRadians(home.getYaw());
        return new Location(home.getWorld(), home.getX() + Math.cos(angle) * x - Math.sin(angle) * z,
                home.getY() + y, home.getZ() + Math.sin(angle) * x + Math.cos(angle) * z);
    }

    @EventHandler
    public void onClick(PlayerInteractEntityEvent event) {
        if (!extras.contains(event.getRightClicked())) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) {
            Player player = event.getPlayer();
            castUntil = Bukkit.getCurrentTick() + 40;
            player.playSound(player.getLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, 0.8f, 1.6f);
            player.performCommand("etable");
        }
    }

    @Override
    public void run() {
        time += STEP;
        Location home = home();
        if (home == null || !home.getWorld().isChunkLoaded(home.getBlockX() >> 4, home.getBlockZ() >> 4)) {
            despawn();
            return;
        }
        if (blocks.isEmpty() || blocks.stream().anyMatch(b -> !b.isValid())
                || extras.stream().anyMatch(e -> !e.isValid())) {
            spawn(home);
            return;
        }
        Player near = null;
        double best = 10 * 10;
        Location middle = spot(home, 0, PERCH_Y, PERCH_Z);
        for (Player player : home.getWorld().getPlayers()) {
            double distance = player.getLocation().distanceSquared(middle);
            if (distance < best) {
                best = distance;
                near = player;
            }
        }
        // He turns to whoever is nearest, and casts now and then of his own accord.
        float wanted = 0;
        if (near != null) {
            Vector to = near.getLocation().toVector().subtract(middle.toVector());
            double angle = Math.toRadians(home.getYaw());
            double left = to.getX() * Math.cos(angle) + to.getZ() * Math.sin(angle);
            double front = -to.getX() * Math.sin(angle) + to.getZ() * Math.cos(angle);
            wanted = (float) Math.clamp(Math.atan2(left, front), -0.9, 0.9);
        }
        look += (wanted - look) * 0.1f;
        boolean casting = Bukkit.getCurrentTick() < castUntil || time % 300 < 50;
        cast = Math.clamp(cast + (casting ? 0.1f : -0.1f), 0, 1);
        for (int i = 0; i < PARTS.size(); i++) {
            if (PARTS.get(i).group() != Group.STALL) {
                blocks.get(i).setInterpolationDelay(0);
                blocks.get(i).setTransformation(pose(PARTS.get(i)));
            }
        }
        if (near != null || best < 100) {
            sparkle(home);
        }
    }

    private float bob() {
        return (float) Math.sin(time * 0.08) * 0.12f;
    }

    private void sparkle(Location home) {
        World world = home.getWorld();
        double y = PERCH_Y + bob();
        Particle.DustOptions glow = new Particle.DustOptions(GLOW, 0.8f);
        Particle.DustOptions pale = new Particle.DustOptions(PALE, 0.6f);
        // Purple fire rising from the open book.
        world.spawnParticle(Particle.DUST, spot(home, 0, 1.4, PERCH_Z), 4, 0.25, 0.14, 0.2, 0, glow);
        if (time % 6 == 0) {
            world.spawnParticle(Particle.WITCH, spot(home, 0, 1.45, PERCH_Z), 2, 0.25, 0.1, 0.2, 0);
            world.spawnParticle(Particle.ENCHANT, spot(home, 0, 2.6, PERCH_Z), 5, 0.3, 0.2, 0.3, 0.6);
            // A twinkling plus sign somewhere round him.
            double angle = time * 0.23;
            Location star = spot(home, Math.cos(angle) * 0.75, y + 0.6 + Math.sin(angle * 1.7) * 0.5,
                    PERCH_Z + Math.sin(angle) * 0.4);
            for (double d = -0.08; d <= 0.08; d += 0.04) {
                world.spawnParticle(Particle.DUST, star.clone().add(0, d, 0), 1, 0, 0, 0, 0, pale);
                double turn = Math.toRadians(home.getYaw());
                world.spawnParticle(Particle.DUST, star.clone().add(Math.cos(turn) * d, 0, Math.sin(turn) * d), 1,
                        0, 0, 0, 0, pale);
            }
        }
        if (time % 4 == 0) {
            for (float[] candle : CANDLES) {
                world.spawnParticle(Particle.SMALL_FLAME, spot(home, candle[0],
                        candle[1] + candleBob(candle) + 0.27, candle[2]), 1, 0, 0, 0, 0);
            }
        }
        // Rings of runes while he casts.
        if (cast > 0.3f) {
            for (int i = 0; i < 10; i++) {
                double angle = time * 0.15 + i * Math.PI / 5;
                Location rune = spot(home, Math.cos(angle) * 0.9, y + 0.6 + Math.sin(angle * 2) * 0.25,
                        PERCH_Z + Math.sin(angle) * 0.9);
                world.spawnParticle(Particle.DUST, rune, 1, 0.02, 0.05, 0.02, 0, glow);
                if (i % 3 == 0) {
                    world.spawnParticle(Particle.ENCHANT, rune, 2, 0, 0, 0, 0.3);
                }
            }
        }
    }

    private float candleBob(float[] candle) {
        return (float) Math.sin(time * 0.07 + candle[0] * 2 + candle[1]) * 0.1f;
    }

    private Transformation pose(Part part) {
        Quaternionf turn = new Quaternionf()
                .rotateX((float) Math.toRadians(part.tiltX()))
                .rotateZ((float) Math.toRadians(part.tiltZ()));
        Vector3f size = new Vector3f(part.wide(), part.tall(), part.deep());
        Vector3f corner = turn.transform(new Vector3f(size).mul(-0.5f)).add(part.x(), part.y(), part.z());
        Group group = part.group();
        if (group.ordinal() >= Group.CANDLE_0.ordinal()) {
            corner.y += candleBob(CANDLES[group.ordinal() - Group.CANDLE_0.ordinal()]);
        } else if (group != Group.STALL) {
            if (group == Group.ARM_LEFT || group == Group.ARM_RIGHT) {
                int side = group == Group.ARM_LEFT ? 1 : -1;
                // Arms drift as he floats; the right one is thrown up to cast.
                float out = (float) Math.sin(time * 0.08 + 1) * 0.12f;
                float up = side < 0 ? cast * 1.9f : cast * 0.5f;
                Vector3f shoulder = new Vector3f(side * 0.17f, 0.56f, 0);
                Quaternionf swing = new Quaternionf().rotateZ(side * (out + up));
                corner.sub(shoulder);
                swing.transform(corner);
                corner.add(shoulder);
                turn = swing.mul(turn);
            }
            Quaternionf round = new Quaternionf().rotateY(look)
                    .rotateZ((float) Math.sin(time * 0.045) * 0.06f);
            round.transform(corner);
            turn = round.mul(turn, new Quaternionf());
            corner.add(0, PERCH_Y + bob(), PERCH_Z);
        }
        return new Transformation(corner, turn, size, new Quaternionf());
    }

    private void spawn(Location home) {
        despawn();
        World world = home.getWorld();
        for (Part part : PARTS) {
            blocks.add(world.spawn(home, BlockDisplay.class, display -> {
                display.setPersistent(false);
                display.setBlock(part.block().createBlockData());
                display.setInterpolationDuration(STEP + 1);
                display.setTransformation(pose(part));
                if (part.lit()) {
                    display.setBrightness(new Display.Brightness(15, 15));
                }
            }));
        }
        extras.add(world.spawn(spot(home, 0, 0.4, PERCH_Z), Interaction.class, box -> {
            box.setPersistent(false);
            box.setInteractionWidth(1.8f);
            box.setInteractionHeight(3.0f);
        }));
        extras.add(world.spawn(spot(home, 0, 3.55, PERCH_Z + 0.4), TextDisplay.class, text -> {
            text.setPersistent(false);
            text.setBillboard(Display.Billboard.CENTER);
            text.text(Component.text(NAME, NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD).appendNewline()
                    .append(Component.text("Right-click to enchant", NamedTextColor.GRAY)
                            .decoration(TextDecoration.BOLD, false)));
        }));
    }

    private void despawn() {
        blocks.forEach(Entity::remove);
        blocks.clear();
        extras.forEach(Entity::remove);
        extras.clear();
    }

    void shutdown() {
        despawn();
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
        stall(parts);
        quillby(parts);
        Group[] candles = {Group.CANDLE_0, Group.CANDLE_1, Group.CANDLE_2, Group.CANDLE_3};
        for (int i = 0; i < CANDLES.length; i++) {
            float[] c = CANDLES[i];
            add(parts, candles[i], Material.SMOOTH_SANDSTONE, c[0], c[1], c[2], 0.2, 0.34, 0.2, 0, 0, true);
            box(parts, candles[i], Material.BLACK_CONCRETE, c[0], c[1] + 0.2, c[2], 0.03, 0.07, 0.03);
        }
        return List.copyOf(parts);
    }

    private static void stall(List<Part> parts) {
        Random random = new Random(3);
        Material[] stone = {Material.DEEPSLATE_BRICKS, Material.DEEPSLATE_TILES, Material.MUD_BRICKS,
                Material.DEEPSLATE_BRICKS, Material.POLISHED_BLACKSTONE_BRICKS};
        Material wood = Material.STRIPPED_SPRUCE_LOG;
        Material dark = Material.DARK_OAK_PLANKS;
        Material purple = Material.PURPLE_WOOL;
        Material gold = Material.HONEYCOMB_BLOCK;

        // A brick platform with a step in front, and stepped corners.
        for (double x = -3.25; x <= 3.3; x += 0.65) {
            for (double z = -1.0; z <= 1.2; z += 0.7) {
                stall(parts, stone[random.nextInt(stone.length)], x, 0.17, z, 0.64, 0.34, 0.69);
            }
            stall(parts, stone[random.nextInt(stone.length)], x, 0.09, 1.72, 0.64, 0.18, 0.55);
        }
        // Back wall of dark planks between stone pillars.
        stall(parts, dark, 0, 2.35, -1.25, 5.8, 4.0, 0.2);
        for (int side : new int[] {1, -1}) {
            for (double y = 0.65; y < 4.5; y += 0.6) {
                stall(parts, stone[random.nextInt(stone.length)], side * 3.4, y, -1.05,
                        0.62 + random.nextDouble() * 0.12, 0.59, 0.65);
            }
            stall(parts, wood, side * 2.95, 2.35, 1.05, 0.34, 4.0, 0.34);
            stall(parts, wood, side * 2.95, 2.35, -0.95, 0.34, 4.0, 0.34);
            stall(parts, wood, side * 2.95, 4.25, 0.05, 0.3, 0.3, 2.3);
            add(parts, Group.STALL, wood, side * 2.6, 3.85, 1.05, 0.18, 0.9, 0.18, 0, side * 45, false);
        }
        // Roof beam and stepped brick roof.
        stall(parts, wood, 0, 4.4, 1.05, 6.8, 0.32, 0.4);
        for (double x = -3.25; x <= 3.3; x += 0.65) {
            stall(parts, stone[random.nextInt(stone.length)], x, 4.75, 0.6, 0.64, 0.36, 1.3);
            stall(parts, stone[random.nextInt(stone.length)], x, 4.9, -0.65, 0.64, 0.42, 1.3);
        }
        for (double x = -2.6; x <= 2.7; x += 0.65) {
            stall(parts, stone[random.nextInt(stone.length)], x, 5.22, -0.35, 0.64, 0.3, 1.5);
        }
        // A purple swag between two hanging pennants.
        for (int i = -4; i <= 4; i++) {
            double sag = 0.28 * (1 - i * i / 16.0);
            add(parts, Group.STALL, purple, i * 0.32, 4.18 - sag, 1.28, 0.36, 0.28 + sag * 0.6, 0.1, 0, i * 4.5,
                    false);
        }
        for (int side : new int[] {1, -1}) {
            pennant(parts, side * 1.9, 4.6, 1.33, 1.1);
        }
        // A long banner down the left post, as seen from the front on the right.
        pennant(parts, 3.25, 4.2, 1.34, 2.3);
        // Lanterns on chains.
        for (int side : new int[] {1, -1}) {
            double x = side * (side > 0 ? 3.85 : 3.4);
            stall(parts, wood, side * 3.45, 4.4, 1.2, 0.9, 0.2, 0.2);
            stall(parts, Material.IRON_BARS, x, 3.95, 1.25, 0.2, 0.75, 0.2);
            stall(parts, Material.DARK_OAK_PLANKS, x, 3.55, 1.25, 0.5, 0.1, 0.5);
            add(parts, Group.STALL, Material.SHROOMLIGHT, x, 3.28, 1.25, 0.38, 0.44, 0.38, 0, 0, true);
            stall(parts, Material.DARK_OAK_PLANKS, x, 3.01, 1.25, 0.46, 0.1, 0.46);
            for (int a : new int[] {1, -1}) {
                for (int b : new int[] {1, -1}) {
                    stall(parts, Material.DARK_OAK_PLANKS, x + a * 0.2, 3.28, 1.25 + b * 0.2, 0.06, 0.46, 0.06);
                }
            }
        }
        // Bookcases, barrels and crates heaped with lapis.
        for (int side : new int[] {1, -1}) {
            stall(parts, Material.BOOKSHELF, side * 1.85, 0.95, -0.85, 1.25, 1.1, 0.55);
            stall(parts, Material.SPRUCE_PLANKS, side * 1.85, 1.56, -0.83, 1.4, 0.12, 0.65);
            if (side > 0) {
                stall(parts, Material.BOOKSHELF, side * 1.85, 2.17, -0.85, 1.25, 1.1, 0.55);
                stall(parts, Material.SPRUCE_PLANKS, side * 1.85, 2.78, -0.83, 1.4, 0.12, 0.65);
            }
            stall(parts, Material.BARREL, side * 2.5, 0.75, 0.75, 0.85, 0.82, 0.85);
            lapis(parts, random, side * 2.5, 1.2, 0.75);
        }
        stall(parts, Material.BARREL, 1.6, 0.6, 0.1, 0.8, 0.52, 0.7);
        lapis(parts, random, 1.6, 0.9, 0.1);
        // Candles standing on the right-hand bookcase.
        for (double[] c : new double[][] {{-1.55, 1.82, 0.4}, {-2.1, 1.74, 0.24}}) {
            add(parts, Group.STALL, Material.SMOOTH_SANDSTONE, c[0], c[1], -0.75, 0.22, c[2], 0.22, 0, 0, true);
            add(parts, Group.STALL, Material.OCHRE_FROGLIGHT, c[0], c[1] + c[2] / 2 + 0.07, -0.75, 0.07, 0.12,
                    0.07, 0, 0, true);
        }
        // The enchanting table, its cloth and the open book.
        double z = PERCH_Z;
        stall(parts, Material.OBSIDIAN, 0, 0.66, z, 1.4, 0.65, 1.1);
        stall(parts, purple, 0, 1.06, z, 1.56, 0.16, 1.26);
        for (int a : new int[] {1, -1}) {
            for (int b : new int[] {1, -1}) {
                stall(parts, gold, a * 0.74, 1.07, z + b * 0.6, 0.18, 0.2, 0.18);
            }
            stall(parts, purple, a * 0.45, 0.8, z + 0.57, 0.28, 0.45, 0.04);
            stall(parts, gold, a * 0.45, 0.56, z + 0.58, 0.28, 0.05, 0.04);
            add(parts, Group.STALL, Material.BROWN_WOOL, a * 0.3, 1.2, z, 0.62, 0.07, 0.72, 0, a * 10, false);
            add(parts, Group.STALL, Material.SMOOTH_SANDSTONE, a * 0.28, 1.27, z, 0.55, 0.09, 0.64, 0, a * 10,
                    true);
        }
        add(parts, Group.STALL, Material.AMETHYST_BLOCK, 0, 1.23, z, 0.08, 0.08, 0.66, 0, 0, true);
    }

    private static void pennant(List<Part> parts, double x, double top, double z, double length) {
        Material gold = Material.HONEYCOMB_BLOCK;
        double middle = top - length / 2;
        box(parts, Group.STALL, Material.PURPLE_WOOL, x, middle, z, 0.7, length, 0.07);
        box(parts, Group.STALL, gold, x, top, z, 0.86, 0.09, 0.12);
        for (int side : new int[] {1, -1}) {
            box(parts, Group.STALL, gold, x + side * 0.36, middle, z, 0.06, length, 0.09);
            add(parts, Group.STALL, gold, x + side * 0.18, top - length - 0.07, z, 0.42, 0.07, 0.09, 0, side * 22,
                    false);
        }
        add(parts, Group.STALL, Material.PURPLE_WOOL, x, top - length, z - 0.005, 0.36, 0.36, 0.06, 0, 45, false);
        // The golden rune.
        double y = top - 0.55;
        box(parts, Group.STALL, gold, x, y + 0.2, z + 0.05, 0.3, 0.07, 0.03);
        box(parts, Group.STALL, gold, x, y, z + 0.05, 0.3, 0.07, 0.03);
        box(parts, Group.STALL, gold, x, y - 0.2, z + 0.05, 0.3, 0.07, 0.03);
        box(parts, Group.STALL, gold, x + 0.115, y + 0.1, z + 0.05, 0.07, 0.2, 0.03);
        box(parts, Group.STALL, gold, x - 0.115, y - 0.1, z + 0.05, 0.07, 0.2, 0.03);
    }

    private static void lapis(List<Part> parts, Random random, double x, double y, double z) {
        for (int i = 0; i < 9; i++) {
            double size = 0.18 + random.nextDouble() * 0.1;
            add(parts, Group.STALL, Material.LAPIS_BLOCK, x + (i % 3 - 1) * 0.24 + random.nextDouble() * 0.06,
                    y + random.nextDouble() * 0.12 + (i == 4 ? 0.16 : 0), z + (i / 3 - 1) * 0.22, size, size, size,
                    random.nextDouble() * 30 - 15, random.nextDouble() * 30 - 15, false);
        }
    }

    /** Measured from his feet, about a block tall with the book. */
    private static void quillby(List<Part> parts) {
        Material robe = Material.PURPLE_CONCRETE;
        Material trim = Material.HONEYCOMB_BLOCK;
        Material skin = Material.LIGHT_GRAY_CONCRETE;
        Group body = Group.BODY;
        for (int side : new int[] {1, -1}) {
            box(parts, body, Material.BLACK_CONCRETE, side * 0.07, 0.04, 0, 0.1, 0.1, 0.14);
        }
        box(parts, body, robe, 0, 0.22, 0, 0.34, 0.28, 0.23);
        box(parts, body, trim, 0, 0.1, 0, 0.36, 0.04, 0.25);
        box(parts, body, robe, 0, 0.47, 0, 0.3, 0.24, 0.2);
        box(parts, body, Material.BROWN_CONCRETE, 0, 0.36, 0, 0.33, 0.06, 0.23);
        box(parts, body, trim, 0, 0.36, 0.12, 0.08, 0.08, 0.02);
        box(parts, body, trim, 0, 0.23, 0.12, 0.035, 0.22, 0.01);
        box(parts, body, trim, 0, 0.48, 0.103, 0.035, 0.18, 0.01);
        box(parts, body, skin, 0, 0.77, 0, 0.36, 0.38, 0.34);
        box(parts, body, Material.LIGHT_GRAY_TERRACOTTA, 0, 0.68, 0.21, 0.09, 0.21, 0.09);
        box(parts, body, Material.BLACK_CONCRETE, 0, 0.845, 0.172, 0.28, 0.035, 0.012);
        for (int side : new int[] {1, -1}) {
            box(parts, body, Material.WHITE_CONCRETE, side * 0.1, 0.8, 0.172, 0.08, 0.05, 0.01);
            box(parts, body, Material.BLACK_CONCRETE, side * 0.08, 0.8, 0.179, 0.04, 0.05, 0.01);
        }
        // The great book on his head: covers, pages, gold corners and a rune front and back.
        box(parts, body, Material.SMOOTH_SANDSTONE, 0, 1.11, 0.01, 0.52, 0.2, 0.42);
        box(parts, body, robe, 0, 1.235, 0, 0.6, 0.06, 0.48);
        box(parts, body, robe, 0, 0.985, 0, 0.6, 0.06, 0.48);
        box(parts, body, robe, 0, 1.11, -0.215, 0.6, 0.2, 0.05);
        for (int side : new int[] {1, -1}) {
            for (int end : new int[] {1, -1}) {
                box(parts, body, trim, side * 0.285, 1.11 + end * 0.125, 0.225, 0.07, 0.08, 0.06);
                box(parts, body, trim, side * 0.285, 1.11 + end * 0.125, -0.225, 0.07, 0.08, 0.06);
            }
        }
        for (double z : new double[] {0.225, -0.245}) {
            box(parts, body, trim, 0, 1.155, z, 0.16, 0.025, 0.012);
            box(parts, body, trim, -0.068, 1.11, z, 0.025, 0.1, 0.012);
            box(parts, body, trim, 0.015, 1.105, z, 0.11, 0.025, 0.012);
            box(parts, body, trim, 0.068, 1.075, z, 0.025, 0.07, 0.012);
        }
        for (double y : new double[] {1.08, 1.14}) {
            box(parts, body, Material.BROWN_CONCRETE, 0.17, y, 0.222, 0.1, 0.018, 0.006);
            box(parts, body, Material.BROWN_CONCRETE, -0.17, y, 0.222, 0.1, 0.018, 0.006);
        }
        for (int side : new int[] {1, -1}) {
            Group arm = side > 0 ? Group.ARM_LEFT : Group.ARM_RIGHT;
            add(parts, arm, robe, side * 0.23, 0.45, 0.02, 0.1, 0.27, 0.12, 0, side * 32, false);
            add(parts, arm, trim, side * 0.29, 0.36, 0.02, 0.11, 0.04, 0.13, 0, side * 32, false);
            add(parts, arm, skin, side * 0.32, 0.31, 0.02, 0.09, 0.09, 0.1, 0, side * 32, false);
        }
        // His little glowing wand.
        add(parts, Group.ARM_RIGHT, Material.AMETHYST_BLOCK, -0.34, 0.24, 0.1, 0.035, 0.035, 0.26, 35, 0, true);
    }
}
