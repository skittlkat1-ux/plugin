package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;

/** The top 10 players in one category, as player heads showing all their stats. */
final class LeaderboardMenu extends Menu {

    /** First place sits alone at the top; places 2 to 10 fill the middle row. */
    private static final int[] RANK_SLOTS = {4, 9, 10, 11, 12, 13, 14, 15, 16, 17};
    private static final int[] TAB_SLOTS = {19, 20, 21, 22, 23, 24, 25, 26};

    private final Economy economy;

    LeaderboardMenu(SummonersPlugin plugin, Economy economy, Category category) {
        super(plugin);
        this.economy = economy;
        createInventory(27, "Top 10: " + category.title);

        List<Economy.Stats> top = economy.top(category);
        for (int rank = 0; rank < top.size(); rank++) {
            Economy.Stats stats = top.get(rank);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(stats.id()));
            meta.customName(line("#" + (rank + 1) + " " + stats.name(), NamedTextColor.GOLD));
            meta.lore(lines(
                    "⛃ Coins: " + Economy.number(stats.coins()),
                    "⌚ Playtime: " + Economy.formatTime(stats.playtime()),
                    "★ Overall: Lv " + stats.overall(),
                    "✦ Combat: Lv " + Economy.level(stats.combatXp()),
                    "⛏ Mining: Lv " + Economy.level(stats.miningXp()),
                    "⚒ Crafting: Lv " + Economy.level(stats.craftingXp()),
                    "⚔ Mob kills: " + Economy.number(stats.kills()),
                    "▣ Blocks mined: " + Economy.number(stats.blocks())));
            head.setItemMeta(meta);
            inventory.setItem(RANK_SLOTS[rank], head);
        }
        for (Category tab : Category.values()) {
            inventory.setItem(TAB_SLOTS[tab.ordinal()], icon(tab.icon, tab.title,
                    tab == category ? "Showing now" : "Click to view"));
        }
    }

    @Override
    boolean adminOnly() {
        return false;
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        for (Category tab : Category.values()) {
            if (slot == TAB_SLOTS[tab.ordinal()]) {
                openNextTick(player, new LeaderboardMenu(plugin, economy, tab));
            }
        }
    }
}
