package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** What a spawner's mob wears and holds, its health, and the way to the drops menu. */
final class EquipmentMenu extends Menu {

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};
    private static final String[] NAMES = {"Helmet", "Chestplate", "Leggings", "Boots", "Main hand", "Off hand"};
    private static final int[] POSITIONS = {10, 11, 12, 13, 15, 16};
    private static final int BACK = 27;
    private static final int HEALTH = 30;
    private static final int DROPS = 32;

    private final SummonerType type;

    EquipmentMenu(SummonersPlugin plugin, SummonerType type) {
        super(plugin);
        this.type = type;
        createInventory(36, "Equipment: " + type.name);
        render();
    }

    private void render() {
        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack equipped = type.equipment.get(SLOTS[i]);
            // The label above each slot shows what it is for, even when filled.
            inventory.setItem(POSITIONS[i] - 9, icon(Material.LIGHT_GRAY_STAINED_GLASS_PANE, NAMES[i]));
            if (equipped == null) {
                inventory.setItem(POSITIONS[i], icon(Material.GRAY_DYE, NAMES[i] + ": empty",
                        "Pick up an item and click here,", "or shift-click it in your inventory."));
                continue;
            }
            ItemStack preview = equipped.clone();
            ItemMeta meta = preview.getItemMeta();
            List<net.kyori.adventure.text.Component> lore = new ArrayList<>(lines(NAMES[i], "Right-click to remove"));
            meta.lore(lore);
            preview.setItemMeta(meta);
            inventory.setItem(POSITIONS[i], preview);
        }
        inventory.setItem(BACK, icon(Material.ARROW, "Back"));
        inventory.setItem(HEALTH, icon(Material.GOLDEN_APPLE,
                "Health: " + (type.health == 0 ? "normal" : type.health + " (" + type.health / 2.0 + " hearts)"),
                "Click to change"));
        inventory.setItem(DROPS, icon(Material.CHEST, "Drops",
                type.loot.size() + " item(s)", "Choose what it drops and how often"));
    }

    private void equip(Player player, EquipmentSlot slot, ItemStack stack) {
        if (plugin.blocks().typeId(stack) != null) {
            player.sendMessage(line("Mobs cannot hold summoner or spawner blocks.", NamedTextColor.RED));
            return;
        }
        type.equipment.put(slot, stack.asOne());
        plugin.store().save();
        render();
    }

    @Override
    void click(Player player, int position, ItemStack cursor) {
        if (plugin.store().byId(type.id) == null) {
            openNextTick(player, new MainMenu(plugin, true, 0));
        } else if (position == BACK) {
            openNextTick(player, new EditorMenu(plugin, type));
        } else if (position == HEALTH) {
            plugin.input().ask(player, type, ChatInput.Field.HEALTH);
        } else if (position == DROPS) {
            openNextTick(player, new LootMenu(plugin, type));
        } else if (!cursor.isEmpty()) {
            for (int i = 0; i < SLOTS.length; i++) {
                if (position == POSITIONS[i]) {
                    equip(player, SLOTS[i], cursor);
                }
            }
        }
    }

    @Override
    void rightClick(Player player, int position, ItemStack cursor) {
        if (cursor.isEmpty() && plugin.store().byId(type.id) != null) {
            for (int i = 0; i < SLOTS.length; i++) {
                if (position == POSITIONS[i]) {
                    type.equipment.remove(SLOTS[i]);
                    plugin.store().save();
                    render();
                    return;
                }
            }
        }
        click(player, position, cursor);
    }

    /** Shift-clicking puts armour in its own slot; anything else goes to a free hand. */
    @Override
    void shiftClick(Player player, ItemStack stack) {
        if (plugin.store().byId(type.id) == null) {
            return;
        }
        EquipmentSlot slot = stack.getType().getEquipmentSlot();
        if (slot == EquipmentSlot.HAND && type.equipment.containsKey(EquipmentSlot.HAND)) {
            slot = EquipmentSlot.OFF_HAND;
        }
        if (List.of(SLOTS).contains(slot)) {
            equip(player, slot, stack);
        }
    }
}
