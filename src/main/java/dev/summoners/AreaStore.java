package dev.summoners;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** Areas, saved to areas.yml. */
final class AreaStore {

    static final int MAX_AREAS = 45;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]+( [A-Za-z0-9_-]+)*");

    private final File file;
    private final Logger logger;
    private final List<Area> areas = new ArrayList<>();

    AreaStore(File folder, Logger logger) {
        this.file = new File(folder, "areas.yml");
        this.logger = logger;
    }

    void load() throws IOException, InvalidConfigurationException {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        for (Map<?, ?> m : yaml.getMapList("areas")) {
            Area area = new Area((String) m.get("name"));
            area.level = ((Number) m.get("level")).intValue();
            area.colour = (String) m.get("colour");
            area.fullHeight = (Boolean) m.get("full-height");
            area.world = UUID.fromString((String) m.get("world"));
            area.minX = ((Number) m.get("min-x")).intValue();
            area.minY = ((Number) m.get("min-y")).intValue();
            area.minZ = ((Number) m.get("min-z")).intValue();
            area.maxX = ((Number) m.get("max-x")).intValue();
            area.maxY = ((Number) m.get("max-y")).intValue();
            area.maxZ = ((Number) m.get("max-z")).intValue();
            areas.add(area);
        }
    }

    List<Area> areas() {
        return Collections.unmodifiableList(areas);
    }

    Area byName(String name) {
        return areas.stream().filter(a -> a.name.equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    /** Throws if the name cannot be used for this area, which is null for a new one. */
    void checkName(String name, Area area) {
        Area other = byName(name);
        if (name.length() > 24 || !NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Use up to 24 letters, numbers, spaces, _ or -.");
        }
        if (other != null && other != area) {
            throw new IllegalArgumentException("There is already an area with that name.");
        }
        if (area == null && areas.size() >= MAX_AREAS) {
            throw new IllegalArgumentException("There can be at most " + MAX_AREAS + " areas.");
        }
    }

    void add(Area area) {
        areas.add(area);
        save();
    }

    void remove(Area area) {
        areas.remove(area);
        save();
    }

    void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("areas", areas.stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", a.name);
            m.put("level", a.level);
            m.put("colour", a.colour);
            m.put("full-height", a.fullHeight);
            m.put("world", a.world.toString());
            m.put("min-x", a.minX);
            m.put("min-y", a.minY);
            m.put("min-z", a.minZ);
            m.put("max-x", a.maxX);
            m.put("max-y", a.maxY);
            m.put("max-z", a.maxZ);
            return m;
        }).toList());
        try {
            Files.createDirectories(file.getParentFile().toPath());
            File temp = new File(file.getParentFile(), "areas.yml.tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save areas.yml", e);
        }
    }
}
