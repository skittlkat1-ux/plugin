package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** /ranks opens the editor; /rank <player> <rank|none> gives a rank. */
final class RankCommand implements TabExecutor {

    private final SummonersPlugin plugin;

    RankCommand(SummonersPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(SummonersPlugin.PERMISSION)) {
            error(sender, "You do not have permission to do that.");
            return true;
        }
        if (command.getName().equals("ranks")) {
            if (sender instanceof Player player) {
                player.openInventory(new RanksMenu(plugin).getInventory());
            } else {
                error(sender, "Only players can open the ranks menu.");
            }
            return true;
        }
        if (args.length != 2) {
            error(sender, "Usage: /rank <player> <rank|none>");
            return true;
        }
        Player online = Bukkit.getPlayerExact(args[0]);
        OfflinePlayer target = online != null ? online : Bukkit.getOfflinePlayerIfCached(args[0]);
        Rank rank = plugin.rankStore().byName(args[1]);
        if (target == null) {
            error(sender, "No player called " + args[0] + " has joined this server.");
        } else if (rank == null && !args[1].equalsIgnoreCase("none")) {
            error(sender, "No rank called " + args[1] + ". Create it with /ranks.");
        } else {
            plugin.rankStore().assign(target.getUniqueId(), rank);
            sender.sendMessage(Component.text(rank == null ? "Removed " + args[0] + "'s rank."
                    : args[0] + " is now " + rank.name + ".", NamedTextColor.GREEN));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equals("rank") || !sender.hasPermission(SummonersPlugin.PERMISSION)) {
            return List.of();
        }
        Stream<String> options = Stream.empty();
        if (args.length == 1) {
            options = Bukkit.getOnlinePlayers().stream().map(HumanEntity::getName);
        } else if (args.length == 2) {
            options = Stream.concat(plugin.rankStore().ranks().stream().map(r -> r.name), Stream.of("none"));
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }

    private static void error(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.RED));
    }
}
