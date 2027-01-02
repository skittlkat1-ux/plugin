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

    private static final String[] SIZES = {"small", "medium", "large"};

    private final NamespacedKey typeKey;

    private final NamespacedKey sizeKey;

    SummonerBlocks(SummonersPlugin plugin) {
        this.sizeKey = new NamespacedKey(plugin, "ore-size");
        this.typeKey = new NamespacedKey(plugin, "type");
    }

    ItemStack create(SummonerType type) {
        return create(type, 0);
    }

    /** size is the one ore size the block grows (1 to 3), or 0 for the summoner's own mix. */
    ItemStack create(SummonerType type, int size) {
        ItemStack stack = new ItemStack(type.block);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Component.text((type.spawner ? "Spawner: " : "Summoner: ") + type.name
                + (size == 0 ? "" : " (" + SIZES[size - 1] + ")"), NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Place to start " + (type.spawner ? "spawning." : "summoning."), NamedTextColor.GRAY)));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, type.id.toString());
        if (size != 0) {
            meta.getPersistentDataContainer().set(sizeKey, PersistentDataType.INTEGER, size);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    void give(Player player, SummonerType type) {
        give(player, type, 0);
    }

    void give(Player player, SummonerType type, int size) {
        player.getInventory().addItem(create(type, size)).values()
                .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
    }

    /** The ore size stored on a summoner block item, or 0. */
    int size(ItemStack stack) {
        return stack == null || !stack.hasItemMeta() ? 0
                : stack.getItemMeta().getPersistentDataContainer().getOrDefault(sizeKey, PersistentDataType.INTEGER, 0);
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
