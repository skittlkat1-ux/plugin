package dev.summoners;

import org.bukkit.util.Transformation;
import org.joml.Vector3f;
import org.joml.Quaternionf;
import org.bukkit.util.Vector;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.BoundingBox;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.NamespacedKey;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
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
import org.bukkit.entity.ExperienceOrb;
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

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import dev.summoners.OreModels.Piece;
import dev.summoners.OreModels.Size;

/**
 * The custom ores of {@link OreKind}, in three sizes. The model is block displays; what is hit and walked into is a cube of
 * invisible barriers of the same size. Barriers cannot be broken by the game, so the mining is counted here:
 * pickaxes by holding left click, drills by holding right click. A mined ore grows back. Run every few ticks.
 */
final class CustomOres implements Listener, Runnable {

    static final int STEP = 2;
    /** How long after the last swing or click a player still counts as mining. */
    private static final int HELD = 6;

    private static final Map<OreKind, Map<Size, List<Piece>>> MODELS = new EnumMap<>(OreKind.class);

    static {
        for (OreKind kind : OreKind.values()) {
            Map<Size, List<Piece>> sizes = new EnumMap<>(Size.class);
            for (Size size : Size.values()) {
                sizes.put(size, OreModels.build(kind, size));
            }
            MODELS.put(kind, sizes);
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
        /** The way the ore grows out: up from a floor, down from a ceiling, or sideways from a wall. */
        BlockFace face = BlockFace.UP;
        /** The summoner whose settings it keeps, for one placed from a summoner block. */
        UUID type;
        OreKind kind;
        Size size;
        /** The summoner block that grew it, or null for one placed with /ore. */
        BlockKey owner;
        /** Made to break at once, for double drops, by the Amber set. */
        boolean crystallised;
        /** True once old, taller barriers have been cleared. */
        boolean trimmed;
        /** True once a summoner's ore has been mined away. */
        boolean gone;
        /** When it grows back, or 0 while it is standing. */
        long readyAt;
        double progress;
        int minedAt;
        final List<BlockDisplay> shown = new ArrayList<>();
        /** Whether the displays show the whole ore or only the rubble left behind. */
        boolean whole;

        /** How many blocks it takes up along each axis. */
        int spanX() {
            return face.getModX() != 0 ? size.high : size.across;
        }

        int spanY() {
            return face.getModY() != 0 ? size.high : size.across;
        }

        int spanZ() {
            return face.getModZ() != 0 ? size.high : size.across;
        }
    }

    private record Miner(Ore ore, int until) {
    }

    private final SummonersPlugin plugin;
    private final Economy economy;
    private final MiningGear mining;
    private final Enchants enchants;
    private final YamlFile file;
    private final Store store;
    private final Map<String, Ore> ores = new HashMap<>();
    private final Map<UUID, Miner> miners = new HashMap<>();

    CustomOres(SummonersPlugin plugin, Economy economy, MiningGear mining, Enchants enchants, Store store) {
        this.plugin = plugin;
        this.store = store;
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
                ore.face = BlockFace.valueOf(s.getString("face", "UP"));
                String type = s.getString("type");
                ore.type = type == null ? null : UUID.fromString(type);
                // Ores saved before there were kinds are all ruby.
                ore.kind = OreKind.valueOf(s.getString("kind", "RUBY"));
                ore.size = Size.valueOf(s.getString("size", "SMALL"));
                ore.readyAt = s.getLong("ready-at");
                String owner = s.getString("owner");
                if (owner != null) {
                    String[] parts = owner.split(",");
                    ore.owner = new BlockKey(UUID.fromString(parts[0]), Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                }
                ores.put(id, ore);
            }
        }
    }

    // The command.

    void command(Player player, String[] args) {
        if (!player.hasPermission(SummonersPlugin.PERMISSION)) {
            error(player, "Only admins can place ores.");
        } else if (args.length == 1 && args[0].equalsIgnoreCase("wand")) {
            player.getInventory().addItem(wand()).values()
                    .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
            player.sendMessage(Component.text("Right-click an ore with the wand to remove it.", NamedTextColor.GREEN));
        } else if (args.length == 1 && args[0].equalsIgnoreCase("remove")) {
            removeNear(player);
        } else {
            for (OreKind kind : OreKind.values()) {
                for (Size size : Size.values()) {
                    if (args.length == 2 && args[0].equalsIgnoreCase(kind.name())
                            && args[1].equalsIgnoreCase(size.name())) {
                        place(player, kind, size);
                        return;
                    }
                }
            }
            String kinds = Arrays.stream(OreKind.values()).map(kind -> kind.name().toLowerCase())
                    .collect(Collectors.joining("|"));
            error(player, "Use /ore <" + kinds + "> <small|medium|large>, /ore wand or /ore remove.");
        }
    }

    private static void error(Player player, String text) {
        player.sendMessage(Component.text(text, NamedTextColor.RED));
    }

    private void place(Player player, OreKind kind, Size size) {
        Block target = player.getTargetBlockExact(10);
        BlockFace face = player.getTargetBlockFace(10);
        if (target == null || face == null || !face.isCartesian()) {
            error(player, "Look at a floor, wall or ceiling within 10 blocks.");
        } else if (!put(player, target.getRelative(face), face, kind, size, null)) {
            error(player, noRoom(size));
        } else {
            player.sendMessage(Component.text("Placed " + kind.title.toLowerCase() + " ("
                    + size.name().toLowerCase() + ").", NamedTextColor.GREEN));
        }
    }

    private static String noRoom(Size size) {
        return "There is not room: it needs " + size.across + "x" + size.across + " of clear surface, "
                + size.high + " deep, with nobody standing there.";
    }

    /**
     * Puts an ore on a surface, starting at the block of air against it and sliding sideways if that is what
     * it takes to fit. The face is the way out from the surface.
     */
    private boolean put(Player player, Block at, BlockFace face, OreKind kind, Size size, SummonerType type) {
        Ore ore = new Ore();
        ore.world = at.getWorld().getName();
        ore.face = face;
        ore.kind = kind;
        ore.size = size;
        ore.type = type == null ? null : type.id;
        ore.yaw = face.getModY() == 0 ? 0 : Math.round((player.getLocation().getYaw() + 180) / 90) * 90f;
        int[] slides = size.across == 1 ? new int[] {0} : size.across == 2 ? new int[] {0, -1}
                : new int[] {-1, 0, -2};
        int deep = size.high - 1;
        for (int first : slides) {
            for (int second : slides) {
                // The two directions along the surface take the slides; the third grows out of it.
                ore.x = at.getX() + (face.getModX() != 0 ? Math.min(0, face.getModX() * deep) : first);
                ore.y = at.getY() + (face.getModY() != 0 ? Math.min(0, face.getModY() * deep)
                        : face.getModX() != 0 ? first : second);
                ore.z = at.getZ() + (face.getModZ() != 0 ? Math.min(0, face.getModZ() * deep) : second);
                if (blocks(ore).stream().allMatch(block -> block.getType().isAir()) && clear(ore)) {
                    ore.id = Long.toString(System.currentTimeMillis(), 36) + "-" + ore.x + "-" + ore.y + "-" + ore.z;
                    ores.put(ore.id, ore);
                    stand(ore);
                    at.getWorld().playSound(middle(ore), Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 1.5f, 0.6f);
                    save();
                    return true;
                }
            }
        }
        return false;
    }

    /** An ore summoner block turns into its ore, facing out from whatever it was placed against. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        UUID id = plugin.blocks().typeId(event.getItemInHand());
        SummonerType type = id == null ? null : store.byId(id);
        if (type == null || !type.growsOre()) {
            return;
        }
        Player player = event.getPlayer();
        Block block = event.getBlockPlaced();
        BlockFace clicked = event.getBlockAgainst().getFace(block);
        BlockFace face = clicked == null || !clicked.isCartesian() ? BlockFace.UP : clicked;
        int only = plugin.blocks().size(event.getItemInHand());
        ItemStack back = event.getItemInHand().asOne();
        Material placed = block.getType();
        // A tick later, once the server has finished placing the block.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (block.getType() != placed) {
                return;
            }
            block.setType(Material.AIR);
            Size size = Size.values()[only == 0 ? pick(type.oreSizes) : only - 1];
            if (!put(player, block, face, type.ore, size, type)) {
                error(player, noRoom(size));
                if (player.getGameMode() != GameMode.CREATIVE) {
                    player.getInventory().addItem(back).values()
                            .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
                }
            }
        });
    }

    /** A size picked by the summoner's mix: 0 small, 1 medium, 2 large. */
    private static int pick(int[] weights) {
        int roll = ThreadLocalRandom.current().nextInt(Math.max(1, weights[0] + weights[1] + weights[2]));
        return roll < weights[0] ? 0 : roll < weights[0] + weights[1] ? 1 : 2;
    }

    // The wand.

    private ItemStack wand() {
        ItemStack stack = new ItemStack(Material.BREEZE_ROD);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Component.text("Ore Wand", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Right-click an ore to remove it.", NamedTextColor.GRAY)));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "ore-wand"), PersistentDataType.BOOLEAN, true);
        stack.setItemMeta(meta);
        return stack;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onWand(PlayerInteractEvent event) {
        ItemStack held = event.getItem();
        if (event.getHand() != EquipmentSlot.HAND || !event.getAction().isRightClick() || held == null
                || !held.hasItemMeta() || !held.getItemMeta().getPersistentDataContainer()
                        .has(new NamespacedKey(plugin, "ore-wand"), PersistentDataType.BOOLEAN)) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!player.hasPermission(SummonersPlugin.PERMISSION)) {
            return;
        }
        // Looked for along the line of sight, so ores still growing back can be removed too.
        Vector eye = player.getEyeLocation().toVector();
        Vector way = player.getEyeLocation().getDirection();
        Ore found = null;
        double best = Double.MAX_VALUE;
        for (Ore ore : ores.values()) {
            if (!ore.world.equals(player.getWorld().getName())) {
                continue;
            }
            RayTraceResult hit = box(ore).rayTrace(eye, way, 8);
            if (hit != null && hit.getHitPosition().distanceSquared(eye) < best) {
                best = hit.getHitPosition().distanceSquared(eye);
                found = ore;
            }
        }
        if (found == null) {
            return;
        }
        // One grown by an old summoner block takes the block with it, or it would only grow again.
        if (found.owner != null && store.placed.remove(found.owner) != null) {
            store.save();
            World world = Bukkit.getWorld(found.owner.world());
            if (world != null) {
                world.getBlockAt(found.owner.x(), found.owner.y(), found.owner.z()).setType(Material.AIR);
            }
        }
        delete(found);
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1, 0.8f);
        player.sendMessage(Component.text("Ore removed.", NamedTextColor.YELLOW));
    }

    private static BoundingBox box(Ore ore) {
        return new BoundingBox(ore.x, ore.y, ore.z, ore.x + ore.spanX(), ore.y + ore.spanY(), ore.z + ore.spanZ());
    }

    // Summoners.

    boolean has(BlockKey owner) {
        return ores.values().stream().anyMatch(ore -> owner.equals(ore.owner));
    }

    /** Grows a summoner's next ore at its offset: a size picked by chance, or a smaller one if that does not fit. */
    boolean grow(Block source, SummonerType type, int only) {
        World world = source.getWorld();
        int x = source.getX() + type.offsetX;
        int y = source.getY() + type.offsetY;
        int z = source.getZ() + type.offsetZ;
        if (y < world.getMinHeight() || y + 3 >= world.getMaxHeight() || !world.isChunkLoaded(x >> 4, z >> 4)) {
            return false;
        }
        // A block given in one size grows only that; otherwise the summoner's mix decides.
        int[] weights = only == 0 ? type.oreSizes : new int[] {only == 1 ? 1 : 0, only == 2 ? 1 : 0, only == 3 ? 1 : 0};
        int picked = pick(weights);
        for (int i = picked; i >= 0; i--) {
            if (weights[i] == 0) {
                continue;
            }
            Size size = Size.values()[i];
            Ore ore = new Ore();
            ore.world = world.getName();
            int back = size.across == 3 ? 1 : 0;
            ore.x = x - back;
            ore.y = y;
            ore.z = z - back;
            ore.yaw = ThreadLocalRandom.current().nextInt(4) * 90f;
            ore.kind = type.ore;
            ore.size = size;
            ore.owner = BlockKey.of(source);
            // Never over a block, and never around a player, who would be stuck inside it.
            if (blocks(ore).stream().allMatch(block -> block.getType().isAir()) && clear(ore)) {
                ore.id = Long.toString(System.currentTimeMillis(), 36) + "-" + ore.x + "-" + ore.y + "-" + ore.z;
                ores.put(ore.id, ore);
                stand(ore);
                world.playSound(middle(ore), Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 1.5f, 0.6f);
                save();
                return true;
            }
        }
        return false;
    }

    /** The settings of the summoner that grew an ore, or null. */
    private SummonerType type(Ore ore) {
        if (ore.type != null) {
            return store.byId(ore.type);
        }
        PlacedSummoner placed = ore.owner == null ? null : store.placed.get(ore.owner);
        return placed == null ? null : store.byId(placed.typeId);
    }

    // For the mining armour sets and drills.

    /** Standing ores within this many blocks of a box of blocks. */
    private List<Ore> around(String world, int x, int y, int z, int across, int reach) {
        return ores.values().stream().filter(ore -> ore.readyAt == 0 && ore.world.equals(world)
                && ore.x <= x + across - 1 + reach && ore.x + ore.spanX() - 1 >= x - reach
                && ore.y <= y + across - 1 + reach && ore.y + ore.spanY() - 1 >= y - reach
                && ore.z <= z + across - 1 + reach && ore.z + ore.spanZ() - 1 >= z - reach).toList();
    }

    private List<Ore> around(Block block, int reach) {
        return around(block.getWorld().getName(), block.getX(), block.getY(), block.getZ(), 1, reach);
    }

    /** Breaks every ore in reach of a block, for the right-click abilities. */
    void breakAround(Player player, Block block, int reach, int times, long coins) {
        breakLater(player, around(block, reach), times, coins);
    }

    /** Mines ores for the player on the next tick. They set off no further area abilities. */
    private void breakLater(Player player, List<Ore> found, int times, long coins) {
        if (found.isEmpty()) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Ore ore : found) {
                if (player.isOnline() && !player.isDead() && ores.get(ore.id) == ore && ore.readyAt == 0) {
                    mined(player, ore, true, times, coins);
                }
            }
        });
    }

    private void removeNear(Player player) {
        Ore nearest = null;
        double best = 8 * 8;
        for (Ore ore : ores.values()) {
            if (ore.world.equals(player.getWorld().getName())) {
                double far = middle(ore).distanceSquared(player.getLocation());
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
        ore.gone = true;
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
            file.yaml.set(path + "face", ore.face.name());
            file.yaml.set(path + "type", ore.type == null ? null : ore.type.toString());
            file.yaml.set(path + "kind", ore.kind.name());
            file.yaml.set(path + "size", ore.size.name());
            file.yaml.set(path + "ready-at", ore.readyAt);
            if (ore.owner != null) {
                file.yaml.set(path + "owner", ore.owner.world() + "," + ore.owner.x() + "," + ore.owner.y() + ","
                        + ore.owner.z());
            }
        }
        file.unsaved = true;
        file.save();
    }

    // The blocks and the model.

    private static List<Block> blocks(Ore ore) {
        World world = Bukkit.getWorld(ore.world);
        List<Block> found = new ArrayList<>();
        if (world != null) {
            for (int x = 0; x < ore.spanX(); x++) {
                for (int y = 0; y < ore.spanY(); y++) {
                    for (int z = 0; z < ore.spanZ(); z++) {
                        found.add(world.getBlockAt(ore.x + x, ore.y + y, ore.z + z));
                    }
                }
            }
        }
        return found;
    }

    /** The middle of the side against the surface, where the model's displays stand. */
    private static Location anchor(Ore ore) {
        double x = ore.x + ore.spanX() / 2.0 - ore.face.getModX() * ore.spanX() / 2.0;
        double y = ore.y + ore.spanY() / 2.0 - ore.face.getModY() * ore.spanY() / 2.0;
        double z = ore.z + ore.spanZ() / 2.0 - ore.face.getModZ() * ore.spanZ() / 2.0;
        return new Location(Bukkit.getWorld(ore.world), x, y, z, ore.yaw, 0);
    }

    private static Location middle(Ore ore) {
        return new Location(Bukkit.getWorld(ore.world), ore.x + ore.spanX() / 2.0, ore.y + ore.spanY() / 2.0,
                ore.z + ore.spanZ() / 2.0);
    }

    /** Ores placed by an earlier version had barriers as tall as they were wide. */
    private static void trim(Ore ore) {
        World world = Bukkit.getWorld(ore.world);
        // Only floor ores are old enough to have them.
        for (int x = 0; ore.face == BlockFace.UP && x < ore.size.across; x++) {
            for (int y = ore.size.high; y < ore.size.across; y++) {
                for (int z = 0; z < ore.size.across; z++) {
                    Block block = world.getBlockAt(ore.x + x, ore.y + y, ore.z + z);
                    if (block.getType() == Material.BARRIER) {
                        block.setType(Material.AIR, false);
                    }
                }
            }
        }
        ore.trimmed = true;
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
        Location at = anchor(ore);
        // The model is built standing up; this lays it against a wall or hangs it from a ceiling.
        Quaternionf lay = ore.face == BlockFace.DOWN ? new Quaternionf().rotateX((float) Math.PI)
                : new Quaternionf().rotationTo(0, 1, 0, ore.face.getModX(), ore.face.getModY(), ore.face.getModZ());
        for (Piece piece : MODELS.get(ore.kind).get(ore.size)) {
            if (!ore.whole && !piece.rock()) {
                continue;
            }
            ore.shown.add(at.getWorld().spawn(at, BlockDisplay.class, display -> {
                display.setPersistent(false);
                display.setBlock(piece.block().createBlockData());
                Transformation shape = piece.shape();
                display.setTransformation(ore.face == BlockFace.UP ? shape : new Transformation(
                        lay.transform(new Vector3f(shape.getTranslation())),
                        new Quaternionf(lay).mul(shape.getLeftRotation()), shape.getScale(), shape.getRightRotation()));
                display.setInterpolationDuration(STEP);
                display.setTeleportDuration(STEP);
                if (ore.kind.shape == OreKind.Shape.CRYSTALS && !piece.rock()) {
                    // Crystals shimmer in the dark.
                    display.setBrightness(new Display.Brightness(13, 15));
                }
            }));
        }
    }

    /** The middle top of each standing ore within 20 blocks, for the Lantern set. */
    List<Location> highlights(Location at) {
        return ores.values().stream()
                .filter(ore -> ore.readyAt == 0 && ore.world.equals(at.getWorld().getName())
                        && Math.abs(ore.x - at.getBlockX()) <= 20 && Math.abs(ore.y - at.getBlockY()) <= 20
                        && Math.abs(ore.z - at.getBlockZ()) <= 20)
                .map(ore -> middle(ore).add(0, ore.spanY() / 2.0 + 0.15, 0))
                .toList();
    }

    void shutdown() {
        ores.values().forEach(CustomOres::hide);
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
            if (ore.world.equals(block.getWorld().getName()) && dx >= 0 && dx < ore.spanX() && dy >= 0
                    && dy < ore.spanY() && dz >= 0 && dz < ore.spanZ()) {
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
            start(player, ore);
        }
    }

    private void start(Player player, Ore ore) {
        Miner before = miners.put(player.getUniqueId(), new Miner(ore, Bukkit.getCurrentTick() + HELD));
        // The Flint set's chance to break at once, rolled each time a new ore is started.
        if ((before == null || before.ore() != ore) && ore.progress == 0 && mining.instant(player)) {
            ore.progress = needed(ore);
        }
    }

    private double needed(Ore ore) {
        SummonerType type = type(ore);
        return ore.size.work * ore.kind.toughness[ore.size.ordinal()] * (type == null ? 1 : type.toughness);
    }

    @EventHandler
    public void onDrill(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Ore ore = at(event.getClickedBlock());
        if (ore != null && drill(event.getPlayer().getInventory().getItemInMainHand())) {
            start(event.getPlayer(), ore);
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
        // Copies, because mining can remove both ores and miners.
        for (Map.Entry<UUID, Miner> entry : List.copyOf(miners.entrySet())) {
            Player player = Bukkit.getPlayer(entry.getKey());
            Miner miner = entry.getValue();
            if (player == null || now > miner.until() || miner.ore().gone || miner.ore().readyAt != 0
                    || player.getGameMode() == GameMode.CREATIVE
                    || !pickaxe(player.getInventory().getItemInMainHand())) {
                miners.remove(entry.getKey());
            } else {
                work(player, miner.ore(), now);
            }
        }
        for (Ore ore : List.copyOf(ores.values())) {
            // Its summoner has been broken or deleted.
            if (ore.owner != null && !store.placed.containsKey(ore.owner)) {
                delete(ore);
                continue;
            }
            World world = Bukkit.getWorld(ore.world);
            if (world == null || !world.isChunkLoaded(ore.x >> 4, ore.z >> 4)) {
                hide(ore);
                continue;
            }
            if (!ore.trimmed) {
                trim(ore);
            }
            if (ore.readyAt != 0 && System.currentTimeMillis() >= ore.readyAt && clear(ore)) {
                stand(ore);
                world.playSound(middle(ore), Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 1.5f, 0.6f);
                save();
            }
            if (ore.shown.isEmpty() || ore.whole != (ore.readyAt == 0)
                    || ore.shown.stream().anyMatch(display -> !display.isValid())) {
                show(ore);
            }
            if (ore.progress > 0 && now - ore.minedAt > 100) {
                ore.progress = 0;
            }
            if (ore.readyAt == 0 && ore.kind.shape == OreKind.Shape.CRYSTALS && now % 20 < STEP) {
                Location middle = middle(ore);
                double spread = ore.size.across * 0.3;
                world.spawnParticle(Particle.DUST, middle, 2 * ore.size.across, spread, spread * 1.3, spread, 0,
                        new Particle.DustOptions(ore.kind.glow, 0.7f));
            }
        }
    }

    /** Whether nobody is standing where the ore would grow back. */
    private static boolean clear(Ore ore) {
        World world = Bukkit.getWorld(ore.world);
        return world.getNearbyEntities(box(ore).expand(0.1), entity -> entity instanceof Player).isEmpty();
    }

    private void work(Player player, Ore ore, int now) {
        ore.progress += power(player) * STEP;
        ore.minedAt = now;
        Location middle = middle(ore);
        World world = middle.getWorld();
        if (now % 6 < STEP) {
            double spread = ore.size.across * 0.25;
            world.spawnParticle(Particle.BLOCK, middle, 12, spread, spread, spread,
                    ore.kind.shaft.createBlockData());
            world.playSound(middle, ore.kind.shape == OreKind.Shape.CRYSTALS ? Sound.BLOCK_AMETHYST_BLOCK_HIT
                    : Sound.BLOCK_STONE_HIT, 1, 0.7f);
        }
        // The crystals shudder as they are struck.
        Location shake = anchor(ore);
        if (now % 4 < STEP) {
            shake.add(0.04, 0, 0.03);
        }
        ore.shown.forEach(display -> display.teleport(shake));
        double done = ore.crystallised ? 1 : Math.min(1, ore.progress / needed(ore));
        int bars = (int) (done * 10);
        Hud.xp(player, Component.text(ore.kind.title + " ", ore.kind.colour)
                .append(Component.text("|".repeat(bars), NamedTextColor.GREEN))
                .append(Component.text("|".repeat(10 - bars), NamedTextColor.DARK_GRAY)));
        if (done >= 1) {
            // A drill takes the ores beside the one drilled with it, unless sneaking.
            int radius = player.isSneaking() ? 0 : mining.drillRadius(player);
            List<Ore> beside = radius == 0 ? List.of()
                    : around(ore.world, ore.x, ore.y, ore.z, ore.size.across, radius).stream()
                    .filter(other -> other != ore).toList();
            mined(player, ore, false, 1, 0);
            breakLater(player, beside, 1, 0);
        }
    }

    /**
     * @param chained broken by an ability or drill rather than mined, so it sets off no area abilities
     * @param atLeast the fewest times over it drops
     * @param coins   paid for each block it counts as
     */
    private void mined(Player player, Ore ore, boolean chained, int atLeast, long coins) {
        Location middle = middle(ore);
        World world = middle.getWorld();
        double spread = ore.size.across * 0.4;
        world.spawnParticle(Particle.BLOCK, middle, 60 * ore.size.across, spread, spread, spread,
                ore.kind.shaft.createBlockData());
        world.spawnParticle(Particle.DUST, middle, 40 * ore.size.across, spread, spread, spread, 0,
                new Particle.DustOptions(ore.kind.glow, 1.6f));
        world.playSound(middle, ore.kind.shape == OreKind.Shape.CRYSTALS ? Sound.BLOCK_AMETHYST_CLUSTER_BREAK
                : Sound.BLOCK_STONE_BREAK, 2, 0.5f);
        world.playSound(middle, Sound.BLOCK_DEEPSLATE_BREAK, 2, 0.6f);

        // A bigger ore counts as more blocks for the armour sets' chances and coins.
        int rolls = Math.max(1, ore.size.drops / 2);
        SummonerType type = type(ore);
        if (coins > 0) {
            economy.add(player.getUniqueId(), coins * rolls);
        }
        int times = Math.max(atLeast, mining.fortuneTimes(player));
        if (ore.crystallised) {
            times = Math.max(times, 2);
        }
        long xp = Math.round(ore.size.xp * ore.kind.xp);
        MiningGear.OreBonus bonus = mining.oreMined(player, middle, rolls, xp, chained);
        times = Math.max(times, bonus.times());
        int amount = ore.size.drops * times;
        for (int left = amount; left > 0; left -= 64) {
            ItemStack found = item(ore.kind, Math.min(64, left));
            if (!Pouch.stash(player, found)) {
                player.getInventory().addItem(found).values()
                        .forEach(spare -> world.dropItemNaturally(player.getLocation(), spare));
            }
        }
        economy.countBlocks(player.getUniqueId(), ore.size.counts);
        economy.addMiningXp(player.getUniqueId(), xp);
        enchants.prospect(player);
        if (type != null && type.orbXp > 0) {
            world.spawn(middle, ExperienceOrb.class, orb -> orb.setExperience(type.orbXp));
        }

        // Found before this one goes, and broken afterwards.
        List<Ore> near = bonus.reach() < 0 ? List.of()
                : around(ore.world, ore.x, ore.y, ore.z, ore.size.across, bonus.reach()).stream()
                .filter(other -> other != ore && (!bonus.sameKind() || other.kind == ore.kind)).toList();

        ore.progress = 0;
        ore.crystallised = false;
        if (ore.owner != null) {
            // Its summoner grows the next one.
            delete(ore);
        } else {
            ore.readyAt = System.currentTimeMillis() + ore.size.regrow * 1000L;
            clearBarriers(ore);
            hide(ore);
            save();
        }
        if (bonus.crystallise()) {
            near.forEach(other -> {
                other.crystallised = true;
                Location at = middle(other);
                world.spawnParticle(Particle.DUST, at, 60, 0.5, 0.5, 0.5, 0,
                        new Particle.DustOptions(org.bukkit.Color.fromRGB(0xE3880F), 1.6f));
            });
        } else {
            breakLater(player, near, bonus.chainTimes(), 0);
        }
    }

    /** What an ore drops, named after it and priced for /sell. */
    private static ItemStack item(OreKind kind, int amount) {
        ItemStack stack = new ItemStack(kind.drop, amount);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Component.text(kind.label, kind.colour, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Sells for " + kind.price + " coins", NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(SummonerType.PRICE_KEY, PersistentDataType.INTEGER, kind.price);
        meta.setEnchantmentGlintOverride(true);
        stack.setItemMeta(meta);
        return stack;
    }
}
