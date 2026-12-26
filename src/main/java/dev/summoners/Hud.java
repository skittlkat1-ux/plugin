package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.WeakHashMap;

/** Shares the line above the hotbar between XP progress and ability cooldowns. */
final class Hud {

    private static final class Line {
        Component xp;
        int xpUntil;
        Component cooldown;
    }

    /** Keyed by the player object, so entries go when the player leaves. */
    private static final Map<Player, Line> LINES = new WeakHashMap<>();

    private Hud() {
    }

    static void xp(Player player, Component text) {
        Line line = LINES.computeIfAbsent(player, p -> new Line());
        line.xp = text;
        line.xpUntil = Bukkit.getCurrentTick() + 40;
        send(player, line);
    }

    /** Null when there is nothing to count down. */
    static void cooldown(Player player, Component text) {
        Line line = LINES.computeIfAbsent(player, p -> new Line());
        line.cooldown = text;
        if (text != null) {
            send(player, line);
        }
    }

    private static void send(Player player, Line line) {
        Component xp = Bukkit.getCurrentTick() < line.xpUntil ? line.xp : null;
        if (xp != null && line.cooldown != null) {
            player.sendActionBar(xp.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(line.cooldown));
        } else if (xp != null || line.cooldown != null) {
            player.sendActionBar(xp != null ? xp : line.cooldown);
        }
    }
}
