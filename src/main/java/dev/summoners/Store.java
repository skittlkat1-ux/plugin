package dev.summoners;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/** All summoner types and placed blocks, saved to data.yml. */
public final class Store {

    private final File file;
    private final Logger logger;
    private final Map<String, SummonerType> types = new LinkedHashMap<>();
    final Map<BlockKey, PlacedSummoner> placed = new HashMap<>();
    /** Blocks that summoners have placed and nobody has mined yet. */
    final Map<BlockKey, PlacedSummoner> generated = new HashMap<>();
    private boolean unsaved;

    /** Generated blocks change often, so they are written periodically rather than every time. */
    void markUnsaved() {
        unsaved = true;
    }

    void saveIfUnsaved() {
        if (unsaved) {
            save();
        }
    }

    Store(File folder, Logger logger) {
        this.file = new File(folder, "data.yml");
        this.logger = logger;
    }

    /** Summoners and spawners have separate names, so both can have a "zombie". */
    private static String key(boolean spawner, String name) {
        return (spawner ? "mob:" : "item:") + name.toLowerCase(Locale.ROOT);
    }

    SummonerType byName(boolean spawner, String name) {
        return types.get(key(spawner, name));
    }

    SummonerType byId(UUID id) {
        for (SummonerType type : types.values()) {
            if (type.id.equals(id)) {
                return type;
            }
        }
        return null;
    }

    List<SummonerType> types(boolean spawner) {
        return types.values().stream().filter(type -> type.spawner == spawner).toList();
    }

    SummonerType create(boolean spawner, String name) {
        SummonerType type = new SummonerType(UUID.randomUUID(), name, spawner);
        types.put(key(spawner, name), type);
        save();
        return type;
    }

    /** A new type with the same settings. Placed blocks are not copied. */
    SummonerType duplicate(SummonerType from, String name) {
        SummonerType to = new SummonerType(UUID.randomUUID(), name, from.spawner);
        to.mob = from.mob;
        from.equipment.forEach((slot, item) -> to.equipment.put(slot, item.clone()));
        from.loot.forEach(loot -> to.loot.add(new Loot(loot.item.clone(), loot.chance)));
        to.health = from.health;
        to.maxMobs = from.maxMobs;
        to.announce = from.announce;
        to.orbXp = from.orbXp;
        to.combatXp = from.combatXp;
        to.damage = from.damage;
        to.size = from.size;
        to.speed = from.speed;
        to.sight = from.sight;
        to.bossBar = from.bossBar;
        to.aggressive = from.aggressive;
        to.item = from.item == null ? null : from.item.clone();
        to.amount = from.amount;
        to.interval = from.interval;
        to.offsetX = from.offsetX;
        to.offsetY = from.offsetY;
        to.offsetZ = from.offsetZ;
        to.block = from.block;
        to.customName = from.customName;
        to.colour = from.colour;
        to.bold = from.bold;
        to.placeBlock = from.placeBlock;
        to.toughness = from.toughness;
        to.ore = from.ore;
        to.oreSizes = from.oreSizes.clone();
        to.minedDrop = from.minedDrop == null ? null : from.minedDrop.clone();
        to.price = from.price;
        types.put(key(to.spawner, name), to);
        save();
        return to;
    }

    /**
     * An earlier version made a summoner for each ore and size, such as coal_2. Their blocks move to the real
     * summoner for that ore, keeping the size, and they leave the list.
     */
    void mergeSizedSummoners() {
        String pattern = "(?i)(pebbles|flint|coal|ruby)_[123]";
        boolean changed = false;
        for (SummonerType extra : List.copyOf(types(false))) {
            if (!extra.name.matches(pattern) || !extra.growsOre()) {
                continue;
            }
            SummonerType real = types(false).stream()
                    .filter(type -> type.growsOre() && type.ore == extra.ore && !type.name.matches(pattern))
                    .findFirst().orElse(null);
            if (real == null) {
                continue;
            }
            int size = extra.name.charAt(extra.name.length() - 1) - '0';
            placed.replaceAll((key, record) -> {
                if (!record.typeId.equals(extra.id)) {
                    return record;
                }
                PlacedSummoner moved = new PlacedSummoner(real.id, record.material);
                moved.original = record.original;
                moved.size = size;
                return moved;
            });
            delete(extra);
            changed = true;
        }
        if (changed) {
            save();
        }
    }

    void delete(SummonerType type) {
        types.remove(key(type.spawner, type.name));
        placed.values().removeIf(p -> p.typeId.equals(type.id));
        generated.values().removeIf(p -> p.typeId.equals(type.id));
        save();
    }

    /** Throws if the file exists but cannot be read, so that it is never overwritten with partial data. */
    void load() throws IOException, InvalidConfigurationException {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);

        ConfigurationSection typeSection = yaml.getConfigurationSection("types");
        if (typeSection != null) {
            for (String id : typeSection.getKeys(false)) {
                ConfigurationSection s = typeSection.getConfigurationSection(id);
                SummonerType type = new SummonerType(UUID.fromString(id), s.getString("name"),
                        s.getBoolean("spawner"));
                String mob = s.getString("mob");
                if (mob != null) {
                    type.mob = EntityType.valueOf(mob);
                }
                for (Map<?, ?> m : s.getMapList("loot")) {
                    type.loot.add(new Loot(
                            ItemStack.deserializeBytes(Base64.getDecoder().decode((String) m.get("item"))),
                            ((Number) m.get("chance")).doubleValue()));
                }
                String item = s.getString("item");
                if (item != null) {
                    type.item = ItemStack.deserializeBytes(Base64.getDecoder().decode(item));
                }
                type.amount = s.getInt("amount", 1);
                type.interval = Math.max(1, s.getInt("interval", 5));
                type.offsetX = s.getInt("offset.x", 0);
                type.offsetY = s.getInt("offset.y", 1);
                type.offsetZ = s.getInt("offset.z", 0);
                type.block = Material.valueOf(s.getString("block", "SPAWNER"));
                type.customName = s.getString("custom-name");
                type.colour = s.getString("colour");
                type.bold = s.getBoolean("bold");
                type.price = s.getInt("price", 0);
                type.placeBlock = s.getBoolean("place-block");
                type.toughness = s.getDouble("toughness", 1);
                String ore = s.getString("ore");
                if (ore != null) {
                    type.ore = OreKind.valueOf(ore);
                }
                List<Integer> sizes = s.getIntegerList("ore-sizes");
                if (sizes.size() == 3) {
                    type.oreSizes = new int[] {sizes.get(0), sizes.get(1), sizes.get(2)};
                }
                String drop = s.getString("mined-drop");
                if (drop != null) {
                    type.minedDrop = ItemStack.deserializeBytes(Base64.getDecoder().decode(drop));
                }
                type.health = s.getInt("health", 0);
                type.maxMobs = s.getInt("max-mobs", 10);
                type.announce = s.getBoolean("announce");
                type.orbXp = s.getInt("orb-xp", -1);
                type.combatXp = s.getInt("combat-xp", -1);
                type.damage = s.getDouble("damage", 0);
                type.size = s.getDouble("size", 0);
                type.speed = s.getDouble("speed", 0);
                type.sight = s.getInt("sight", 0);
                type.bossBar = s.getBoolean("boss-bar");
                type.aggressive = s.getBoolean("aggressive");
                ConfigurationSection equipment = s.getConfigurationSection("equipment");
                if (equipment != null) {
                    for (String slot : equipment.getKeys(false)) {
                        type.equipment.put(EquipmentSlot.valueOf(slot),
                                ItemStack.deserializeBytes(Base64.getDecoder().decode(equipment.getString(slot))));
                    }
                } else if (!s.contains("health")) {
                    wearLoot(type);
                }
                // The single mined drop of older versions is now the first entry of the drop list.
                if (!type.spawner && type.minedDrop != null && type.loot.isEmpty()) {
                    type.loot.add(new Loot(type.minedDrop, 100));
                    type.minedDrop = null;
                }
                types.put(key(type.spawner, type.name), type);
            }
        }

        readBlocks(yaml.getMapList("placed"), placed);
        readBlocks(yaml.getMapList("generated"), generated);
    }

    /** Spawners saved before there was an equipment menu wore their drop items. Keep them looking the same. */
    private static void wearLoot(SummonerType type) {
        for (Loot loot : type.loot) {
            EquipmentSlot slot = loot.item.getType().getEquipmentSlot();
            if (slot == EquipmentSlot.HAND && type.equipment.containsKey(slot)) {
                slot = EquipmentSlot.OFF_HAND;
            }
            if (slot == EquipmentSlot.HAND || slot == EquipmentSlot.OFF_HAND || slot == EquipmentSlot.HEAD
                    || slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET) {
                type.equipment.putIfAbsent(slot, loot.item.asOne());
            }
        }
    }

    private static void readBlocks(List<Map<?, ?>> list, Map<BlockKey, PlacedSummoner> into) {
        for (Map<?, ?> m : list) {
            BlockKey key = new BlockKey(UUID.fromString((String) m.get("world")),
                    (Integer) m.get("x"), (Integer) m.get("y"), (Integer) m.get("z"));
            PlacedSummoner record = new PlacedSummoner(UUID.fromString((String) m.get("type")),
                    Material.valueOf((String) m.get("block")));
            String original = (String) m.get("original");
            if (original != null) {
                record.original = Material.valueOf(original);
            }
            record.size = m.get("size") instanceof Integer size ? size : 0;
            into.put(key, record);
        }
    }

    private static List<Map<String, Object>> writeBlocks(Map<BlockKey, PlacedSummoner> blocks) {
        List<Map<String, Object>> list = new ArrayList<>();
        blocks.forEach((key, p) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("world", key.world().toString());
            m.put("x", key.x());
            m.put("y", key.y());
            m.put("z", key.z());
            m.put("type", p.typeId.toString());
            m.put("block", p.material.name());
            if (p.original != null) {
                m.put("original", p.original.name());
            }
            if (p.size != 0) {
                m.put("size", p.size);
            }
            list.add(m);
        });
        return list;
    }

    void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (SummonerType type : types.values()) {
            ConfigurationSection s = yaml.createSection("types." + type.id);
            s.set("name", type.name);
            if (type.item != null) {
                s.set("item", Base64.getEncoder().encodeToString(type.item.serializeAsBytes()));
            }
            s.set("amount", type.amount);
            s.set("interval", type.interval);
            s.set("offset.x", type.offsetX);
            s.set("offset.y", type.offsetY);
            s.set("offset.z", type.offsetZ);
            s.set("block", type.block.name());
            s.set("custom-name", type.customName);
            s.set("colour", type.colour);
            s.set("bold", type.bold);
            s.set("price", type.price);
            s.set("spawner", type.spawner);
            s.set("health", type.health);
            s.set("max-mobs", type.maxMobs);
            s.set("announce", type.announce);
            s.set("orb-xp", type.orbXp);
            s.set("toughness", type.toughness);
            if (type.ore != null) {
                s.set("ore", type.ore.name());
            }
            s.set("ore-sizes", List.of(type.oreSizes[0], type.oreSizes[1], type.oreSizes[2]));
            s.set("combat-xp", type.combatXp);
            s.set("damage", type.damage);
            s.set("size", type.size);
            s.set("speed", type.speed);
            s.set("sight", type.sight);
            s.set("boss-bar", type.bossBar);
            s.set("aggressive", type.aggressive);
            type.equipment.forEach((slot, item) -> s.set("equipment." + slot.name(),
                    Base64.getEncoder().encodeToString(item.serializeAsBytes())));
            s.set("place-block", type.placeBlock);
            if (type.minedDrop != null) {
                s.set("mined-drop", Base64.getEncoder().encodeToString(type.minedDrop.serializeAsBytes()));
            }
            if (type.mob != null) {
                s.set("mob", type.mob.name());
            }
            s.set("loot", type.loot.stream().map(loot -> Map.<String, Object>of(
                    "item", Base64.getEncoder().encodeToString(loot.item.serializeAsBytes()),
                    "chance", loot.chance)).toList());
        }

        yaml.set("placed", writeBlocks(placed));
        yaml.set("generated", writeBlocks(generated));

        try {
            // Write to a temporary file first so a crash cannot leave a half-written data.yml.
            Files.createDirectories(file.getParentFile().toPath());
            File temp = new File(file.getParentFile(), "data.yml.tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            unsaved = false;
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save data.yml", e);
        }
    }
}
