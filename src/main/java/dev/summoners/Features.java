package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.function.BiConsumer;

/** Sets up the pouch, quests, parties, trading, settings, NPCs and the starter kit. */
final class Features {

    private final YamlFile pouchFile;
    private final YamlFile questFile;
    private final YamlFile dailyFile;
    Pouch pouch;
    Quests quests;
    private Trading trading;
    MoleGuide mole;
    private Enchanter enchanter;
    private GoblinTrader goblin;
    private Blacksmith blacksmith;

    Features(SummonersPlugin plugin) {
        pouchFile = new YamlFile(plugin.getDataFolder(), "pouch.yml", plugin.getLogger());
        questFile = new YamlFile(plugin.getDataFolder(), "quests.yml", plugin.getLogger());
        dailyFile = new YamlFile(plugin.getDataFolder(), "daily.yml", plugin.getLogger());
    }

    void load() throws IOException, InvalidConfigurationException {
        pouchFile.load();
        questFile.load();
        dailyFile.load();
    }

    void enable(SummonersPlugin plugin, Economy economy, RankStore ranks) {
        pouch = new Pouch(pouchFile);
        quests = new Quests(questFile, economy);
        trading = new Trading(plugin, economy);
        Parties parties = new Parties(economy);
        Npcs npcs = new Npcs(plugin);
        StarterKit kit = new StarterKit(plugin, ranks);
        Daily daily = new Daily(dailyFile, economy, ranks);
        Hub hub = new Hub(plugin);
        mole = new MoleGuide(plugin);
        register(plugin, "tutorial", mole::command);
        enchanter = new Enchanter(plugin);
        register(plugin, "enchanter", enchanter::command);
        Bukkit.getPluginManager().registerEvents(enchanter, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, enchanter, Enchanter.STEP, Enchanter.STEP);
        goblin = new GoblinTrader(plugin);
        register(plugin, "goblin", goblin::command);
        Bukkit.getPluginManager().registerEvents(goblin, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, goblin, Stall.STEP, Stall.STEP);
        blacksmith = new Blacksmith(plugin);
        register(plugin, "blacksmith", blacksmith::command);
        Bukkit.getPluginManager().registerEvents(blacksmith, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, blacksmith, Stall.STEP, Stall.STEP);
        Bukkit.getPluginManager().registerEvents(mole, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, mole, MoleGuide.STEP, MoleGuide.STEP);
        register(plugin, "menu", (player, args) -> hub.open(player));
        register(plugin, "daily", (player, args) -> {
            boolean edit = args.length == 1 && args[0].equalsIgnoreCase("edit")
                    && player.hasPermission(SummonersPlugin.PERMISSION);
            player.openInventory(new Daily.DailyMenu(plugin, daily, player, edit).getInventory());
        });
        for (org.bukkit.event.Listener listener : new org.bukkit.event.Listener[] {pouch, quests, trading, parties,
                npcs, kit, daily, hub, new Looks()}) {
            Bukkit.getPluginManager().registerEvents(listener, plugin);
        }
        register(plugin, "npc", (player, args) -> {
            if (player.hasPermission(SummonersPlugin.PERMISSION)) {
                npcs.command(player, args);
            }
        });
        register(plugin, "pouch", (player, args) ->
                player.openInventory(new Pouch.PouchMenu(plugin, pouch, player).getInventory()));
        register(plugin, "quests", (player, args) -> {
            boolean edit = args.length == 1 && args[0].equalsIgnoreCase("edit")
                    && player.hasPermission(SummonersPlugin.PERMISSION);
            player.openInventory(new Quests.QuestMenu(plugin, quests, player, edit).getInventory());
        });
        register(plugin, "party", parties::command);
        register(plugin, "trade", trading::command);
        register(plugin, "settings", (player, args) ->
                player.openInventory(new Settings.SettingsMenu(plugin, player).getInventory()));
        register(plugin, "starterkit", kit::command);
        Bukkit.getOnlinePlayers().forEach(player -> ranks.giveMember(player.getUniqueId()));
        Bukkit.getScheduler().runTaskTimer(plugin, Settings::refresh, 40L, 40L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::save, 1200L, 1200L);
    }

    private static void register(SummonersPlugin plugin, String name, BiConsumer<Player, String[]> action) {
        PluginCommand command = plugin.getCommand(name);
        command.setExecutor((sender, cmd, label, args) -> {
            if (sender instanceof Player player) {
                action.accept(player, args);
            } else {
                sender.sendMessage("Only players can use this command.");
            }
            return true;
        });
    }

    private void save() {
        pouchFile.save();
        questFile.save();
    }

    void disable() {
        if (trading != null) {
            trading.shutdown();
            mole.shutdown();
            enchanter.shutdown();
            goblin.shutdown();
            blacksmith.shutdown();
            save();
        }
    }
}
