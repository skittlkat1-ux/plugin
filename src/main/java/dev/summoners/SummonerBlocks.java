package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Bisected;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.UUID;

/** Creates and recognises the summoner block item. */
public final class SummonerBlocks {

    private final NamespacedKey typeKey;

    SummonerBlocks(SummonersPlugin plugin) {
        this.typeKey = new NamespacedKey(plugin, "type");
    }

    ItemStack create(SummonerType type) {
        ItemStack stack = new ItemStack(type.block);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Component.text((type.spawner ? "Spawner: " : "Summoner: ") + type.name, NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Place to start " + (type.spawner ? "spawning." : "summoning."), NamedTextColor.GRAY)));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, type.id.toString());
        stack.setItemMeta(meta);
        return stack;
    }

    void give(Player player, SummonerType type) {
        player.getInventory().addItem(create(type)).values()
                .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
    }

    /** The type id stored on a summoner block item, or null for any other item. */
    UUID typeId(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) {
            return null;
        }
        String id = stack.getItemMeta().getPersistentDataContainer().get(typeKey, PersistentDataType.STRING);
        return id == null ? null : UUID.fromString(id);
    }

    /**
     * Only sturdy blocks are allowed: nothing that falls, explodes, takes two spaces,
     * or (apart from the spawner) holds data such as a chest inventory.
     */
    static boolean isAllowedBlock(Material material) {
        if (material == Material.SPAWNER) {
            return true;
        }
        if (material.isLegacy() || !material.isBlock() || !material.isItem() || !material.isSolid()
                || material.hasGravity() || material == Material.TNT) {
            return false;
        }
        BlockData data = material.createBlockData();
        if (material.name().endsWith("_BED")) {
            return false;
        }
        return !(data instanceof Bisected && !data.getMaterial().name().endsWith("STAIRS")
                && !data.getMaterial().name().endsWith("TRAPDOOR"))
                && !(data.createBlockState() instanceof TileState);
    }
}
