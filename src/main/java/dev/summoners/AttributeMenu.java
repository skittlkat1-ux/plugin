package dev.summoners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Damage, size, speed and view distance of a spawner's mob. Zero means the mob's normal value. */
final class AttributeMenu extends Menu {

    private static final int DAMAGE = 10;
    private static final int SIZE = 12;
    private static final int SPEED = 14;
    private static final int SIGHT = 16;
    private static final int BACK = 22;

    private final SummonerType type;

    AttributeMenu(SummonersPlugin plugin, SummonerType type) {
        super(plugin);
        this.type = type;
        createInventory(27, "Attributes: " + type.name);
        inventory.setItem(DAMAGE, icon(Material.IRON_SWORD,
                "Attack damage: " + (type.damage == 0 ? "normal" : type.damage),
                "Melee damage, 2 is one heart", "Click to change"));
        inventory.setItem(SIZE, icon(Material.SLIME_BALL,
                "Size: " + (type.size == 0 ? "normal" : type.size + "x"), "Click to change"));
        inventory.setItem(SPEED, icon(Material.SUGAR,
                "Speed: " + (type.speed == 0 ? "normal" : type.speed + "x"), "Click to change"));
        inventory.setItem(SIGHT, icon(Material.ENDER_EYE,
                "View distance: " + (type.sight == 0 ? "normal" : type.sight + " blocks"),
                "How close you get before", "the mob notices you", "Click to change"));
        inventory.setItem(BACK, icon(Material.ARROW, "Back"));
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (plugin.store().byId(type.id) == null) {
            openNextTick(player, new MainMenu(plugin, true, 0));
            return;
        }
        switch (slot) {
            case DAMAGE -> plugin.input().ask(player, type, ChatInput.Field.DAMAGE);
            case SIZE -> plugin.input().ask(player, type, ChatInput.Field.SIZE);
            case SPEED -> plugin.input().ask(player, type, ChatInput.Field.SPEED);
            case SIGHT -> plugin.input().ask(player, type, ChatInput.Field.SIGHT);
            case BACK -> openNextTick(player, new EditorMenu(plugin, type));
            default -> {
            }
        }
    }
}
