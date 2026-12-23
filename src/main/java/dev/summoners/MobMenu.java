package dev.summoners;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** A paged list of the mobs a spawner can spawn. */
final class MobMenu extends Menu {

    private static final int PER_PAGE = 45;

    private final SummonerType type;
    private final List<EntityType> mobs;
    private final int page;
    private final int pages;

    MobMenu(SummonersPlugin plugin, SummonerType type, int requestedPage) {
        super(plugin);
        this.type = type;
        this.mobs = Arrays.stream(EntityType.values())
                .filter(m -> m != EntityType.UNKNOWN && m != EntityType.ENDER_DRAGON && m.isSpawnable()
                        && m.getEntityClass() != null && Mob.class.isAssignableFrom(m.getEntityClass()))
                .sorted(Comparator.comparing(EntityType::name))
                .toList();
        this.pages = pageCount(mobs.size(), PER_PAGE);
        this.page = Math.clamp(requestedPage, 0, pages - 1);
        createInventory(54, "Choose mob (" + (page + 1) + "/" + pages + ")");

        for (int slot = 0; slot < PER_PAGE && page * PER_PAGE + slot < mobs.size(); slot++) {
            EntityType mob = mobs.get(page * PER_PAGE + slot);
            inventory.setItem(slot, icon(iconFor(mob), mob.name(), "Click to select"));
        }
        if (page > 0) {
            inventory.setItem(45, icon(Material.ARROW, "Previous page"));
        }
        inventory.setItem(49, icon(Material.BARRIER, "Back"));
        if (page < pages - 1) {
            inventory.setItem(53, icon(Material.ARROW, "Next page"));
        }
    }

    /** The mob's spawn egg, or a name tag for mobs without one. */
    static Material iconFor(EntityType mob) {
        Material egg = Material.getMaterial(mob.name() + "_SPAWN_EGG");
        return egg != null ? egg : Material.NAME_TAG;
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (plugin.store().byId(type.id) == null) {
            openNextTick(player, new MainMenu(plugin, true, 0));
        } else if (slot == 45 && page > 0) {
            openNextTick(player, new MobMenu(plugin, type, page - 1));
        } else if (slot == 53 && page < pages - 1) {
            openNextTick(player, new MobMenu(plugin, type, page + 1));
        } else if (slot == 49) {
            openNextTick(player, new EditorMenu(plugin, type));
        } else if (slot < PER_PAGE && page * PER_PAGE + slot < mobs.size()) {
            type.mob = mobs.get(page * PER_PAGE + slot);
            plugin.store().save();
            openNextTick(player, new EditorMenu(plugin, type));
        }
    }
}
