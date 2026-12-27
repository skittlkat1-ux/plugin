package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Admin commands for building boss arenas. */
final class ArenaCommand implements TabExecutor {

    private static final int MAX_WIDTH = 128;
    private static final int MAX_HEIGHT = 64;
    private static final String USAGE = "/arena <pos1|pos2|create <name> [spawners...]|player <name>|bossspawn <name>"
            + "|level <name> <level>|cooldown <name> <seconds>|resave <name>|delete <name>|gui>";

    private final SummonersPlugin plugin;
    private final ArenaManager manager;
    private final Map<UUID, Block> first = new HashMap<>();
    private final Map<UUID, Block> second = new HashMap<>();

    ArenaCommand(SummonersPlugin plugin, ArenaManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player) || !player.hasPermission(SummonersPlugin.PERMISSION)) {
            error(sender, "You cannot do that.");
            return true;
        }
        String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "pos1" -> corner(player, first, 1);
            case "pos2" -> corner(player, second, 2);
            case "gui" -> player.openInventory(new ArenaMenu(plugin, manager).getInventory());
            case "create" -> {
                if (args.length >= 2 && args.length <= 2 + Arena.MAX_BOSSES) {
                    // With no spawners listed, use the one with the same name as the arena.
                    create(player, args[1].toLowerCase(Locale.ROOT),
                            List.of(args).subList(args.length == 2 ? 1 : 2, args.length));
                } else {
                    error(player, "Usage: /arena create <name> [spawners...], up to " + Arena.MAX_BOSSES);
                }
            }
            case "player", "bossspawn", "level", "cooldown", "resave", "delete" -> edit(player, action, args);
            default -> error(player, "Usage: " + USAGE);
        }
        return true;
    }

    /** The block being looked at, however far off, or the one the player is in when looking at nothing. */
    private void corner(Player player, Map<UUID, Block> corners, int number) {
        Block looked = player.getTargetBlockExact(120);
        Block block = looked != null ? looked : player.getLocation().getBlock();
        corners.put(player.getUniqueId(), block);
        String what = looked != null ? block.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ')
                : "where you are standing, as you were not looking at a block";
        ok(player, "Corner " + number + " set at " + block.getX() + " " + block.getY() + " " + block.getZ()
                + " (" + what + ").");
        Block a = first.get(player.getUniqueId());
        Block b = second.get(player.getUniqueId());
        if (a != null && b != null && a.getWorld() == b.getWorld()) {
            int width = Math.abs(a.getX() - b.getX()) + 1;
            int height = Math.abs(a.getY() - b.getY()) + 1;
            int depth = Math.abs(a.getZ() - b.getZ()) + 1;
            ok(player, "Selection: " + width + " wide, " + height + " high, " + depth + " deep. It covers y "
                    + Math.min(a.getY(), b.getY()) + " to " + Math.max(a.getY(), b.getY())
                    + ". The outline shows exactly what will be saved.");
            if (width <= MAX_WIDTH && depth <= MAX_WIDTH && height <= MAX_HEIGHT) {
                outline(a, b);
            }
        }
    }

    /** Draws the edges of the selection for fifteen seconds. */
    private void outline(Block a, Block b) {
        double[] low = {Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ())};
        double[] high = {Math.max(a.getX(), b.getX()) + 1, Math.max(a.getY(), b.getY()) + 1,
                Math.max(a.getZ(), b.getZ()) + 1};
        World world = a.getWorld();
        Particle.DustOptions red = new Particle.DustOptions(Color.RED, 1.5f);
        new BukkitRunnable() {
            private int runs;

            @Override
            public void run() {
                if (runs++ >= 30) {
                    cancel();
                    return;
                }
                for (int axis = 0; axis < 3; axis++) {
                    int u = (axis + 1) % 3;
                    int v = (axis + 2) % 3;
                    for (int corner = 0; corner < 4; corner++) {
                        double[] at = low.clone();
                        at[u] = corner % 2 == 0 ? low[u] : high[u];
                        at[v] = corner < 2 ? low[v] : high[v];
                        for (double d = low[axis]; d <= high[axis]; d += 1) {
                            at[axis] = d;
                            world.spawnParticle(Particle.DUST, new Location(world, at[0], at[1], at[2]), 1,
                                    0, 0, 0, 0, red, true);
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 10L);
    }

    /** Names the sides of the selection that have blocks right outside them, which would not be saved. */
    private static String cutOff(World world, Arena arena) {
        int[] low = {arena.minX, arena.minY, arena.minZ};
        int[] size = {arena.sizeX, arena.sizeY, arena.sizeZ};
        String[][] names = {{"west", "east"}, {"bottom", "top"}, {"north", "south"}};
        List<String> found = new ArrayList<>();
        for (int axis = 0; axis < 3; axis++) {
            int u = (axis + 1) % 3;
            int v = (axis + 2) % 3;
            for (int side = 0; side < 2; side++) {
                int[] at = new int[3];
                at[axis] = side == 0 ? low[axis] - 1 : low[axis] + size[axis];
                boolean solid = false;
                for (int i = 0; i < size[u] && !solid; i++) {
                    for (int j = 0; j < size[v] && !solid; j++) {
                        at[u] = low[u] + i;
                        at[v] = low[v] + j;
                        solid = !world.getBlockAt(at[0], at[1], at[2]).getType().isAir();
                    }
                }
                if (solid) {
                    found.add(names[axis][side]);
                }
            }
        }
        return String.join(", ", found);
    }

    private void create(Player player, String name, List<String> bosses) {
        Block a = first.get(player.getUniqueId());
        Block b = second.get(player.getUniqueId());
        if (!name.matches("[a-z0-9_-]{1,32}") || name.equals("leave") || name.equals("list")) {
            error(player, "Use up to 32 letters, numbers, - or _. 'leave' and 'list' are taken.");
        } else if (manager.arenas().get(name) != null) {
            error(player, "There is already an arena called " + name + ". Use /arena resave or delete.");
        } else if (bosses.stream().anyMatch(boss -> plugin.store().byName(true, boss) == null)) {
            error(player, "There is no spawner called " + bosses.stream()
                    .filter(boss -> plugin.store().byName(true, boss) == null).findFirst().orElse("")
                    + ". Make it with /spawners create first.");
        } else if (a == null || b == null || a.getWorld() != b.getWorld()) {
            error(player, "Set both corners with /arena pos1 and /arena pos2 first.");
        } else {
            Arena arena = new Arena(name);
            bosses.forEach(boss -> arena.bosses.add(plugin.store().byName(true, boss).name));
            arena.world = a.getWorld().getUID().toString();
            arena.minX = Math.min(a.getX(), b.getX());
            arena.minY = Math.min(a.getY(), b.getY());
            arena.minZ = Math.min(a.getZ(), b.getZ());
            arena.sizeX = Math.abs(a.getX() - b.getX()) + 1;
            arena.sizeY = Math.abs(a.getY() - b.getY()) + 1;
            arena.sizeZ = Math.abs(a.getZ() - b.getZ()) + 1;
            if (arena.sizeX > MAX_WIDTH || arena.sizeZ > MAX_WIDTH || arena.sizeY > MAX_HEIGHT) {
                error(player, "Too big. The limit is " + MAX_WIDTH + " x " + MAX_HEIGHT + " x " + MAX_WIDTH + ".");
                return;
            }
            String problem = manager.capture(arena);
            if (problem != null) {
                error(player, problem);
                return;
            }
            arena.row = manager.arenas().newRow();
            manager.arenas().put(arena);
            ok(player, "Saved " + name + " (" + arena.sizeX + " x " + arena.sizeY + " x " + arena.sizeZ
                    + "). Now stand inside and use /arena player " + name + " and /arena bossspawn " + name + ".");
            String outside = cutOff(a.getWorld(), arena);
            if (!outside.isEmpty()) {
                player.sendMessage(Component.text("Note: there are blocks just outside these sides, which were not "
                        + "saved: " + outside + ". Ground under the floor is fine. If a floor or wall is part of "
                        + "the arena, use /arena delete " + name + " and pick the corners again.",
                        NamedTextColor.YELLOW));
            }
        }
    }

    private void edit(Player player, String action, String[] args) {
        Arena arena = args.length < 2 ? null : manager.arenas().get(args[1]);
        if (arena == null) {
            error(player, "Name an existing arena. Usage: " + USAGE);
            return;
        }
        switch (action) {
            case "player", "bossspawn" -> {
                ok(player, setSpot(player, arena, action.equals("bossspawn")));
                manager.arenas().save();
            }
            case "level", "cooldown" -> {
                int value;
                try {
                    value = args.length == 3 ? Integer.parseInt(args[2]) : -1;
                } catch (NumberFormatException e) {
                    value = -1;
                }
                int max = action.equals("level") ? 10000 : 604800;
                if (value < 0 || value > max) {
                    error(player, "Enter a whole number from 0 to " + max + ".");
                    return;
                }
                if (action.equals("level")) {
                    arena.level = value;
                } else {
                    arena.cooldown = value;
                }
                manager.arenas().save();
                ok(player, arena.name + " " + action + " is now " + value + ".");
            }
            case "resave" -> ok(player, resave(manager, arena));
            default -> {
                manager.endAll(arena);
                manager.arenas().delete(arena);
                ok(player, "Deleted " + arena.name + ".");
            }
        }
    }

    /** Saves the build again. It moves to a fresh row so that nothing from the old copy is left over. */
    static String resave(ArenaManager manager, Arena arena) {
        manager.endAll(arena);
        String problem = manager.capture(arena);
        if (problem != null) {
            return problem;
        }
        arena.row = manager.arenas().newRow();
        manager.arenas().save();
        return "Saved the latest build of " + arena.name + ".";
    }

    /** Sets where the player or boss appears, from where the admin is standing in the build. */
    static String setSpot(Player player, Arena arena, boolean boss) {
        double x = player.getLocation().getX() - arena.minX;
        double y = player.getLocation().getY() - arena.minY;
        double z = player.getLocation().getZ() - arena.minZ;
        if (!player.getWorld().getUID().toString().equals(arena.world) || x < 0 || y < 0 || z < 0
                || x >= arena.sizeX || y > arena.sizeY || z >= arena.sizeZ) {
            return "Stand inside the arena you built, then try again.";
        }
        if (boss) {
            arena.bossSpot = new Vector(x, y, z);
        } else {
            arena.playerSpot = new Vector(x, y, z);
            arena.playerYaw = player.getLocation().getYaw();
        }
        return (boss ? "Boss" : "Player") + " spot set for " + arena.name + ".";
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(SummonersPlugin.PERMISSION)) {
            return List.of();
        }
        List<String> options = List.of();
        if (args.length == 1) {
            options = List.of("pos1", "pos2", "create", "player", "bossspawn", "level", "cooldown", "resave",
                    "delete", "gui");
        } else if (args.length == 2 && !args[0].equalsIgnoreCase("create")) {
            options = manager.arenas().all().stream().map(a -> a.name).toList();
        } else if (args.length >= 3 && args[0].equalsIgnoreCase("create")) {
            options = plugin.store().types(true).stream().map(t -> t.name).toList();
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }

    private static void ok(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.GREEN));
    }

    private static void error(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.RED));
    }
}
