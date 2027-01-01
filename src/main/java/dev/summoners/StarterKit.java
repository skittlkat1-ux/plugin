package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** New players pick a style of armour and two weapons. Also gives everyone without a rank the Member rank. */
final class StarterKit implements Listener {

    private static final NamespacedKey PENDING = new NamespacedKey("summoners", "kit_pending");
    private static final String[] CLASSES = {"Speed", "Damage", "Tank"};
    private static final String[] WEAPONS = {"Sword", "Axe", "Hammer", "Spear", "Bow"};

    private final SummonersPlugin plugin;
    private final RankStore ranks;

    StarterKit(SummonersPlugin plugin, RankStore ranks) {
        this.plugin = plugin;
        this.ranks = ranks;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        ranks.giveMember(player.getUniqueId());
        if (!player.hasPlayedBefore()) {
            player.getPersistentDataContainer().set(PENDING, PersistentDataType.BOOLEAN, true);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> open(player), 40L);
    }

    private static boolean pending(Player player) {
        return player.getPersistentDataContainer().has(PENDING);
    }

    private void open(Player player) {
        if (player.isOnline() && pending(player)) {
            player.sendMessage(Component.text("Welcome! Choose your starter kit. You can reopen it with /starterkit.",
                    NamedTextColor.GOLD));
            player.openInventory(new KitMenu(plugin).getInventory());
        }
    }

    void command(Player player, String[] args) {
        if (args.length == 2 && args[0].equalsIgnoreCase("reset") && player.hasPermission(SummonersPlugin.PERMISSION)) {
            Player other = Bukkit.getPlayerExact(args[1]);
            if (other != null) {
                other.getPersistentDataContainer().set(PENDING, PersistentDataType.BOOLEAN, true);
                open(other);
            }
        } else if (pending(player)) {
            open(player);
        } else {
            player.sendMessage(Component.text("You have already had your starter kit.", NamedTextColor.RED));
        }
    }

    private static final class KitMenu extends Menu {

        private static final int CONFIRM = 22;

        private int style = -1;
        private final Set<Integer> weapons = new LinkedHashSet<>();

        KitMenu(SummonersPlugin plugin) {
            super(plugin);
            createInventory(27, "Starter kit");
            render();
        }

        private void render() {
            Material[] styles = {Material.FEATHER, Material.BLAZE_POWDER, Material.SHIELD};
            Material[] icons = {Material.IRON_SWORD, Material.IRON_AXE, Material.MACE, Material.TRIDENT, Material.BOW};
            for (int i = 0; i < 3; i++) {
                inventory.setItem(3 + i, icon(styles[i], CLASSES[i] + (style == i ? " (chosen)" : ""),
                        "Armour: pick one of the three"));
            }
            for (int i = 0; i < 5; i++) {
                inventory.setItem(11 + i, icon(icons[i], WEAPONS[i] + (weapons.contains(i) ? " (chosen)" : ""),
                        "Pick two weapons"));
            }
            boolean ready = style >= 0 && weapons.size() == 2;
            inventory.setItem(CONFIRM, icon(ready ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE, "Start",
                    ready ? "Click to get your kit" : "Choose a style and two weapons first"));
        }

        @Override
        boolean adminOnly() {
            return false;
        }

        @Override
        void click(Player player, int slot, ItemStack cursor) {
            if (slot >= 3 && slot <= 5) {
                style = slot - 3;
            } else if (slot >= 11 && slot <= 15) {
                if (!weapons.remove(slot - 11)) {
                    if (weapons.size() >= 2) {
                        weapons.remove(weapons.iterator().next());
                    }
                    weapons.add(slot - 11);
                }
            } else if (slot == CONFIRM && style >= 0 && weapons.size() == 2 && pending(player)) {
                give(player);
                Bukkit.getScheduler().runTask(plugin, () -> player.closeInventory());
                return;
            }
            render();
        }

        private void give(Player player) {
            player.getPersistentDataContainer().remove(PENDING);
            // Straight on to the tutorial, once the kit menu has closed.
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    plugin.features().mole.start(player);
                }
            }, 30L);
            List<Catalogue.ArmourSet> sets = style == 0 ? Catalogue.SPEED_SETS
                    : style == 1 ? Catalogue.DAMAGE_SETS : Catalogue.TANK_SETS;
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            List<ItemStack> items = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                ItemStack piece = sets.get(0).pieces().get(i).clone();
                ItemStack worn = player.getInventory().getItem(slots[i]);
                if (worn == null || worn.isEmpty()) {
                    player.getInventory().setItem(slots[i], piece);
                } else {
                    items.add(piece);
                }
            }
            for (int weapon : weapons) {
                // The first of each kind is the most basic.
                items.add((weapon == 4 ? Bows.items() : Melee.items(Melee.Kind.values()[weapon])).get(0));
            }
            items.add(Catalogue.MINER_PICKS.get(0).clone());
            player.getInventory().addItem(items.toArray(ItemStack[]::new)).values()
                    .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
        }
    }
}
