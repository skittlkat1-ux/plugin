package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.WeakHashMap;

/** Shares the line above the hotbar between health, XP progress and ability cooldowns. */
final class Hud {

    private static final class Line {
        Component xp;
        int xpUntil;
        Component cooldown;
        Component health;
        int sentAt;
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

    /** Always on show. Sent again when it changes, and often enough that it does not fade. */
    static void health(Player player, Component text) {
        Line line = LINES.computeIfAbsent(player, p -> new Line());
        boolean changed = !text.equals(line.health);
        line.health = text;
        if (changed || Bukkit.getCurrentTick() - line.sentAt >= 20) {
            send(player, line);
        }
    }

    private static void send(Player player, Line line) {
        Component xp = Bukkit.getCurrentTick() < line.xpUntil ? line.xp : null;
        Component shown = line.health == null ? null : Component.empty().append(line.health);
        for (Component part : new Component[] {xp, line.cooldown}) {
            if (part != null) {
                shown = shown == null ? part : shown.append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                        .append(part);
            }
        }
        if (shown != null) {
            line.sentAt = Bukkit.getCurrentTick();
            player.sendActionBar(shown);
        }
    }
}
