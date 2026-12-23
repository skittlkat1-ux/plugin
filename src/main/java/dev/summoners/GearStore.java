package dev.summoners;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Every saved /gear item, in gear.yml, with the previous version kept in gear.yml.bak. */
final class GearStore {

    private final File file;
    private final Logger logger;
    private final List<ItemStack> items = new ArrayList<>();

    GearStore(File folder, Logger logger) {
        this.file = new File(folder, "gear.yml");
        this.logger = logger;
    }

    void load() throws IOException, InvalidConfigurationException {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        for (String data : yaml.getStringList("items")) {
            items.add(ItemStack.deserializeBytes(Base64.getDecoder().decode(data)));
        }
    }

    List<ItemStack> items() {
        return items.stream().map(ItemStack::clone).toList();
    }

    /** Saves a copy unless an identical one is already there. Returns true if it was added. */
    boolean add(ItemStack item) {
        ItemStack copy = item.asOne();
        if (items.stream().anyMatch(copy::isSimilar)) {
            return false;
        }
        items.add(copy);
        save();
        return true;
    }

    void remove(ItemStack item) {
        if (items.removeIf(item::isSimilar)) {
            save();
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("items", items.stream()
                .map(item -> Base64.getEncoder().encodeToString(item.serializeAsBytes()))
                .toList());
        try {
            File folder = file.getParentFile();
            Files.createDirectories(folder.toPath());
            if (file.exists()) {
                Files.copy(file.toPath(), new File(folder, "gear.yml.bak").toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
            }
            File temp = new File(folder, "gear.yml.tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save gear.yml", e);
        }
    }
}
