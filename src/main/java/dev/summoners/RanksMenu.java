package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** Every rank, highest first. */
final class RanksMenu extends Menu {

    private static final int ADD = 49;

    private final RankStore ranks;

    RanksMenu(SummonersPlugin plugin) {
        super(plugin);
        this.ranks = plugin.rankStore();
        createInventory(54, "Ranks (top of tab list first)");
        List<Rank> list = ranks.ranks();
        for (int slot = 0; slot < list.size() && slot < RankStore.MAX_RANKS; slot++) {
            ItemStack tag = new ItemStack(Material.NAME_TAG);
            ItemMeta meta = tag.getItemMeta();
            meta.customName(list.get(slot).styledName().decoration(
                    net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
            meta.lore(lines("Position " + (slot + 1), "Click to edit"));
            tag.setItemMeta(meta);
            inventory.setItem(slot, tag);
        }
        inventory.setItem(ADD, icon(Material.EMERALD, "Add a rank"));
    }

    static boolean validName(String text) {
        return text.matches("[A-Za-z0-9_-]{1,16}") && !text.equalsIgnoreCase("none");
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (slot == ADD) {
            if (ranks.ranks().size() >= RankStore.MAX_RANKS) {
                player.sendMessage(line("You cannot have more than " + RankStore.MAX_RANKS + " ranks.",
                        NamedTextColor.RED));
                return;
            }
            plugin.input().prompt(player, "a name for the new rank", text -> {
                if (!validName(text) || ranks.byName(text) != null) {
                    throw new IllegalArgumentException(
                            "Use an unused name of 1-16 letters, numbers, _ or -, other than 'none'.");
                }
                ranks.add(text);
            }, () -> new RanksMenu(plugin));
        } else if (slot < ranks.ranks().size()) {
            openNextTick(player, new RankEditMenu(plugin, ranks.ranks().get(slot)));
        }
    }
}
