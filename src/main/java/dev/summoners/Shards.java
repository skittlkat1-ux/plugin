package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

/** Enchant shards, tier 1 to 5: what /etable charges for an enchantment of that level. */
final class Shards implements Listener {

    static final int TIERS = 5;
    private static final NamespacedKey TIER_KEY = new NamespacedKey("summoners", "shard_tier");
    private static final TextColor[] COLOURS = {NamedTextColor.WHITE, NamedTextColor.GREEN,
            NamedTextColor.BLUE, NamedTextColor.DARK_PURPLE, NamedTextColor.GOLD};

    static ItemStack create(int tier) {
        ItemStack stack = new ItemStack(Material.AMETHYST_SHARD);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Component.text("Tier " + tier + " Enchant Shard", COLOURS[tier - 1])
                .decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, true));
        meta.lore(List.of(Component.text("Adds a level " + tier + " enchantment in /etable", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)));
        meta.setEnchantmentGlintOverride(true);
        // For a resource pack to give each tier its own texture.
        CustomModelDataComponent model = meta.getCustomModelDataComponent();
        model.setStrings(List.of("enchant_shard_" + tier));
        meta.setCustomModelDataComponent(model);
        meta.getPersistentDataContainer().set(TIER_KEY, PersistentDataType.INTEGER, tier);
        stack.setItemMeta(meta);
        return stack;
    }

    /** The tier of a shard, or 0 for anything else. */
    static int tier(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return 0;
        }
        return stack.getItemMeta().getPersistentDataContainer()
                .getOrDefault(TIER_KEY, PersistentDataType.INTEGER, 0);
    }

    static int count(Player player, int tier) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (tier(stack) == tier) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    /** Removes one shard of this tier. Returns false if the player has none. */
    static boolean take(Player player, int tier) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (tier(stack) == tier) {
                stack.setAmount(stack.getAmount() - 1);
                inventory.setItem(slot, stack);
                return true;
            }
        }
        return false;
    }

    // Shards are amethyst underneath, so keep them out of ordinary recipes.

    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack stack : event.getInventory().getMatrix()) {
            if (tier(stack) > 0) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent event) {
        if (event.getBlock().getState() instanceof org.bukkit.block.Crafter crafter) {
            for (ItemStack stack : crafter.getInventory().getContents()) {
                if (tier(stack) > 0) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
    }
}
