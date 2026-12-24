package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /warp lists warps, /warp <name> travels there and /warp gui edits them. */
final class WarpCommand implements TabExecutor {

    private final SummonersPlugin plugin;
    private final WarpStore store;

    WarpCommand(SummonersPlugin plugin, WarpStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    WarpStore store() {
        return store;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (args.length == 0) {
            player.openInventory(new WarpMenu(plugin, this, false).getInventory());
        } else if (args.length == 1 && args[0].equalsIgnoreCase("gui")) {
            if (player.hasPermission(SummonersPlugin.PERMISSION)) {
                player.openInventory(new WarpMenu(plugin, this, true).getInventory());
            } else {
                error(player, "You do not have permission to edit warps.");
            }
        } else {
            String name = String.join(" ", args);
            Warp warp = store.byName(name);
            if (warp == null) {
                error(player, "There is no warp called " + name + ".");
            } else {
                travel(player, warp);
            }
        }
        return true;
    }

    void travel(Player player, Warp warp) {
        var destination = warp.location();
        if (destination == null) {
            error(player, "That warp's world is not loaded.");
            return;
        }
        player.leaveVehicle();
        if (player.teleport(destination)) {
            player.setFallDistance(0);
            player.sendMessage(Component.text("Warped to ", NamedTextColor.GREEN).append(warp.title()));
        }
    }

    /** Arena copies are temporary, so warps cannot point into them. */
    boolean canPlace(Player player) {
        if (player.getWorld().getName().equals("summoners_arenas")) {
            error(player, "Warps cannot be placed in a boss arena.");
            return false;
        }
        return true;
    }

    /** Asks for a name, then makes a warp where the player stood when they asked. */
    void create(Player player) {
        if (!canPlace(player)) {
            return;
        }
        var here = player.getLocation();
        plugin.input().prompt(player, "the name of the new warp", text -> {
            store.checkName(text.trim(), null);
            Warp warp = new Warp(text.trim());
            warp.moveTo(here);
            store.add(warp);
        }, () -> new WarpMenu(plugin, this, true));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        List<String> options = new ArrayList<>(store.warps().stream().map(w -> w.name).toList());
        if (sender.hasPermission(SummonersPlugin.PERMISSION)) {
            options.add("gui");
        }
        String typed = args[0].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }

    private static void error(Player player, String text) {
        player.sendMessage(Component.text(text, NamedTextColor.RED));
    }
}
