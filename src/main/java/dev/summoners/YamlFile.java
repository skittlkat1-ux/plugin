package dev.summoners;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.logging.Level;
import java.util.logging.Logger;

/** A yml data file that is saved by way of a temporary file. */
final class YamlFile {

    final YamlConfiguration yaml = new YamlConfiguration();
    private final File file;
    private final Logger logger;
    boolean unsaved;

    YamlFile(File folder, String name, Logger logger) {
        this.file = new File(folder, name);
        this.logger = logger;
    }

    void load() throws IOException, InvalidConfigurationException {
        if (file.exists()) {
            yaml.load(file);
        }
    }

    void save() {
        if (!unsaved) {
            return;
        }
        try {
            Files.createDirectories(file.getParentFile().toPath());
            File temp = new File(file.getParentFile(), file.getName() + ".tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            unsaved = false;
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save " + file.getName(), e);
        }
    }
}
