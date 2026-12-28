package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * A 30 day track of rewards, one claim a day, saved to daily.yml. Missing a day does not lose your
 * place, and after day 30 it starts again.
 */
final class Daily implements Listener {

    private static final int DAYS = 30;
    private static final int DEFAULT_COINS = 100;

    private final YamlFile file;
    private final Economy economy;
    private final RankStore ranks;

    Daily(YamlFile file, Economy economy, RankStore ranks) {
        this.file = file;
        this.economy = economy;
        this.ranks = ranks;
    }

    /** "coins", "item" or "rank". A day nobody has set gives coins. */
    private String type(int day) {
        return file.yaml.getString("rewards." + day + ".type", "coins");
    }

    private int coins(int day) {
        return file.yaml.getInt("rewards." + day + ".coins", DEFAULT_COINS);
    }

    private ItemStack item(int day) {
        return ItemStack.deserializeBytes(Base64.getDecoder().decode(file.yaml.getString("rewards." + day + ".item")));
    }

    private Rank rank(int day) {
        String id = file.yaml.getString("rewards." + day + ".rank", "");
        return ranks.ranks().stream().filter(r -> r.id.toString().equals(id)).findFirst().orElse(null);
    }

    private void reward(int day, String type, Object value) {
        file.yaml.set("rewards." + day, null);
        file.yaml.set("rewards." + day + ".type", type);
        file.yaml.set("rewards." + day + "." + type, value);
        file.unsaved = true;
        file.save();
    }

    /** The day, from 0, that the player claims next. */
    private int next(UUID player) {
        return Math.floorMod(file.yaml.getInt("players." + player + ".next"), DAYS);
    }

    private boolean claimedToday(UUID player) {
        return LocalDate.now().toString().equals(file.yaml.getString("players." + player + ".last"));
    }

    private String describe(int day) {
        return switch (type(day)) {
            case "item" -> {
                ItemStack item = item(day);
                yield item.getAmount() + " x " + item.getType().name().toLowerCase(java.util.Locale.ROOT)
                        .replace('_', ' ');
            }
            case "rank" -> rank(day) == null ? "A rank that no longer exists" : "Rank: " + rank(day).name;
            default -> Economy.number(coins(day)) + " coins";
        };
    }

    /** What stands for a day in the menu. */
    private ItemStack preview(int day, List<Component> lore) {
        ItemStack stack = switch (type(day)) {
            case "item" -> item(day);
            case "rank" -> new ItemStack(Material.NAME_TAG);
            default -> new ItemStack(Material.GOLD_INGOT);
        };
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Menu.line("Day " + (day + 1), NamedTextColor.YELLOW));
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    private void claim(Player player) {
        UUID id = player.getUniqueId();
        if (claimedToday(id)) {
            return;
        }
        int day = next(id);
        // Saved first, so that a reward can never be claimed twice.
        file.yaml.set("players." + id + ".next", (day + 1) % DAYS);
        file.yaml.set("players." + id + ".last", LocalDate.now().toString());
        file.unsaved = true;
        file.save();
        String got = describe(day);
        switch (type(day)) {
            case "item" -> player.getInventory().addItem(item(day)).values()
                    .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
            case "rank" -> {
                Rank won = rank(day);
                Rank has = ranks.of(id);
                // Higher ranks come first in the list. A reward never moves anyone down.
                if (won == null || has != null && ranks.ranks().indexOf(has) <= ranks.ranks().indexOf(won)) {
                    got = "nothing, as you already have that rank or a higher one";
                } else {
                    ranks.assign(id, won);
                }
            }
            default -> economy.add(id, coins(day));
        }
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.5f);
        player.sendMessage(Component.text("Daily reward, day " + (day + 1) + ": " + got, NamedTextColor.GOLD));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!claimedToday(event.getPlayer().getUniqueId())) {
            event.getPlayer().sendMessage(Component.text("Your daily reward is ready: /daily", NamedTextColor.GOLD));
        }
    }

    static final class DailyMenu extends Menu {

        private final Daily daily;
        private final boolean editing;

        DailyMenu(SummonersPlugin plugin, Daily daily, Player player, boolean editing) {
            super(plugin);
            this.daily = daily;
            this.editing = editing;
            createInventory(36, editing ? "Edit daily rewards" : "Daily rewards");
            render(player);
        }

        private void render(Player player) {
            int next = daily.next(player.getUniqueId());
            boolean done = daily.claimedToday(player.getUniqueId());
            for (int day = 0; day < DAYS; day++) {
                String state = editing ? "Click to change" : day < next ? "Claimed"
                        : day > next ? "Not yet" : done ? "Come back tomorrow" : "Click to claim!";
                ItemStack stack = daily.preview(day, lines(daily.describe(day), state));
                if (!editing && day < next) {
                    stack = icon(Material.LIME_DYE, "Day " + (day + 1), daily.describe(day), state);
                } else if (!editing && day == next && !done) {
                    ItemMeta meta = stack.getItemMeta();
                    meta.setEnchantmentGlintOverride(true);
                    stack.setItemMeta(meta);
                }
                inventory.setItem(day, stack);
            }
        }

        @Override
        boolean adminOnly() {
            return editing;
        }

        @Override
        void click(Player player, int slot, ItemStack cursor) {
            if (slot >= DAYS) {
                return;
            }
            if (editing) {
                openNextTick(player, new DayMenu(plugin, daily, slot));
            } else if (slot == daily.next(player.getUniqueId())) {
                daily.claim(player);
                render(player);
            }
        }
    }

    private static final class DayMenu extends Menu {

        private final Daily daily;
        private final int day;

        DayMenu(SummonersPlugin plugin, Daily daily, int day) {
            super(plugin);
            this.daily = daily;
            this.day = day;
            createInventory(9, "Day " + (day + 1));
            render();
        }

        private void render() {
            inventory.setItem(0, daily.preview(day, lines("Now: " + daily.describe(day),
                    "Click an item in your inventory", "to give that stack instead.")));
            inventory.setItem(2, icon(Material.GOLD_INGOT, "Give coins", "Click, then type how many."));
            inventory.setItem(4, icon(Material.NAME_TAG, "Give a rank", "Click to go through your ranks."));
            inventory.setItem(8, icon(Material.ARROW, "Back"));
        }

        @Override
        boolean takesInventoryClicks() {
            return true;
        }

        @Override
        void shiftClick(Player player, ItemStack stack) {
            daily.reward(day, "item", Base64.getEncoder().encodeToString(stack.serializeAsBytes()));
            render();
        }

        @Override
        void click(Player player, int slot, ItemStack cursor) {
            if (slot == 2) {
                plugin.input().prompt(player, "how many coins", text -> {
                    String value = text.trim();
                    if (!value.matches("\\d{1,8}")) {
                        throw new IllegalArgumentException("Enter a whole number.");
                    }
                    daily.reward(day, "coins", Integer.parseInt(value));
                }, () -> new DayMenu(plugin, daily, day));
            } else if (slot == 4) {
                List<Rank> all = daily.ranks.ranks();
                if (all.isEmpty()) {
                    player.sendMessage(line("Make a rank first.", NamedTextColor.RED));
                    return;
                }
                int at = daily.type(day).equals("rank") ? all.indexOf(daily.rank(day)) : -1;
                daily.reward(day, "rank", all.get((at + 1) % all.size()).id.toString());
                render();
            } else if (slot == 8) {
                openNextTick(player, new DailyMenu(plugin, daily, player, true));
            }
        }
    }
}
