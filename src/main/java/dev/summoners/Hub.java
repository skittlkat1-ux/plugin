package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.Arrays;

/** The Menu star every player carries, and the menu it opens. */
final class Hub implements Listener {

    private static final NamespacedKey KEY = new NamespacedKey("summoners", "menu_item");

    private final SummonersPlugin plugin;

    Hub(SummonersPlugin plugin) {
        this.plugin = plugin;
    }

    private static ItemStack star() {
        ItemStack stack = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Component.text("Menu", NamedTextColor.WHITE)
                .decoration(TextDecoration.BOLD, true)
                .decoration(TextDecoration.ITALIC, false));
        meta.setMaxStackSize(1);
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.BOOLEAN, true);
        stack.setItemMeta(meta);
        return stack;
    }

    static boolean is(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasItemMeta()
                && stack.getItemMeta().getPersistentDataContainer().has(KEY);
    }

    /** Gives the star if the player has none, in the last hotbar slot when that is free. */
    private static void give(Player player) {
        if (Arrays.stream(player.getInventory().getContents()).anyMatch(Hub::is)) {
            return;
        }
        ItemStack last = player.getInventory().getItem(8);
        if (last == null || last.isEmpty()) {
            player.getInventory().setItem(8, star());
        } else {
            player.getInventory().addItem(star());
        }
    }

    void open(Player player) {
        give(player);
        player.openInventory(new HubMenu(plugin).getInventory());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        give(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Bukkit.getScheduler().runTask(plugin, () -> give(event.getPlayer()));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.HAND && event.getAction().isRightClick() && is(event.getItem())) {
            event.setCancelled(true);
            Bukkit.getScheduler().runTask(plugin, () -> open(event.getPlayer()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (is(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(Hub::is);
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        if (Arrays.stream(event.getInventory().getMatrix()).anyMatch(Hub::is)) {
            event.getInventory().setResult(null);
        }
    }

    private static final class HubMenu extends Menu {

        private record Button(int slot, Material icon, String name, String text, String command) {
        }

        private static final Button[] BUTTONS = {
                new Button(10, Material.WRITABLE_BOOK, "Quests", "Tasks with rewards", "quests"),
                new Button(11, Material.CHEST, "Daily reward", "Claim today's reward", "daily"),
                new Button(12, Material.BUNDLE, "Pouch", "Your stored items", "pouch"),
                new Button(13, Material.EXPERIENCE_BOTTLE, "Levels", "Your levels and XP", "levels"),
                new Button(14, Material.CRAFTING_TABLE, "Crafting", "Craft custom items", "craft"),
                new Button(15, Material.ANVIL, "Reforge", "Give a weapon a new title", "reforge"),
                new Button(16, Material.ENCHANTING_TABLE, "Enchant", "Spend enchant shards", "etable"),
                new Button(19, Material.EMERALD, "Shop", "Buy items", "shop"),
                new Button(20, Material.GOLD_INGOT, "Sell", "Sell your items", "sell"),
                new Button(21, Material.ENDER_PEARL, "Warps", "Travel somewhere", "warp"),
                new Button(22, Material.COMPASS, "Spawn", "Go back to spawn", "spawn"),
                new Button(23, Material.WITHER_SKELETON_SKULL, "Bosses", "Lists the boss arenas", "boss"),
                new Button(24, Material.PLAYER_HEAD, "Leaderboards", "See who is on top", "leaderboard"),
                new Button(25, Material.COMPARATOR, "Settings", "Night vision and more", "settings"),
                new Button(30, Material.CAKE, "Party", "Shows the party commands", "party"),
                new Button(32, Material.PAPER, "Trade", "Type /trade <player> near them", "trade"),
        };

        HubMenu(SummonersPlugin plugin) {
            super(plugin);
            createInventory(45, "Menu");
            for (Button button : BUTTONS) {
                inventory.setItem(button.slot(), icon(button.icon(), button.name(), button.text()));
            }
        }

        @Override
        boolean adminOnly() {
            return false;
        }

        @Override
        void click(Player player, int slot, ItemStack cursor) {
            for (Button button : BUTTONS) {
                if (button.slot() == slot) {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        player.closeInventory();
                        player.performCommand(button.command());
                    });
                }
            }
        }
    }
}
