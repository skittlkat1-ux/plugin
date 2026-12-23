package dev.summoners;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Coin balances, saved to balances.yml, and the panel on the right of the screen. */
public final class Economy implements Listener {

    private final File file;
    private final Logger logger;
    private final YamlConfiguration yaml = new YamlConfiguration();

    Economy(File folder, Logger logger) {
        this.file = new File(folder, "balances.yml");
        this.logger = logger;
    }

    void load() throws IOException, InvalidConfigurationException {
        if (file.exists()) {
            yaml.load(file);
        }
    }

    long balance(UUID player) {
        return yaml.getLong(player.toString(), 0);
    }

    void add(Player player, long coins) {
        yaml.set(player.getUniqueId().toString(), balance(player.getUniqueId()) + coins);
        try {
            yaml.save(file);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save balances.yml", e);
        }
        show(player);
    }

    void show(Player player) {
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective objective = board.registerNewObjective("coins", Criteria.DUMMY,
                Component.text("Wallet", NamedTextColor.GOLD));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        objective.numberFormat(NumberFormat.blank());
        Score score = objective.getScore("balance");
        score.setScore(0);
        score.customName(Component.text("Coins: " + balance(player.getUniqueId()), NamedTextColor.YELLOW));
        player.setScoreboard(board);
    }

    void hide(Player player) {
        player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        show(event.getPlayer());
    }
}
