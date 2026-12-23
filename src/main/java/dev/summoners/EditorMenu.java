package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Edits one summoner type. */
final class EditorMenu extends Menu {

    private static final int PRICE = 4;
    private static final int ITEM = 10;
    private static final int AMOUNT = 11;
    private static final int INTERVAL = 12;
    private static final int OFFSET = 13;
    private static final int BLOCK = 14;
    private static final int NAME = 15;
    private static final int COLOUR = 16;
    private static final int BOLD = 17;
    private static final int BACK = 22;

    private final SummonerType type;

    EditorMenu(SummonersPlugin plugin, SummonerType type) {
        super(plugin);
        this.type = type;
        createInventory(27, "Edit: " + type.name);
        render();
    }

    private void render() {
        inventory.setItem(PRICE, icon(Material.GOLD_INGOT,
                "Sell price: " + (type.price == 0 ? "not sellable" : type.price + " coins each"), "Click to change"));
        if (type.item == null) {
            inventory.setItem(ITEM, icon(Material.BARRIER, "Item: not set",
                    "Click to choose from a list,", "or click here holding an item."));
        } else {
            ItemStack preview = type.createStack();
            ItemMeta meta = preview.getItemMeta();
            meta.lore(lines("Item to spawn", "Click to choose from a list,", "or click here holding an item."));
            preview.setItemMeta(meta);
            inventory.setItem(ITEM, preview);
        }
        inventory.setItem(AMOUNT, icon(Material.HOPPER, "Amount: " + type.amount, "Click to change"));
        inventory.setItem(INTERVAL, icon(Material.CLOCK, "Interval: " + type.interval + "s", "Click to change"));
        inventory.setItem(OFFSET, icon(Material.COMPASS,
                "Offset: " + type.offsetX + " " + type.offsetY + " " + type.offsetZ, "Click to change"));
        inventory.setItem(BLOCK, icon(type.block, "Block: " + type.block.name(),
                "Click to choose from a list,", "or click here holding a block."));
        inventory.setItem(NAME, icon(Material.NAME_TAG,
                "Item name: " + (type.customName == null ? "default" : type.customName), "Click to change"));
        inventory.setItem(COLOUR, icon(Material.ORANGE_DYE,
                "Name colour: " + (type.colour == null ? "default" : type.colour), "Click to change"));
        inventory.setItem(BOLD, icon(type.bold ? Material.LIME_DYE : Material.GRAY_DYE,
                "Bold: " + (type.bold ? "on" : "off"), "Click to toggle"));
        inventory.setItem(BACK, icon(Material.ARROW, "Back to list"));
    }

    private boolean stillExists(Player player) {
        if (plugin.store().byId(type.id) != null) {
            return true;
        }
        player.sendMessage(line("That summoner has been deleted.", NamedTextColor.RED));
        openNextTick(player, new MainMenu(plugin, 0));
        return false;
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (!stillExists(player)) {
            return;
        }
        boolean holding = !cursor.isEmpty();
        switch (slot) {
            case ITEM -> {
                if (holding) {
                    setItem(player, cursor);
                } else {
                    openNextTick(player, new PickerMenu(plugin, type, false, 0));
                }
            }
            case BLOCK -> {
                if (holding) {
                    setBlock(player, cursor.getType());
                } else {
                    openNextTick(player, new PickerMenu(plugin, type, true, 0));
                }
            }
            case AMOUNT -> plugin.input().ask(player, type, ChatInput.Field.AMOUNT);
            case INTERVAL -> plugin.input().ask(player, type, ChatInput.Field.INTERVAL);
            case OFFSET -> plugin.input().ask(player, type, ChatInput.Field.OFFSET);
            case NAME -> plugin.input().ask(player, type, ChatInput.Field.NAME);
            case COLOUR -> plugin.input().ask(player, type, ChatInput.Field.COLOUR);
            case PRICE -> plugin.input().ask(player, type, ChatInput.Field.PRICE);
            case BOLD -> {
                type.bold = !type.bold;
                plugin.store().save();
                render();
            }
            case BACK -> openNextTick(player, new MainMenu(plugin, 0));
            default -> {
            }
        }
    }

    @Override
    void shiftClick(Player player, ItemStack stack) {
        if (stillExists(player)) {
            setItem(player, stack);
        }
    }

    private void setItem(Player player, ItemStack stack) {
        if (plugin.blocks().typeId(stack) != null) {
            player.sendMessage(line("A summoner cannot spawn summoner blocks.", NamedTextColor.RED));
            return;
        }
        type.item = stack.asOne();
        plugin.store().save();
        render();
    }

    private void setBlock(Player player, Material material) {
        if (!SummonerBlocks.isAllowedBlock(material)) {
            player.sendMessage(line("Choose a sturdy block: nothing that falls, explodes, is two blocks "
                    + "big or stores things.", NamedTextColor.RED));
            return;
        }
        // Loaded blocks change on the next tick; unloaded ones when their chunk loads.
        type.block = material;
        plugin.store().save();
        render();
    }
}
