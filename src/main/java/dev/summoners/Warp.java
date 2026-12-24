package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.UUID;

/** A named place players can travel to. */
final class Warp {

    String name;
    String colour = "#FFFF55";
    boolean bold;
    Material item = Material.ENDER_PEARL;
    String world;
    double x;
    double y;
    double z;
    float yaw;
    float pitch;

    Warp(String name) {
        this.name = name;
    }

    Component title() {
        return Component.text(name, TextColor.fromHexString(colour))
                .decoration(TextDecoration.BOLD, bold)
                .decoration(TextDecoration.ITALIC, false);
    }

    void moveTo(Location location) {
        world = location.getWorld().getUID().toString();
        x = location.getX();
        y = location.getY();
        z = location.getZ();
        yaw = location.getYaw();
        pitch = location.getPitch();
    }

    /** Null if the world is not loaded. */
    Location location() {
        World found = Bukkit.getWorld(UUID.fromString(world));
        return found == null ? null : new Location(found, x, y, z, yaw, pitch);
    }
}
