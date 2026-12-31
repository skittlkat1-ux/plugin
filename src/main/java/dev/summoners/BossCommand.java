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

/** /boss <name> starts a fight; /boss leave gives up; /boss on its own opens the boss menu. */
final class BossCommand implements TabExecutor {

    private final SummonersPlugin plugin;
    private final ArenaManager manager;

    BossCommand(SummonersPlugin plugin, ArenaManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (args.length == 0) {
            player.openInventory(new BossMenu(plugin, manager, player).getInventory());
        } else if (args.length != 1 || args[0].equalsIgnoreCase("list")) {
            list(player);
        } else if (args[0].equalsIgnoreCase("leave")) {
            if (manager.fighting(player)) {
                manager.end(player, true);
            } else {
                player.sendMessage(Component.text("You are not in a boss fight.", NamedTextColor.RED));
            }
        } else {
            Arena arena = manager.arenas().get(args[0]);
            if (arena == null) {
                player.sendMessage(Component.text("There is no boss called " + args[0] + ".", NamedTextColor.RED));
            } else {
                manager.start(player, arena);
            }
        }
        return true;
    }

    private void list(Player player) {
        player.sendMessage(Component.text("Bosses (use /boss <name>):", NamedTextColor.GOLD));
        for (Arena arena : manager.arenas().all()) {
            if (arena.ready()) {
                long wait = manager.arenas().cooldownLeft(arena, player.getUniqueId());
                player.sendMessage(Component.text(" " + arena.name + " - level " + arena.level
                        + (wait > 0 ? " - ready in " + (wait / 60) + "m " + (wait % 60) + "s" : " - ready"),
                        NamedTextColor.GRAY));
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String typed = args[0].toLowerCase(Locale.ROOT);
        List<String> names = new ArrayList<>(manager.arenas().all().stream().map(a -> a.name).toList());
        names.add("leave");
        return names.stream().filter(name -> name.startsWith(typed)).toList();
    }
}
