package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.SlimeSplitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Spawns mobs for spawner blocks and controls what they hold and drop. */
public final class MobSpawning implements Listener {

    /** The most mobs one placed spawner can have alive at once. */
    static final int CAP = 10;

    private final Store store;
    private final NamespacedKey typeKey;
    /** Which placed spawner a mob came from. */
    private final NamespacedKey sourceKey;
    private final Set<Mob> alive = new HashSet<>();

    MobSpawning(SummonersPlugin plugin, Store store) {
        this.store = store;
        this.typeKey = new NamespacedKey(plugin, "mob_type");
        this.sourceKey = new NamespacedKey(plugin, "mob_source");
    }

    void spawn(Block block, Location target, SummonerType type) {
        String source = BlockKey.of(block).toString();
        alive.removeIf(mob -> !mob.isValid());
        long existing = alive.stream()
                .filter(mob -> source.equals(mob.getPersistentDataContainer().get(sourceKey, PersistentDataType.STRING)))
                .count();
        Class<? extends Mob> mobClass = type.mob.getEntityClass().asSubclass(Mob.class);
        for (long i = 0; i < Math.min(type.amount, CAP - existing); i++) {
            // No random extras, which would add riders and random equipment.
            Mob spawned = block.getWorld().spawn(target, mobClass, false, mob -> {
                PersistentDataContainer data = mob.getPersistentDataContainer();
                data.set(typeKey, PersistentDataType.STRING, type.id.toString());
                data.set(sourceKey, PersistentDataType.STRING, source);
                mob.setCanPickupItems(false);
                equip(mob, type);
                if (type.isStyled()) {
                    mob.customName(type.mobName());
                    mob.setCustomNameVisible(true);
                }
            });
            if (spawned.isValid()) {
                alive.add(spawned);
            }
        }
    }

    /** Armour goes in its slot; the first two other items go in the hands. */
    private void equip(Mob mob, SummonerType type) {
        EntityEquipment equipment = mob.getEquipment();
        if (equipment == null) {
            return;
        }
        equipment.clear();
        Set<EquipmentSlot> used = new HashSet<>();
        for (Loot loot : type.loot) {
            EquipmentSlot slot = loot.item.getType().getEquipmentSlot();
            if (slot == EquipmentSlot.HAND && used.contains(EquipmentSlot.HAND)) {
                slot = EquipmentSlot.OFF_HAND;
            }
            boolean wearable = slot == EquipmentSlot.HAND || slot == EquipmentSlot.OFF_HAND
                    || slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST
                    || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
            if (wearable && used.add(slot)) {
                equipment.setItem(slot, loot.item.clone());
            }
        }
    }

    private SummonerType typeOf(Entity entity) {
        String id = entity.getPersistentDataContainer().get(typeKey, PersistentDataType.STRING);
        return id == null ? null : store.byId(UUID.fromString(id));
    }

    private boolean isOurs(Entity entity) {
        return entity.getPersistentDataContainer().has(typeKey, PersistentDataType.STRING);
    }

    /** Replaces the normal drops. A deleted type leaves its mobs with no drops at all. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(EntityDeathEvent event) {
        if (!isOurs(event.getEntity())) {
            return;
        }
        event.getDrops().clear();
        SummonerType type = typeOf(event.getEntity());
        if (type == null) {
            return;
        }
        for (Loot loot : type.loot) {
            if (ThreadLocalRandom.current().nextDouble(100) < loot.chance) {
                ItemStack drop = loot.item.clone();
                event.getDrops().add(drop);
            }
        }
    }

    /** Split slimes would be untagged and drop normal loot. */
    @EventHandler(ignoreCancelled = true)
    public void onSplit(SlimeSplitEvent event) {
        if (isOurs(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** Keeps the tags when a mob turns into another, such as a zombie drowning. */
    @EventHandler(ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (!isOurs(event.getEntity())) {
            return;
        }
        PersistentDataContainer old = event.getEntity().getPersistentDataContainer();
        for (Entity result : event.getTransformedEntities()) {
            for (NamespacedKey key : List.of(typeKey, sourceKey)) {
                String value = old.get(key, PersistentDataType.STRING);
                if (value != null) {
                    result.getPersistentDataContainer().set(key, PersistentDataType.STRING, value);
                }
            }
            if (result instanceof Mob mob) {
                alive.add(mob);
            }
        }
    }

    private void track(Iterable<? extends Entity> entities) {
        for (Entity entity : entities) {
            if (entity instanceof Mob mob && isOurs(mob)) {
                alive.add(mob);
            }
        }
    }

    void trackLoaded() {
        for (World world : Bukkit.getWorlds()) {
            track(world.getEntitiesByClass(Mob.class));
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        track(event.getEntities());
    }
}
