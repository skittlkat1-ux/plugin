package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Ruby crystal ores in three sizes. The crystals are block displays; what is hit and walked into is a cube of
 * invisible barriers of the same size. Barriers cannot be broken by the game, so the mining is counted here:
 * pickaxes by holding left click, drills by holding right click. A mined ore grows back. Run every few ticks.
 */
final class RubyOre implements Listener, Runnable {

    static final int STEP = 2;
    /** How long after the last swing or click a player still counts as mining. */
    private static final int HELD = 6;
    private static final Color GLOW = Color.fromRGB(0xFF1E50);

    private enum Size {
        // blocks each way, work to mine it, rubies, mining XP, blocks counted, seconds to grow back
        SMALL(1, 60, 2, 10, 1, 60),
        MEDIUM(2, 160, 8, 35, 8, 120),
        LARGE(3, 320, 24, 100, 27, 180);

        final int across;
        final int work;
        final int rubies;
        final int xp;
        final int counts;
        final int regrow;

        Size(int across, int work, int rubies, int xp, int counts, int regrow) {
            this.across = across;
            this.work = work;
            this.rubies = rubies;
            this.xp = xp;
            this.counts = counts;
            this.regrow = regrow;
        }
    }

    /** One display of the model, measured from the middle of the ore's floor. */
    private record Piece(Material block, Transformation shape, boolean rock) {
    }

    private static final Map<Size, List<Piece>> MODELS = new HashMap<>();

    static {
        for (Size size : Size.values()) {
            MODELS.put(size, model(size));
        }
    }

    private static final class Ore {
        String id;
        String world;
        /** The block with the lowest x, y and z. */
        int x;
        int y;
        int z;
        float yaw;
        Size size;
        /** When it grows back, or 0 while it is standing. */
        long readyAt;
        double progress;
        int minedAt;
        final List<BlockDisplay> shown = new ArrayList<>();
        /** Whether the displays show the whole ore or only the rubble left behind. */
        boolean whole;
    }

    private record Miner(Ore ore, int until) {
    }

    private final Economy economy;
    private final MiningGear mining;
    private final Enchants enchants;
    private final YamlFile file;
    private final Map<String, Ore> ores = new HashMap<>();
    private final Map<UUID, Miner> miners = new HashMap<>();

    RubyOre(SummonersPlugin plugin, Economy economy, MiningGear mining, Enchants enchants) {
        this.economy = economy;
        this.mining = mining;
        this.enchants = enchants;
        this.file = new YamlFile(plugin.getDataFolder(), "ores.yml", plugin.getLogger());
        try {
            file.load();
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException e) {
            plugin.getLogger().warning("Could not read ores.yml: " + e.getMessage());
        }
        ConfigurationSection all = file.yaml.getConfigurationSection("ores");
        if (all != null) {
            for (String id : all.getKeys(false)) {
                ConfigurationSection s = all.getConfigurationSection(id);
                Ore ore = new Ore();
                ore.id = id;
                ore.world = s.getString("world");
                ore.x = s.getInt("x");
                ore.y = s.getInt("y");
                ore.z = s.getInt("z");
                ore.yaw = (float) s.getDouble("yaw");
                ore.size = Size.valueOf(s.getString("size", "SMALL"));
                ore.readyAt = s.getLong("ready-at");
                ores.put(id, ore);
            }
        }
    }

    // The command.

    void command(Player player, String[] args) {
        if (!player.hasPermission(SummonersPlugin.PERMISSION)) {
            error(player, "Only admins can place ores.");
        } else if (args.length == 1 && args[0].equalsIgnoreCase("remove")) {
            removeNear(player);
        } else {
            for (Size size : Size.values()) {
                if (args.length == 1 && args[0].equalsIgnoreCase(size.name())) {
                    place(player, size);
                    return;
                }
            }
            error(player, "Use /ore <small|medium|large|remove>.");
        }
    }

    private static void error(Player player, String text) {
        player.sendMessage(Component.text(text, NamedTextColor.RED));
    }

    private void place(Player player, Size size) {
        Block floor = player.getTargetBlockExact(10);
        if (floor == null || player.getTargetBlockFace(10) != BlockFace.UP) {
            error(player, "Look at the top of a floor block within 10 blocks.");
            return;
        }
        Ore ore = new Ore();
        ore.id = Long.toString(System.currentTimeMillis(), 36);
        ore.world = floor.getWorld().getName();
        int back = size.across == 3 ? 1 : 0;
        ore.x = floor.getX() - back;
        ore.y = floor.getY() + 1;
        ore.z = floor.getZ() - back;
        ore.yaw = Math.round((player.getLocation().getYaw() + 180) / 90) * 90f;
        ore.size = size;
        if (blocks(ore).stream().anyMatch(block -> !block.getType().isAir())) {
            error(player, "There is not room: it needs " + size.across + "x" + size.across + "x" + size.across
                    + " of air.");
            return;
        }
        ores.put(ore.id, ore);
        stand(ore);
        save();
        player.sendMessage(Component.text("Placed a " + size.name().toLowerCase() + " ruby ore. /ore remove takes "
                + "away the nearest.", NamedTextColor.GREEN));
    }

    private void removeNear(Player player) {
        Ore nearest = null;
        double best = 8 * 8;
        for (Ore ore : ores.values()) {
            if (ore.world.equals(player.getWorld().getName())) {
                double far = centre(ore).distanceSquared(player.getLocation());
                if (far < best) {
                    best = far;
                    nearest = ore;
                }
            }
        }
        if (nearest == null) {
            error(player, "There is no ore within 8 blocks.");
            return;
        }
        delete(nearest);
        player.sendMessage(Component.text("Ore removed.", NamedTextColor.YELLOW));
    }

    private void delete(Ore ore) {
        clearBarriers(ore);
        hide(ore);
        ores.remove(ore.id);
        miners.values().removeIf(miner -> miner.ore() == ore);
        save();
    }

    private void save() {
        file.yaml.set("ores", null);
        for (Ore ore : ores.values()) {
            String path = "ores." + ore.id + ".";
            file.yaml.set(path + "world", ore.world);
            file.yaml.set(path + "x", ore.x);
            file.yaml.set(path + "y", ore.y);
            file.yaml.set(path + "z", ore.z);
            file.yaml.set(path + "yaw", (double) ore.yaw);
            file.yaml.set(path + "size", ore.size.name());
            file.yaml.set(path + "ready-at", ore.readyAt);
        }
        file.unsaved = true;
        file.save();
    }

    // The blocks and the model.

    private static List<Block> blocks(Ore ore) {
        World world = Bukkit.getWorld(ore.world);
        List<Block> found = new ArrayList<>();
        if (world != null) {
            for (int x = 0; x < ore.size.across; x++) {
                for (int y = 0; y < ore.size.across; y++) {
                    for (int z = 0; z < ore.size.across; z++) {
                        found.add(world.getBlockAt(ore.x + x, ore.y + y, ore.z + z));
                    }
                }
            }
        }
        return found;
    }

    private static Location centre(Ore ore) {
        double half = ore.size.across / 2.0;
        return new Location(Bukkit.getWorld(ore.world), ore.x + half, ore.y, ore.z + half, ore.yaw, 0);
    }

    private void stand(Ore ore) {
        blocks(ore).stream().filter(block -> block.getType().isAir())
                .forEach(block -> block.setType(Material.BARRIER, false));
        ore.readyAt = 0;
        ore.progress = 0;
        hide(ore);
    }

    private static void clearBarriers(Ore ore) {
        blocks(ore).stream().filter(block -> block.getType() == Material.BARRIER)
                .forEach(block -> block.setType(Material.AIR, false));
    }

    private static void hide(Ore ore) {
        ore.shown.forEach(BlockDisplay::remove);
        ore.shown.clear();
    }

    private static void show(Ore ore) {
        hide(ore);
        ore.whole = ore.readyAt == 0;
        Location at = centre(ore);
        for (Piece piece : MODELS.get(ore.size)) {
            if (!ore.whole && !piece.rock()) {
                continue;
            }
            ore.shown.add(at.getWorld().spawn(at, BlockDisplay.class, display -> {
                display.setPersistent(false);
                display.setBlock(piece.block().createBlockData());
                display.setTransformation(piece.shape());
                display.setInterpolationDuration(STEP);
                display.setTeleportDuration(STEP);
                if (!piece.rock()) {
                    // Crystals shimmer in the dark.
                    display.setBrightness(new Display.Brightness(13, 15));
                }
            }));
        }
    }

    void shutdown() {
        ores.values().forEach(RubyOre::hide);
    }

    // Mining.

    private Ore at(Block block) {
        if (block == null || block.getType() != Material.BARRIER) {
            return null;
        }
        for (Ore ore : ores.values()) {
            int dx = block.getX() - ore.x;
            int dy = block.getY() - ore.y;
            int dz = block.getZ() - ore.z;
            if (ore.world.equals(block.getWorld().getName()) && dx >= 0 && dx < ore.size.across && dy >= 0
                    && dy < ore.size.across && dz >= 0 && dz < ore.size.across) {
                return ore;
            }
        }
        return null;
    }

    private static boolean drill(ItemStack held) {
        if (!held.hasItemMeta()) {
            return false;
        }
        String id = held.getItemMeta().getPersistentDataContainer()
                .getOrDefault(Catalogue.ID_KEY, PersistentDataType.STRING, "");
        return id.startsWith("drill_") || id.startsWith("newdrill_");
    }

    private static boolean pickaxe(ItemStack held) {
        return held.getType().name().endsWith("_PICKAXE");
    }

    /** The game keeps swinging the arm for as long as left click is held on a block. */
    @EventHandler
    public void onSwing(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING || !pickaxe(held) || drill(held)) {
            return;
        }
        Ore ore = at(player.getTargetBlockExact(5));
        if (ore != null) {
            miners.put(player.getUniqueId(), new Miner(ore, Bukkit.getCurrentTick() + HELD));
        }
    }

    @EventHandler
    public void onDrill(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Ore ore = at(event.getClickedBlock());
        if (ore != null && drill(event.getPlayer().getInventory().getItemInMainHand())) {
            miners.put(event.getPlayer().getUniqueId(), new Miner(ore, Bukkit.getCurrentTick() + HELD));
        }
    }

    /** Only someone in creative can break a barrier, and breaking one takes the whole ore. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Ore ore = at(event.getBlock());
        if (ore != null) {
            event.setCancelled(true);
            if (event.getPlayer().hasPermission(SummonersPlugin.PERMISSION)) {
                Bukkit.getScheduler().runTask(SummonersPlugin.getPlugin(SummonersPlugin.class), () -> delete(ore));
            }
        }
    }

    /** How much work a player does on an ore each tick: 1 with a plain netherite pickaxe. */
    private double power(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        double tool = Bukkit.createBlockData(Material.STONE).getDestroySpeed(mining.harvestTool(player), true);
        double power = Math.max(1, tool / 9);
        AttributeInstance speed = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (speed != null) {
            // Added up by hand to leave out the lock a held drill puts on ordinary mining.
            double added = speed.getBaseValue();
            double scale = 1;
            double multiply = 1;
            for (AttributeModifier modifier : speed.getModifiers()) {
                if (modifier.getAmount() <= -1) {
                    continue;
                }
                switch (modifier.getOperation()) {
                    case ADD_NUMBER -> added += modifier.getAmount();
                    case ADD_SCALAR -> scale += modifier.getAmount();
                    case MULTIPLY_SCALAR_1 -> multiply *= 1 + modifier.getAmount();
                }
            }
            power *= Math.max(0.1, added * scale * multiply);
        }
        PotionEffect haste = player.getPotionEffect(PotionEffectType.HASTE);
        if (haste != null) {
            power *= 1 + 0.2 * (haste.getAmplifier() + 1);
        }
        return held.isEmpty() ? 0 : power;
    }

    @Override
    public void run() {
        int now = Bukkit.getCurrentTick();
        miners.entrySet().removeIf(entry -> {
            Player player = Bukkit.getPlayer(entry.getKey());
            Miner miner = entry.getValue();
            if (player == null || now > miner.until() || miner.ore().readyAt != 0
                    || player.getGameMode() == GameMode.CREATIVE
                    || !pickaxe(player.getInventory().getItemInMainHand())) {
                return true;
            }
            work(player, miner.ore(), now);
            return miner.ore().readyAt != 0;
        });
        for (Ore ore : ores.values()) {
            World world = Bukkit.getWorld(ore.world);
            if (world == null || !world.isChunkLoaded(ore.x >> 4, ore.z >> 4)) {
                hide(ore);
                continue;
            }
            if (ore.readyAt != 0 && System.currentTimeMillis() >= ore.readyAt && clear(ore)) {
                stand(ore);
                world.playSound(centre(ore), Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 1.5f, 0.6f);
                save();
            }
            if (ore.shown.isEmpty() || ore.whole != (ore.readyAt == 0)
                    || ore.shown.stream().anyMatch(display -> !display.isValid())) {
                show(ore);
            }
            if (ore.progress > 0 && now - ore.minedAt > 100) {
                ore.progress = 0;
            }
            if (ore.readyAt == 0 && now % 20 < STEP) {
                Location middle = centre(ore).add(0, ore.size.across * 0.6, 0);
                double spread = ore.size.across * 0.3;
                world.spawnParticle(Particle.DUST, middle, 2 * ore.size.across, spread, spread * 1.3, spread, 0,
                        new Particle.DustOptions(GLOW, 0.7f));
            }
        }
    }

    /** Whether nobody is standing where the ore would grow back. */
    private static boolean clear(Ore ore) {
        Location middle = centre(ore).add(0, ore.size.across / 2.0, 0);
        double reach = ore.size.across / 2.0 + 0.4;
        return middle.getWorld().getNearbyEntities(middle, reach, reach + 0.5, reach,
                entity -> entity instanceof Player).isEmpty();
    }

    private void work(Player player, Ore ore, int now) {
        ore.progress += power(player) * STEP;
        ore.minedAt = now;
        Location middle = centre(ore).add(0, ore.size.across * 0.5, 0);
        World world = middle.getWorld();
        if (now % 6 < STEP) {
            double spread = ore.size.across * 0.25;
            world.spawnParticle(Particle.BLOCK, middle, 12, spread, spread, spread,
                    Material.REDSTONE_BLOCK.createBlockData());
            world.playSound(middle, Sound.BLOCK_AMETHYST_BLOCK_HIT, 1, 0.7f);
        }
        // The crystals shudder as they are struck.
        Location shake = centre(ore);
        if (now % 4 < STEP) {
            shake.add(0.04, 0, 0.03);
        }
        ore.shown.forEach(display -> display.teleport(shake));
        double done = Math.min(1, ore.progress / ore.size.work);
        int bars = (int) (done * 10);
        Hud.xp(player, Component.text("Ruby ore ", NamedTextColor.RED)
                .append(Component.text("|".repeat(bars), NamedTextColor.GREEN))
                .append(Component.text("|".repeat(10 - bars), NamedTextColor.DARK_GRAY)));
        if (done >= 1) {
            mined(player, ore);
        }
    }

    private void mined(Player player, Ore ore) {
        Location middle = centre(ore).add(0, ore.size.across * 0.5, 0);
        World world = middle.getWorld();
        double spread = ore.size.across * 0.4;
        world.spawnParticle(Particle.BLOCK, middle, 60 * ore.size.across, spread, spread, spread,
                Material.REDSTONE_BLOCK.createBlockData());
        world.spawnParticle(Particle.DUST, middle, 40 * ore.size.across, spread, spread, spread, 0,
                new Particle.DustOptions(GLOW, 1.6f));
        world.playSound(middle, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 2, 0.5f);
        world.playSound(middle, Sound.BLOCK_DEEPSLATE_BREAK, 2, 0.6f);

        int amount = ore.size.rubies * mining.fortuneTimes(player);
        for (int left = amount; left > 0; left -= 64) {
            ItemStack rubies = ruby(Math.min(64, left));
            if (!Pouch.stash(player, rubies)) {
                player.getInventory().addItem(rubies).values()
                        .forEach(spare -> world.dropItemNaturally(player.getLocation(), spare));
            }
        }
        economy.countBlocks(player.getUniqueId(), ore.size.counts);
        economy.addMiningXp(player.getUniqueId(), ore.size.xp);
        enchants.prospect(player);

        ore.readyAt = System.currentTimeMillis() + ore.size.regrow * 1000L;
        ore.progress = 0;
        clearBarriers(ore);
        hide(ore);
        save();
    }

    /** A ruby, which /sell takes for 25 coins. */
    private static ItemStack ruby(int amount) {
        ItemStack stack = new ItemStack(Material.RED_DYE, amount);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Component.text("Ruby", NamedTextColor.RED, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Sells for 25 coins", NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(SummonerType.PRICE_KEY, PersistentDataType.INTEGER, 25);
        meta.setEnchantmentGlintOverride(true);
        stack.setItemMeta(meta);
        return stack;
    }

    // The model.

    private static List<Piece> model(Size size) {
        // x, z, height, width, lean sideways, lean forwards
        double[][] crystals = switch (size) {
            case SMALL -> new double[][] {{0, 0, 1.25, 0.32, 0, 0}, {-0.24, 0.1, 0.65, 0.2, 22, 8},
                    {0.25, 0.08, 0.75, 0.2, -24, 6}};
            case MEDIUM -> new double[][] {{-0.05, -0.05, 2.25, 0.55, 2, 0}, {-0.45, 0.12, 1.45, 0.38, 19, 5},
                    {0.48, -0.15, 1.75, 0.34, -12, -4}, {0.22, 0.38, 1.15, 0.36, -6, 14},
                    {0.6, 0.35, 0.95, 0.3, -32, 10}, {-0.72, 0.4, 0.55, 0.22, 30, 12},
                    {-0.18, 0.62, 0.62, 0.26, 10, 24}, {0.05, -0.55, 1.3, 0.3, 6, -16}};
            case LARGE -> new double[][] {{0, -0.1, 3.45, 0.82, 0, 0}, {-0.7, 0.15, 2.4, 0.55, 21, 4},
                    {0.6, -0.35, 2.55, 0.48, -12, -6}, {0.85, 0.35, 1.95, 0.58, -31, 8},
                    {0.05, 0.65, 1.8, 0.52, 3, 13}, {-1.1, 0.6, 1.2, 0.36, 30, 14},
                    {-0.6, 1.0, 0.85, 0.36, 12, 22}, {0.65, 1.0, 0.95, 0.34, -18, 24},
                    {1.2, 0.75, 0.65, 0.28, -32, 18}, {-0.35, -0.85, 2.0, 0.45, 12, -16},
                    {0.85, -0.85, 1.35, 0.36, -24, -18}};
        };
        List<Piece> pieces = new ArrayList<>();
        // A cube stood on one corner makes the point of a crystal.
        Quaternionf corner = new Quaternionf().rotationTo(new Vector3f(1, 1, 1).normalize(), new Vector3f(0, 1, 0));
        for (double[] c : crystals) {
            float height = (float) c[2] * 0.82f;
            float width = (float) c[3];
            Quaternionf lean = new Quaternionf().rotateZ((float) Math.toRadians(c[4]))
                    .rotateX((float) Math.toRadians(c[5]));
            Vector3f base = new Vector3f((float) c[0], 0.05f, (float) c[1]);
            Vector3f up = lean.transform(new Vector3f(0, 1, 0));
            Quaternionf turned = new Quaternionf(lean).rotateY((float) Math.toRadians(45));
            pieces.add(piece(Material.REDSTONE_BLOCK, new Vector3f(up).mul(height / 2).add(base), turned,
                    new Vector3f(width, height, width), false));
            // A lighter face running up one side.
            Vector3f face = turned.transform(new Vector3f(0, 0, width / 2));
            pieces.add(piece(Material.RED_CONCRETE, new Vector3f(up).mul(height / 2).add(base).add(face), turned,
                    new Vector3f(width * 0.55f, height * 0.94f, 0.02f), false));
            Quaternionf point = new Quaternionf(lean).mul(corner);
            pieces.add(piece(Material.RED_CONCRETE_POWDER, new Vector3f(up).mul(height).add(base), point,
                    new Vector3f(width * 0.8f), false));
        }
        // Dark rubble round the foot.
        Random random = new Random(size.ordinal() + 4);
        Material[] rocks = {Material.DEEPSLATE, Material.COBBLED_DEEPSLATE, Material.BLACKSTONE,
                Material.POLISHED_BLACKSTONE};
        int count = 6 + size.across * 5;
        for (int i = 0; i < count; i++) {
            double angle = i * Math.PI * 2 / count;
            double reach = size.across * (0.34 + random.nextDouble() * 0.12);
            float edge = (float) (0.18 + size.across * 0.07 + random.nextDouble() * 0.14);
            Quaternionf turn = new Quaternionf().rotateY((float) (random.nextDouble() * 3))
                    .rotateX((float) (random.nextDouble() * 0.5 - 0.25));
            pieces.add(piece(rocks[random.nextInt(rocks.length)],
                    new Vector3f((float) (Math.cos(angle) * reach), edge * 0.32f, (float) (Math.sin(angle) * reach)),
                    turn, new Vector3f(edge * 1.2f, edge * 0.8f, edge), true));
        }
        return pieces;
    }

    private static Piece piece(Material block, Vector3f middle, Quaternionf turn, Vector3f size, boolean rock) {
        Vector3f from = turn.transform(new Vector3f(size).mul(-0.5f)).add(middle);
        return new Piece(block, new Transformation(from, new Quaternionf(turn), size, new Quaternionf()), rock);
    }
}
