package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** /pay <player> <amount> moves coins between two online players. */
final class PayCommand implements CommandExecutor {

    private final Economy economy;

    PayCommand(Economy economy) {
        this.economy = economy;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can pay.");
            return true;
        }
        if (args.length != 2 || !args[1].matches("\\d{1,12}") || Long.parseLong(args[1]) == 0) {
            error(player, "Usage: /pay <player> <amount>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        long amount = Long.parseLong(args[1]);
        if (target == null) {
            error(player, "That player is not online.");
        } else if (target.equals(player)) {
            error(player, "You cannot pay yourself.");
        } else if (economy.balance(player.getUniqueId()) < amount) {
            error(player, "You do not have that many coins.");
        } else if (economy.balance(target.getUniqueId()) + amount > Economy.MAX_COINS) {
            error(player, "They cannot hold that many coins.");
        } else {
            economy.add(player.getUniqueId(), -amount);
            economy.add(target.getUniqueId(), amount);
            player.sendMessage(Component.text("You paid " + target.getName() + " " + Economy.number(amount)
                    + " coins.", NamedTextColor.GREEN));
            target.sendMessage(Component.text(player.getName() + " paid you " + Economy.number(amount)
                    + " coins.", NamedTextColor.GREEN));
        }
        return true;
    }

    private static void error(Player player, String text) {
        player.sendMessage(Component.text(text, NamedTextColor.RED));
    }
}
