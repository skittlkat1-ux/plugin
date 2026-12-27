package dev.summoners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** The /allgear screens: a category list, then the items in one category. */
final class AllGearMenu extends Menu {

    private static final int PER_PAGE = 45;
    private static final int[] CATEGORY_SLOTS = {10, 11, 20, 15, 16, 30, 31, 12, 13, 14, 32, 21, 22, 23, 24};
    private static final String[] TITLES = {"Mining armour", "Combat armour", "Swords", "Pickaxes", "Drills",
            "Mining tools", "Enchant shards",
            "Speed sets", "Damage sets", "Tank sets", "Magic items", "Bows", "Hammers", "Axes", "Spears"};
    private static final Material[] ICONS = {Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE,
            Material.NETHERITE_SWORD, Material.NETHERITE_PICKAXE, Material.PISTON, Material.LANTERN, Material.AMETHYST_SHARD,
            Material.FEATHER, Material.BLAZE_POWDER, Material.SHIELD, Material.HEART_POTTERY_SHERD,
            Material.BOW, Material.MACE, Material.NETHERITE_AXE, Material.TRIDENT};

    /** -1 for the category list. */
    private final int category;
    private final int page;
    private final int pages;
    /** The armour set being shown piece by piece, or null. */
    private final Catalogue.ArmourSet set;

    AllGearMenu(SummonersPlugin plugin) {
        this(plugin, -1, 0, null);
    }

    private AllGearMenu(SummonersPlugin plugin, int category, int requestedPage, Catalogue.ArmourSet set) {
        super(plugin);
        this.category = category;
        this.set = set;
        int size = category < 0 || set != null ? 0 : entries().size();
        this.pages = pageCount(size, PER_PAGE);
        this.page = Math.clamp(requestedPage, 0, pages - 1);

        if (category < 0) {
            createInventory(45, "All gear");
            for (int i = 0; i < TITLES.length; i++) {
                inventory.setItem(CATEGORY_SLOTS[i], icon(ICONS[i], TITLES[i], "Click to open"));
            }
            return;
        }
        createInventory(54, set != null ? set.name() + " set" : TITLES[category] + " (" + (page + 1) + "/" + pages + ")");
        if (set != null) {
            for (int i = 0; i < set.pieces().size(); i++) {
                inventory.setItem(i, set.pieces().get(i));
            }
        } else {
            List<ItemStack> entries = entries();
            for (int slot = 0; slot < PER_PAGE && page * PER_PAGE + slot < entries.size(); slot++) {
                inventory.setItem(slot, entries.get(page * PER_PAGE + slot));
            }
        }
        if (page > 0) {
            inventory.setItem(45, icon(Material.ARROW, "Previous page"));
        }
        inventory.setItem(49, icon(Material.BARRIER, "Back"));
        if (page < pages - 1) {
            inventory.setItem(53, icon(Material.ARROW, "Next page"));
        }
    }

    private List<Catalogue.ArmourSet> sets() {
        return switch (category) {
            case 0 -> Catalogue.MINER_SETS;
            case 1 -> Catalogue.COMBAT_SETS.stream().filter(entry -> !entry.style().equals("damage") && !entry.style().equals("speed")).toList();
            case 7 -> Catalogue.SPEED_SETS;
            case 8 -> Catalogue.DAMAGE_SETS;
            case 9 -> style("tank");
            default -> null;
        };
    }

    private static List<Catalogue.ArmourSet> style(String style) {
        return Catalogue.COMBAT_SETS.stream().filter(entry -> entry.style().equals(style)).toList();
    }

    /** What fills the list: one icon per armour set, or the items themselves. */
    private List<ItemStack> entries() {
        if (sets() != null) {
            List<ItemStack> icons = new ArrayList<>();
            for (Catalogue.ArmourSet entry : sets()) {
                ItemStack chest = entry.pieces().get(1).clone();
                ItemMeta meta = chest.getItemMeta();
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>(meta.lore());
                lore.addAll(lines("Left-click: full set", "Right-click: single pieces"));
                meta.lore(lore);
                chest.setItemMeta(meta);
                icons.add(chest);
            }
            return icons;
        }
        return switch (category) {
            case 2 -> Melee.items(Melee.Kind.SWORD);
            case 11 -> Bows.items();
            case 12 -> Melee.items(Melee.Kind.HAMMER);
            case 13 -> Melee.items(Melee.Kind.AXE);
            case 14 -> Melee.items(Melee.Kind.SPEAR);
            case 3 -> Catalogue.MINER_PICKS;
            case 4 -> Catalogue.MINER_DRILLS;
            case 6 -> java.util.stream.IntStream.rangeClosed(1, Shards.TIERS).mapToObj(Shards::create).toList();
            case 10 -> Healing.items();
            default -> Catalogue.TOOLS;
        };
    }

    private static void give(Player player, ItemStack item) {
        player.getInventory().addItem(item.clone()).values()
                .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (category < 0) {
            for (int i = 0; i < CATEGORY_SLOTS.length; i++) {
                if (slot == CATEGORY_SLOTS[i]) {
                    openNextTick(player, new AllGearMenu(plugin, i, 0, null));
                }
            }
        } else if (slot == 49) {
            openNextTick(player, set != null
                    ? new AllGearMenu(plugin, category, 0, null) : new AllGearMenu(plugin));
        } else if (slot == 45 && page > 0) {
            openNextTick(player, new AllGearMenu(plugin, category, page - 1, null));
        } else if (slot == 53 && page < pages - 1) {
            openNextTick(player, new AllGearMenu(plugin, category, page + 1, null));
        } else if (set != null) {
            if (slot < set.pieces().size()) {
                give(player, set.pieces().get(slot));
            }
        } else {
            int index = page * PER_PAGE + slot;
            if (slot >= PER_PAGE || index >= entries().size()) {
                return;
            }
            if (sets() != null) {
                sets().get(index).pieces().forEach(piece -> give(player, piece));
            } else {
                give(player, entries().get(index));
            }
        }
    }

    @Override
    void rightClick(Player player, int slot, ItemStack cursor) {
        int index = page * PER_PAGE + slot;
        if (category >= 0 && set == null && sets() != null && slot < PER_PAGE && index < sets().size()) {
            openNextTick(player, new AllGearMenu(plugin, category, 0, sets().get(index)));
        } else {
            click(player, slot, cursor);
        }
    }
}
