package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public final class SummonersPlugin extends JavaPlugin {

    static final String PERMISSION = "summoners.admin";

    private Store store;
    private SummonerBlocks blocks;
    private SummonerEngine engine;
    private ChatInput input;
    private Economy economy;
    private CustomOres ores;
    private GearStore gearStore;
    private RankStore rankStore;
    private ArenaManager arenaManager;
    private MobSpawning mobSpawning;
    private Protection protection;
    private DamageSets damageSets;
    private Melee melee;
    private Hits hits;
    private Features features;
    private TankSets tankSets;
    private SpeedSets speedSets;
    /** What each admin is currently building in /gear. */
    private final Map<UUID, GearDraft> drafts = new HashMap<>();

    @Override
    public void onEnable() {
        Store loaded = new Store(getDataFolder(), getLogger());
        ArenaStore arenaStore = new ArenaStore(getDataFolder(), getLogger());
        WarpStore warpStore = new WarpStore(getDataFolder(), getLogger());
        AreaStore areaStore = new AreaStore(getDataFolder(), getLogger());
        SpawnStore spawnStore = new SpawnStore(getDataFolder(), getLogger());
        ShopStore shopStore = new ShopStore(getDataFolder(), getLogger());
        CraftStore craftStore = new CraftStore(getDataFolder(), getLogger());
        try {
            loaded.load();
            loaded.mergeSizedSummoners();
            economy = new Economy(getDataFolder(), getLogger());
            economy.load();
            gearStore = new GearStore(getDataFolder(), getLogger());
            gearStore.load();
            rankStore = new RankStore(getDataFolder(), getLogger());
            rankStore.load();
            arenaStore.load();
            warpStore.load();
            areaStore.load();
            spawnStore.load();
            shopStore.load();
            craftStore.load();
            features = new Features(this);
            features.load();
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Could not read data.yml, balances.yml, gear.yml, ranks.yml, arenas.yml, warps.yml, areas.yml, spawn.yml, shop.yml, crafting.yml, pouch.yml, quests.yml or daily.yml. They have been left untouched; "
                    + "fix or restore them and restart.", e);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        store = loaded;
        createMossGolem();
        createFlintjaw();
        createClaymother();
        createTinTinker();
        createGritmaw();
        createIronForeman();
        createPaleSpire();
        createDripfang();
        createRedcore();
        createNightglass();
        createHoarder();
        createDuelist();
        createBrute();
        createWarlord();
        createQueen();
        createHeart();
        raiseBossHealth();
        blocks = new SummonerBlocks(this);
        MobSpawning mobs = new MobSpawning(this, store);
        engine = new SummonerEngine(this, store, mobs);
        Bukkit.getPluginManager().registerEvents(mobs, this);
        Bukkit.getPluginManager().registerEvents(mobs.golem, this);
        Bukkit.getPluginManager().registerEvents(mobs.flintjaw, this);
        Bukkit.getPluginManager().registerEvents(mobs.claymother, this);
        Bukkit.getPluginManager().registerEvents(mobs.tinker, this);
        Bukkit.getPluginManager().registerEvents(mobs.gritmaw, this);
        Bukkit.getPluginManager().registerEvents(mobs.foreman, this);
        Bukkit.getPluginManager().registerEvents(mobs.spire, this);
        Bukkit.getPluginManager().registerEvents(mobs.dripfang, this);
        Bukkit.getPluginManager().registerEvents(mobs.redcore, this);
        Bukkit.getPluginManager().registerEvents(mobs.knight, this);
        Bukkit.getPluginManager().registerEvents(mobs.hoarder, this);
        Bukkit.getPluginManager().registerEvents(mobs.duelist, this);
        Bukkit.getPluginManager().registerEvents(mobs.brute, this);
        Bukkit.getPluginManager().registerEvents(mobs.warlord, this);
        Bukkit.getPluginManager().registerEvents(mobs.queen, this);
        Bukkit.getPluginManager().registerEvents(mobs.heart, this);
        Vitals vitals = new Vitals(economy);
        Bukkit.getPluginManager().registerEvents(vitals, this);
        Bukkit.getScheduler().runTaskTimer(this, vitals, 5L, 5L);
        VisibleCommand visible = new VisibleCommand(store);
        getCommand("visible").setExecutor(visible);
        Bukkit.getPluginManager().registerEvents(visible, this);
        Bukkit.getScheduler().runTaskTimer(this, visible, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.golem, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.flintjaw, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.claymother, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.tinker, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.gritmaw, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.foreman, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.spire, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.dripfang, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.redcore, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.knight, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.hoarder, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.duelist, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.brute, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.warlord, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.queen, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, mobs.heart, 1L, 1L);
        input = new ChatInput(this);

        Bukkit.getPluginManager().registerEvents(engine, this);
        BlockListener blockListener = new BlockListener(store, blocks);
        Bukkit.getPluginManager().registerEvents(blockListener, this);
        Toughness toughness = new Toughness(store);
        Bukkit.getPluginManager().registerEvents(toughness, this);
        Drilling drills = new Drilling(store, toughness);
        Bukkit.getPluginManager().registerEvents(drills, this);
        Bukkit.getScheduler().runTaskTimer(this, drills, 1L, 1L);
        Bukkit.getPluginManager().registerEvents(new MenuListener(), this);
        Bukkit.getPluginManager().registerEvents(input, this);

        PluginCommand command = getCommand("summoner");
        SummonerCommand handler = new SummonerCommand(this, false);
        SummonerCommand spawnerHandler = new SummonerCommand(this, true);
        getCommand("spawners").setExecutor(spawnerHandler);
        getCommand("spawners").setTabCompleter(spawnerHandler);
        command.setExecutor(handler);
        command.setTabCompleter(handler);

        SellMenu.Events sellEvents = new SellMenu.Events();
        Bukkit.getPluginManager().registerEvents(sellEvents, this);
        Bukkit.getPluginManager().registerEvents(economy, this);
        getCommand("sell").setExecutor((sender, cmd, label, args) -> {
            if (sender instanceof Player player) {
                if (args.length == 1 && args[0].equalsIgnoreCase("all")) {
                    SellMenu.sellAll(player, economy);
                } else {
                    player.openInventory(new SellMenu(this, economy).getInventory());
                }
            } else {
                sender.sendMessage("Only players can sell items.");
            }
            return true;
        });
        getCommand("sell").setTabCompleter((sender, cmd, label, args) ->
                args.length == 1 ? java.util.List.of("all") : java.util.List.of());
        PayCommand pay = new PayCommand(economy);
        getCommand("pay").setExecutor(pay);
        SpawnCommand spawn = new SpawnCommand(this, spawnStore);
        getCommand("spawn").setExecutor(spawn);
        getCommand("setspawn").setExecutor(spawn);
        Bukkit.getPluginManager().registerEvents(spawn, this);
        ShopCommand shop = new ShopCommand(this, shopStore, economy);
        getCommand("shop").setExecutor(shop);
        getCommand("shop").setTabCompleter(shop);
        CraftCommand crafting = new CraftCommand(this, craftStore, economy);
        getCommand("craft").setExecutor(crafting);
        getCommand("craft").setTabCompleter(crafting);
        getCommand("levels").setExecutor(crafting);
        getCommand("levels").setTabCompleter(crafting);
        CoinsCommand coins = new CoinsCommand(economy);
        getCommand("coins").setExecutor(coins);
        getCommand("coins").setTabCompleter(coins);
        // Refresh the panels every second and save pickup counts every minute.
        Bukkit.getScheduler().runTaskTimer(this, economy::updateAll, 1L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, economy::save, 1200L, 1200L);

        features.enable(this, economy, rankStore);
        economy.recordMissing();
        Holograms holograms = new Holograms(this, economy);
        LeaderboardCommand leaderboards = new LeaderboardCommand(this, economy, holograms);
        for (String name : new String[] {"leaderboard", "lead"}) {
            getCommand(name).setExecutor(leaderboards);
            getCommand(name).setTabCompleter(leaderboards);
        }
        Bukkit.getScheduler().runTaskTimer(this, holograms::updateAll, 20L, 100L);

        Bukkit.getScheduler().runTaskTimer(this, new TabList(rankStore, economy), 1L, 20L);
        RankDisplay rankDisplay = new RankDisplay(rankStore);
        Bukkit.getPluginManager().registerEvents(rankDisplay, this);
        Bukkit.getScheduler().runTaskTimer(this, rankDisplay, 5L, 20L);
        RankCommand rankCommand = new RankCommand(this);
        for (String name : new String[] {"rank", "ranks"}) {
            getCommand(name).setExecutor(rankCommand);
            getCommand(name).setTabCompleter(rankCommand);
        }

        GearListener gear = new GearListener(economy);
        Bukkit.getPluginManager().registerEvents(gear, this);
        Bukkit.getScheduler().runTaskTimer(this, gear, 10L, 10L);
        getCommand("gear").setExecutor((sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Only players can use this command.");
            } else if (player.hasPermission(PERMISSION)) {
                Menu menu = args.length == 1 && args[0].equalsIgnoreCase("saved")
                        ? new GearLibraryMenu(this, 0) : gearMenu(player);
                player.openInventory(menu.getInventory());
            }
            return true;
        });

        LevelCommand levels = new LevelCommand(economy);
        for (String name : new String[] {"level", "levelxp"}) {
            getCommand(name).setExecutor(levels);
            getCommand(name).setTabCompleter(levels);
        }

        Catalogue.build();
        ToolListener tools = new ToolListener(this);
        Bukkit.getPluginManager().registerEvents(tools, this);
        Bukkit.getScheduler().runTaskTimer(this, tools, 10L, 10L);
        Abilities abilities = new Abilities(this, economy, tools.drilling);
        Bukkit.getPluginManager().registerEvents(abilities, this);
        Bukkit.getScheduler().runTaskTimer(this, abilities, 10L, 10L);
        MiningGear mining = new MiningGear(this, store, economy, tools.drilling);
        blockListener.mining = mining;
        Bukkit.getPluginManager().registerEvents(mining, this);
        Bukkit.getScheduler().runTaskTimer(this, mining, 10L, 10L);
        damageSets = new DamageSets(this, economy);
        Bukkit.getPluginManager().registerEvents(damageSets, this);
        Bukkit.getScheduler().runTaskTimer(this, damageSets, 1L, 1L);
        speedSets = new SpeedSets(this, damageSets);
        Bukkit.getPluginManager().registerEvents(speedSets, this);
        Bukkit.getScheduler().runTaskTimer(this, speedSets, 1L, 1L);
        Bows bows = new Bows(damageSets);
        speedSets.bows = bows;
        Bukkit.getPluginManager().registerEvents(bows, this);
        Bukkit.getScheduler().runTaskTimer(this, bows, 1L, 1L);
        melee = new Melee(damageSets, economy, bows);
        Bukkit.getPluginManager().registerEvents(melee, this);
        Bukkit.getScheduler().runTaskTimer(this, melee, 1L, 1L);
        Bukkit.getPluginManager().registerEvents(new Impacts(damageSets), this);
        hits = new Hits(this, damageSets);
        Bukkit.getPluginManager().registerEvents(hits, this);
        getCommand("reforge").setExecutor((sender, cmd, label, args) -> {
            if (sender instanceof Player player) {
                player.openInventory(new ReforgeMenu(this, economy, player).getInventory());
            } else {
                sender.sendMessage("Only players can reforge.");
            }
            return true;
        });
        tankSets = new TankSets(damageSets);
        Bukkit.getPluginManager().registerEvents(tankSets, this);
        Bukkit.getScheduler().runTaskTimer(this, tankSets, 1L, 1L);
        getCommand("allgear").setExecutor((sender, cmd, label, args) -> {
            if (sender instanceof Player player && player.hasPermission(PERMISSION)) {
                player.openInventory(new AllGearMenu(this).getInventory());
            }
            return true;
        });

        arenaManager = new ArenaManager(this, arenaStore, economy, mobs);
        mobs.busy = arenaManager::fighting;
        Bukkit.getPluginManager().registerEvents(arenaManager, this);
        Bukkit.getScheduler().runTaskTimer(this, arenaManager, 10L, 10L);
        BossCommand boss = new BossCommand(this, arenaManager);
        getCommand("boss").setExecutor(boss);
        getCommand("boss").setTabCompleter(boss);
        ArenaCommand arena = new ArenaCommand(this, arenaManager);
        getCommand("arena").setExecutor(arena);
        getCommand("arena").setTabCompleter(arena);
        if (!arenaStore.all().isEmpty()) {
            // Loaded at startup so that anyone who was inside when the server stopped is found there.
            arenaManager.world();
        }

        mobSpawning = mobs;
        Bukkit.getScheduler().runTaskTimer(this, mobs::updateBars, 5L, 5L);
        Bukkit.getScheduler().runTaskTimer(this, mobs::updateAggression, 5L, 5L);

        Bukkit.getPluginManager().registerEvents(new Shards(), this);
        Enchants enchants = new Enchants(economy, store);
        ores = new CustomOres(this, economy, mining, enchants, store);
        mining.ores = ores;
        getCommand("ore").setExecutor((sender, cmd, label, args) -> {
            if (sender instanceof Player player) {
                ores.command(player, args);
            }
            return true;
        });
        Bukkit.getPluginManager().registerEvents(ores, this);
        Bukkit.getScheduler().runTaskTimer(this, ores, CustomOres.STEP, CustomOres.STEP);
        Bukkit.getPluginManager().registerEvents(enchants, this);
        Bukkit.getScheduler().runTaskTimer(this, enchants, 10L, 10L);
        Bukkit.getPluginManager().registerEvents(new Healing(this), this);
        Bukkit.getPluginManager().registerEvents(new Hunger(), this);
        Bukkit.getOnlinePlayers().forEach(Hunger::fill);
        Bukkit.getPluginManager().registerEvents(new EtableMenu.Events(), this);
        getCommand("etable").setExecutor((sender, cmd, label, args) -> {
            if (sender instanceof Player player) {
                player.openInventory(new EtableMenu(this, player).getInventory());
            } else {
                sender.sendMessage("Only players can use this command.");
            }
            return true;
        });

        WarpCommand warps = new WarpCommand(this, warpStore);
        getCommand("warp").setExecutor(warps);
        getCommand("warp").setTabCompleter(warps);

        protection = new Protection(store, rankStore);
        Bukkit.getPluginManager().registerEvents(protection, this);
        AreaListener areas = new AreaListener(areaStore, economy);
        Bukkit.getPluginManager().registerEvents(areas, this);
        Bukkit.getScheduler().runTaskTimer(this, areas, 10L, 5L);
        AreaCommand areaCommand = new AreaCommand(this, areas);
        getCommand("area").setExecutor(areaCommand);
        getCommand("area").setTabCompleter(areaCommand);

        engine.trackLoaded();
        Bukkit.getScheduler().runTaskTimer(this, store::saveIfUnsaved, 600L, 600L);
        mobs.trackLoaded();
        Bukkit.getScheduler().runTaskTimer(this, engine, 1L, 1L);
    }

    @Override
    public void onDisable() {
        if (store == null) {
            return;
        }
        if (arenaManager != null) {
            arenaManager.endAll(null);
        }
        // Without this, open menus would stay clickable with no listener protecting them.
        Bukkit.getOnlinePlayers().forEach(player -> {
            // Listeners no longer run while disabling, so hand back items in an open sell menu here.
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof SellMenu sell) {
                sell.close(player, false);
                player.closeInventory();
            }
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof EtableMenu table) {
                table.returnItem(player, false);
                player.closeInventory();
            }
            economy.hide(player);
            TabList.reset(player);
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) {
                player.closeInventory();
            }
        });
        engine.shutdown();
        if (ores != null) {
            ores.shutdown();
        }
        if (tankSets != null) {
            tankSets.shutdown();
        }
        if (features != null) {
            features.disable();
        }
        if (hits != null) {
            hits.shutdown();
        }
        if (melee != null) {
            melee.shutdown();
        }
        if (speedSets != null) {
            speedSets.shutdown();
        }
        if (damageSets != null) {
            damageSets.shutdown();
        }
        if (mobSpawning != null) {
            mobSpawning.removeBars();
            mobSpawning.golem.shutdown();
            mobSpawning.flintjaw.shutdown();
            mobSpawning.claymother.shutdown();
            mobSpawning.tinker.shutdown();
            mobSpawning.gritmaw.shutdown();
            mobSpawning.foreman.shutdown();
            mobSpawning.spire.shutdown();
            mobSpawning.dripfang.shutdown();
            mobSpawning.redcore.shutdown();
            mobSpawning.knight.shutdown();
            mobSpawning.hoarder.shutdown();
            mobSpawning.duelist.shutdown();
            mobSpawning.brute.shutdown();
            mobSpawning.warlord.shutdown();
            mobSpawning.queen.shutdown();
            mobSpawning.heart.shutdown();
        }
        economy.save();
        store.save();
    }

    /** Sets up the second boss's spawner the first time, like the golem's. */
    private void createFlintjaw() {
        if (store.byName(true, Flintjaw.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, Flintjaw.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 2000;
        type.size = 2.0;
        type.speed = 1.1;
        type.sight = 32;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.BLACKSTONE;
        type.customName = "Flintjaw";
        type.colour = "#9E9E9E";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the third boss's spawner the first time, like the golem's. */
    private void createClaymother() {
        if (store.byName(true, Claymother.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, Claymother.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 3000;
        type.size = 2.5;
        type.speed = 0.8;
        type.sight = 32;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.PACKED_MUD;
        type.customName = "The Claymother";
        type.colour = "#B07D6B";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the fourth boss's spawner the first time, like the golem's. */
    private void createTinTinker() {
        if (store.byName(true, TinTinker.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, TinTinker.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 4000;
        type.size = 2.5;
        type.speed = 0.9;
        type.sight = 32;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.IRON_BLOCK;
        type.customName = "Tin Tinker";
        type.colour = "#808C7E";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the fifth boss's spawner the first time, like the golem's. */
    private void createGritmaw() {
        if (store.byName(true, Gritmaw.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, Gritmaw.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 5000;
        type.size = 2.7;
        type.speed = 0.85;
        type.sight = 32;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.COBBLED_DEEPSLATE;
        type.customName = "Gritmaw";
        type.colour = "#9E7E78";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the sixth boss's spawner the first time, like the golem's. */
    private void createIronForeman() {
        if (store.byName(true, IronForeman.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, IronForeman.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 6000;
        type.size = 2.5;
        type.speed = 0.85;
        type.sight = 32;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.DEEPSLATE_TILES;
        type.customName = "The Iron Foreman";
        type.colour = "#A070D0";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the seventh boss's spawner the first time, like the golem's. */
    private void createPaleSpire() {
        if (store.byName(true, PaleSpire.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, PaleSpire.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 7000;
        type.size = 2.5;
        type.speed = 0.7;
        type.sight = 32;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.QUARTZ_BLOCK;
        type.customName = "The Pale Spire";
        type.colour = "#E0D6F0";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the eighth boss's spawner the first time, like the golem's. */
    private void createDripfang() {
        if (store.byName(true, Dripfang.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, Dripfang.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 7500;
        type.size = 2.0;
        type.speed = 0.8;
        type.sight = 32;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.DRIPSTONE_BLOCK;
        type.customName = "Dripfang";
        type.colour = "#B89A8A";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the ninth boss's spawner the first time, like the golem's. */
    private void createRedcore() {
        if (store.byName(true, RedcoreEngine.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, RedcoreEngine.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 8750;
        type.size = 5.0;
        type.speed = 0.7;
        type.sight = 40;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.REDSTONE_BLOCK;
        type.customName = "The Redcore Engine";
        type.colour = "#FF3B4A";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the tenth boss's spawner the first time, like the golem's. */
    private void createNightglass() {
        if (store.byName(true, NightglassKnight.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, NightglassKnight.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 10000;
        type.size = 3.0;
        type.speed = 1.0;
        type.sight = 36;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.CRYING_OBSIDIAN;
        type.customName = "Nightglass Knight";
        type.colour = "#B060FF";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the eleventh boss's spawner the first time, like the golem's. */
    private void createHoarder() {
        if (store.byName(true, EmeraldHoarder.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, EmeraldHoarder.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 11250;
        type.size = 3.0;
        type.speed = 0.7;
        type.sight = 36;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.EMERALD_BLOCK;
        type.customName = "The Emerald Hoarder";
        type.colour = "#2EE68A";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the twelfth boss's spawner the first time, like the golem's. */
    private void createDuelist() {
        if (store.byName(true, CrimsonDuelist.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, CrimsonDuelist.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 12500;
        type.size = 2.8;
        type.speed = 1.15;
        type.sight = 36;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.REDSTONE_BLOCK;
        type.customName = "The Crimson Duelist";
        type.colour = "#FF1F5A";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the thirteenth boss's spawner the first time, like the golem's. */
    private void createBrute() {
        if (store.byName(true, CinderBrute.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, CinderBrute.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 13750;
        type.size = 3.5;
        type.speed = 0.8;
        type.sight = 36;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.MAGMA_BLOCK;
        type.customName = "The Cinder Brute";
        type.colour = "#FF6A1F";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the fourteenth boss's spawner the first time, like the golem's. */
    private void createWarlord() {
        if (store.byName(true, AshenWarlord.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, AshenWarlord.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 15000;
        type.size = 3.9;
        type.speed = 0.75;
        type.sight = 36;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.CHISELED_DEEPSLATE;
        type.customName = "The Ashen Warlord";
        type.colour = "#D6452C";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the fifteenth boss's spawner the first time, like the golem's. */
    private void createQueen() {
        if (store.byName(true, HollowQueen.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, HollowQueen.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 16250;
        type.size = 4.0;
        type.speed = 0.7;
        type.sight = 40;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.AMETHYST_BLOCK;
        type.customName = "Queen of the Hollow";
        type.colour = "#E04BD8";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Gives bosses set up by an older version their new health, leaving any an admin has changed. */
    private void raiseBossHealth() {
        raiseHealth(MossGolem.NAME, 400, 1000);
        raiseHealth(Flintjaw.NAME, 800, 2000);
        raiseHealth(Claymother.NAME, 1200, 3000);
        raiseHealth(TinTinker.NAME, 1600, 4000);
        raiseHealth(Gritmaw.NAME, 2000, 5000);
        raiseHealth(IronForeman.NAME, 2400, 6000);
        raiseHealth(PaleSpire.NAME, 2800, 7000);
        raiseHealth(Dripfang.NAME, 3000, 7500);
        raiseHealth(RedcoreEngine.NAME, 3500, 8750);
        raiseHealth(NightglassKnight.NAME, 4000, 10000);
        raiseHealth(EmeraldHoarder.NAME, 4500, 11250);
        raiseHealth(CrimsonDuelist.NAME, 5000, 12500);
        raiseHealth(CinderBrute.NAME, 5500, 13750);
        raiseHealth(AshenWarlord.NAME, 6000, 15000);
        raiseHealth(HollowQueen.NAME, 6500, 16250);
        raiseHealth(MountainHeart.NAME, 8000, 20000);
    }

    private void raiseHealth(String name, int old, int raised) {
        SummonerType type = store.byName(true, name);
        if (type != null && type.health == old) {
            type.health = raised;
            store.save();
        }
    }

    /** Sets up the last boss's spawner the first time, like the golem's. */
    private void createHeart() {
        if (store.byName(true, MountainHeart.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, MountainHeart.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 20000;
        type.size = 5.5;
        type.speed = 0.65;
        type.sight = 48;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.DIAMOND_BLOCK;
        type.customName = "Heart of the Mountain";
        type.colour = "#2FE0D0";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** Sets up the test boss's spawner the first time, so it only has to be given out and placed. */
    private void createMossGolem() {
        if (store.byName(true, MossGolem.NAME) != null) {
            return;
        }
        SummonerType type = store.create(true, MossGolem.NAME);
        type.mob = org.bukkit.entity.EntityType.HUSK;
        type.health = 1000;
        type.size = 2.2;
        type.speed = 0.9;
        type.sight = 32;
        type.maxMobs = 1;
        type.interval = 30;
        type.block = org.bukkit.Material.MOSS_BLOCK;
        type.customName = "Moss Golem";
        type.colour = "#4CAF50";
        type.bold = true;
        type.bossBar = true;
        type.aggressive = true;
        store.save();
    }

    /** The creator showing what this player was last working on. */
    GearMenu gearMenu(Player player) {
        return new GearMenu(this, drafts.computeIfAbsent(player.getUniqueId(), id -> new GearDraft()));
    }

    /** Takes a new player to fight this boss. False if no arena has it. */
    boolean fightTutorialBoss(Player player, String boss) {
        Arena arena = arenaManager == null ? null : arenaManager.withBoss(boss);
        if (arena == null) {
            return false;
        }
        arenaManager.start(player, arena, true);
        return true;
    }

    Features features() {
        return features;
    }

    RankStore rankStore() {
        return rankStore;
    }

    GearStore gearStore() {
        return gearStore;
    }

    /** Throws away a player's draft and returns a menu for a fresh one. */
    GearMenu newGearMenu(Player player) {
        GearDraft draft = new GearDraft();
        drafts.put(player.getUniqueId(), draft);
        return new GearMenu(this, draft);
    }

    Protection protection() {
        return protection;
    }

    Economy economy() {
        return economy;
    }

    Store store() {
        return store;
    }

    CustomOres ores() {
        return ores;
    }

    SummonerBlocks blocks() {
        return blocks;
    }

    ChatInput input() {
        return input;
    }
}
