package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Arenas, cooldowns and where to send players back to, saved in arenas.yml. */
final class ArenaStore {

    private final File folder;
    private final File file;
    private final Logger logger;
    private final Map<String, Arena> arenas = new LinkedHashMap<>();
    /** Cooldowns ("cooldowns.name.player") and return places ("returns.player") live here directly. */
    private final YamlConfiguration yaml = new YamlConfiguration();
    private int nextRow;

    ArenaStore(File folder, Logger logger) {
        this.folder = folder;
        this.file = new File(folder, "arenas.yml");
        this.logger = logger;
    }

    File structureFile(Arena arena) {
        return new File(new File(folder, "arenas"), arena.name + ".nbt");
    }

    void load() throws IOException, InvalidConfigurationException {
        if (!file.exists()) {
            return;
        }
        yaml.load(file);
        nextRow = yaml.getInt("next-row");
        ConfigurationSection section = yaml.getConfigurationSection("arenas");
        if (section == null) {
            return;
        }
        for (String name : section.getKeys(false)) {
            ConfigurationSection s = section.getConfigurationSection(name);
            Arena arena = new Arena(name);
            arena.bosses.addAll(s.getStringList("bosses"));
            // Arenas saved when there could only be one boss.
            if (arena.bosses.isEmpty() && s.getString("boss") != null) {
                arena.bosses.add(s.getString("boss"));
            }
            arena.level = s.getInt("level");
            arena.cooldown = s.getInt("cooldown", 300);
            arena.row = s.getInt("row");
            arena.world = s.getString("world");
            arena.minX = s.getInt("min.x");
            arena.minY = s.getInt("min.y");
            arena.minZ = s.getInt("min.z");
            arena.sizeX = s.getInt("size.x");
            arena.sizeY = s.getInt("size.y");
            arena.sizeZ = s.getInt("size.z");
            arena.playerSpot = s.getVector("player-spot");
            arena.playerYaw = (float) s.getDouble("player-yaw");
            arena.bossSpot = s.getVector("boss-spot");
            arenas.put(name, arena);
        }
    }

    Arena get(String name) {
        return arenas.get(name.toLowerCase(java.util.Locale.ROOT));
    }

    List<Arena> all() {
        return List.copyOf(arenas.values());
    }

    int newRow() {
        return nextRow++;
    }

    void put(Arena arena) {
        arenas.put(arena.name, arena);
        save();
    }

    void delete(Arena arena) {
        arenas.remove(arena.name);
        yaml.set("cooldowns." + arena.name, null);
        structureFile(arena).delete();
        save();
    }

    /** Seconds left before this player may fight here again. */
    long cooldownLeft(Arena arena, UUID player) {
        long until = yaml.getLong("cooldowns." + arena.name + "." + player);
        return Math.max(0, (until - System.currentTimeMillis() + 999) / 1000);
    }

    void startCooldown(Arena arena, UUID player) {
        yaml.set("cooldowns." + arena.name + "." + player, System.currentTimeMillis() + arena.cooldown * 1000L);
        save();
    }

    void clearCooldown(Arena arena, UUID player) {
        yaml.set("cooldowns." + arena.name + "." + player, null);
        save();
    }

    void setReturn(UUID player, Location location) {
        String path = "returns." + player;
        yaml.set(path + ".world", location.getWorld().getUID().toString());
        yaml.set(path + ".x", location.getX());
        yaml.set(path + ".y", location.getY());
        yaml.set(path + ".z", location.getZ());
        yaml.set(path + ".yaw", location.getYaw());
        yaml.set(path + ".pitch", location.getPitch());
        save();
    }

    /** Where this player was before their fight, or the main world's spawn if that is unknown. */
    Location returnPlace(UUID player) {
        String path = "returns." + player;
        String id = yaml.getString(path + ".world");
        World world = id == null ? null : Bukkit.getWorld(UUID.fromString(id));
        if (world == null) {
            return Bukkit.getWorlds().get(0).getSpawnLocation();
        }
        return new Location(world, yaml.getDouble(path + ".x"), yaml.getDouble(path + ".y"),
                yaml.getDouble(path + ".z"), (float) yaml.getDouble(path + ".yaw"),
                (float) yaml.getDouble(path + ".pitch"));
    }

    boolean hasReturn(UUID player) {
        return yaml.contains("returns." + player);
    }

    void clearReturn(UUID player) {
        yaml.set("returns." + player, null);
        save();
    }

    void save() {
        yaml.set("next-row", nextRow);
        yaml.set("arenas", null);
        for (Arena arena : arenas.values()) {
            ConfigurationSection s = yaml.createSection("arenas." + arena.name);
            s.set("bosses", arena.bosses);
            s.set("level", arena.level);
            s.set("cooldown", arena.cooldown);
            s.set("row", arena.row);
            s.set("world", arena.world);
            s.set("min.x", arena.minX);
            s.set("min.y", arena.minY);
            s.set("min.z", arena.minZ);
            s.set("size.x", arena.sizeX);
            s.set("size.y", arena.sizeY);
            s.set("size.z", arena.sizeZ);
            s.set("player-spot", arena.playerSpot);
            s.set("player-yaw", arena.playerYaw);
            s.set("boss-spot", arena.bossSpot);
        }
        try {
            Files.createDirectories(folder.toPath());
            File temp = new File(folder, "arenas.yml.tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save arenas.yml", e);
        }
    }
}
