package dev.summoners;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** /etable: put an item in, pick an enchantment and pay with a shard. */
final class EtableMenu extends Menu {

    private static final int ITEM = 19;
    private static final int TABLE = 28;
    private static final int PREVIOUS = 26;
    private static final int NEXT = 35;
    private static final int TIER = 48;
    private static final int CLOSE = 49;
    private static final int HELP = 50;
    private static final int[] BOOKS = {12, 13, 14, 15, 16, 21, 22, 23, 24, 25, 30, 31, 32, 33, 34};

    private final Player owner;
    private List<Enchantment> options = List.of();
    /** Our own enchants, offered for particle weapons instead of the game's. */
    private List<Enchants.Type> custom = List.of();
    private int page;
    private int tier = 1;

    EtableMenu(SummonersPlugin plugin, Player owner) {
        super(plugin);
        this.owner = owner;
        createInventory(54, "Enchant Item");
        // Start on the best shard the player is carrying.
        for (int t = Shards.TIERS; t >= 1; t--) {
            if (Shards.count(owner, t) > 0) {
                tier = t;
                break;
            }
        }
        ItemStack filler = icon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int slot = 0; slot < 54; slot++) {
            if (slot != ITEM) {
                inventory.setItem(slot, filler);
            }
        }
        render();
    }

    private void render() {
        ItemStack item = inventory.getItem(ITEM);
        List<Enchantment> found = new ArrayList<>();
        if (item != null && !item.isEmpty()) {
            RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).forEach(enchant -> {
                // The particle weapons ignore the game's own enchantments, so none are offered.
                if (!particleWeapon(item) && enchant.getKey().getNamespace().equals("minecraft")
                        && enchant.canEnchantItem(item)) {
                    found.add(enchant);
                }
            });
            found.sort(Comparator.comparing((Enchantment e) -> e.getKey().getKey()));
        }
        options = found;
        custom = item == null || item.isEmpty() ? List.of() : Enchants.forItem(item);
        int count = custom.isEmpty() ? options.size() : custom.size();
        int pages = pageCount(count, BOOKS.length);
        page = Math.clamp(page, 0, pages - 1);

        ItemStack filler = icon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < BOOKS.length; i++) {
            int index = page * BOOKS.length + i;
            inventory.setItem(BOOKS[i], index >= count ? filler
                    : custom.isEmpty() ? book(item, options.get(index)) : book(item, custom.get(index)));
        }
        inventory.setItem(TABLE, icon(Material.ENCHANTING_TABLE, "Enchant Item",
                item == null || item.isEmpty() ? "Click an item in your inventory"
                        : count == 0 ? "Nothing can enchant this item" : "Click a book to enchant"));
        inventory.setItem(PREVIOUS, page > 0 ? icon(Material.ARROW, "Previous page") : filler);
        inventory.setItem(NEXT, page < pages - 1 ? icon(Material.ARROW, "Next page") : filler);
        ItemStack selector = icon(Material.BOOKSHELF, "Shard tier " + tier,
                "You have " + Shards.count(owner, tier),
                "Left click: higher tier", "Right click: lower tier");
        selector.setAmount(tier);
        inventory.setItem(TIER, selector);
        inventory.setItem(CLOSE, icon(Material.BARRIER, "Close"));
        inventory.setItem(HELP, icon(Material.WRITABLE_BOOK, "How it works",
                "Click your item to put it in,", "choose a shard tier,", "then click an enchantment.",
                "One shard is used each time."));
    }

    private static boolean particleWeapon(ItemStack item) {
        return item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer()
                .getOrDefault(Catalogue.ID_KEY, org.bukkit.persistence.PersistentDataType.STRING, "")
                .matches("(sword|bow|hammer|axe|spear)_.*");
    }

    /** The level a shard of the chosen tier gives. */
    private int level(Enchantment enchant) {
        // Some only have one level, and Lure above 3 stops fish biting.
        if (enchant.getMaxLevel() == 1) {
            return 1;
        }
        return enchant.getKey().getKey().equals("lure") ? Math.min(tier, 3) : tier;
    }

    /** Why this can't be added, or null if it can. */
    private String problem(ItemStack item, Enchantment enchant) {
        if (item.getEnchantmentLevel(enchant) >= level(enchant)) {
            return "Already on this item";
        }
        // Levels are bought one at a time, in order.
        if (item.getEnchantmentLevel(enchant) < level(enchant) - 1) {
            return "Needs level " + (level(enchant) - 1) + " first";
        }
        for (Enchantment other : item.getEnchantments().keySet()) {
            if (!other.equals(enchant) && enchant.conflictsWith(other)) {
                return "Clashes with another enchantment";
            }
        }
        return null;
    }

    private ItemStack book(ItemStack item, Enchantment enchant) {
        String problem = problem(item, enchant);
        ItemStack stack = new ItemStack(problem == null ? Material.ENCHANTED_BOOK : Material.BOOK);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(enchant.description().color(NamedTextColor.YELLOW)
                .decoration(TextDecoration.ITALIC, false));
        int has = item.getEnchantmentLevel(enchant);
        meta.lore(lines("Gives level " + level(enchant), "On your item: " + (has == 0 ? "none" : has),
                problem != null ? problem : "Costs 1 tier " + tier + " shard"));
        stack.setItemMeta(meta);
        return stack;
    }

    /** Why this level can't be added, or null if it can. Levels are bought one at a time, in order. */
    private String problem(ItemStack item, Enchants.Type type) {
        int has = Enchants.level(item, type);
        if (has >= tier) {
            return "Already on this item";
        }
        return has < tier - 1 ? "Needs " + Enchants.name(type, tier - 1) + " first" : null;
    }

    private ItemStack book(ItemStack item, Enchants.Type type) {
        int has = Enchants.level(item, type);
        String problem = problem(item, type);
        ItemStack stack = new ItemStack(problem == null ? Material.ENCHANTED_BOOK : Material.BOOK);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Component.text(Enchants.name(type, tier), NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lines(type.describe(tier), "On your item: " + (has == 0 ? "none" : "level " + has),
                problem != null ? problem : "Costs 1 tier " + tier + " shard"));
        stack.setItemMeta(meta);
        return stack;
    }

    private void enchant(Player player, Enchants.Type type) {
        ItemStack item = inventory.getItem(ITEM);
        if (item == null || item.isEmpty()) {
            return;
        }
        String problem = problem(item, type);
        if (problem != null) {
            player.sendMessage(line(problem + ".", NamedTextColor.RED));
            return;
        }
        if (!Shards.take(player, tier)) {
            player.sendMessage(line("You need a tier " + tier + " enchant shard.", NamedTextColor.RED));
            return;
        }
        inventory.setItem(ITEM, Enchants.with(item, type, tier));
        player.sendMessage(Component.text("Added " + Enchants.name(type, tier), NamedTextColor.GREEN));
    }

    @Override
    boolean adminOnly() {
        return false;
    }

    @Override
    boolean takesInventoryClicks() {
        return true;
    }

    /** Moves one of the clicked item into the table, swapping out whatever was there. */
    void put(Player player, int inventorySlot) {
        ItemStack clicked = player.getInventory().getItem(inventorySlot);
        if (clicked == null || clicked.isEmpty()) {
            return;
        }
        ItemStack one = clicked.asOne();
        clicked.setAmount(clicked.getAmount() - 1);
        player.getInventory().setItem(inventorySlot, clicked);
        returnItem(player, false);
        inventory.setItem(ITEM, one);
        page = 0;
        render();
    }

    void returnItem(Player player, boolean drop) {
        ItemStack item = inventory.getItem(ITEM);
        if (item == null || item.isEmpty()) {
            return;
        }
        inventory.setItem(ITEM, null);
        if (drop) {
            player.getWorld().dropItemNaturally(player.getLocation(), item);
        } else {
            player.getInventory().addItem(item).values()
                    .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
        }
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        click(player, slot, 1);
    }

    @Override
    void rightClick(Player player, int slot, ItemStack cursor) {
        click(player, slot, -1);
    }

    private void click(Player player, int slot, int step) {
        if (slot == ITEM) {
            returnItem(player, false);
        } else if (slot == TIER) {
            tier = Math.floorMod(tier - 1 + step, Shards.TIERS) + 1;
        } else if (slot == PREVIOUS) {
            page--;
        } else if (slot == NEXT) {
            page++;
        } else if (slot == CLOSE) {
            org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> player.closeInventory());
            return;
        } else {
            for (int i = 0; i < BOOKS.length; i++) {
                int index = page * BOOKS.length + i;
                if (slot != BOOKS[i]) {
                    continue;
                }
                if (index < custom.size()) {
                    enchant(player, custom.get(index));
                } else if (custom.isEmpty() && index < options.size()) {
                    enchant(player, options.get(index));
                }
            }
        }
        render();
    }

    private void enchant(Player player, Enchantment enchant) {
        ItemStack item = inventory.getItem(ITEM);
        if (item == null || item.isEmpty()) {
            return;
        }
        String problem = problem(item, enchant);
        if (problem != null) {
            player.sendMessage(line(problem + ".", NamedTextColor.RED));
            return;
        }
        if (!Shards.take(player, tier)) {
            player.sendMessage(line("You need a tier " + tier + " enchant shard.", NamedTextColor.RED));
            return;
        }
        ItemStack result = item.clone();
        result.addUnsafeEnchantment(enchant, level(enchant));
        ItemMeta meta = result.getItemMeta();
        meta.removeItemFlags(ItemFlag.HIDE_ENCHANTS);
        result.setItemMeta(meta);
        inventory.setItem(ITEM, result);
        player.sendMessage(Component.text("Added ", NamedTextColor.GREEN)
                .append(enchant.displayName(level(enchant))));
    }

    static final class Events implements Listener {

        @EventHandler
        public void onClose(InventoryCloseEvent event) {
            if (event.getInventory().getHolder(false) instanceof EtableMenu menu
                    && event.getPlayer() instanceof Player player) {
                // Arenas keep inventories on death, and anything dropped there would be lost.
                menu.returnItem(player, event.getReason() == InventoryCloseEvent.Reason.DEATH
                        && !player.getWorld().getName().equals("summoners_arenas"));
            }
        }
    }
}
