package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** /reforge: pay coins to give the held weapon a random title. */
final class ReforgeMenu extends Menu {

    private static final int WEAPON = 11;
    private static final int BUTTON = 13;
    private static final int TITLES = 15;

    private final Economy economy;
    /** The inventory slot of the weapon being reforged. */
    private int chosen;

    ReforgeMenu(SummonersPlugin plugin, Economy economy, Player player) {
        super(plugin);
        this.economy = economy;
        this.chosen = player.getInventory().getHeldItemSlot();
        createInventory(27, "Reforge");
        render(player);
    }

    private void render(Player player) {
        inventory.clear();
        ItemStack held = player.getInventory().getItem(chosen);
        long cost = Reforge.cost(held);
        if (cost < 0) {
            inventory.setItem(BUTTON, icon(Material.BARRIER, "Nothing to reforge",
                    "Click a sword, axe, hammer,", "spear or bow in your inventory."));
            return;
        }
        inventory.setItem(WEAPON, held.clone());
        inventory.setItem(BUTTON, icon(Material.ANVIL, "Reforge for " + Economy.number(cost) + " coins",
                "You have " + Economy.number(economy.balance(player.getUniqueId())) + " coins.",
                "Gives a random new title.", "It replaces the current one."));
        List<Reforge.Title> titles = Reforge.titles(Reforge.kind(held));
        int total = titles.stream().mapToInt(title -> title.weight).sum();
        List<String> lines = new ArrayList<>();
        for (Reforge.Title title : titles) {
            lines.add(title.label + " (" + Math.round(100.0 * title.weight / total) + "%): "
                    + String.join(", ", title.describe()));
        }
        inventory.setItem(TITLES, icon(Material.BOOK, "Possible titles", lines.toArray(String[]::new)));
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
    void shiftClick(Player player, ItemStack stack) {
        int found = player.getInventory().first(stack);
        if (found >= 0 && Reforge.cost(stack) >= 0) {
            chosen = found;
            render(player);
        }
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (slot != BUTTON) {
            return;
        }
        ItemStack held = player.getInventory().getItem(chosen);
        long cost = Reforge.cost(held);
        if (cost < 0) {
            render(player);
            return;
        }
        long balance = economy.balance(player.getUniqueId());
        if (balance < cost) {
            player.sendMessage(line("You need " + Economy.number(cost - balance) + " more coins.",
                    NamedTextColor.RED));
            return;
        }
        Reforge.Title title = Reforge.roll(held);
        ItemStack result = Reforge.with(held, title);
        economy.set(player.getUniqueId(), balance - cost);
        player.getInventory().setItem(chosen, result);
        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.7f, 1.3f);
        player.sendMessage(Component.text("Your weapon is now ", NamedTextColor.GRAY)
                .append(Component.text(title.label, title.colour()))
                .append(Component.text(".", NamedTextColor.GRAY)));
        render(player);
    }
}
