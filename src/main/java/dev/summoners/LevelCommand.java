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
import java.util.UUID;

/** /level sets a combat, mining, crafting or overall level; /levelxp adds XP. */
final class LevelCommand implements TabExecutor {

    private static final long MAX_LEVEL = 10000;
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
        String kind = args.length == 3 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (!kinds(setLevel).contains(kind)) {
            error(sender, setLevel ? "Usage: /level <player> <combat|mining|crafting|overall> <level>"
                    : "Usage: /levelxp <player> <combat|mining|crafting> <amount>");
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
            value = Long.parseLong(args[2]);
        } catch (NumberFormatException e) {
            value = -1;
        }
        if (value < min || value > max) {
            error(sender, "Enter a whole number from " + min + " to " + max + ".");
            return true;
        }
        UUID id = target.getUniqueId();
        // Overall is the average of the other three, so setting it sets them all.
        boolean all = kind.equals("overall");
        if (all || kind.equals("combat")) {
            economy.setCombatXp(id, setLevel ? Economy.xpForLevel(value) : economy.combatXp(id) + value);
        }
        if (all || kind.equals("mining")) {
            economy.setMiningXp(id, setLevel ? Economy.xpForLevel(value) : economy.miningXp(id) + value);
        }
        if (all || kind.equals("crafting")) {
            economy.setCraftingXp(id, setLevel ? Economy.xpForLevel(value) : economy.craftingXp(id) + value);
        }
        sender.sendMessage(Component.text(args[0] + " is now combat level " + Economy.level(economy.combatXp(id))
                + ", mining level " + Economy.level(economy.miningXp(id))
                + ", crafting level " + Economy.level(economy.craftingXp(id))
                + " and overall level " + economy.overallLevel(id) + ".", NamedTextColor.GREEN));
        return true;
    }

    private static List<String> kinds(boolean setLevel) {
        return setLevel ? List.of("combat", "mining", "crafting", "overall") : List.of("combat", "mining", "crafting");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(SummonersPlugin.PERMISSION) || args.length < 1 || args.length > 2) {
            return List.of();
        }
        List<String> options = args.length == 1
                ? Bukkit.getOnlinePlayers().stream().map(HumanEntity::getName).toList()
                : kinds(command.getName().equals("level"));
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }

    private static void error(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.RED));
    }
}
