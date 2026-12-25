package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Edits one area. */
final class AreaEditMenu extends Menu {

    private static final int INFO = 4;
    private static final int NAME = 10;
    private static final int LEVEL = 11;
    private static final int COLOUR = 12;
    private static final int HEIGHT = 13;
    private static final int RESELECT = 14;
    private static final int VISIT = 15;
    private static final int BACK = 18;
    private static final int DELETE = 26;

    private final AreaCommand command;
    private final Area area;
    private boolean confirmDelete;

    AreaEditMenu(SummonersPlugin plugin, AreaCommand command, Area area) {
        super(plugin);
        this.command = command;
        this.area = area;
        createInventory(27, "Edit area: " + area.name);
        render();
    }

    private void render() {
        inventory.setItem(INFO, icon(Material.FILLED_MAP, area.name,
                "From " + area.minX + ", " + area.minY + ", " + area.minZ,
                "To " + area.maxX + ", " + area.maxY + ", " + area.maxZ));
        inventory.setItem(NAME, icon(Material.PAPER, "Name: " + area.name, "Click to change"));
        inventory.setItem(LEVEL, icon(Material.EXPERIENCE_BOTTLE, "Required level: " + area.level,
                "Overall level. 0 means anyone", "and no particle wall", "Click to change"));
        inventory.setItem(COLOUR, icon(Material.ORANGE_DYE, "Particle colour: " + area.colour, "Click to change"));
        inventory.setItem(HEIGHT, icon(area.fullHeight ? Material.LIME_DYE : Material.GRAY_DYE,
                "All heights: " + (area.fullHeight ? "on" : "off"),
                "Off uses only the height of your", "two corners, which players may", "be able to go over or under"));
        inventory.setItem(RESELECT, icon(Material.BLAZE_ROD, "Use my new corners", "Moves the area to your selection"));
        inventory.setItem(VISIT, icon(Material.ENDER_EYE, "Go there"));
        inventory.setItem(BACK, icon(Material.OAK_DOOR, "Back"));
        inventory.setItem(DELETE, icon(Material.BARRIER, confirmDelete ? "Click again to DELETE" : "Delete area"));
    }

    private void ask(Player player, String prompt, java.util.function.Consumer<String> apply) {
        plugin.input().prompt(player, prompt, text -> {
            apply.accept(text);
            command.areas().store().save();
        }, () -> new AreaEditMenu(plugin, command, area));
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        AreaStore store = command.areas().store();
        if (!store.areas().contains(area)) {
            openNextTick(player, new AreaMenu(plugin, command));
            return;
        }
        if (slot != DELETE) {
            confirmDelete = false;
        }
        switch (slot) {
            case NAME -> ask(player, "the new name", text -> {
                store.checkName(text.trim(), area);
                area.name = text.trim();
            });
            case LEVEL -> ask(player, "the required level (0-" + AreaCommand.MAX_LEVEL + ")",
                    text -> area.level = AreaCommand.parseLevel(text));
            case COLOUR -> openNextTick(player, new AreaColourMenu(plugin, command, area));
            case HEIGHT -> {
                area.fullHeight = !area.fullHeight;
                store.save();
            }
            case RESELECT -> {
                var corners = command.areas().selection(player);
                if (corners == null) {
                    player.sendMessage(line("Pick two corners with the area wand first.", NamedTextColor.RED));
                } else {
                    area.bounds(corners[0], corners[1]);
                    store.save();
                }
            }
            case VISIT -> Bukkit.getScheduler().runTask(plugin, () -> {
                player.closeInventory();
                World world = Bukkit.getWorld(area.world);
                if (world != null) {
                    int x = (area.minX + area.maxX) / 2;
                    int z = (area.minZ + area.maxZ) / 2;
                    // Refused, with the usual message, if the admin's own level is too low.
                    player.teleport(world.getHighestBlockAt(x, z).getLocation().add(0.5, 1, 0.5));
                }
            });
            case BACK -> openNextTick(player, new AreaMenu(plugin, command));
            case DELETE -> {
                if (confirmDelete) {
                    store.remove(area);
                    openNextTick(player, new AreaMenu(plugin, command));
                    return;
                }
                confirmDelete = true;
            }
            default -> {
            }
        }
        render();
    }
}
