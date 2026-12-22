package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

public final class SummonersPlugin extends JavaPlugin {

    static final String PERMISSION = "summoners.admin";

    private Store store;
    private SummonerBlocks blocks;
    private SummonerEngine engine;
    private ChatInput input;

    @Override
    public void onEnable() {
        Store loaded = new Store(getDataFolder(), getLogger());
        try {
            loaded.load();
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Could not read data.yml. It has been left untouched; "
                    + "fix or restore it and restart.", e);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        store = loaded;
        blocks = new SummonerBlocks(this);
        engine = new SummonerEngine(this, store);
        input = new ChatInput(this);

        Bukkit.getPluginManager().registerEvents(engine, this);
        Bukkit.getPluginManager().registerEvents(new BlockListener(store, blocks), this);
        Bukkit.getPluginManager().registerEvents(new MenuListener(), this);
        Bukkit.getPluginManager().registerEvents(input, this);

        PluginCommand command = getCommand("summoner");
        SummonerCommand handler = new SummonerCommand(this);
        command.setExecutor(handler);
        command.setTabCompleter(handler);

        engine.trackLoaded();
        Bukkit.getScheduler().runTaskTimer(this, engine, 1L, 1L);
    }

    @Override
    public void onDisable() {
        if (store == null) {
            return;
        }
        // Without this, open menus would stay clickable with no listener protecting them.
        Bukkit.getOnlinePlayers().forEach(player -> {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) {
                player.closeInventory();
            }
        });
        engine.shutdown();
        store.save();
    }

    Store store() {
        return store;
    }

    SummonerBlocks blocks() {
        return blocks;
    }

    ChatInput input() {
        return input;
    }
}
