package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Every area, plus the wand and a create button. */
final class AreaMenu extends Menu {

    private static final int WAND = 47;
    private static final int CREATE = 49;

    private final AreaCommand command;
    private final List<Area> shown;

    AreaMenu(SummonersPlugin plugin, AreaCommand command) {
        super(plugin);
        this.command = command;
        this.shown = List.copyOf(command.areas().store().areas());
        createInventory(54, "Areas");
        for (int i = 0; i < shown.size(); i++) {
            Area area = shown.get(i);
            inventory.setItem(i, icon(Material.FILLED_MAP, area.name, "Required level: " + area.level,
                    "Colour: " + area.colour, "Click to edit"));
        }
        inventory.setItem(WAND, icon(Material.BLAZE_ROD, "Get the area wand"));
        inventory.setItem(CREATE, icon(Material.LIME_DYE, "Create area", "Uses your two wand corners"));
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (slot >= 0 && slot < shown.size() && command.areas().store().areas().contains(shown.get(slot))) {
            openNextTick(player, new AreaEditMenu(plugin, command, shown.get(slot)));
        } else if (slot == WAND) {
            player.getInventory().addItem(AreaListener.wand());
        } else if (slot == CREATE) {
            if (command.areas().selection(player) == null) {
                player.sendMessage(line("Pick two corners with the area wand first.", NamedTextColor.RED));
                return;
            }
            Area[] made = new Area[1];
            plugin.input().prompt(player, "the name of the new area",
                    text -> made[0] = command.create(player, text.trim(), 0),
                    () -> made[0] == null ? new AreaMenu(plugin, command)
                            : new AreaEditMenu(plugin, command, made[0]));
        }
    }
}
