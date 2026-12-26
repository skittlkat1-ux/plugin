package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;

/** /shop opens the shop; /shop edit changes what it sells. */
final class ShopCommand implements TabExecutor {

    private final SummonersPlugin plugin;
    private final ShopStore store;
    private final Economy economy;

    ShopCommand(SummonersPlugin plugin, ShopStore store, Economy economy) {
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
        boolean edit = args.length == 1 && args[0].equalsIgnoreCase("edit");
        if (edit && !player.hasPermission(SummonersPlugin.PERMISSION)) {
            player.sendMessage(Component.text("You do not have permission to edit the shop.", NamedTextColor.RED));
            return true;
        }
        player.openInventory(new ShopMenu(plugin, store, economy, edit, 0).getInventory());
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 && sender.hasPermission(SummonersPlugin.PERMISSION) ? List.of("edit") : List.of();
    }
}
