package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Each player's pouch of stackable items, saved to pouch.yml. */
final class Pouch implements Listener {

    private static final class Entry {
        final ItemStack item;
        long count;

        Entry(ItemStack item, long count) {
            this.item = item.asOne();
            this.count = count;
        }
    }

    /** Marks an item a summoner dropped. */
    private static final NamespacedKey FROM_SUMMONER = NamespacedKey.fromString("summoners:spawned_at");
    private static Pouch active;

    private final YamlFile file;
    private final Map<UUID, List<Entry>> pouches = new HashMap<>();

    Pouch(YamlFile file) {
        this.file = file;
        active = this;
    }

    /** Puts a summoner's drop in the player's pouch, if they have that switched on and it stacks. */
    static boolean stash(Player player, ItemStack stack) {
        if (active == null || !fits(stack) || !Settings.on(player, Settings.Option.POUCH_PICKUP)) {
            return false;
        }
        active.add(player.getUniqueId(), stack);
        return true;
    }

    private List<Entry> of(UUID player) {
        return pouches.computeIfAbsent(player, id -> {
            List<Entry> list = new ArrayList<>();
            for (Map<?, ?> saved : file.yaml.getMapList(id.toString())) {
                list.add(new Entry(ItemStack.deserializeBytes(Base64.getDecoder().decode((String) saved.get("item"))),
                        ((Number) saved.get("count")).longValue()));
            }
            return list;
        });
    }

    private void changed(UUID player) {
        of(player).removeIf(entry -> entry.count <= 0);
        file.yaml.set(player.toString(), of(player).stream().map(entry -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("item", Base64.getEncoder().encodeToString(entry.item.serializeAsBytes()));
            m.put("count", entry.count);
            return m;
        }).toList());
        file.unsaved = true;
    }

    private Entry find(UUID player, ItemStack item) {
        return of(player).stream().filter(entry -> entry.item.isSimilar(item)).findFirst().orElse(null);
    }

    /** Only things that stack. Shards stay out, as /etable looks for them in the inventory. */
    static boolean fits(ItemStack item) {
        return item != null && !item.isEmpty() && item.getMaxStackSize() > 1 && Shards.tier(item) == 0;
    }

    void add(UUID player, ItemStack item) {
        Entry entry = find(player, item);
        if (entry == null) {
            of(player).add(new Entry(item, item.getAmount()));
        } else {
            entry.count += item.getAmount();
        }
        changed(player);
    }

    long count(UUID player, ItemStack item) {
        Entry entry = find(player, item);
        return entry == null ? 0 : entry.count;
    }

    /** Takes up to this many out, for crafting. */
    void remove(UUID player, ItemStack item, long amount) {
        Entry entry = find(player, item);
        if (entry != null) {
            entry.count -= amount;
            changed(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        ItemStack stack = event.getItem().getItemStack();
        // A summoner's drops always go to the pouch; other things only if their kind is already in it.
        if (event.getEntity() instanceof Player player && Settings.on(player, Settings.Option.POUCH_PICKUP)
                && fits(stack) && (event.getItem().getPersistentDataContainer().has(FROM_SUMMONER)
                        || find(player.getUniqueId(), stack) != null)) {
            event.setCancelled(true);
            add(player.getUniqueId(), stack);
            event.getItem().remove();
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.3f, 1.4f);
        }
    }

    static final class PouchMenu extends Menu {

        private static final int PER_PAGE = 45;
        private static final int PREVIOUS = 45;
        private static final int STORE = 49;
        private static final int NEXT = 53;

        private final Pouch pouch;
        private final UUID owner;
        private int page;
        private List<Entry> shown = List.of();

        PouchMenu(SummonersPlugin plugin, Pouch pouch, Player player) {
            super(plugin);
            this.pouch = pouch;
            this.owner = player.getUniqueId();
            createInventory(54, "Your pouch");
            render();
        }

        private void render() {
            inventory.clear();
            List<Entry> all = pouch.of(owner);
            page = Math.clamp(page, 0, pageCount(all.size(), PER_PAGE) - 1);
            shown = List.copyOf(all.subList(page * PER_PAGE, Math.min(all.size(), (page + 1) * PER_PAGE)));
            for (int i = 0; i < shown.size(); i++) {
                ItemStack preview = shown.get(i).item.clone();
                ItemMeta meta = preview.getItemMeta();
                List<Component> lore = new ArrayList<>();
                if (meta.hasLore()) {
                    lore.addAll(meta.lore());
                }
                lore.add(line("In pouch: " + Economy.number(shown.get(i).count), NamedTextColor.YELLOW));
                lore.add(line("Left-click: take a stack. Right-click: take all", NamedTextColor.GRAY));
                meta.lore(lore);
                preview.setItemMeta(meta);
                inventory.setItem(i, preview);
            }
            inventory.setItem(STORE, icon(Material.HOPPER, "Store all", "Stores everything that stacks,",
                    "except your hotbar and shards.", "Or click single items to store them."));
            if (page > 0) {
                inventory.setItem(PREVIOUS, icon(Material.ARROW, "Previous page"));
            }
            if ((page + 1) * PER_PAGE < all.size()) {
                inventory.setItem(NEXT, icon(Material.ARROW, "Next page"));
            }
        }

        @Override
        boolean adminOnly() {
            return false;
        }

        @Override
        boolean takesInventoryClicks() {
            return true;
        }

        @Override
        void click(Player player, int slot, ItemStack cursor) {
            if (slot == PREVIOUS) {
                page--;
            } else if (slot == NEXT) {
                page++;
            } else if (slot == STORE) {
                for (int i = 9; i < 36; i++) {
                    ItemStack stack = player.getInventory().getItem(i);
                    if (fits(stack)) {
                        pouch.add(owner, stack);
                        player.getInventory().setItem(i, null);
                    }
                }
            } else if (slot < shown.size()) {
                take(player, shown.get(slot), false);
            }
            render();
        }

        @Override
        void rightClick(Player player, int slot, ItemStack cursor) {
            if (slot < shown.size()) {
                take(player, shown.get(slot), true);
                render();
            } else {
                click(player, slot, cursor);
            }
        }

        private void take(Player player, Entry entry, boolean all) {
            while (entry.count > 0) {
                int amount = (int) Math.min(entry.count, entry.item.getMaxStackSize());
                ItemStack stack = entry.item.clone();
                stack.setAmount(amount);
                int left = player.getInventory().addItem(stack).values().stream().mapToInt(ItemStack::getAmount).sum();
                entry.count -= amount - left;
                if (!all || left > 0) {
                    break;
                }
            }
            pouch.changed(owner);
        }

        @Override
        void shiftClick(Player player, ItemStack stack) {
            if (!fits(stack)) {
                return;
            }
            int left = player.getInventory().removeItem(stack.clone()).values().stream()
                    .mapToInt(ItemStack::getAmount).sum();
            if (stack.getAmount() > left) {
                ItemStack stored = stack.clone();
                stored.setAmount(stack.getAmount() - left);
                pouch.add(owner, stored);
                render();
            }
        }
    }
}
