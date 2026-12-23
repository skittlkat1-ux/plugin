package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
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
        boolean announced = false;
        for (long i = 0; i < Math.min(type.amount, type.maxMobs - existing); i++) {
            // No random extras, which would add riders and random equipment.
            Mob spawned = block.getWorld().spawn(target, mobClass, false, mob -> {
                PersistentDataContainer data = mob.getPersistentDataContainer();
                data.set(typeKey, PersistentDataType.STRING, type.id.toString());
                data.set(sourceKey, PersistentDataType.STRING, source);
                mob.setCanPickupItems(false);
                equip(mob, type);
                setHealth(mob, type.health);
                setAttributes(mob, type);
                if (type.isStyled()) {
                    mob.customName(type.mobName());
                    mob.setCustomNameVisible(true);
                }
            });
            if (spawned.isValid()) {
                alive.add(spawned);
                // One message per spawn, even when several mobs appear together.
                if (type.announce && !announced) {
                    announce(type);
                    announced = true;
                }
            }
        }
    }

    /** Mobs without an attribute, such as a cow with attack damage, are left as they are. */
    private static void setAttributes(Mob mob, SummonerType type) {
        AttributeInstance damage = mob.getAttribute(Attribute.ATTACK_DAMAGE);
        if (type.damage > 0 && damage != null) {
            damage.setBaseValue(type.damage);
        }
        AttributeInstance size = mob.getAttribute(Attribute.SCALE);
        if (type.size > 0 && size != null) {
            size.setBaseValue(type.size);
        }
        AttributeInstance speed = mob.getAttribute(Attribute.MOVEMENT_SPEED);
        if (type.speed > 0 && speed != null) {
            speed.setBaseValue(speed.getBaseValue() * type.speed);
        }
    }

    private static void announce(SummonerType type) {
        // The custom mob name if there is one, in ordinary chat styling.
        Component name = type.customName != null ? Component.text(type.customName)
                : Component.translatable(type.mob.translationKey());
        Component prefix = Component.text("BOSS SPAWNED ", NamedTextColor.GOLD).decorate(TextDecoration.BOLD);
        // Appending to an empty parent stops the gold and bold carrying on to the name.
        Bukkit.broadcast(Component.text().append(prefix).append(name).build());
    }

    private void equip(Mob mob, SummonerType type) {
        EntityEquipment equipment = mob.getEquipment();
        if (equipment == null) {
            return;
        }
        equipment.clear();
        type.equipment.forEach((slot, item) -> equipment.setItem(slot, item.clone()));
    }

    private static void setHealth(Mob mob, int health) {
        AttributeInstance max = mob.getAttribute(Attribute.MAX_HEALTH);
        if (health > 0 && max != null) {
            max.setBaseValue(health);
            mob.setHealth(max.getValue());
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
        if (type.orbXp >= 0 && event.getEntity().getKiller() != null) {
            event.setDroppedExp(type.orbXp);
        }
        if (type.combatXp >= 0) {
            // Read by Economy, which handles this event after us.
            event.getEntity().getPersistentDataContainer()
                    .set(Economy.COMBAT_XP_KEY, PersistentDataType.INTEGER, type.combatXp);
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
