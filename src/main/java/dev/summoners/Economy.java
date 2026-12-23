package dev.summoners;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.io.File;
import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Coins and pickup counts, saved to balances.yml, and the panel on the right of the screen. */
public final class Economy implements Listener {

    static final long MAX_COINS = 1_000_000_000_000L;

    private static final String OBJECTIVE = "summoners_panel";

    private final File file;
    private final Logger logger;
    private final YamlConfiguration yaml = new YamlConfiguration();
    /** Pickup counts change constantly, so they are saved periodically rather than every time. */
    private boolean unsaved;

    Economy(File folder, Logger logger) {
        this.file = new File(folder, "balances.yml");
        this.logger = logger;
    }

    /** Everything shown about one player. Playtime is in ticks. */
    record Stats(UUID id, String name, long coins, long playtime, long pickups, long kills) {
    }

    /** Remembers a player's name and playtime so they can be ranked while offline. */
    private void record(OfflinePlayer player) {
        String name = player.getName();
        if (name != null) {
            yaml.set("names." + player.getUniqueId(), name);
            yaml.set("playtime." + player.getUniqueId(), (long) player.getStatistic(Statistic.PLAY_ONE_MINUTE));
            yaml.set("kills." + player.getUniqueId(), (long) player.getStatistic(Statistic.MOB_KILLS));
            unsaved = true;
        }
    }

    /** Adds players who joined before this was installed. */
    void recordMissing() {
        for (OfflinePlayer player : Bukkit.getOfflinePlayers()) {
            if (!yaml.contains("kills." + player.getUniqueId())) {
                record(player);
            }
        }
    }

    /** The ten highest players in a category. */
    List<Stats> top(Category category) {
        ConfigurationSection names = yaml.getConfigurationSection("names");
        if (names == null) {
            return List.of();
        }
        return names.getKeys(false).stream()
                .map(UUID::fromString)
                .map(id -> new Stats(id, yaml.getString("names." + id), balance(id),
                        yaml.getLong("playtime." + id), pickups(id),
                        yaml.getLong("kills." + id)))
                .sorted(Comparator.comparingLong(category.value).reversed()
                        .thenComparing(Stats::name))
                .limit(10)
                .toList();
    }

    void load() throws IOException, InvalidConfigurationException {
        if (file.exists()) {
            yaml.load(file);
        }
    }

    long balance(UUID player) {
        return yaml.getLong(player.toString(), 0);
    }

    private long pickups(UUID player) {
        return yaml.getLong("pickups." + player, 0);
    }

    void add(UUID player, long coins) {
        set(player, balance(player) + coins);
    }

    void set(UUID player, long coins) {
        yaml.set(player.toString(), Math.clamp(coins, 0, MAX_COINS));
        unsaved = true;
        save();
        Player online = Bukkit.getPlayer(player);
        if (online != null) {
            update(online);
        }
    }

    void save() {
        if (!unsaved) {
            return;
        }
        try {
            yaml.save(file);
            unsaved = false;
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save balances.yml", e);
        }
    }

    /** Creates the player's panel if needed and refreshes every line. */
    void update(Player player) {
        record(player);
        Scoreboard board = player.getScoreboard();
        Objective objective = board.getObjective(OBJECTIVE);
        if (objective == null) {
            board = Bukkit.getScoreboardManager().getNewScoreboard();
            objective = board.registerNewObjective(OBJECTIVE, Criteria.DUMMY,
                    Component.text("✦ SUMMONERS ✦", NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            objective.numberFormat(NumberFormat.blank());
            player.setScoreboard(board);
        }

        Component divider = Component.text("                    ", NamedTextColor.DARK_GRAY)
                .decorate(TextDecoration.STRIKETHROUGH);
        line(objective, 8, divider);
        line(objective, 7, entry("☻", NamedTextColor.AQUA, "", player.getName()));
        line(objective, 6, Component.empty());
        line(objective, 5, entry("⛃", NamedTextColor.YELLOW, "Coins: ", number(balance(player.getUniqueId()))));
        line(objective, 4, entry("⌚", NamedTextColor.GREEN, "Playtime: ", formatTime(player.getStatistic(Statistic.PLAY_ONE_MINUTE))));
        line(objective, 3, entry("⬇", NamedTextColor.LIGHT_PURPLE, "Picked up: ",
                number(pickups(player.getUniqueId()))));
        line(objective, 2, entry("⚔", NamedTextColor.RED, "Mob kills: ",
                number(player.getStatistic(Statistic.MOB_KILLS))));
        line(objective, 1, divider);
    }

    private static Component entry(String icon, TextColor colour, String label, String value) {
        return Component.text(icon + " ", colour)
                .append(Component.text(label, NamedTextColor.GRAY))
                .append(Component.text(value, NamedTextColor.WHITE));
    }

    private static void line(Objective objective, int position, Component text) {
        Score score = objective.getScore("line" + position);
        score.setScore(position);
        score.customName(text);
    }

    static String number(long value) {
        return String.format(Locale.UK, "%,d", value);
    }

    /** Formats the playtime statistic, which counts ticks despite its name. */
    static String formatTime(long ticks) {
        long minutes = ticks / (20 * 60);
        long days = minutes / 1440;
        long hours = minutes / 60 % 24;
        if (days > 0) {
            return days + "d " + hours + "h";
        }
        return hours + "h " + minutes % 60 + "m";
    }

    void updateAll() {
        Bukkit.getOnlinePlayers().forEach(this::update);
    }

    void hide(Player player) {
        player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        update(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        record(event.getPlayer());
    }

    /** Items thrown by a player are not counted, so dropping and re-collecting does nothing. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && event.getItem().getThrower() == null) {
            int taken = event.getItem().getItemStack().getAmount() - event.getRemaining();
            yaml.set("pickups." + player.getUniqueId(), pickups(player.getUniqueId()) + taken);
            unsaved = true;
        }
    }
}
