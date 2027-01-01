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
        Health health;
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

    /** What the health bar and number show. */
    private record Health(int now, int max, int extra) {
    }

    /** How many pieces the health bar is cut into. */
    private static final int PIECES = 20;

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
    static void health(Player player, double now, double max, double extra) {
        Line line = LINES.computeIfAbsent(player, p -> new Line());
        Health health = new Health((int) Math.ceil(now), (int) Math.ceil(max), (int) Math.ceil(extra));
        boolean changed = !health.equals(line.health);
        line.health = health;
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
            Component plain = plain(line.health);
            shown = shown == null ? plain : Component.empty().append(plain)
                    .append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(shown);
        }
        if (shown != null) {
            line.sentAt = Bukkit.getCurrentTick();
            player.sendActionBar(shown);
        }
    }

    private static int filled(Health health) {
        return Math.clamp((int) Math.ceil((double) PIECES * health.now() / Math.max(1, health.max())), 0, PIECES);
    }

    /** For anyone without the resource pack: drawn with the game's own font, in the usual place. */
    private static Component plain(Health health) {
        int full = filled(health);
        Component drawn = Component.text("HP ", NamedTextColor.WHITE, TextDecoration.BOLD)
                .append(Component.text("\u2588".repeat(full / 2), NamedTextColor.RED))
                .append(Component.text("\u2591".repeat(PIECES / 2 - full / 2), NamedTextColor.DARK_GRAY))
                .append(Component.text(" " + health.now() + "/" + health.max(), NamedTextColor.WHITE));
        return health.extra() > 0
                ? drawn.append(Component.text(" +" + health.extra(), NamedTextColor.GOLD)) : drawn;
    }

    /**
     * The action bar is centred, so after the other text the cursor is moved to where the hearts start, the
     * health drawn, and the cursor put back. That leaves the other text exactly in the middle.
     */
    private static Component withHealth(Component other, Health health) {
        int otherWidth = other == null ? 0 : width(other, false);
        int full = filled(health);
        // Each piece of bar is drawn a pixel wide of the next, so step back to join them up.
        String joined = shift(-1);
        String number = " " + health.now() + "/" + health.max();
        String extra = health.extra() > 0 ? " +" + health.extra() : "";
        int healthWidth = width("HP ") + PIECES * 4 + width(number) + width(extra);
        int there = HEARTS_LEFT - otherWidth / 2;
        Component drawn = Component.empty().font(FONT)
                .append(Component.text(shift(there) + "HP ", NamedTextColor.WHITE))
                .append(Component.text(("\u2588" + joined).repeat(full), NamedTextColor.RED))
                .append(Component.text(("\u2591" + joined).repeat(PIECES - full), NamedTextColor.DARK_GRAY))
                .append(Component.text(number, NamedTextColor.WHITE))
                .append(Component.text(extra, NamedTextColor.GOLD))
                .append(Component.text(shift(-(there + healthWidth))));
        return other == null ? drawn : Component.empty().append(other).append(drawn);
    }

    /** How wide the pack's font draws these digits and letters. */
    private static int width(String text) {
        return text.chars().map(c -> c == ' ' ? 4 : 7).sum();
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
