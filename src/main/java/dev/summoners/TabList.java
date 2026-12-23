package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** The player list shown when holding Tab: a header, a footer and everyone's ping. */
final class TabList implements Runnable {

    @Override
    public void run() {
        int online = Bukkit.getOnlinePlayers().size();
        Component divider = Component.text("                              ", NamedTextColor.DARK_GRAY)
                .decorate(TextDecoration.STRIKETHROUGH);
        Component header = Component.text()
                .append(divider).appendNewline()
                .append(Component.text("✦ SUMMONERS ✦", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .appendNewline()
                .append(Component.text("Players online: ", NamedTextColor.GRAY))
                .append(Component.text(online + "/" + Bukkit.getMaxPlayers(), NamedTextColor.WHITE))
                .appendNewline()
                .build();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Component footer = Component.text()
                    .appendNewline()
                    .append(Component.text("Your ping: ", NamedTextColor.GRAY))
                    .append(ping(player.getPing()))
                    .appendNewline()
                    .append(divider)
                    .build();
            player.sendPlayerListHeaderAndFooter(header, footer);
            player.playerListName(Component.text("☻ ", NamedTextColor.AQUA)
                    .append(Component.text(player.getName() + "  ", NamedTextColor.WHITE))
                    .append(ping(player.getPing())));
        }
    }

    /** Green is good, yellow is fair, red is poor. */
    private static Component ping(int millis) {
        NamedTextColor colour = millis < 80 ? NamedTextColor.GREEN
                : millis < 150 ? NamedTextColor.YELLOW : NamedTextColor.RED;
        return Component.text(millis + " ms", colour);
    }

    static void reset(Player player) {
        player.playerListName(null);
        player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
    }
}
