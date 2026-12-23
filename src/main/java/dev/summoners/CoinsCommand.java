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

/** /coins give|set <player> <amount> */
final class CoinsCommand implements TabExecutor {

    private final Economy economy;

    CoinsCommand(Economy economy) {
        this.economy = economy;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(SummonersPlugin.PERMISSION)) {
            error(sender, "You do not have permission to do that.");
            return true;
        }
        String sub = args.length == 3 ? args[0].toLowerCase(Locale.ROOT) : "";
        boolean give = sub.equals("give");
        if (!give && !sub.equals("set")) {
            error(sender, "Usage: /coins give <player> <amount> | set <player> <amount>");
            return true;
        }
        // Works for offline players too, as long as they have joined this server.
        Player online = Bukkit.getPlayerExact(args[1]);
        OfflinePlayer target = online != null ? online : Bukkit.getOfflinePlayerIfCached(args[1]);
        if (target == null) {
            error(sender, "No player called " + args[1] + " has joined this server.");
            return true;
        }
        long amount;
        try {
            amount = Long.parseLong(args[2]);
        } catch (NumberFormatException e) {
            amount = -1;
        }
        if (amount < (give ? 1 : 0) || amount > Economy.MAX_COINS) {
            error(sender, "Amount must be a whole number from " + (give ? 1 : 0) + " to " + Economy.MAX_COINS + ".");
            return true;
        }
        if (give) {
            economy.add(target.getUniqueId(), amount);
        } else {
            economy.set(target.getUniqueId(), amount);
        }
        sender.sendMessage(Component.text(args[1] + " now has " + economy.balance(target.getUniqueId()) + " coins.",
                NamedTextColor.GREEN));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(SummonersPlugin.PERMISSION)) {
            return List.of();
        }
        Stream<String> options = Stream.empty();
        if (args.length == 1) {
            options = Stream.of("give", "set");
        } else if (args.length == 2) {
            options = Bukkit.getOnlinePlayers().stream().map(HumanEntity::getName);
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }

    private static void error(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.RED));
    }
}
