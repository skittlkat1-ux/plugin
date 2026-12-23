package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Edits one rank. */
final class RankEditMenu extends Menu {

    private static final int PREVIEW = 4;
    private static final int NAME = 10;
    private static final int COLOUR = 11;
    private static final int GRADIENT = 12;
    private static final int END_COLOUR = 13;
    private static final int BOLD = 14;
    private static final int UP = 15;
    private static final int DOWN = 16;
    private static final int BACK = 18;
    private static final int DELETE = 26;

    private final RankStore ranks;
    private final Rank rank;
    private boolean confirmDelete;

    RankEditMenu(SummonersPlugin plugin, Rank rank) {
        super(plugin);
        this.ranks = plugin.rankStore();
        this.rank = rank;
        createInventory(27, "Edit rank: " + rank.name);
        render();
    }

    private void render() {
        ItemStack preview = new ItemStack(Material.NAME_TAG);
        ItemMeta meta = preview.getItemMeta();
        meta.customName(rank.prefix().decoration(TextDecoration.ITALIC, false));
        meta.lore(lines("Preview", "Position " + (ranks.ranks().indexOf(rank) + 1) + " of " + ranks.ranks().size()));
        preview.setItemMeta(meta);
        inventory.setItem(PREVIEW, preview);
        inventory.setItem(NAME, icon(Material.PAPER, "Name: " + rank.name, "Click to change"));
        inventory.setItem(COLOUR, icon(Material.ORANGE_DYE, "Colour: " + rank.colour, "Click to change"));
        inventory.setItem(GRADIENT, icon(rank.gradient ? Material.LIME_DYE : Material.GRAY_DYE,
                "Gradient: " + (rank.gradient ? "on" : "off"), "Click to toggle"));
        inventory.setItem(END_COLOUR, icon(Material.MAGENTA_DYE, "Gradient end: " + rank.endColour,
                "Used when gradient is on", "Click to change"));
        inventory.setItem(BOLD, icon(rank.bold ? Material.LIME_DYE : Material.GRAY_DYE,
                "Bold: " + (rank.bold ? "on" : "off"), "Click to toggle"));
        inventory.setItem(UP, icon(Material.ARROW, "Move up", "Higher in the tab list"));
        inventory.setItem(DOWN, icon(Material.SPECTRAL_ARROW, "Move down", "Lower in the tab list"));
        inventory.setItem(BACK, icon(Material.OAK_DOOR, "Back"));
        inventory.setItem(DELETE, icon(Material.BARRIER, confirmDelete ? "Click again to DELETE" : "Delete rank"));
    }

    private void ask(Player player, String prompt, java.util.function.Consumer<String> apply) {
        plugin.input().prompt(player, prompt, text -> {
            apply.accept(text);
            ranks.changed();
        }, () -> new RankEditMenu(plugin, rank));
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (!ranks.ranks().contains(rank)) {
            openNextTick(player, new RanksMenu(plugin));
            return;
        }
        if (slot != DELETE) {
            confirmDelete = false;
        }
        switch (slot) {
            case NAME -> ask(player, "the new name", text -> {
                Rank other = ranks.byName(text);
                if (!RanksMenu.validName(text) || other != null && other != rank) {
                    throw new IllegalArgumentException(
                            "Use an unused name of 1-16 letters, numbers, _ or -, other than 'none'.");
                }
                rank.name = text;
            });
            case COLOUR -> ask(player, "a hex colour such as #FF8800",
                    text -> rank.colour = InputParser.parseHex(text));
            case END_COLOUR -> ask(player, "a hex colour such as #FF8800",
                    text -> rank.endColour = InputParser.parseHex(text));
            case GRADIENT -> {
                rank.gradient = !rank.gradient;
                ranks.changed();
            }
            case BOLD -> {
                rank.bold = !rank.bold;
                ranks.changed();
            }
            case UP -> ranks.move(rank, -1);
            case DOWN -> ranks.move(rank, 1);
            case BACK -> openNextTick(player, new RanksMenu(plugin));
            case DELETE -> {
                if (confirmDelete) {
                    ranks.remove(rank);
                    openNextTick(player, new RanksMenu(plugin));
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
