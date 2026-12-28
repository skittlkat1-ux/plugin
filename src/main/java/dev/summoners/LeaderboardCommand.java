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
import java.util.stream.Stream;

/** /leaderboard for everyone, and /lead place|remove for operators. */
final class LeaderboardCommand implements TabExecutor {

    private final SummonersPlugin plugin;
    private final Economy economy;
    private final Holograms holograms;

    LeaderboardCommand(SummonersPlugin plugin, Economy economy, Holograms holograms) {
        this.plugin = plugin;
        this.economy = economy;
        this.holograms = holograms;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (command.getName().equals("leaderboard")) {
            player.openInventory(new LeaderboardMenu(plugin, economy, Category.COINS).getInventory());
            return true;
        }
        if (!player.hasPermission(SummonersPlugin.PERMISSION)) {
            error(player, "You do not have permission to do that.");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("place") && Category.parse(args[1]) != null) {
            holograms.place(player.getLocation().add(0, 1, 0), Category.parse(args[1]));
            player.sendMessage(Component.text("Leaderboard placed.", NamedTextColor.GREEN));
        } else if (args.length == 1 && args[0].equalsIgnoreCase("remove")) {
            if (holograms.removeNearest(player.getLocation())) {
                player.sendMessage(Component.text("Leaderboard removed.", NamedTextColor.GREEN));
            } else {
                error(player, "No leaderboard within 5 blocks.");
            }
        } else {
            error(player, "Usage: /lead place <coins|playtime|kills|combat|mining|crafting|overall|blocks> | /lead remove");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equals("lead") || !sender.hasPermission(SummonersPlugin.PERMISSION)) {
            return List.of();
        }
        Stream<String> options = Stream.empty();
        if (args.length == 1) {
            options = Stream.of("place", "remove");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("place")) {
            options = Arrays.stream(Category.values()).map(Category::id);
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(o -> o.startsWith(typed)).toList();
    }

    private static void error(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.RED));
    }
}
