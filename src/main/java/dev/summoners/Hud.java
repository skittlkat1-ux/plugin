package dev.summoners;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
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
        String health;
        /** Whether they have the resource pack, and so the font that draws health where the hearts were. */
        boolean pack;
        int sentAt;
    }

    /** Keyed by the player object, so entries go when the player leaves. */
    private static final Map<Player, Line> LINES = new WeakHashMap<>();

    /** The font in the resource pack: low bold digits, and blank characters for moving along the line. */
    private static final Key FONT = Key.key("depthfall", "health");
    /** Where the hearts start, left of the middle of the screen. */
    private static final int HEARTS_LEFT = -91;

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
    static void health(Player player, String text) {
        Line line = LINES.computeIfAbsent(player, p -> new Line());
        boolean changed = !text.equals(line.health);
        line.health = text;
        if (changed || Bukkit.getCurrentTick() - line.sentAt >= 20) {
            send(player, line);
        }
    }

    static void pack(Player player, boolean loaded) {
        LINES.computeIfAbsent(player, p -> new Line()).pack = loaded;
    }

    private static void send(Player player, Line line) {
        Component xp = Bukkit.getCurrentTick() < line.xpUntil ? line.xp : null;
        Component shown = null;
        for (Component part : new Component[] {xp, line.cooldown}) {
            if (part != null) {
                shown = shown == null ? part : Component.empty().append(shown)
                        .append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(part);
            }
        }
        if (line.health != null && line.pack) {
            shown = withHealth(shown, line.health);
        } else if (line.health != null) {
            Component plain = Component.text(line.health, NamedTextColor.RED, TextDecoration.BOLD);
            shown = shown == null ? plain : Component.empty().append(plain)
                    .append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(shown);
        }
        if (shown != null) {
            line.sentAt = Bukkit.getCurrentTick();
            player.sendActionBar(shown);
        }
    }

    /**
     * The action bar is centred, so after the other text the cursor is moved to where the hearts start, the
     * health drawn, and the cursor put back. That leaves the other text exactly in the middle.
     */
    private static Component withHealth(Component other, String health) {
        int otherWidth = other == null ? 0 : width(other, false);
        int healthWidth = 0;
        for (char c : health.toCharArray()) {
            healthWidth += c == ' ' ? 4 : c == '\u2665' ? 9 : 7;
        }
        int there = HEARTS_LEFT - otherWidth / 2;
        Component drawn = Component.text(shift(there) + health + shift(-(there + healthWidth)), NamedTextColor.RED)
                .font(FONT);
        return other == null ? drawn : Component.empty().append(other).append(drawn);
    }

    /** Blank characters that together move the cursor this many pixels. */
    private static String shift(int pixels) {
        StringBuilder out = new StringBuilder();
        char first = pixels < 0 ? '\uE200' : '\uE100';
        for (int left = Math.abs(pixels), bit = 9; bit >= 0; bit--) {
            while (left >= 1 << bit) {
                out.append((char) (first + bit));
                left -= 1 << bit;
            }
        }
        return out.toString();
    }

    /** How wide the game's own font draws this. */
    private static int width(Component component, boolean bold) {
        TextDecoration.State state = component.decoration(TextDecoration.BOLD);
        boolean heavy = state == TextDecoration.State.NOT_SET ? bold : state == TextDecoration.State.TRUE;
        int width = 0;
        if (component instanceof TextComponent text) {
            for (char c : text.content().toCharArray()) {
                int each = "!,.:;i|'".indexOf(c) >= 0 ? 2 : "l`".indexOf(c) >= 0 ? 3
                        : "I[]t \"".indexOf(c) >= 0 ? 4 : "()*<>fk{}".indexOf(c) >= 0 ? 5
                        : "@~".indexOf(c) >= 0 ? 7 : 6;
                width += each + (heavy ? 1 : 0);
            }
        }
        for (Component child : component.children()) {
            width += width(child, heavy);
        }
        return width;
    }
}
