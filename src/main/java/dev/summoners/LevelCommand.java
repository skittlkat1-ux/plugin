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

/** /level <player> <level> sets a combat level; /levelxp <player> <amount> adds combat XP. */
final class LevelCommand implements TabExecutor {

    private static final long MAX_LEVEL = 1000;
    private static final long MAX_XP_GIVEN = 1_000_000_000L;

    private final Economy economy;

    LevelCommand(Economy economy) {
        this.economy = economy;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        boolean setLevel = command.getName().equals("level");
        if (!sender.hasPermission(SummonersPlugin.PERMISSION)) {
            error(sender, "You do not have permission to do that.");
            return true;
        }
        if (args.length != 2) {
            error(sender, setLevel ? "Usage: /level <player> <level>" : "Usage: /levelxp <player> <amount>");
            return true;
        }
        Player online = Bukkit.getPlayerExact(args[0]);
        OfflinePlayer target = online != null ? online : Bukkit.getOfflinePlayerIfCached(args[0]);
        if (target == null) {
            error(sender, "No player called " + args[0] + " has joined this server.");
            return true;
        }
        long min = setLevel ? 0 : 1;
        long max = setLevel ? MAX_LEVEL : MAX_XP_GIVEN;
        long value;
        try {
            value = Long.parseLong(args[1]);
        } catch (NumberFormatException e) {
            value = -1;
        }
        if (value < min || value > max) {
            error(sender, "Enter a whole number from " + min + " to " + max + ".");
            return true;
        }
        economy.setCombatXp(target.getUniqueId(), setLevel
                ? Economy.xpForLevel(value)
                : economy.combatXp(target.getUniqueId()) + value);
        long xp = economy.combatXp(target.getUniqueId());
        sender.sendMessage(Component.text(args[0] + " is now combat level " + Economy.level(xp)
                + " with " + Economy.number(xp) + " XP in total.", NamedTextColor.GREEN));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(SummonersPlugin.PERMISSION) || args.length != 1) {
            return List.of();
        }
        String typed = args[0].toLowerCase(Locale.ROOT);
        return Bukkit.getOnlinePlayers().stream().map(HumanEntity::getName)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed))
                .toList();
    }

    private static void error(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.RED));
    }
}
