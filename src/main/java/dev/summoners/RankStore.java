package dev.summoners;

import org.bukkit.configuration.ConfigurationSection;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Ranks in tab list order, and who has which, saved to ranks.yml. */
final class RankStore {

    static final int MAX_RANKS = 45;

    private final File file;
    private final Logger logger;
    private final List<Rank> ranks = new ArrayList<>();
    /** Player to rank id. */
    private final Map<UUID, UUID> members = new LinkedHashMap<>();
    /** Ready-made tags, because chat is formatted away from the main thread. */
    private final Map<UUID, net.kyori.adventure.text.Component> prefixes = new ConcurrentHashMap<>();

    RankStore(File folder, Logger logger) {
        this.file = new File(folder, "ranks.yml");
        this.logger = logger;
    }

    void load() throws IOException, InvalidConfigurationException {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        for (Map<?, ?> m : yaml.getMapList("ranks")) {
            Rank rank = new Rank(UUID.fromString((String) m.get("id")), (String) m.get("name"));
            rank.colour = (String) m.get("colour");
            rank.endColour = (String) m.get("end-colour");
            rank.gradient = (Boolean) m.get("gradient");
            rank.bold = (Boolean) m.get("bold");
            ranks.add(rank);
        }
        ConfigurationSection section = yaml.getConfigurationSection("players");
        if (section != null) {
            for (String player : section.getKeys(false)) {
                members.put(UUID.fromString(player), UUID.fromString(section.getString(player)));
            }
        }
        refresh();
    }

    List<Rank> ranks() {
        return Collections.unmodifiableList(ranks);
    }

    Rank byName(String name) {
        return ranks.stream().filter(r -> r.name.equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    Rank of(UUID player) {
        UUID id = members.get(player);
        return ranks.stream().filter(r -> r.id.equals(id)).findFirst().orElse(null);
    }

    /** The player's tag, or null. Safe to call from any thread. */
    net.kyori.adventure.text.Component prefix(UUID player) {
        return prefixes.get(player);
    }

    void add(String name) {
        ranks.add(new Rank(UUID.randomUUID(), name));
        changed();
    }

    void remove(Rank rank) {
        ranks.remove(rank);
        members.values().removeIf(rank.id::equals);
        changed();
    }

    /** Moves a rank up (-1) or down (1) the list. */
    void move(Rank rank, int direction) {
        int from = ranks.indexOf(rank);
        int to = from + direction;
        if (from >= 0 && to >= 0 && to < ranks.size()) {
            Collections.swap(ranks, from, to);
            changed();
        }
    }

    /** Gives a player with no rank the Member rank, making that rank the first time. */
    void giveMember(UUID player) {
        if (of(player) != null) {
            return;
        }
        Rank member = byName("Member");
        if (member == null) {
            if (ranks.size() >= MAX_RANKS) {
                return;
            }
            member = new Rank(UUID.randomUUID(), "Member");
            member.colour = "#707382";
            member.bold = true;
            ranks.add(member);
        }
        members.put(player, member.id);
        changed();
    }

    /** Gives a player a rank, or puts them back to Member when rank is null. */
    void assign(UUID player, Rank rank) {
        if (rank == null) {
            members.remove(player);
            giveMember(player);
        } else {
            members.put(player, rank.id);
        }
        changed();
    }

    private void refresh() {
        prefixes.clear();
        members.keySet().forEach(player -> {
            Rank rank = of(player);
            if (rank != null) {
                prefixes.put(player, rank.prefix());
            }
        });
    }

    /** Call after altering a rank. */
    void changed() {
        refresh();
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("ranks", ranks.stream().map(rank -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", rank.id.toString());
            m.put("name", rank.name);
            m.put("colour", rank.colour);
            m.put("end-colour", rank.endColour);
            m.put("gradient", rank.gradient);
            m.put("bold", rank.bold);
            return m;
        }).toList());
        members.forEach((player, rank) -> yaml.set("players." + player, rank.toString()));
        try {
            Files.createDirectories(file.getParentFile().toPath());
            File temp = new File(file.getParentFile(), "ranks.yml.tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save ranks.yml", e);
        }
    }
}
