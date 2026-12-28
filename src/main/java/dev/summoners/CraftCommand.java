package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;

/** /craft opens the crafting menu, /craft edit changes it, and /levels shows your levels. */
final class CraftCommand implements TabExecutor {

    private final SummonersPlugin plugin;
    private final CraftStore store;
    private final Economy economy;

    CraftCommand(SummonersPlugin plugin, CraftStore store, Economy economy) {
        this.plugin = plugin;
        this.store = store;
        this.economy = economy;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (command.getName().equals("levels")) {
            player.openInventory(new LevelsMenu(plugin, economy, player).getInventory());
            return true;
        }
        boolean edit = args.length == 1 && args[0].equalsIgnoreCase("edit");
        if (edit && !player.hasPermission(SummonersPlugin.PERMISSION)) {
            player.sendMessage(Component.text("You do not have permission to edit crafting.", NamedTextColor.RED));
            return true;
        }
        player.openInventory(new CraftMenu(plugin, store, economy, edit).getInventory());
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return command.getName().equals("craft") && args.length == 1
                && sender.hasPermission(SummonersPlugin.PERMISSION) ? List.of("edit") : List.of();
    }
}
