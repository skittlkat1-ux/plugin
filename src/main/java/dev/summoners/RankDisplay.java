package dev.summoners;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.List;

/** Shows ranks in chat and above heads. The tab list is handled by TabList. */
final class RankDisplay implements Listener, Runnable {

    private static final String TEAM = "smr_";

    private final RankStore ranks;

    RankDisplay(RankStore ranks) {
        this.ranks = ranks;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Component prefix = ranks.prefix(event.getPlayer().getUniqueId());
        if (prefix == null) {
            return;
        }
        String name = event.getPlayer().getName();
        event.renderer(ChatRenderer.viewerUnaware((source, displayName, message) -> Component.text()
                .append(prefix)
                .append(Component.text(name, NamedTextColor.WHITE))
                .append(Component.text(": ", NamedTextColor.GRAY))
                .append(message)
                .build()));
    }

    /** Nametags use teams, and each player has their own scoreboard, so every board needs them. */
    @Override
    public void run() {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Scoreboard board = viewer.getScoreboard();
            for (Player target : Bukkit.getOnlinePlayers()) {
                Rank rank = ranks.of(target.getUniqueId());
                Team current = board.getEntryTeam(target.getName());
                if (rank == null) {
                    if (current != null && current.getName().startsWith(TEAM)) {
                        current.removeEntry(target.getName());
                    }
                    continue;
                }
                String teamName = TEAM + rank.id;
                Team team = board.getTeam(teamName);
                if (team == null) {
                    team = board.registerNewTeam(teamName);
                }
                team.prefix(rank.prefix());
                if (!team.equals(current)) {
                    team.addEntry(target.getName());
                }
            }
            // Clear away teams belonging to deleted ranks.
            for (Team team : List.copyOf(board.getTeams())) {
                if (team.getName().startsWith(TEAM) && ranks.ranks().stream()
                        .noneMatch(rank -> team.getName().equals(TEAM + rank.id))) {
                    team.unregister();
                }
            }
        }
    }
}
