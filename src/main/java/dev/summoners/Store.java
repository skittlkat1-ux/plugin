package dev.summoners;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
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

    Store(File folder, Logger logger) {
        this.file = new File(folder, "data.yml");
        this.logger = logger;
    }

    SummonerType byName(String name) {
        return types.get(name.toLowerCase(Locale.ROOT));
    }

    SummonerType byId(UUID id) {
        for (SummonerType type : types.values()) {
            if (type.id.equals(id)) {
                return type;
            }
        }
        return null;
    }

    List<SummonerType> types() {
        return new ArrayList<>(types.values());
    }

    SummonerType create(String name) {
        SummonerType type = new SummonerType(UUID.randomUUID(), name);
        types.put(name.toLowerCase(Locale.ROOT), type);
        save();
        return type;
    }

    void delete(SummonerType type) {
        types.remove(type.name.toLowerCase(Locale.ROOT));
        placed.values().removeIf(p -> p.typeId.equals(type.id));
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
                SummonerType type = new SummonerType(UUID.fromString(id), s.getString("name"));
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
                type.placeBlock = s.getBoolean("place-block");
                types.put(type.name.toLowerCase(Locale.ROOT), type);
            }
        }

        for (Map<?, ?> m : yaml.getMapList("placed")) {
            BlockKey key = new BlockKey(UUID.fromString((String) m.get("world")),
                    (Integer) m.get("x"), (Integer) m.get("y"), (Integer) m.get("z"));
            placed.put(key, new PlacedSummoner(UUID.fromString((String) m.get("type")),
                    Material.valueOf((String) m.get("block"))));
        }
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
            s.set("place-block", type.placeBlock);
        }

        List<Map<String, Object>> list = new ArrayList<>();
        placed.forEach((key, p) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("world", key.world().toString());
            m.put("x", key.x());
            m.put("y", key.y());
            m.put("z", key.z());
            m.put("type", p.typeId.toString());
            m.put("block", p.material.name());
            list.add(m);
        });
        yaml.set("placed", list);

        try {
            // Write to a temporary file first so a crash cannot leave a half-written data.yml.
            Files.createDirectories(file.getParentFile().toPath());
            File temp = new File(file.getParentFile(), "data.yml.tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save data.yml", e);
        }
    }
}
