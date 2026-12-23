package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** The /gear screen. */
final class GearMenu extends Menu {

    private static final int SAVED = 4;
    private static final int ITEM = 10;
    private static final int NAME = 11;
    private static final int COLOUR = 12;
    private static final int BOLD = 13;
    private static final int ENCHANTS = 14;
    private static final int LEVEL = 15;
    private static final int TAKE = 16;
    private static final int RESET = 22;

    private final GearDraft draft;

    GearMenu(SummonersPlugin plugin, GearDraft draft) {
        super(plugin);
        this.draft = draft;
        createInventory(27, "Gear creator");
        render();
    }

    private void render() {
        inventory.setItem(SAVED, icon(Material.BOOKSHELF, "Saved gear", "Every item you have taken"));
        inventory.setItem(ITEM, draft.base() == null
                ? icon(Material.BARRIER, "Item: not set", "Click to choose from a list,",
                        "or click here holding an item.")
                : draft.build());
        inventory.setItem(NAME, icon(Material.NAME_TAG,
                "Name: " + (draft.name == null ? "default" : draft.name), "Click to change"));
        inventory.setItem(COLOUR, icon(Material.ORANGE_DYE,
                "Colour: " + (draft.colour == null ? "default" : draft.colour), "Click to change"));
        inventory.setItem(BOLD, icon(draft.bold ? Material.LIME_DYE : Material.GRAY_DYE,
                "Bold: " + (draft.bold ? "on" : "off"), "Click to toggle"));
        inventory.setItem(ENCHANTS, icon(Material.ENCHANTED_BOOK,
                "Enchantments: " + draft.enchants.size(), "Click to change"));
        inventory.setItem(LEVEL, icon(Material.EXPERIENCE_BOTTLE,
                "Required combat level: " + (draft.level == 0 ? "none" : draft.level), "Click to change"));
        inventory.setItem(TAKE, icon(Material.CHEST, "Take item", "Puts a copy in your inventory", "and saves it to Saved gear"));
        inventory.setItem(RESET, icon(Material.LAVA_BUCKET, "Start again", "Clears every setting"));
    }

    private void ask(Player player, String prompt, java.util.function.Consumer<String> apply) {
        plugin.input().prompt(player, prompt, apply, () -> new GearMenu(plugin, draft));
    }

    private void setBase(Player player, ItemStack stack) {
        if (plugin.blocks().typeId(stack) != null) {
            player.sendMessage(line("Summoner and spawner blocks cannot be used.", NamedTextColor.RED));
            return;
        }
        draft.setBase(stack);
        render();
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        switch (slot) {
            case SAVED -> openNextTick(player, new GearLibraryMenu(plugin, 0));
            case ITEM -> {
                if (cursor.isEmpty()) {
                    openNextTick(player, new GearItemMenu(plugin, draft, 0));
                } else {
                    setBase(player, cursor);
                }
            }
            case NAME -> ask(player, "the item name, or 'none' for the default",
                    text -> draft.name = text.equalsIgnoreCase("none") ? null : InputParser.parseItemName(text));
            case COLOUR -> ask(player, "a hex colour such as #FF8800, or 'none' for the default",
                    text -> draft.colour = text.equalsIgnoreCase("none") ? null : InputParser.parseHex(text));
            case BOLD -> {
                draft.bold = !draft.bold;
                render();
            }
            case ENCHANTS -> openNextTick(player, new EnchantMenu(plugin, draft, 0));
            case LEVEL -> ask(player, "the combat level needed to use it, 0 for none",
                    text -> draft.level = InputParser.parseRequiredLevel(text));
            case TAKE -> {
                if (draft.base() == null) {
                    player.sendMessage(line("Choose an item first.", NamedTextColor.RED));
                } else {
                    ItemStack made = draft.build();
                    plugin.gearStore().add(made);
                    player.getInventory().addItem(made).values()
                            .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
                }
            }
            case RESET -> openNextTick(player, plugin.newGearMenu(player));
            default -> {
            }
        }
    }

    @Override
    void shiftClick(Player player, ItemStack stack) {
        setBase(player, stack);
    }
}
