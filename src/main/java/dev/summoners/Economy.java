package dev.summoners;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.Statistic;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.io.File;
import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Coins, combat experience and blocks mined, saved to balances.yml, and the panel on the right of the screen. */
public final class Economy implements Listener {

    static final long MAX_COINS = 1_000_000_000_000L;

    /** Set on a mob to override the combat experience it is worth. */
    static final NamespacedKey COMBAT_XP_KEY = new NamespacedKey("summoners", "combat_xp");

    private static final String OBJECTIVE = "summoners_panel";

    private final File file;
    private final Logger logger;
    private final YamlConfiguration yaml = new YamlConfiguration();
    /** Stats change constantly, so they are saved periodically rather than every time. */
    private boolean unsaved;

    Economy(File folder, Logger logger) {
        this.file = new File(folder, "balances.yml");
        this.logger = logger;
    }

    /** Everything shown about one player. Playtime is in ticks. */
    record Stats(UUID id, String name, long coins, long playtime, long kills,
                 long combatXp, long miningXp, long craftingXp, long blocks) {
        /** The average of the combat, mining and crafting levels, rounded down. */
        long overall() {
            return (level(combatXp) + level(miningXp) + level(craftingXp)) / 3;
        }
    }

    /** Remembers a player's name and playtime so they can be ranked while offline. */
    private void record(OfflinePlayer player) {
        String name = player.getName();
        if (name != null) {
            yaml.set("names." + player.getUniqueId(), name);
            yaml.set("playtime." + player.getUniqueId(), (long) player.getStatistic(Statistic.PLAY_ONE_MINUTE));
            yaml.set("kills." + player.getUniqueId(), (long) player.getStatistic(Statistic.MOB_KILLS));
            unsaved = true;
        }
    }

    /** Adds players who joined before this was installed. */
    void recordMissing() {
        for (OfflinePlayer player : Bukkit.getOfflinePlayers()) {
            if (!yaml.contains("kills." + player.getUniqueId())) {
                record(player);
            }
        }
    }

    /** The ten highest players in a category. */
    List<Stats> top(Category category) {
        ConfigurationSection names = yaml.getConfigurationSection("names");
        if (names == null) {
            return List.of();
        }
        return names.getKeys(false).stream()
                .map(UUID::fromString)
                .map(id -> new Stats(id, yaml.getString("names." + id), balance(id),
                        yaml.getLong("playtime." + id),
                        yaml.getLong("kills." + id), combatXp(id), miningXp(id), craftingXp(id), blocksMined(id)))
                .sorted(Comparator.comparingLong(category.value).reversed()
                        .thenComparing(Stats::name))
                .limit(10)
                .toList();
    }

    void load() throws IOException, InvalidConfigurationException {
        if (file.exists()) {
            yaml.load(file);
        }
    }

    long balance(UUID player) {
        return yaml.getLong(player.toString(), 0);
    }

    long combatXp(UUID player) {
        return yaml.getLong("combatxp." + player, 0);
    }

    /** The combat experience killing this mob is worth. */
    static long combatReward(Mob mob) {
        Integer custom = mob.getPersistentDataContainer().get(COMBAT_XP_KEY, PersistentDataType.INTEGER);
        if (custom != null) {
            return custom;
        }
        AttributeInstance health = mob.getAttribute(Attribute.MAX_HEALTH);
        return health == null ? 1 : Math.clamp(Math.round(health.getValue()), 1, 500);
    }

    /** Extra experience from armour. Saved with the next regular save. */
    void addCombatXp(UUID player, long xp) {
        long before = combatXp(player);
        yaml.set("combatxp." + player, before + xp);
        unsaved = true;
        gained(player, "Combat", NamedTextColor.LIGHT_PURPLE, before, before + xp);
    }

    /** Blocks mined by some other way than breaking them, such as a custom ore. Call before adding their XP. */
    void countBlocks(UUID player, int blocks) {
        // Read first: someone with no mining XP yet starts from their block count.
        long xp = miningXp(player);
        yaml.set("miningxp." + player, xp);
        yaml.set("blocks." + player, blocksMined(player) + blocks);
        unsaved = true;
    }

    void addMiningXp(UUID player, long xp) {
        long before = miningXp(player);
        yaml.set("miningxp." + player, before + xp);
        unsaved = true;
        gained(player, "Mining", NamedTextColor.AQUA, before, before + xp);
    }

    private void trained(UUID id, String skill) {
        yaml.set("lastskill." + id, skill);
        unsaved = true;
    }

    /** Fills the experience bar with the skill the player trained last. */
    void showBar(Player player) {
        UUID id = player.getUniqueId();
        String skill = yaml.getString("lastskill." + id, "Combat");
        long xp = skill.equals("Mining") ? miningXp(id) : skill.equals("Crafting") ? craftingXp(id) : combatXp(id);
        long level = level(xp);
        float done = (float) (xp - xpForLevel(level)) / (xpForLevel(level + 1) - xpForLevel(level));
        done = Math.clamp(done, 0f, 0.999f);
        if (player.getLevel() != (int) level) {
            player.setLevel((int) level);
        }
        if (Math.abs(player.getExp() - done) > 0.001f) {
            player.setExp(done);
        }
    }

    /** Shows progress above the hotbar, and celebrates a new level. */
    private void gained(UUID id, String skill, NamedTextColor colour, long before, long after) {
        Player player = Bukkit.getPlayer(id);
        if (player == null || after <= before) {
            return;
        }
        trained(id, skill);
        long level = level(after);
        int filled = (int) ((after - xpForLevel(level)) * 10 / (xpForLevel(level + 1) - xpForLevel(level)));
        Hud.xp(player, Component.text(skill + " Lv " + level + " ", colour)
                .append(Component.text("\u25a0".repeat(filled), colour))
                .append(Component.text("\u25a0".repeat(10 - filled), NamedTextColor.DARK_GRAY))
                .append(Component.text(" " + progress(after) + " XP (+" + number(after - before) + ")",
                        NamedTextColor.WHITE)));
        if (level > level(before)) {
            player.showTitle(Title.title(Component.text("LEVEL UP!", NamedTextColor.GOLD, TextDecoration.BOLD),
                    Component.text(skill + " level " + level, colour)));
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            player.sendMessage(Component.text(skill + " level up! You are now level " + level + ".", colour));
        }
    }

    /** Sets total combat experience, for the admin commands. */
    void setCombatXp(UUID player, long xp) {
        yaml.set("combatxp." + player, Math.max(0, xp));
        unsaved = true;
        save();
        Player online = Bukkit.getPlayer(player);
        if (online != null) {
            update(online);
        }
    }

    /** Players from before mining levels start with one XP for each block they had mined. */
    long miningXp(UUID player) {
        return yaml.contains("miningxp." + player) ? yaml.getLong("miningxp." + player) : blocksMined(player);
    }

    long craftingXp(UUID player) {
        return yaml.getLong("craftingxp." + player, 0);
    }

    void addCraftingXp(UUID player, long xp) {
        long before = craftingXp(player);
        yaml.set("craftingxp." + player, before + xp);
        unsaved = true;
        gained(player, "Crafting", NamedTextColor.GREEN, before, before + xp);
    }

    /** Sets total crafting experience, for the admin commands. */
    void setCraftingXp(UUID player, long xp) {
        yaml.set("craftingxp." + player, Math.max(0, xp));
        unsaved = true;
        save();
        Player online = Bukkit.getPlayer(player);
        if (online != null) {
            update(online);
        }
    }

    long overallLevel(UUID player) {
        return (level(combatXp(player)) + level(miningXp(player)) + level(craftingXp(player))) / 3;
    }

    /** Sets total mining experience, for the admin commands. */
    void setMiningXp(UUID player, long xp) {
        yaml.set("miningxp." + player, Math.max(0, xp));
        unsaved = true;
        save();
        Player online = Bukkit.getPlayer(player);
        if (online != null) {
            update(online);
        }
    }

    long blocksMined(UUID player) {
        return yaml.getLong("blocks." + player, 0);
    }

    /** Total experience needed to reach a level: 100, 300, 600, 1000 and so on. */
    static long xpForLevel(long level) {
        return 50 * level * (level + 1);
    }

    static long level(long xp) {
        long level = 0;
        while (xp >= xpForLevel(level + 1)) {
            level++;
        }
        return level;
    }

    void add(UUID player, long coins) {
        set(player, balance(player) + coins);
    }

    void set(UUID player, long coins) {
        yaml.set(player.toString(), Math.clamp(coins, 0, MAX_COINS));
        unsaved = true;
        save();
        Player online = Bukkit.getPlayer(player);
        if (online != null) {
            update(online);
        }
    }

    void save() {
        if (!unsaved) {
            return;
        }
        try {
            yaml.save(file);
            unsaved = false;
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not save balances.yml", e);
        }
    }

    /** Creates the player's panel if needed and refreshes every line. */
    void update(Player player) {
        record(player);
        Scoreboard board = player.getScoreboard();
        Objective objective = board.getObjective(OBJECTIVE);
        if (objective == null) {
            board = Bukkit.getScoreboardManager().getNewScoreboard();
            objective = board.registerNewObjective(OBJECTIVE, Criteria.DUMMY,
                    Component.text("✦ SUMMONERS ✦", NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            objective.numberFormat(NumberFormat.blank());
            player.setScoreboard(board);
        }

        for (int old = 10; old <= 13; old++) {
            board.resetScores("line" + old);
        }
        Component divider = Component.text("                    ", NamedTextColor.DARK_GRAY)
                .decorate(TextDecoration.STRIKETHROUGH);
        line(objective, 9, divider);
        line(objective, 8, entry("☻", NamedTextColor.AQUA, "", player.getName()));
        line(objective, 7, Component.empty());
        line(objective, 6, entry("⛃", NamedTextColor.YELLOW, "Coins: ", number(balance(player.getUniqueId()))));
        line(objective, 5, entry("⌚", NamedTextColor.GREEN, "Playtime: ",
                formatTime(player.getStatistic(Statistic.PLAY_ONE_MINUTE))));
        line(objective, 4, entry("★", NamedTextColor.GOLD, "Level: ",
                String.valueOf(overallLevel(player.getUniqueId()))));
        line(objective, 3, entry("⚔", NamedTextColor.RED, "Mob kills: ",
                number(player.getStatistic(Statistic.MOB_KILLS))));
        line(objective, 2, entry("▣", NamedTextColor.GRAY, "Blocks mined: ",
                number(blocksMined(player.getUniqueId()))));
        line(objective, 1, divider);
    }

    /** How far through the current level this much experience is. */
    private static String progress(long xp) {
        long level = level(xp);
        return number(xp - xpForLevel(level)) + " / " + number(xpForLevel(level + 1) - xpForLevel(level));
    }

    private static Component entry(String icon, TextColor colour, String label, String value) {
        return Component.text(icon + " ", colour)
                .append(Component.text(label, NamedTextColor.GRAY))
                .append(Component.text(value, NamedTextColor.WHITE));
    }

    private static void line(Objective objective, int position, Component text) {
        Score score = objective.getScore("line" + position);
        score.setScore(position);
        score.customName(text);
    }

    static String number(long value) {
        return String.format(Locale.UK, "%,d", value);
    }

    /** Formats the playtime statistic, which counts ticks despite its name. */
    static String formatTime(long ticks) {
        long minutes = ticks / (20 * 60);
        long days = minutes / 1440;
        long hours = minutes / 60 % 24;
        if (days > 0) {
            return days + "d " + hours + "h";
        }
        return hours + "h " + minutes % 60 + "m";
    }

    void updateAll() {
        Bukkit.getOnlinePlayers().forEach(this::update);
    }

    void hide(Player player) {
        player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        update(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        record(event.getPlayer());
    }

    /** Tougher mobs are worth more: experience equals the mob's maximum health, up to 500. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        long gained = combatReward(mob);
        long before = combatXp(killer.getUniqueId());
        yaml.set("combatxp." + killer.getUniqueId(), before + gained);
        unsaved = true;
        gained(killer.getUniqueId(), "Combat", NamedTextColor.LIGHT_PURPLE, before, before + gained);
    }

    /** Counts blocks mined outside creative. Instantly broken things such as grass do not count. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMine(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() != GameMode.CREATIVE && event.getBlock().getType().getHardness() > 0) {
            UUID id = player.getUniqueId();
            // Read before the block count goes up, as that count is the starting value.
            long before = miningXp(id);
            Material type = event.getBlock().getType();
            // Ores are worth five times as much as other blocks.
            long gained = type.name().endsWith("_ORE") || type == Material.ANCIENT_DEBRIS ? 5 : 1;
            yaml.set("miningxp." + id, before + gained);
            yaml.set("blocks." + id, blocksMined(id) + 1);
            unsaved = true;
            gained(id, "Mining", NamedTextColor.AQUA, before, before + gained);
        }
    }
}
