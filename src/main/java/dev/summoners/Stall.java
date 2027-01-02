package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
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

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * A character and their stall made of block displays, which an admin places and players right-click. Where it
 * stands is kept in its own file. Run every few ticks.
 */
abstract class Stall implements Listener, Runnable {

    static final int STEP = 2;

    /** One block: x is to the stall's left, y up and z to its front. Parts of group 0 never move. */
    record Part(Enum<?> group, Material block, float x, float y, float z, float wide, float tall, float deep,
                float tiltX, float tiltZ, boolean lit) {
    }

    final SummonersPlugin plugin;
    private final YamlFile file;
    private final List<BlockDisplay> blocks = new ArrayList<>();
    private final List<Entity> extras = new ArrayList<>();
    /** Ticks it has been running, for animations. */
    int time;
    /** How far round the character has turned towards the nearest player, in radians. */
    float look;

    Stall(SummonersPlugin plugin, String fileName) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin.getDataFolder(), fileName, plugin.getLogger());
        try {
            file.load();
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException e) {
            plugin.getLogger().warning("Could not read " + fileName + ": " + e.getMessage());
        }
    }

    abstract String title();

    abstract NamedTextColor colour();

    /** The small line under the name. */
    abstract String hint();

    abstract List<Part> parts();

    abstract Transformation pose(Part part);

    /** Runs before the parts move, with the nearest player within 10 blocks or null. */
    abstract void animate(Location home, Player near);

    abstract void click(Player player);

    /** How far in front of its back the stall's middle is. */
    abstract double depth();

    /** How far forwards of the middle the character is. */
    abstract double characterZ();

    abstract double tagHeight();

    void command(Player player, String[] args) {
        if (!player.hasPermission(SummonersPlugin.PERMISSION)) {
            player.sendMessage(Component.text("Only admins can move " + title() + ".", NamedTextColor.RED));
        } else if (args.length == 1 && args[0].equalsIgnoreCase("remove")) {
            remove();
            player.sendMessage(Component.text(title() + " has packed up the stall.", NamedTextColor.YELLOW));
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
            at = open.getLocation().add(0.5 + face.getModX() * (depth() - 0.5), 0,
                    0.5 + face.getModZ() * (depth() - 0.5));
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
        player.sendMessage(Component.text(title() + " has set up shop. Use the command again to move the stall, "
                + "or add 'remove' to take it away.", NamedTextColor.GREEN));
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

    /** A spot in the stall's own measurements. */
    static Location spot(Location home, double x, double y, double z) {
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
            click(event.getPlayer());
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
        Location middle = spot(home, 0, 1.5, characterZ());
        for (Player player : home.getWorld().getPlayers()) {
            double distance = player.getLocation().distanceSquared(middle);
            if (distance < best) {
                best = distance;
                near = player;
            }
        }
        float wanted = 0;
        if (near != null) {
            Vector to = near.getLocation().toVector().subtract(middle.toVector());
            double angle = Math.toRadians(home.getYaw());
            double left = to.getX() * Math.cos(angle) + to.getZ() * Math.sin(angle);
            double front = -to.getX() * Math.sin(angle) + to.getZ() * Math.cos(angle);
            wanted = (float) Math.clamp(Math.atan2(left, front), -0.9, 0.9);
        }
        look += (wanted - look) * 0.1f;
        animate(home, near);
        List<Part> parts = parts();
        for (int i = 0; i < parts.size(); i++) {
            if (parts.get(i).group().ordinal() != 0) {
                // Only what has moved is sent again: restarting a still part makes it shiver on screen.
                Transformation next = pose(parts.get(i));
                if (!next.equals(blocks.get(i).getTransformation())) {
                    blocks.get(i).setInterpolationDelay(0);
                    blocks.get(i).setTransformation(next);
                }
            }
        }
    }

    private void spawn(Location home) {
        despawn();
        World world = home.getWorld();
        for (Part part : parts()) {
            blocks.add(world.spawn(home, BlockDisplay.class, display -> {
                display.setPersistent(false);
                display.setBlock(part.block().createBlockData());
                display.setInterpolationDuration(STEP);
                display.setTransformation(pose(part));
                if (part.lit()) {
                    display.setBrightness(new Display.Brightness(15, 15));
                }
            }));
        }
        extras.add(world.spawn(spot(home, 0, 0.4, characterZ() + 0.5), Interaction.class, box -> {
            box.setPersistent(false);
            box.setInteractionWidth(2.0f);
            box.setInteractionHeight(2.6f);
        }));
        extras.add(world.spawn(spot(home, 0, tagHeight(), characterZ() + 0.8), TextDisplay.class, text -> {
            text.setPersistent(false);
            text.setBillboard(Display.Billboard.CENTER);
            text.text(Component.text(title(), colour(), TextDecoration.BOLD).appendNewline()
                    .append(Component.text(hint(), NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false)));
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
}
