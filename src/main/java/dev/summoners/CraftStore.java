package dev.summoners;

import org.bukkit.Material;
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

/** The sections and recipes of the /craft menu, saved to crafting.yml. */
final class CraftStore {

    static final int MAX_COUNT = 100_000;
    static final int MAX_SECTIONS = 45;
    static final int MAX_INGREDIENTS = 27;
    static final long DEFAULT_XP = 10;

    static final class Ingredient {
        /** One of the item. */
        final ItemStack item;
        int count;

        Ingredient(ItemStack item, int count) {
            this.item = item.asOne();
            this.count = count;
        }
    }

    static final class Recipe {
        /** What is made; its amount is how many at once. */
        ItemStack result;
        final List<Ingredient> ingredients = new ArrayList<>();
        long xp = DEFAULT_XP;

        Recipe(ItemStack result) {
            this.result = result.clone();
        }
    }

    static final class Section {
        String name;
        final List<Recipe> recipes = new ArrayList<>();

        Section(String name) {
            this.name = name;
        }

        /** A section looks like the first thing in it. */
        ItemStack icon() {
            return recipes.isEmpty() ? new ItemStack(Material.CHEST) : recipes.get(0).result.asOne();
        }
    }

    private final File file;
    private final Logger logger;
    final List<Section> sections = new ArrayList<>();

    CraftStore(File folder, Logger logger) {
        this.file = new File(folder, "crafting.yml");
        this.logger = logger;
    }

    void load() throws IOException, InvalidConfigurationException {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        for (Map<?, ?> s : yaml.getMapList("sections")) {
            Section section = new Section((String) s.get("name"));
            for (Object r : (List<?>) s.get("recipes")) {
                Map<?, ?> saved = (Map<?, ?>) r;
                Recipe recipe = new Recipe(decode(saved.get("result")));
                recipe.xp = ((Number) saved.get("xp")).longValue();
                for (Object i : (List<?>) saved.get("needs")) {
                    Map<?, ?> need = (Map<?, ?>) i;
                    recipe.ingredients.add(new Ingredient(decode(need.get("item")),
                            ((Number) need.get("count")).intValue()));
                }
                section.recipes.add(recipe);
            }
            sections.add(section);
        }
    }

    private static ItemStack decode(Object text) {
        return ItemStack.deserializeBytes(Base64.getDecoder().decode((String) text));
    }

    private static String encode(ItemStack item) {
        return Base64.getEncoder().encodeToString(item.serializeAsBytes());
    }

    void save() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Section section : sections) {
            List<Map<String, Object>> recipes = new ArrayList<>();
            for (Recipe recipe : section.recipes) {
                List<Map<String, Object>> needs = new ArrayList<>();
                for (Ingredient ingredient : recipe.ingredients) {
                    Map<String, Object> need = new LinkedHashMap<>();
                    need.put("item", encode(ingredient.item));
                    need.put("count", ingredient.count);
                    needs.add(need);
                }
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("result", encode(recipe.result));
                m.put("xp", recipe.xp);
                m.put("needs", needs);
                recipes.add(m);
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", section.name);
            m.put("recipes", recipes);
            list.add(m);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("sections", list);
        try {
            Files.createDirectories(file.getParentFile().toPath());
            File temp = new File(file.getParentFile(), "crafting.yml.tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save crafting.yml", e);
        }
    }
}
