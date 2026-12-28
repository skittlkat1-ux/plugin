package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** /trade: two players put items and coins side by side, and both confirm. */
final class Trading implements Listener {

    private record Request(UUID to, int expires) {
    }

    private final SummonersPlugin plugin;
    private final Economy economy;
    private final Map<UUID, Request> requests = new HashMap<>();
    private final Map<UUID, TradeMenu> open = new HashMap<>();

    Trading(SummonersPlugin plugin, Economy economy) {
        this.plugin = plugin;
        this.economy = economy;
    }

    private static void tell(Player player, String text) {
        player.sendMessage(Component.text(text, NamedTextColor.GREEN));
    }

    void command(Player player, String[] args) {
        Player other = args.length == 1 ? Bukkit.getPlayerExact(args[0]) : null;
        if (other == null || other == player) {
            tell(player, "Use /trade <player> with someone nearby.");
            return;
        }
        if (other.getWorld() != player.getWorld() || other.getLocation().distance(player.getLocation()) > 15
                || open.containsKey(other.getUniqueId()) || open.containsKey(player.getUniqueId())) {
            tell(player, "Stand near " + other.getName() + ", with neither of you already trading.");
            return;
        }
        Request theirs = requests.get(other.getUniqueId());
        if (theirs != null && theirs.to().equals(player.getUniqueId()) && theirs.expires() > Bukkit.getCurrentTick()) {
            requests.remove(other.getUniqueId());
            TradeMenu menu = new TradeMenu(plugin, other, player);
            open.put(other.getUniqueId(), menu);
            open.put(player.getUniqueId(), menu);
            other.openInventory(menu.getInventory());
            player.openInventory(menu.getInventory());
        } else if (!Settings.on(other, Settings.Option.TRADE_REQUESTS)) {
            tell(player, other.getName() + " has trade requests turned off.");
        } else {
            requests.put(player.getUniqueId(), new Request(other.getUniqueId(), Bukkit.getCurrentTick() + 1200));
            tell(player, "Asked " + other.getName() + " to trade.");
            tell(other, player.getName() + " wants to trade. Type /trade " + player.getName() + " within a minute.");
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder(false) instanceof TradeMenu menu) {
            // Arenas keep inventories on death, and anything dropped there would be lost.
            menu.cancel(event.getReason() == InventoryCloseEvent.Reason.DEATH
                    && !event.getPlayer().getWorld().getName().equals("summoners_arenas")
                    ? (Player) event.getPlayer() : null);
        }
    }

    /** Gives everything back, before the server stops. */
    void shutdown() {
        open.values().stream().distinct().toList().forEach(menu -> menu.cancel(null));
    }

    private final class TradeMenu extends Menu {

        private static final int CANCEL = 49;
        private final int[] hundreds = {45, 53};
        private final int[] thousands = {46, 52};
        private final int[] confirms = {47, 51};

        private final Player[] players;
        private final long[] coins = new long[2];
        private final boolean[] ready = new boolean[2];
        /** No confirming until this tick, so that a last moment swap can be seen. */
        private int lockedUntil;
        private boolean over;

        TradeMenu(SummonersPlugin plugin, Player first, Player second) {
            super(plugin);
            players = new Player[] {first, second};
            createInventory(54, first.getName() + "  |  " + second.getName());
            for (int row = 0; row < 5; row++) {
                inventory.setItem(row * 9 + 4, icon(Material.BLACK_STAINED_GLASS_PANE, " "));
            }
            inventory.setItem(CANCEL, icon(Material.BARRIER, "Cancel"));
            buttons();
        }

        private void buttons() {
            for (int side = 0; side < 2; side++) {
                String has = players[side].getName() + " offers " + Economy.number(coins[side]) + " coins";
                inventory.setItem(hundreds[side], icon(Material.GOLD_NUGGET, "100 coins", has,
                        "Left-click: add. Right-click: take off"));
                inventory.setItem(thousands[side], icon(Material.GOLD_INGOT, "1,000 coins", has,
                        "Left-click: add. Right-click: take off"));
                inventory.setItem(confirms[side], icon(ready[side] ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                        ready[side] ? "Confirmed" : "Confirm", has));
            }
        }

        private int side(Player player) {
            return player.equals(players[0]) ? 0 : 1;
        }

        /** Which half of the offer area a slot is in, or -1. */
        private int half(int slot) {
            return slot >= 45 || slot % 9 == 4 ? -1 : slot % 9 < 4 ? 0 : 1;
        }

        private void touched() {
            ready[0] = false;
            ready[1] = false;
            lockedUntil = Bukkit.getCurrentTick() + 40;
            buttons();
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
            press(player, slot, 1);
        }

        @Override
        void rightClick(Player player, int slot, ItemStack cursor) {
            press(player, slot, -1);
        }

        private void press(Player player, int slot, int direction) {
            if (over) {
                return;
            }
            int side = side(player);
            if (slot == CANCEL) {
                Bukkit.getScheduler().runTask(plugin, () -> cancel(null));
            } else if (slot == hundreds[side] || slot == thousands[side]) {
                long step = slot == hundreds[side] ? 100 : 1000;
                coins[side] = Math.clamp(coins[side] + direction * step, 0,
                        economy.balance(player.getUniqueId()));
                touched();
            } else if (slot == confirms[side]) {
                if (Bukkit.getCurrentTick() >= lockedUntil) {
                    ready[side] = !ready[side];
                    buttons();
                    if (ready[0] && ready[1]) {
                        finishTrade();
                    }
                }
            } else if (half(slot) == side) {
                ItemStack stack = inventory.getItem(slot);
                if (stack != null) {
                    inventory.setItem(slot, null);
                    give(player, stack);
                    touched();
                }
            }
        }

        @Override
        void shiftClick(Player player, ItemStack stack) {
            if (over) {
                return;
            }
            int side = side(player);
            for (int slot = 0; slot < 45; slot++) {
                if (half(slot) == side && inventory.getItem(slot) == null) {
                    int left = player.getInventory().removeItem(stack.clone()).values().stream()
                            .mapToInt(ItemStack::getAmount).sum();
                    if (stack.getAmount() > left) {
                        ItemStack offered = stack.clone();
                        offered.setAmount(stack.getAmount() - left);
                        inventory.setItem(slot, offered);
                        touched();
                    }
                    return;
                }
            }
        }

        private void give(Player player, ItemStack stack) {
            player.getInventory().addItem(stack).values()
                    .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
        }

        private void finishTrade() {
            for (int side = 0; side < 2; side++) {
                if (economy.balance(players[side].getUniqueId()) < coins[side]) {
                    touched();
                    return;
                }
            }
            over = true;
            for (int slot = 0; slot < 45; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (half(slot) >= 0 && stack != null) {
                    inventory.setItem(slot, null);
                    give(players[1 - half(slot)], stack);
                }
            }
            for (int side = 0; side < 2; side++) {
                economy.add(players[side].getUniqueId(), coins[1 - side] - coins[side]);
                tell(players[side], "Trade complete.");
            }
            Bukkit.getScheduler().runTask(plugin, this::closeBoth);
        }

        /** dead is a player whose items must be dropped, or null. */
        private void cancel(Player dead) {
            if (over) {
                return;
            }
            over = true;
            for (int slot = 0; slot < 45; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (half(slot) >= 0 && stack != null) {
                    inventory.setItem(slot, null);
                    Player owner = players[half(slot)];
                    if (owner.equals(dead)) {
                        owner.getWorld().dropItemNaturally(owner.getLocation(), stack);
                    } else {
                        give(owner, stack);
                    }
                }
            }
            for (Player player : players) {
                tell(player, "Trade cancelled.");
            }
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, this::closeBoth);
            }
        }

        private void closeBoth() {
            for (Player player : players) {
                open.remove(player.getUniqueId(), this);
                if (player.getOpenInventory().getTopInventory().getHolder(false) == this) {
                    player.closeInventory();
                }
            }
        }
    }
}
