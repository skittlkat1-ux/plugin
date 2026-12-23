package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** The /summoner command. */
final class SummonerCommand implements TabExecutor {

    private final SummonersPlugin plugin;

    private final boolean spawners;
    private final String noun;
    private final String root;

    SummonerCommand(SummonersPlugin plugin, boolean spawners) {
        this.plugin = plugin;
        this.spawners = spawners;
        this.noun = spawners ? "spawner" : "summoner";
        this.root = spawners ? "/spawners" : "/summoner";
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(SummonersPlugin.PERMISSION)) {
            error(sender, "You do not have permission to do that.");
            return true;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "create" -> create(sender, args);
            case "give" -> give(sender, args);
            case "delete" -> delete(sender, args);
            case "gui" -> {
                if (sender instanceof Player player) {
                    player.openInventory(new MainMenu(plugin, spawners, 0).getInventory());
                } else {
                    error(sender, "Only players can open the editor.");
                }
            }
            default -> error(sender, "Usage: " + root + " create <name> | give <name> [player] | delete <name> | gui");
        }
        return true;
    }

    private void create(CommandSender sender, String[] args) {
        if (args.length != 2) {
            error(sender, "Usage: " + root + " create <name>");
        } else if (!InputParser.isValidTypeName(args[1])) {
            error(sender, "Names are 1-32 letters, numbers, _ or -.");
        } else if (plugin.store().byName(spawners, args[1]) != null) {
            error(sender, "A " + noun + " with that name already exists.");
        } else {
            SummonerType type = plugin.store().create(spawners, args[1]);
            if (sender instanceof Player player) {
                plugin.blocks().give(player, type);
            }
            success(sender, "Created " + type.name + ". Choose its " + (spawners ? "mob" : "item") + " with " + root + " gui.");
        }
    }

    private void give(CommandSender sender, String[] args) {
        if (args.length < 2 || args.length > 3) {
            error(sender, "Usage: " + root + " give <name> [player]");
            return;
        }
        SummonerType type = plugin.store().byName(spawners, args[1]);
        if (type == null) {
            error(sender, "No " + noun + " called " + args[1] + ".");
            return;
        }
        Player target = args.length == 3 ? Bukkit.getPlayerExact(args[2])
                : sender instanceof Player player ? player : null;
        if (target == null) {
            error(sender, args.length == 3 ? "That player is not online." : "From the console, name a player.");
            return;
        }
        plugin.blocks().give(target, type);
        success(sender, "Gave " + type.name + " to " + target.getName() + ".");
    }

    private void delete(CommandSender sender, String[] args) {
        if (args.length != 2) {
            error(sender, "Usage: " + root + " delete <name>");
            return;
        }
        SummonerType type = plugin.store().byName(spawners, args[1]);
        if (type == null) {
            error(sender, "No " + noun + " called " + args[1] + ".");
            return;
        }
        plugin.store().delete(type);
        // Close open menus so nobody keeps editing a deleted type.
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) {
                player.closeInventory();
            }
        }
        success(sender, "Deleted " + type.name + ". Its placed blocks are now ordinary blocks.");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(SummonersPlugin.PERMISSION)) {
            return List.of();
        }
        Stream<String> options = Stream.empty();
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            options = Stream.of("create", "give", "delete", "gui");
        } else if (args.length == 2 && (sub.equals("give") || sub.equals("delete"))) {
            options = plugin.store().types(spawners).stream().map(type -> type.name);
        } else if (args.length == 3 && sub.equals("give")) {
            options = Bukkit.getOnlinePlayers().stream().map(HumanEntity::getName);
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }

    private static void error(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.RED));
    }

    private static void success(CommandSender sender, String text) {
        sender.sendMessage(Component.text(text, NamedTextColor.GREEN));
    }
}
