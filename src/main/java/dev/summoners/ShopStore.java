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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/** What the shop sells, saved to shop.yml. */
final class ShopStore {

    static final long MAX_PRICE = 1_000_000_000L;

    /** One thing for sale: the whole stack is bought at once. */
    static final class Entry {
        final ItemStack item;
        long price;

        Entry(ItemStack item, long price) {
            this.item = item;
            this.price = price;
        }
    }

    private final File file;
    private final Logger logger;
    final List<Entry> entries = new ArrayList<>();

    ShopStore(File folder, Logger logger) {
        this.file = new File(folder, "shop.yml");
        this.logger = logger;
    }

    void load() throws IOException, InvalidConfigurationException {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        for (Map<?, ?> m : yaml.getMapList("items")) {
            entries.add(new Entry(ItemStack.deserializeBytes(Base64.getDecoder().decode((String) m.get("item"))),
                    ((Number) m.get("price")).longValue()));
        }
    }

    void save() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Entry entry : entries) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("item", Base64.getEncoder().encodeToString(entry.item.serializeAsBytes()));
            m.put("price", entry.price);
            list.add(m);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("items", list);
        try {
            Files.createDirectories(file.getParentFile().toPath());
            File temp = new File(file.getParentFile(), "shop.yml.tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save shop.yml", e);
        }
    }
}
