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
    private static final int SHARDS = 48;
    private static final int CLOSE = 49;
    private static final int HELP = 50;
    private static final int[] BOOKS = {12, 13, 14, 15, 16, 21, 22, 23, 24, 25, 30, 31, 32, 33, 34};

    private final Player owner;
    private List<Enchantment> options = List.of();
    /** Our own enchants, offered for particle weapons instead of the game's. */
    private List<Enchants.Type> custom = List.of();
    private int page;

    EtableMenu(SummonersPlugin plugin, Player owner) {
        super(plugin);
        this.owner = owner;
        createInventory(54, "Enchant Item");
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
                // The particle weapons ignore the game's own enchantments, and armour uses only ours, so
                // neither is offered any.
                if (!particleWeapon(item) && enchant.getKey().getNamespace().equals("minecraft")
                        && enchant.canEnchantItem(item) && Enchants.armour(item) == null
                        // The pickaxes and drills have our own in place of these two.
                        && !(Enchants.miningTool(item) && (enchant.equals(Enchantment.FORTUNE)
                                || enchant.equals(Enchantment.EFFICIENCY)))) {
                    found.add(enchant);
                }
            });
            found.sort(Comparator.comparing((Enchantment e) -> e.getKey().getKey()));
        }
        options = found;
        custom = item == null || item.isEmpty() ? List.of() : Enchants.forItem(item);
        int count = options.size() + custom.size();
        int pages = pageCount(count, BOOKS.length);
        page = Math.clamp(page, 0, pages - 1);

        ItemStack filler = icon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < BOOKS.length; i++) {
            int index = page * BOOKS.length + i;
            inventory.setItem(BOOKS[i], index >= count ? filler
                    : index < options.size() ? book(item, options.get(index))
                    : book(item, custom.get(index - options.size())));
        }
        inventory.setItem(TABLE, icon(Material.ENCHANTING_TABLE, "Enchant Item",
                item == null || item.isEmpty() ? "Click an item in your inventory"
                        : count == 0 ? "Nothing can enchant this item" : "Click a book to enchant"));
        inventory.setItem(PREVIOUS, page > 0 ? icon(Material.ARROW, "Previous page") : filler);
        inventory.setItem(NEXT, page < pages - 1 ? icon(Material.ARROW, "Next page") : filler);
        String[] held = new String[Shards.TIERS];
        for (int t = 1; t <= Shards.TIERS; t++) {
            held[t - 1] = "Tier " + t + ": " + Shards.count(owner, t);
        }
        inventory.setItem(SHARDS, icon(Material.BOOKSHELF, "Your shards", held));
        inventory.setItem(CLOSE, icon(Material.BARRIER, "Close"));
        inventory.setItem(HELP, icon(Material.WRITABLE_BOOK, "How it works",
                "Click your item to put it in,", "then click an enchantment.",
                "Level 1 takes a tier 1 shard,", "level 2 a tier 2 shard, and so on."));
    }

    private static boolean particleWeapon(ItemStack item) {
        return item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer()
                .getOrDefault(Catalogue.ID_KEY, org.bukkit.persistence.PersistentDataType.STRING, "")
                .matches("(sword|bow|hammer|axe|spear)_.*");
    }

    /** The level this enchantment would be raised to: always one more than the item has. */
    private int next(ItemStack item, Enchantment enchant) {
        return item.getEnchantmentLevel(enchant) + 1;
    }

    /** The highest level the table goes to. */
    private static int highest(Enchantment enchant) {
        // Some only have one level, and Lure above 3 stops fish biting.
        if (enchant.getMaxLevel() == 1) {
            return 1;
        }
        return enchant.getKey().getKey().equals("lure") ? 3 : Shards.TIERS;
    }

    /**
     * The shard that pays for the next level: the one of that level. An enchantment with only one level
     * takes the lowest shard the player has.
     */
    private int shard(ItemStack item, Enchantment enchant) {
        if (enchant.getMaxLevel() == 1) {
            for (int t = 1; t <= Shards.TIERS; t++) {
                if (Shards.count(owner, t) > 0) {
                    return t;
                }
            }
            return 1;
        }
        return Math.min(next(item, enchant), Shards.TIERS);
    }

    /** As for the game's enchantments: a single-level one takes the lowest shard held. */
    private int shard(Enchants.Type type, int level) {
        if (type.max == 1) {
            for (int t = 1; t <= Shards.TIERS; t++) {
                if (Shards.count(owner, t) > 0) {
                    return t;
                }
            }
            return 1;
        }
        return level;
    }

    /** Why this can't be added, or null if it can. */
    private String problem(ItemStack item, Enchantment enchant) {
        if (item.getEnchantmentLevel(enchant) >= highest(enchant)) {
            return "Already at its highest level";
        }
        for (Enchantment other : item.getEnchantments().keySet()) {
            if (!other.equals(enchant) && enchant.conflictsWith(other)) {
                return "Clashes with another enchantment";
            }
        }
        return null;
    }

    /** The last line of a book: the price, or what stands in the way. */
    private String cost(String problem, int shard) {
        if (problem != null) {
            return problem;
        }
        return "Costs 1 tier " + shard + " shard" + (Shards.count(owner, shard) > 0 ? "" : " (you have none)");
    }

    private ItemStack book(ItemStack item, Enchantment enchant) {
        String problem = problem(item, enchant);
        int shard = shard(item, enchant);
        ItemStack stack = new ItemStack(problem == null && Shards.count(owner, shard) > 0
                ? Material.ENCHANTED_BOOK : Material.BOOK);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(enchant.description().color(NamedTextColor.YELLOW)
                .decoration(TextDecoration.ITALIC, false));
        int has = item.getEnchantmentLevel(enchant);
        meta.lore(lines(problem == null ? "Gives level " + next(item, enchant) : "Nothing left to add",
                "On your item: " + (has == 0 ? "none" : has), cost(problem, shard)));
        stack.setItemMeta(meta);
        return stack;
    }

    private ItemStack book(ItemStack item, Enchants.Type type) {
        int has = Enchants.level(item, type);
        String problem = has >= type.max ? "Already at its highest level" : null;
        int level = Math.min(has + 1, type.max);
        int shard = shard(type, level);
        ItemStack stack = new ItemStack(problem == null && Shards.count(owner, shard) > 0
                ? Material.ENCHANTED_BOOK : Material.BOOK);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Component.text(Enchants.name(type, level), NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lines(type.describe(level), "On your item: " + (has == 0 ? "none" : "level " + has),
                cost(problem, shard)));
        stack.setItemMeta(meta);
        return stack;
    }

    private void enchant(Player player, Enchants.Type type) {
        ItemStack item = inventory.getItem(ITEM);
        if (item == null || item.isEmpty()) {
            return;
        }
        int level = Enchants.level(item, type) + 1;
        if (level > type.max) {
            player.sendMessage(line("Already at its highest level.", NamedTextColor.RED));
            return;
        }
        int shard = shard(type, level);
        if (!Shards.take(player, shard)) {
            player.sendMessage(line("You need a tier " + shard + " enchant shard.", NamedTextColor.RED));
            return;
        }
        inventory.setItem(ITEM, Enchants.with(item, type, level));
        player.sendMessage(Component.text("Added " + Enchants.name(type, level), NamedTextColor.GREEN));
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
        if (slot == ITEM) {
            returnItem(player, false);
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
                if (index < options.size()) {
                    enchant(player, options.get(index));
                } else if (index - options.size() < custom.size()) {
                    enchant(player, custom.get(index - options.size()));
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
        int level = next(item, enchant);
        int shard = shard(item, enchant);
        if (!Shards.take(player, shard)) {
            player.sendMessage(line("You need a tier " + shard + " enchant shard.", NamedTextColor.RED));
            return;
        }
        ItemStack result = item.clone();
        result.addUnsafeEnchantment(enchant, level);
        ItemMeta meta = result.getItemMeta();
        meta.removeItemFlags(ItemFlag.HIDE_ENCHANTS);
        result.setItemMeta(meta);
        inventory.setItem(ITEM, result);
        player.sendMessage(Component.text("Added ", NamedTextColor.GREEN)
                .append(enchant.displayName(level)));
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
