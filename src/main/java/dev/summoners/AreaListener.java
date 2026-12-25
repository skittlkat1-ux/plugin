package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The area wand, keeping players out of areas, and the particle walls. Runs every 5 ticks. */
final class AreaListener implements Listener, Runnable {

    private static final NamespacedKey WAND = new NamespacedKey("summoners", "area_wand");
    /** How close a wall has to be before a player is sent its particles. */
    private static final int VIEW = 20;

    private final AreaStore store;
    private final Economy economy;
    /** The two corners each admin has picked. */
    private final Map<UUID, Location[]> selections = new HashMap<>();
    /** The last place each player stood that they are allowed to be. */
    private final Map<UUID, Location> safe = new HashMap<>();
    private final Map<UUID, Long> told = new HashMap<>();
    private int runs;

    AreaListener(AreaStore store, Economy economy) {
        this.store = store;
        this.economy = economy;
    }

    AreaStore store() {
        return store;
    }

    static ItemStack wand() {
        ItemStack wand = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = wand.getItemMeta();
        meta.customName(Menu.line("Area Wand", NamedTextColor.GOLD));
        meta.lore(Menu.lines("Left-click a block: first corner", "Right-click a block: second corner"));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(WAND, PersistentDataType.BYTE, (byte) 1);
        wand.setItemMeta(meta);
        return wand;
    }

    /** Both corners in the same world, or null. */
    Location[] selection(Player player) {
        Location[] picked = selections.get(player.getUniqueId());
        return picked != null && picked[0] != null && picked[1] != null
                && picked[0].getWorld() == picked[1].getWorld() ? picked : null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onWand(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        if (item == null || !item.hasItemMeta() || !item.getItemMeta().getPersistentDataContainer().has(WAND)) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        boolean first = event.getAction() == Action.LEFT_CLICK_BLOCK;
        if (!player.hasPermission(SummonersPlugin.PERMISSION) || event.getHand() != EquipmentSlot.HAND
                || !first && event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) {
            return;
        }
        Location at = event.getClickedBlock().getLocation();
        selections.computeIfAbsent(player.getUniqueId(), id -> new Location[2])[first ? 0 : 1] = at;
        player.sendMessage(Component.text((first ? "First" : "Second") + " corner set at " + at.getBlockX() + ", "
                + at.getBlockY() + ", " + at.getBlockZ() + "."
                + (selection(player) != null ? " Now use /area create <name> [level]." : ""), NamedTextColor.GREEN));
    }

    /** The area that stops this player being here, or null if they may. */
    private Area barring(Player player, Location at) {
        if (player.getGameMode() == GameMode.SPECTATOR) {
            return null;
        }
        long level = -1;
        for (Area area : store.areas()) {
            if (area.level > 0 && area.contains(at)) {
                if (level < 0) {
                    level = economy.overallLevel(player.getUniqueId());
                }
                if (level < area.level) {
                    return area;
                }
            }
        }
        return null;
    }

    private void tell(Player player, Area area) {
        long now = System.currentTimeMillis();
        if (now - told.getOrDefault(player.getUniqueId(), 0L) < 2000) {
            return;
        }
        told.put(player.getUniqueId(), now);
        Component message = Component.text("You need to be level " + area.level + " to enter " + area.name
                + ". You are level " + economy.overallLevel(player.getUniqueId()) + ".", NamedTextColor.RED);
        player.sendMessage(message);
        player.sendActionBar(message);
    }

    private void stop(Player player, Cancellable event, Location to) {
        Area area = barring(player, to);
        if (area != null) {
            event.setCancelled(true);
            tell(player, area);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ()) {
            return;
        }
        Player player = event.getPlayer();
        // Someone already inside is moved out by the timer, which is left to work.
        if (barring(player, from) == null) {
            stop(player, event, to);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        // Never hold anyone in a boss arena. The timer moves them on if they land somewhere barred.
        if (!event.getFrom().getWorld().getName().equals("summoners_arenas")) {
            stop(event.getPlayer(), event, event.getTo());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        stop(event.getPlayer(), event, event.getTo());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        selections.remove(event.getPlayer().getUniqueId());
        safe.remove(event.getPlayer().getUniqueId());
        told.remove(event.getPlayer().getUniqueId());
    }

    @Override
    public void run() {
        boolean draw = runs++ % 2 == 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.isDead()) {
                keepOut(player);
            }
            if (draw) {
                for (Area area : store.areas()) {
                    if (area.level > 0 && area.world.equals(player.getWorld().getUID())) {
                        draw(player, area);
                    }
                }
            }
        }
    }

    /** Catches what the events miss: riding, respawning, joining, or an area made around someone. */
    private void keepOut(Player player) {
        Location here = player.getLocation();
        Area area = barring(player, here);
        if (area == null) {
            safe.put(player.getUniqueId(), here);
            return;
        }
        tell(player, area);
        Location back = safe.get(player.getUniqueId());
        if (back == null || barring(player, back) != null) {
            // Just outside the nearest edge, on top of the ground there.
            int x = here.getBlockX();
            int z = here.getBlockZ();
            int west = x - area.minX;
            int east = area.maxX - x;
            int north = z - area.minZ;
            int south = area.maxZ - z;
            int nearest = Math.min(Math.min(west, east), Math.min(north, south));
            if (nearest == west) {
                x = area.minX - 2;
            } else if (nearest == east) {
                x = area.maxX + 2;
            } else if (nearest == north) {
                z = area.minZ - 2;
            } else {
                z = area.maxZ + 2;
            }
            back = here.getWorld().getHighestBlockAt(x, z).getLocation().add(0.5, 1, 0.5);
        }
        player.leaveVehicle();
        player.teleport(back);
        player.setFallDistance(0);
    }

    /** Dots every two blocks, only on the stretches of wall near this player, and only sent to them. */
    private void draw(Player player, Area area) {
        Location at = player.getLocation();
        Particle.DustOptions dust = new Particle.DustOptions(
                Color.fromRGB(Integer.parseInt(area.colour.substring(1), 16)), 1.3f);
        double west = area.minX;
        double east = area.maxX + 1;
        double north = area.minZ;
        double south = area.maxZ + 1;
        double low = Math.floor(at.getY()) - 1;
        double high = low + 6;
        if (!area.fullHeight) {
            // A short box is shown at its own height even from just above or below.
            low = Math.max(area.minY, Math.min(low, area.maxY - 2));
            high = Math.min(area.maxY + 1, low + 6);
        }
        for (double wallX : new double[] {west, east}) {
            if (Math.abs(at.getX() - wallX) <= VIEW) {
                wall(player, dust, wallX, true, Math.max(north, at.getZ() - VIEW),
                        Math.min(south, at.getZ() + VIEW), low, high);
            }
        }
        for (double wallZ : new double[] {north, south}) {
            if (Math.abs(at.getZ() - wallZ) <= VIEW) {
                wall(player, dust, wallZ, false, Math.max(west, at.getX() - VIEW),
                        Math.min(east, at.getX() + VIEW), low, high);
            }
        }
    }

    private void wall(Player player, Particle.DustOptions dust, double fixed, boolean alongZ,
                      double from, double to, double low, double high) {
        // Starting on even numbers keeps the dots still as the player moves.
        for (double along = Math.ceil(from / 2) * 2; along <= to; along += 2) {
            for (double y = low + 0.5; y <= high; y += 1.5) {
                player.spawnParticle(Particle.DUST, alongZ ? fixed : along, y, alongZ ? along : fixed,
                        1, 0, 0, 0, 0, dust);
            }
        }
    }
}
