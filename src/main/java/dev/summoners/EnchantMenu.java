package dev.summoners;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Every enchantment, with the level chosen for each. */
final class EnchantMenu extends Menu {

    private static final int PER_PAGE = 45;

    private final GearDraft draft;
    private final List<Enchantment> enchants = new ArrayList<>();
    private final int page;
    private final int pages;

    EnchantMenu(SummonersPlugin plugin, GearDraft draft, int requestedPage) {
        super(plugin);
        this.draft = draft;
        RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).forEach(enchants::add);
        enchants.sort(Comparator.comparing((Enchantment e) -> e.getKey().getKey()));
        this.pages = pageCount(enchants.size(), PER_PAGE);
        this.page = Math.clamp(requestedPage, 0, pages - 1);
        createInventory(54, "Enchantments (" + (page + 1) + "/" + pages + ")");

        for (int slot = 0; slot < PER_PAGE && page * PER_PAGE + slot < enchants.size(); slot++) {
            Enchantment enchant = enchants.get(page * PER_PAGE + slot);
            Integer chosen = draft.enchants.get(enchant);
            ItemStack stack = new ItemStack(chosen == null ? Material.BOOK : Material.ENCHANTED_BOOK);
            ItemMeta meta = stack.getItemMeta();
            meta.customName(enchant.description().color(NamedTextColor.YELLOW)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(lines("Level: " + (chosen == null ? "none" : chosen),
                    "Click to set the level", "Right-click to remove"));
            stack.setItemMeta(meta);
            inventory.setItem(slot, stack);
        }
        if (page > 0) {
            inventory.setItem(45, icon(Material.ARROW, "Previous page"));
        }
        inventory.setItem(49, icon(Material.BARRIER, "Back"));
        if (page < pages - 1) {
            inventory.setItem(53, icon(Material.ARROW, "Next page"));
        }
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (slot == 45 && page > 0) {
            openNextTick(player, new EnchantMenu(plugin, draft, page - 1));
        } else if (slot == 53 && page < pages - 1) {
            openNextTick(player, new EnchantMenu(plugin, draft, page + 1));
        } else if (slot == 49) {
            openNextTick(player, new GearMenu(plugin, draft));
        } else if (slot < PER_PAGE && page * PER_PAGE + slot < enchants.size()) {
            Enchantment enchant = enchants.get(page * PER_PAGE + slot);
            plugin.input().prompt(player, "the level from 1 to 255, or 0 to remove it", text -> {
                int level = InputParser.parseEnchantLevel(text);
                if (level == 0) {
                    draft.enchants.remove(enchant);
                } else {
                    draft.enchants.put(enchant, level);
                }
            }, () -> new EnchantMenu(plugin, draft, page));
        }
    }

    @Override
    void rightClick(Player player, int slot, ItemStack cursor) {
        if (slot < PER_PAGE && page * PER_PAGE + slot < enchants.size()) {
            draft.enchants.remove(enchants.get(page * PER_PAGE + slot));
            openNextTick(player, new EnchantMenu(plugin, draft, page));
        } else {
            click(player, slot, cursor);
        }
    }
}
