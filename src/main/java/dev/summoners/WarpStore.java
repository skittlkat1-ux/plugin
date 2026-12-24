package dev.summoners;

import org.bukkit.Material;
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
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** Warps, saved to warps.yml. */
final class WarpStore {

    static final int MAX_WARPS = 45;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]+( [A-Za-z0-9_-]+)*");

    private final File file;
    private final Logger logger;
    private final List<Warp> warps = new ArrayList<>();

    WarpStore(File folder, Logger logger) {
        this.file = new File(folder, "warps.yml");
        this.logger = logger;
    }

    void load() throws IOException, InvalidConfigurationException {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        for (Map<?, ?> m : yaml.getMapList("warps")) {
            Warp warp = new Warp((String) m.get("name"));
            warp.colour = (String) m.get("colour");
            warp.bold = (Boolean) m.get("bold");
            Material item = Material.getMaterial((String) m.get("item"));
            if (item != null) {
                warp.item = item;
            }
            warp.world = (String) m.get("world");
            warp.x = ((Number) m.get("x")).doubleValue();
            warp.y = ((Number) m.get("y")).doubleValue();
            warp.z = ((Number) m.get("z")).doubleValue();
            warp.yaw = ((Number) m.get("yaw")).floatValue();
            warp.pitch = ((Number) m.get("pitch")).floatValue();
            warps.add(warp);
        }
    }

    List<Warp> warps() {
        return Collections.unmodifiableList(warps);
    }

    Warp byName(String name) {
        return warps.stream().filter(w -> w.name.equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    /** Throws if the name cannot be used for this warp, which is null for a new one. */
    void checkName(String name, Warp warp) {
        Warp other = byName(name);
        if (name.length() > 24 || !NAME.matcher(name).matches() || name.equalsIgnoreCase("gui")
                || other != null && other != warp) {
            throw new IllegalArgumentException(
                    "Use an unused name of up to 24 letters, numbers, spaces, _ or -, other than 'gui'.");
        }
    }

    void add(Warp warp) {
        if (warps.size() >= MAX_WARPS) {
            throw new IllegalArgumentException("There can be up to " + MAX_WARPS + " warps.");
        }
        warps.add(warp);
        save();
    }

    void remove(Warp warp) {
        warps.remove(warp);
        save();
    }

    void save() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Warp warp : warps) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", warp.name);
            m.put("colour", warp.colour);
            m.put("bold", warp.bold);
            m.put("item", warp.item.name());
            m.put("world", warp.world);
            m.put("x", warp.x);
            m.put("y", warp.y);
            m.put("z", warp.z);
            m.put("yaw", warp.yaw);
            m.put("pitch", warp.pitch);
            list.add(m);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("warps", list);
        try {
            Files.createDirectories(file.getParentFile().toPath());
            File temp = new File(file.getParentFile(), "warps.yml.tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save warps.yml", e);
        }
    }
}
