package dev.summoners;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Runs the summoners every tick and removes their items after 10 seconds. */
public final class SummonerEngine implements Listener, Runnable {

    private static final long ITEM_LIFETIME_TICKS = 200;

    private final SummonersPlugin plugin;
    private final Store store;
    /** Marks a dropped item as ours. The value is the world game time when it spawned. */
    private final NamespacedKey spawnedAt;
    /** Dropped items and XP orbs waiting to expire. */
    private final Set<Entity> items = new HashSet<>();
    private final MobSpawning mobs;

    SummonerEngine(SummonersPlugin plugin, Store store, MobSpawning mobs) {
        this.mobs = mobs;
        this.plugin = plugin;
        this.store = store;
        this.spawnedAt = new NamespacedKey(plugin, "spawned_at");
    }

    @Override
    public void run() {
        removeExpiredItems();

        boolean changed = false;
        for (Map.Entry<BlockKey, PlacedSummoner> entry : new ArrayList<>(store.placed.entrySet())) {
            BlockKey key = entry.getKey();
            PlacedSummoner placed = entry.getValue();
            World world = Bukkit.getWorld(key.world());
            if (world == null || !world.isChunkLoaded(key.x() >> 4, key.z() >> 4)) {
                continue;
            }
            SummonerType type = store.byId(placed.typeId);
            Block block = world.getBlockAt(key.x(), key.y(), key.z());
            if (type == null || block.getType() != placed.material) {
                // Removed by something that fires no event we handle, such as /setblock.
                store.placed.remove(key);
                changed = true;
                continue;
            }
            if (placed.material != type.block) {
                block.setType(type.block, false);
                placed.material = type.block;
                changed = true;
            }
            // An ore summoner waits until its ore has been mined before counting down to the next.
            if (type.growsOre() && plugin.ores().has(key)) {
                placed.elapsed = 0;
            } else if (++placed.elapsed >= type.interval * 20) {
                placed.elapsed = 0;
                if (!type.growsOre()) {
                    spawn(block, type);
                } else if (!plugin.ores().grow(block, type, placed.size)) {
                    // Something is in the way: try again in a few seconds, not after the whole wait.
                    placed.elapsed = Math.max(0, type.interval * 20 - 100);
                }
            }
        }
        if (changed) {
            store.save();
        }
    }

    private void spawn(Block block, SummonerType type) {
        // A drop list stands in for the single item, except that block mode still needs a block to place.
        if (type.spawner ? type.mob == null : type.item == null && (type.placeBlock || type.loot.isEmpty())) {
            return;
        }
        World world = block.getWorld();
        Location target = block.getLocation().add(type.offsetX + 0.5, type.offsetY + 0.25, type.offsetZ + 0.5);
        if (target.getY() < world.getMinHeight() || target.getY() >= world.getMaxHeight()
                || !world.isChunkLoaded(target.getBlockX() >> 4, target.getBlockZ() >> 4)) {
            return;
        }
        if (type.spawner) {
            mobs.spawn(block, target, type);
            return;
        }
        if (type.placeBlock) {
            place(block, type);
            return;
        }
        if (type.orbXp > 0) {
            items.add(world.spawn(target, ExperienceOrb.class, orb -> {
                orb.setExperience(type.orbXp);
                orb.getPersistentDataContainer().set(spawnedAt, PersistentDataType.LONG, world.getGameTime());
            }));
        }
        List<ItemStack> stacks;
        if (type.loot.isEmpty()) {
            stacks = new ArrayList<>();
            ItemStack template = type.createStack();
            for (int left = type.amount; left > 0; ) {
                ItemStack stack = template.clone();
                stack.setAmount(Math.min(left, stack.getMaxStackSize()));
                left -= stack.getAmount();
                stacks.add(stack);
            }
        } else {
            stacks = type.rollDrops(type.amount);
        }
        for (ItemStack stack : stacks) {
            Component name = !type.isStyled() ? null : type.loot.isEmpty() ? type.displayName()
                    : type.loot.size() == 1 ? stack.getItemMeta().customName() : null;
            Item dropped = world.dropItem(target, stack, item -> {
                item.setVelocity(new Vector(0, 0, 0));
                item.getPersistentDataContainer().set(spawnedAt, PersistentDataType.LONG, world.getGameTime());
                if (name != null) {
                    item.customName(name);
                    item.setCustomNameVisible(true);
                }
            });
            items.add(dropped);
        }
    }

    /** Places one block, only into air, so nothing that is already there gets overwritten. */
    private void place(Block source, SummonerType type) {
        Material material = type.item.getType();
        World world = source.getWorld();
        int x = source.getX() + type.offsetX;
        int y = source.getY() + type.offsetY;
        int z = source.getZ() + type.offsetZ;
        if (!SummonerType.canBePlaced(material) || y < world.getMinHeight() || y >= world.getMaxHeight()
                || !world.isChunkLoaded(x >> 4, z >> 4)) {
            return;
        }
        Block target = world.getBlockAt(x, y, z);
        BlockData data = material.createBlockData();
        // canPlace stops torches, flowers and the like popping off as items where they have no support.
        if (target.getType().isAir() && target.canPlace(data)) {
            target.setBlockData(data);
            store.generated.put(BlockKey.of(target), new PlacedSummoner(type.id, material));
            store.markUnsaved();
        }
    }

    private void removeExpiredItems() {
        items.removeIf(item -> {
            if (!item.isValid()) {
                // Picked up, destroyed or unloaded. Unloaded items come back through EntitiesLoadEvent.
                return true;
            }
            Long born = item.getPersistentDataContainer().get(spawnedAt, PersistentDataType.LONG);
            if (born != null && item.getWorld().getGameTime() - born >= ITEM_LIFETIME_TICKS) {
                item.remove();
                return true;
            }
            return false;
        });
    }

    private boolean isSummonerItem(Item item) {
        return item.getPersistentDataContainer().has(spawnedAt, PersistentDataType.LONG);
    }

    private void track(Iterable<? extends Entity> entities) {
        for (Entity entity : entities) {
            if ((entity instanceof Item || entity instanceof ExperienceOrb)
                    && entity.getPersistentDataContainer().has(spawnedAt, PersistentDataType.LONG)) {
                items.add(entity);
            }
        }
    }

    /** Picks up items that are already loaded, for example after a reload. */
    void trackLoaded() {
        for (World world : Bukkit.getWorlds()) {
            track(world.getEntitiesByClass(Item.class));
            track(world.getEntitiesByClass(ExperienceOrb.class));
        }
    }

    void shutdown() {
        List.copyOf(items).forEach(Entity::remove);
        items.clear();
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        track(event.getEntities());
    }

    /** Merging would mix our timer with ordinary drops, so summoner items never merge. */
    @EventHandler(ignoreCancelled = true)
    public void onMerge(ItemMergeEvent event) {
        if (isSummonerItem(event.getEntity()) || isSummonerItem(event.getTarget())) {
            event.setCancelled(true);
        }
    }
}
