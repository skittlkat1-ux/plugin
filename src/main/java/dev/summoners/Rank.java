package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.UUID;

/** One rank and how its tag looks. */
final class Rank {

    final UUID id;
    String name;
    String colour = "#FFFFFF";
    /** The colour the gradient fades to. */
    String endColour = "#FF8800";
    boolean gradient;
    boolean bold;

    Rank(UUID id, String name) {
        this.id = id;
        this.name = name;
    }

    /** The rank name in its colours. */
    Component styledName() {
        TextColor start = TextColor.fromHexString(colour);
        if (!gradient) {
            return Component.text(name, start).decoration(TextDecoration.BOLD, bold);
        }
        TextColor end = TextColor.fromHexString(endColour);
        TextComponent.Builder text = Component.text().decoration(TextDecoration.BOLD, bold);
        for (int i = 0; i < name.length(); i++) {
            float progress = name.length() == 1 ? 0 : (float) i / (name.length() - 1);
            text.append(Component.text(name.charAt(i), TextColor.lerp(progress, start, end)));
        }
        return text.build();
    }

    /** What goes in front of a player's name: [Name] and a space. */
    Component prefix() {
        TextColor start = TextColor.fromHexString(colour);
        TextColor end = gradient ? TextColor.fromHexString(endColour) : start;
        // Wrapped in an empty parent so that no style carries on to the player's name.
        return Component.text()
                .append(Component.text("[", start))
                .append(styledName())
                .append(Component.text("] ", end))
                .build();
    }
}
