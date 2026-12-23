package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Stops players using /gear items above their combat level. Creative mode is exempt. */
final class GearListener implements Listener, Runnable {

    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFF_HAND};

    private final Economy economy;

    GearListener(Economy economy) {
        this.economy = economy;
    }

    private boolean tooLow(Player player, ItemStack stack) {
        if (player.getGameMode() == GameMode.CREATIVE || stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return false;
        }
        int needed = stack.getItemMeta().getPersistentDataContainer()
                .getOrDefault(GearDraft.LEVEL_KEY, PersistentDataType.INTEGER, 0);
        return needed > Economy.level(economy.combatXp(player.getUniqueId()));
    }

    private static void warn(Player player) {
        player.sendActionBar(Component.text("Your combat level is too low for that item.", NamedTextColor.RED));
    }

    /** Armour and off-hand items go back to the inventory, however they were equipped. */
    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.isDead()) {
                continue;
            }
            for (EquipmentSlot slot : WORN) {
                ItemStack stack = player.getInventory().getItem(slot);
                if (tooLow(player, stack)) {
                    ItemStack removed = stack.clone();
                    player.getInventory().setItem(slot, null);
                    player.getInventory().addItem(removed).values()
                            .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
                    warn(player);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent event) {
        if (tooLow(event.getPlayer(), event.getItem())) {
            event.setUseItemInHand(Event.Result.DENY);
            warn(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onUseOnEntity(PlayerInteractEntityEvent event) {
        if (tooLow(event.getPlayer(), event.getPlayer().getInventory().getItem(event.getHand()))) {
            event.setCancelled(true);
            warn(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player
                && tooLow(player, player.getInventory().getItemInMainHand())) {
            event.setCancelled(true);
            warn(player);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (tooLow(event.getPlayer(), event.getPlayer().getInventory().getItemInMainHand())) {
            event.setCancelled(true);
            warn(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player player && tooLow(player, event.getBow())) {
            event.setCancelled(true);
            warn(player);
        }
    }
}
