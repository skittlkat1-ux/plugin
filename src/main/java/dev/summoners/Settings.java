package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** What each player has switched on or off, kept on the player. */
final class Settings {

    enum Option {
        DAMAGE_NUMBERS("Damage numbers", Material.NAME_TAG, true),
        NIGHT_VISION("Night vision", Material.ENDER_EYE, false),
        POUCH_PICKUP("Summoner drops to pouch", Material.BUNDLE, true),
        PARTY_INVITES("Party invites", Material.CAKE, true),
        TRADE_REQUESTS("Trade requests", Material.EMERALD, true);

        final String label;
        final Material icon;
        private final boolean initially;
        private final NamespacedKey key;

        Option(String label, Material icon, boolean initially) {
            this.label = label;
            this.icon = icon;
            this.initially = initially;
            this.key = new NamespacedKey("summoners", "setting_" + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private Settings() {
    }

    static boolean on(Player player, Option option) {
        return player.getPersistentDataContainer()
                .getOrDefault(option.key, PersistentDataType.BOOLEAN, option.initially);
    }

    private static void toggle(Player player, Option option) {
        boolean now = !on(player, option);
        player.getPersistentDataContainer().set(option.key, PersistentDataType.BOOLEAN, now);
        if (option == Option.NIGHT_VISION) {
            PotionEffect has = player.getPotionEffect(PotionEffectType.NIGHT_VISION);
            // Only takes away our own endless effect, not one from a potion.
            if (!now && has != null && has.isInfinite()) {
                player.removePotionEffect(PotionEffectType.NIGHT_VISION);
            }
            nightVision(player);
        }
    }

    private static void nightVision(Player player) {
        if (on(player, Option.NIGHT_VISION)) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, PotionEffect.INFINITE_DURATION,
                    0, false, false, false));
        }
    }

    /** Puts night vision back after milk, death and the like. */
    static void refresh() {
        Bukkit.getOnlinePlayers().forEach(Settings::nightVision);
    }

    static final class SettingsMenu extends Menu {

        SettingsMenu(SummonersPlugin plugin, Player player) {
            super(plugin);
            createInventory(9, "Settings");
            render(player);
        }

        private void render(Player player) {
            for (Option option : Option.values()) {
                inventory.setItem(option.ordinal() * 2, icon(option.icon,
                        option.label + ": " + (on(player, option) ? "ON" : "OFF"), "Click to change"));
            }
        }

        @Override
        boolean adminOnly() {
            return false;
        }

        @Override
        void click(Player player, int slot, ItemStack cursor) {
            if (slot % 2 == 0 && slot / 2 < Option.values().length) {
                toggle(player, Option.values()[slot / 2]);
                render(player);
            }
        }
    }
}
