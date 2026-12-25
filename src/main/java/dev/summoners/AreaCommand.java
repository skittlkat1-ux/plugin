package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** /area opens the list, /area wand gives the wand and /area create <name> [level] saves the selection. */
final class AreaCommand implements TabExecutor {

    static final int MAX_LEVEL = 10000;

    private final SummonersPlugin plugin;
    private final AreaListener areas;

    AreaCommand(SummonersPlugin plugin, AreaListener areas) {
        this.plugin = plugin;
        this.areas = areas;
    }

    AreaListener areas() {
        return areas;
    }

    static int parseLevel(String text) {
        try {
            int level = Integer.parseInt(text.trim());
            if (level >= 0 && level <= MAX_LEVEL) {
                return level;
            }
        } catch (NumberFormatException ignored) {
            // Falls through to the message below.
        }
        throw new IllegalArgumentException("The level must be a whole number from 0 to " + MAX_LEVEL + ".");
    }

    /** Saves the player's selection as a new area. Throws if it cannot. */
    Area create(Player player, String name, int level) {
        var corners = areas.selection(player);
        if (corners == null) {
            throw new IllegalArgumentException("Pick two corners with /area wand first.");
        }
        areas.store().checkName(name, null);
        Area area = new Area(name);
        area.level = level;
        area.bounds(corners[0], corners[1]);
        areas.store().add(area);
        return area;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (!player.hasPermission(SummonersPlugin.PERMISSION)) {
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("gui")) {
            player.openInventory(new AreaMenu(plugin, this).getInventory());
        } else if (args[0].equalsIgnoreCase("wand")) {
            player.getInventory().addItem(AreaListener.wand()).values()
                    .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
            player.sendMessage(Component.text("Left-click and right-click two opposite corners.",
                    NamedTextColor.GREEN));
        } else if (args[0].equalsIgnoreCase("create") && args.length >= 2) {
            // A number at the end is the level. Everything before it is the name.
            boolean numbered = args.length >= 3 && args[args.length - 1].matches("\\d+");
            String name = String.join(" ", Arrays.copyOfRange(args, 1, args.length - (numbered ? 1 : 0)));
            try {
                Area area = create(player, name, numbered ? parseLevel(args[args.length - 1]) : 0);
                player.openInventory(new AreaEditMenu(plugin, this, area).getInventory());
            } catch (IllegalArgumentException e) {
                player.sendMessage(Component.text(e.getMessage(), NamedTextColor.RED));
            }
        } else {
            player.sendMessage(Component.text("Use /area, /area wand or /area create <name> [level].",
                    NamedTextColor.RED));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String typed = args[0].toLowerCase(Locale.ROOT);
        return java.util.stream.Stream.of("wand", "create", "gui").filter(o -> o.startsWith(typed)).toList();
    }
}
