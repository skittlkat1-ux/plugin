package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** The items a spawner's mob, or a summoner, can drop. Adding copies the item, so nothing leaves the player's inventory. */
final class LootMenu extends Menu {

    private static final int MAX = 18;
    private static final int BACK = 22;

    private final SummonerType type;

    LootMenu(SummonersPlugin plugin, SummonerType type) {
        super(plugin);
        this.type = type;
        createInventory(27, "Drops: " + type.name);
        render();
    }

    private void render() {
        inventory.clear();
        for (int slot = 0; slot < type.loot.size() && slot < MAX; slot++) {
            Loot loot = type.loot.get(slot);
            ItemStack preview = loot.item.clone();
            ItemMeta meta = preview.getItemMeta();
            List<Component> lore = new ArrayList<>();
            if (meta.hasLore()) {
                lore.addAll(meta.lore());
            }
            lore.add(line("Drop chance: " + loot.chance + "%", NamedTextColor.YELLOW));
            lore.add(line("Left-click: set chance", NamedTextColor.GRAY));
            lore.add(line("Right-click: remove", NamedTextColor.GRAY));
            meta.lore(lore);
            preview.setItemMeta(meta);
            inventory.setItem(slot, preview);
        }
        inventory.setItem(BACK, icon(Material.ARROW, "Back", "Click items in your inventory", "to add them."));
    }

    private void addItem(Player player, ItemStack stack) {
        if (plugin.store().byId(type.id) == null) {
            return;
        }
        if (plugin.blocks().typeId(stack) != null) {
            player.sendMessage(line("Summoner and spawner blocks cannot be drops.", NamedTextColor.RED));
        } else if (type.loot.size() >= MAX) {
            player.sendMessage(line("You can add at most " + MAX + " items.", NamedTextColor.RED));
        } else {
            type.loot.add(new Loot(stack.clone(), 100));
            plugin.store().save();
            render();
        }
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (plugin.store().byId(type.id) == null) {
            openNextTick(player, new MainMenu(plugin, type.spawner, 0));
        } else if (!cursor.isEmpty()) {
            addItem(player, cursor);
        } else if (slot == BACK) {
            openNextTick(player, type.spawner ? new EquipmentMenu(plugin, type) : new EditorMenu(plugin, type));
        } else if (slot < type.loot.size()) {
            plugin.input().askChance(player, type, type.loot.get(slot));
        }
    }

    @Override
    void rightClick(Player player, int slot, ItemStack cursor) {
        if (cursor.isEmpty() && slot < type.loot.size() && plugin.store().byId(type.id) != null) {
            type.loot.remove(slot);
            plugin.store().save();
            render();
        } else {
            click(player, slot, cursor);
        }
    }

    @Override
    void shiftClick(Player player, ItemStack stack) {
        addItem(player, stack);
    }

    /** A plain click on an inventory item adds it too. */
    @Override
    boolean takesInventoryClicks() {
        return true;
    }
}
