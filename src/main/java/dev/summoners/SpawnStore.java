package dev.summoners;

import org.bukkit.Location;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

/** The spawn point set with /setspawn, saved to spawn.yml. */
final class SpawnStore {

    private final File file;
    private final Logger logger;
    /** Held as a warp, which already knows how to remember a place. Null until set. */
    private Warp spawn;

    SpawnStore(File folder, Logger logger) {
        this.file = new File(folder, "spawn.yml");
        this.logger = logger;
    }

    void load() throws IOException, InvalidConfigurationException {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        String world = yaml.getString("world");
        if (world == null) {
            return;
        }
        spawn = new Warp("spawn");
        spawn.world = world;
        spawn.x = yaml.getDouble("x");
        spawn.y = yaml.getDouble("y");
        spawn.z = yaml.getDouble("z");
        spawn.yaw = (float) yaml.getDouble("yaw");
        spawn.pitch = (float) yaml.getDouble("pitch");
    }

    /** Null if not set, or if its world is not loaded. */
    Location location() {
        return spawn == null ? null : spawn.location();
    }

    void set(Location location) {
        spawn = new Warp("spawn");
        spawn.moveTo(location);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("world", spawn.world);
        yaml.set("x", spawn.x);
        yaml.set("y", spawn.y);
        yaml.set("z", spawn.z);
        yaml.set("yaw", spawn.yaw);
        yaml.set("pitch", spawn.pitch);
        try {
            yaml.save(file);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save spawn.yml", e);
        }
    }
}
