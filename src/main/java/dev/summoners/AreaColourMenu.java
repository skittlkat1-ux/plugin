package dev.summoners;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;

/** Picks an area's particle colour by red, green and blue. */
final class AreaColourMenu extends Menu {

    /** What the four buttons on each row add, and the columns they sit in. */
    private static final int[] STEPS = {-50, -5, 5, 50};
    private static final int[] COLUMNS = {1, 2, 6, 7};
    private static final int PREVIEW = 31;
    private static final int BACK = 36;
    private static final int TYPE = 44;

    private final AreaCommand command;
    private final Area area;

    AreaColourMenu(SummonersPlugin plugin, AreaCommand command, Area area) {
        super(plugin);
        this.command = command;
        this.area = area;
        createInventory(45, "Colour: " + area.name);
        render();
    }

    private void render() {
        int rgb = Integer.parseInt(area.colour.substring(1), 16);
        String[] names = {"Red", "Green", "Blue"};
        Material[] dyes = {Material.RED_DYE, Material.LIME_DYE, Material.BLUE_DYE};
        for (int row = 0; row < 3; row++) {
            for (int i = 0; i < STEPS.length; i++) {
                inventory.setItem(row * 9 + COLUMNS[i], icon(STEPS[i] < 0 ? Material.STONE_BUTTON : Material.OAK_BUTTON,
                        (STEPS[i] > 0 ? "+" : "") + STEPS[i] + " " + names[row]));
            }
            inventory.setItem(row * 9 + 4, icon(dyes[row], names[row] + ": " + (rgb >> (16 - row * 8) & 255)));
        }
        ItemStack preview = new ItemStack(Material.LEATHER_CHESTPLATE);
        ItemMeta meta = preview.getItemMeta();
        meta.customName(line("Colour " + area.colour, net.kyori.adventure.text.format.NamedTextColor.WHITE));
        ((LeatherArmorMeta) meta).setColor(Color.fromRGB(rgb));
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
        preview.setItemMeta(meta);
        inventory.setItem(PREVIEW, preview);
        inventory.setItem(BACK, icon(Material.OAK_DOOR, "Back"));
        inventory.setItem(TYPE, icon(Material.PAPER, "Type a hex colour"));
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (!command.areas().store().areas().contains(area)) {
            openNextTick(player, new AreaMenu(plugin, command));
            return;
        }
        if (slot == BACK) {
            openNextTick(player, new AreaEditMenu(plugin, command, area));
            return;
        }
        if (slot == TYPE) {
            plugin.input().prompt(player, "a hex colour such as #FF8800", text -> {
                area.colour = InputParser.parseHex(text);
                command.areas().store().save();
            }, () -> new AreaColourMenu(plugin, command, area));
            return;
        }
        for (int i = 0; i < STEPS.length; i++) {
            if (slot < 27 && slot % 9 == COLUMNS[i]) {
                int shift = 16 - slot / 9 * 8;
                int rgb = Integer.parseInt(area.colour.substring(1), 16);
                int value = Math.clamp((rgb >> shift & 255) + STEPS[i], 0, 255);
                area.colour = String.format("#%06X", rgb & ~(255 << shift) | value << shift);
                command.areas().store().save();
                render();
                return;
            }
        }
    }
}
