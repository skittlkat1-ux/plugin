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
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The mining armour sets, pickaxes and drills. Everything here works on blocks that block summoners
 * placed, and never on the summoner blocks themselves or on the rest of the world.
 */
final class MiningGear implements Listener, Runnable {

    /** One armour set. Toughness and speed are per piece; the rest need all four pieces. */
    record ArmourSpec(String name, String colour, String trim, String pattern, int tier, int armour, int toughness,
                      int hearts, double fortune, int speed, String text) {
        String id() {
            return "miner_" + Catalogue.slug(name);
        }
    }

    /** A pickaxe or drill. radius is 0 for pickaxes, or how far a drill's cube reaches. */
    record ToolSpec(String name, int tier, int speed, int fortune, int radius) {
        String id() {
            return (radius > 0 ? "newdrill_" : "newpick_") + Catalogue.slug(name);
        }
    }

    static final Map<String, ArmourSpec> ARMOUR = new LinkedHashMap<>();
    static final Map<String, ToolSpec> TOOLS = new LinkedHashMap<>();

    private static void armour(String name, String colour, String trim, String pattern, int tier, int armour,
                               int toughness, int hearts, double fortune, int speed, String text) {
        ArmourSpec spec = new ArmourSpec(name, colour, trim, pattern, tier, armour, toughness, hearts, fortune,
                speed, text);
        ARMOUR.put(spec.id(), spec);
    }

    private static void tool(String name, int tier, int speed, int fortune, int radius) {
        ToolSpec spec = new ToolSpec(name, tier, speed, fortune, radius);
        TOOLS.put(spec.id(), spec);
    }

    static {
        armour("Pebble", "B8AFB0", "IRON", "HOST", 1, 0, 0, 0, 0, 2, "None");
        armour("Flint", "43464B", "NETHERITE", "VEX", 1, 1, 0, 0, 0, 3, "Chip Away: 5% chance to insta-break a block");
        armour("Coal", "161616", "NETHERITE", "COAST", 1, 1, 0, 0, 1, 5, "Cheap XP: +5% mining XP");
        armour("Clay", "B07D6B", "COPPER", "FLOW", 1, 2, 0, 0, 2, 8, "Soft Clay: +10% mining speed");
        armour("Copper", "4FA58A", "COPPER", "BOLT", 2, 2, 0, 0, 3, 10,
                "Copper Rod: 5% chance of lightning that mines a vein of summoner blocks");
        armour("Tin", "808C7E", "IRON", "SENTRY", 2, 2, 0, 0, 4, 12,
                "Tin Wrapped: 5% chance of double drops from a summoner block");
        armour("Limestone", "BBC4AF", "QUARTZ", "TIDE", 2, 3, 0, 0, 5, 14,
                "Erosion: 5% chance to break a 3x3x3 area of summoner blocks");
        armour("Granite", "9E7E78", "IRON", "RAISER", 2, 3, 0, 0, 6, 16, "Grit: +15% mining speed");
        armour("Lantern", "F2C53D", "RESIN", "EYE", 2, 3, 0, 0, 7, 18,
                "Lighting the Way: highlights summoner blocks within 20 blocks");
        armour("Iron", "C9CDD1", "IRON", "SHAPER", 3, 4, 0, 0, 7.5, 20, "None");
        armour("Lapis", "2649A6", "LAPIS", "WAYFINDER", 3, 4, 0, 0, 8, 22, "Lavish XP: +15% mining XP");
        armour("Quartz", "EDE7DE", "QUARTZ", "SPIRE", 3, 5, 0, 0, 8.5, 24, "Expensive XP: +20% mining XP");
        armour("Basalt", "4C4D55", "NETHERITE", "RIB", 3, 5, 0, 0, 9, 26, "Tough Skin: lava resistance");
        armour("Stalactite", "8B7061", "COPPER", "DUNE", 3, 5, 0, 0, 9.5, 28, "Sharp Point: +20% mining speed");
        armour("Gold", "E5B52B", "GOLD", "SNOUT", 4, 5, 1, 0, 10, 30, "Gold Rush: 20% chance of 40 coins per block");
        armour("Redstone", "B3261E", "REDSTONE", "SILENCE", 4, 5, 1, 0, 10.5, 32, "Wealthy XP: +30% mining XP");
        armour("Amethyst", "8D5FC4", "AMETHYST", "WARD", 4, 5, 2, 0, 11, 34,
                "Sharp Reflections: +25% mining speed");
        armour("Obsidian", "1D1529", "NETHERITE", "WILD", 4, 5, 2, 0, 11.5, 36,
                "Obsidian Smash: 5% chance to blast a vein for double drops");
        armour("Geode", "6E687F", "DIAMOND", "EYE", 4, 5, 3, 0, 12, 38,
                "Geode Luck: +15% mining XP, and 5% chance to blast a vein for double drops");
        armour("Emerald", "17B265", "EMERALD", "SPIRE", 5, 6, 3, 0, 12.5, 40,
                "Emerald Fortune: 5% chance of 200 coins per block");
        armour("Sapphire", "1B4FD1", "LAPIS", "WARD", 5, 6, 4, 0, 13, 42,
                "Unbroken Haste: 5% chance of Haste II for 10s");
        armour("Ruby", "C0163C", "REDSTONE", "RIB", 5, 6, 4, 0, 13.5, 44, "Sharp Red: +35% mining speed");
        armour("Amber", "E3880F", "GOLD", "VEX", 5, 6, 5, 0, 14, 46,
                "Crystalisation: 30% chance to turn a vein to raw gold that breaks instantly for double drops");
        armour("Magma Vein", "3A1410", "RESIN", "FLOW", 5, 6, 5, 0, 14.5, 48,
                "Magma Cast: right-click with a pickaxe or drill every 30s to erode blocks within 5");
        armour("Diamond", "5CE1DC", "DIAMOND", "SILENCE", 6, 6, 5, 2, 15, 50,
                "Diamond Riches: 10% chance of 300 coins per block");
        armour("Netherite", "3B3437", "NETHERITE", "SNOUT", 6, 6, 5, 2, 15.5, 52,
                "Heavy Toll: every 5s, mining smashes all blocks in an 8x8x8 area");
        armour("Starmetal", "232B5C", "IRON", "EYE", 6, 6, 5, 2, 16, 54,
                "Mythic Shards: right-click every 30s to shatter 4x4x4 for 150 coins a block. 5% Haste III");
        armour("Crystal Hollow", "E58BD8", "AMETHYST", "SPIRE", 6, 6, 5, 2, 16.5, 56,
                "Crystal Bounty: every block drops triple and gives 40 coins");
        armour("Deepslate Sovereign", "2F2F36", "GOLD", "SILENCE", 6, 6, 5, 2, 17, 58,
                "DeepCut: 5% chance to mine a vein for 4x items. +60% mining XP");
        armour("Heart of the Mountain", "12B8B0", "GOLD", "WARD", 7, 6, 5, 4, 17.5, 60,
                "Mountain's Heart: triple drops, 50 coins a block, +75% mining XP. "
                        + "Right-click with a pickaxe or drill every 30s for a shockwave with 4x drops");

        String[] picks = {"Chipped Pick", "Flint Pick", "Copper Pick", "Tin Biter", "Iron Prospector", "Lapis Pick",
                "Quartz Splitter", "Amethyst Cleaver", "Redstone Pulse", "Obsidian Fang", "Geode Cracker",
                "Emerald Excavator", "Ruby Render", "Magma Pick", "Diamond Sovereign", "Netherite Ravager",
                "Starfall Pick", "Core Breaker", "The Motherlode"};
        int[] pickTiers = {1, 1, 2, 2, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 6, 6, 6, 7, 7};
        for (int i = 0; i < picks.length; i++) {
            int tier = pickTiers[i];
            tool(picks[i], tier, 10 * (i + 1), Math.max(0, tier - 4), 0);
        }
        String[] drills = {"Sapphire Surge", "Amber Turbine", "Magma Core Drill", "Diamond Devastator",
                "Netherite Maw", "Crystal Cataclysm", "Worldcore Drill", "The Deep Engine"};
        for (int i = 0; i < drills.length; i++) {
            int tier = i < 3 ? 5 : i < 6 ? 6 : 7;
            tool(drills[i], tier, 200 + 10 * i, tier == 7 ? 3 : 2, 1);
        }
    }

    /** What applies to every block an ability breaks. */
    private record Chain(int multiplier, long coins) {
    }

    private static final Set<String> RIGHT_CLICK = Set.of("miner_magma_vein", "miner_starmetal",
            "miner_heart_of_the_mountain");
    private static final int VEIN_LIMIT = 64;

    /** Set once the ores exist, which is after this. */
    CustomOres ores;
    private final SummonersPlugin plugin;
    private final Store store;
    private final Economy economy;
    /** Shared with the drills, so that blocks broken by any ability set off no further area abilities. */
    private final Set<UUID> chaining;
    private final Map<UUID, Chain> chains = new HashMap<>();
    private final Map<UUID, Integer> readyAt = new HashMap<>();
    private final Set<UUID> counting = new HashSet<>();

    MiningGear(SummonersPlugin plugin, Store store, Economy economy, Set<UUID> chaining) {
        this.plugin = plugin;
        this.store = store;
        this.economy = economy;
        this.chaining = chaining;
    }

    private static boolean chance(double percent) {
        return ThreadLocalRandom.current().nextDouble(100) < percent;
    }

    private static String idOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return "";
        }
        return stack.getItemMeta().getPersistentDataContainer()
                .getOrDefault(Catalogue.ID_KEY, PersistentDataType.STRING, "");
    }

    private static ToolSpec held(Player player) {
        return TOOLS.get(idOf(player.getInventory().getItemInMainHand()));
    }

    /**
     * The new pickaxes are wooden, which would get nothing from ores and the like, so they harvest
     * as well as a netherite one does.
     */
    ItemStack harvestTool(Player player) {
        return held(player) != null ? new ItemStack(Material.NETHERITE_PICKAXE)
                : player.getInventory().getItemInMainHand();
    }

    /** How many times over a custom ore drops, by the same Fortune as ordinary mining. */
    int fortuneTimes(Player player) {
        ArmourSpec set = ARMOUR.get(Abilities.worn(player));
        ToolSpec tool = held(player);
        double percent = ((set == null ? 0 : set.fortune()) + (tool == null ? 0 : tool.fortune())) * 5
                + 20 * Enchants.level(player, Enchants.Type.FORTUNE);
        return 1 + (int) (percent / 100) + (chance(percent % 100) ? 1 : 0);
    }

    /**
     * What a set does when a custom ore is mined: how many times over it drops; how far from it other ores are
     * caught (below 0 for none), whether only of its kind, how many times over those drop, and whether they are
     * crystallised instead of broken.
     */
    record OreBonus(int times, int reach, boolean sameKind, int chainTimes, boolean crystallise) {
        private static OreBonus drops(int times) {
            return new OreBonus(times, -1, false, 1, false);
        }
    }

    boolean instant(Player player) {
        return Abilities.worn(player).equals("miner_flint") && chance(5);
    }

    int drillRadius(Player player) {
        ToolSpec tool = held(player);
        return tool == null ? 0 : tool.radius();
    }

    /**
     * The set bonuses for a custom ore. rolls is how many blocks it counts as; chained means an ability or drill
     * broke it, which sets off no further area abilities.
     */
    OreBonus oreMined(Player player, Location at, int rolls, long xp, boolean chained) {
        UUID id = player.getUniqueId();
        String worn = Abilities.worn(player);
        switch (worn) {
            case "miner_coal" -> oreXp(player, xp, 0.05);
            case "miner_lapis" -> oreXp(player, xp, 0.15);
            case "miner_quartz" -> oreXp(player, xp, 0.20);
            case "miner_redstone" -> oreXp(player, xp, 0.30);
            case "miner_gold" -> coins(player, rolls, 20, 40);
            case "miner_emerald" -> coins(player, rolls, 5, 200);
            case "miner_diamond" -> coins(player, rolls, 10, 300);
            case "miner_tin" -> {
                if (chance(5)) {
                    return OreBonus.drops(2);
                }
            }
            case "miner_sapphire" -> {
                if (chance(5 * rolls)) {
                    effect(player, PotionEffectType.HASTE, 200, 2);
                }
            }
            case "miner_starmetal" -> {
                if (chance(5 * rolls)) {
                    effect(player, PotionEffectType.HASTE, 200, 3);
                }
            }
            case "miner_crystal_hollow" -> {
                economy.add(id, 40L * rolls);
                return OreBonus.drops(3);
            }
            case "miner_heart_of_the_mountain" -> {
                economy.add(id, 50L * rolls);
                oreXp(player, xp, 0.75);
                return OreBonus.drops(3);
            }
            case "miner_copper" -> {
                if (!chained && chance(5 * rolls)) {
                    at.getWorld().strikeLightningEffect(at);
                    return new OreBonus(1, 3, true, 1, false);
                }
            }
            case "miner_limestone" -> {
                if (!chained && chance(5 * rolls)) {
                    return new OreBonus(1, 2, false, 1, false);
                }
            }
            case "miner_obsidian" -> {
                if (!chained && chance(5 * rolls)) {
                    return oreBlast(at, Color.fromRGB(0x0B0710), 2);
                }
            }
            case "miner_geode" -> {
                oreXp(player, xp, 0.15);
                if (!chained && chance(5 * rolls)) {
                    return oreBlast(at, Color.fromRGB(0xC08CF0), 2);
                }
            }
            case "miner_deepslate_sovereign" -> {
                oreXp(player, xp, 0.60);
                if (!chained && chance(5 * rolls)) {
                    return oreBlast(at, Color.fromRGB(0x2F2F36), 4);
                }
            }
            case "miner_amber" -> {
                if (!chained && chance(30)) {
                    return new OreBonus(1, 3, true, 1, true);
                }
            }
            case "miner_netherite" -> {
                if (!chained && ready(player, 5)) {
                    at.getWorld().spawnParticle(Particle.EXPLOSION, at, 25, 3, 3, 3);
                    at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 0.6f);
                    return new OreBonus(1, 4, false, 1, false);
                }
            }
            default -> {
            }
        }
        return OreBonus.drops(1);
    }

    private static OreBonus oreBlast(Location at, Color colour, int times) {
        at.getWorld().spawnParticle(Particle.DUST, at, 120, 1.2, 1.2, 1.2, 0, new Particle.DustOptions(colour, 2f));
        at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.2f);
        return new OreBonus(times, 3, true, times, false);
    }

    private void coins(Player player, int rolls, double percent, long amount) {
        for (int i = 0; i < rolls; i++) {
            coins(player, percent, amount);
        }
    }

    private void oreXp(Player player, long xp, double share) {
        double extra = xp * share;
        long whole = (long) extra + (chance(100 * (extra % 1)) ? 1 : 0);
        if (whole > 0) {
            economy.addMiningXp(player.getUniqueId(), whole);
        }
    }

    /** Called for each summoner-placed block a survival player mines. Returns how many times it drops. */
    int mined(Player player, Block block, PlacedSummoner record) {
        String worn = Abilities.worn(player);
        ArmourSpec set = ARMOUR.get(worn);
        ToolSpec tool = held(player);
        double fortune = (set == null ? 0 : set.fortune()) + (tool == null ? 0 : tool.fortune());
        // Each level of the Fortune enchant is another 20% chance of a second drop.
        double percent = fortune * 5 + 20 * Enchants.level(player, Enchants.Type.FORTUNE);
        int times = 1 + (int) (percent / 100) + (chance(percent % 100) ? 1 : 0);
        if (record.original != null) {
            times = Math.max(times, 2);
        }
        Chain chain = chains.get(player.getUniqueId());
        boolean extra = chaining.contains(player.getUniqueId());
        if (chain != null) {
            times = Math.max(times, chain.multiplier());
            if (chain.coins() > 0) {
                economy.add(player.getUniqueId(), chain.coins());
            }
        }
        if (set != null) {
            times = Math.max(times, abilities(player, block, record, worn, extra));
        }
        if (!extra && tool != null && tool.radius() > 0 && !player.isSneaking()) {
            breakLater(player, cube(block, -tool.radius(), tool.radius()), new Chain(1, 0));
        }
        return times;
    }

    private int abilities(Player player, Block block, PlacedSummoner record, String worn, boolean extra) {
        UUID id = player.getUniqueId();
        switch (worn) {
            case "miner_coal" -> bonusXp(player, block, 0.05);
            case "miner_lapis" -> bonusXp(player, block, 0.15);
            case "miner_quartz" -> bonusXp(player, block, 0.20);
            case "miner_redstone" -> bonusXp(player, block, 0.30);
            case "miner_gold" -> coins(player, 20, 40);
            case "miner_emerald" -> coins(player, 5, 200);
            case "miner_diamond" -> coins(player, 10, 300);
            case "miner_tin" -> {
                if (chance(5)) {
                    return 2;
                }
            }
            case "miner_sapphire" -> {
                if (chance(5)) {
                    effect(player, PotionEffectType.HASTE, 200, 2);
                }
            }
            case "miner_crystal_hollow" -> {
                economy.add(id, 40);
                return 3;
            }
            case "miner_heart_of_the_mountain" -> {
                economy.add(id, 50);
                bonusXp(player, block, 0.75);
                return 3;
            }
            case "miner_copper" -> {
                if (!extra && chance(5)) {
                    block.getWorld().strikeLightningEffect(block.getLocation());
                    breakLater(player, vein(block, record), new Chain(1, 0));
                }
            }
            case "miner_limestone" -> {
                if (!extra && chance(5)) {
                    breakLater(player, cube(block, -1, 1), new Chain(1, 0));
                }
            }
            case "miner_obsidian" -> {
                if (!extra && chance(5)) {
                    return blast(player, block, record, Color.fromRGB(0x0B0710), 2);
                }
            }
            case "miner_geode" -> {
                bonusXp(player, block, 0.15);
                if (!extra && chance(5)) {
                    return blast(player, block, record, Color.fromRGB(0xC08CF0), 2);
                }
            }
            case "miner_deepslate_sovereign" -> {
                bonusXp(player, block, 0.60);
                if (!extra && chance(5)) {
                    return blast(player, block, record, Color.fromRGB(0x2F2F36), 4);
                }
            }
            case "miner_amber" -> {
                if (!extra && record.original == null && chance(30)) {
                    crystallise(vein(block, record));
                }
            }
            case "miner_netherite" -> {
                if (!extra && ready(player, 5)) {
                    Location at = block.getLocation().add(0.5, 0.5, 0.5);
                    block.getWorld().spawnParticle(Particle.EXPLOSION, at, 25, 3, 3, 3);
                    block.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 0.6f);
                    breakLater(player, cube(block, -4, 3), new Chain(1, 0));
                }
            }
            case "miner_starmetal" -> {
                if (chance(5)) {
                    effect(player, PotionEffectType.HASTE, 200, 3);
                }
            }
            default -> {
            }
        }
        return 1;
    }

    private void coins(Player player, double percent, long amount) {
        if (chance(percent)) {
            economy.add(player.getUniqueId(), amount);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.4f);
        }
    }

    /** A share of the block's own mining XP, rounded by chance so that it averages out. */
    private void bonusXp(Player player, Block block, double share) {
        Material type = block.getType();
        double extra = (type.name().endsWith("_ORE") || type == Material.ANCIENT_DEBRIS ? 5 : 1) * share;
        long whole = (long) extra + (chance(100 * (extra % 1)) ? 1 : 0);
        if (whole > 0) {
            economy.addMiningXp(player.getUniqueId(), whole);
        }
    }

    private static void effect(Player player, PotionEffectType type, int ticks, int level) {
        player.addPotionEffect(new PotionEffect(type, ticks, level - 1, true, false, true));
    }

    private int blast(Player player, Block block, PlacedSummoner record, Color colour, int times) {
        Location at = block.getLocation().add(0.5, 0.5, 0.5);
        block.getWorld().spawnParticle(Particle.DUST, at, 120, 1.2, 1.2, 1.2, 0,
                new Particle.DustOptions(colour, 2f));
        block.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.2f);
        breakLater(player, vein(block, record), new Chain(times, 0));
        return times;
    }

    // Finding summoner blocks.

    private PlacedSummoner generated(Block block) {
        PlacedSummoner record = store.generated.get(BlockKey.of(block));
        return record != null && record.material == block.getType() ? record : null;
    }

    private List<Block> cube(Block centre, int from, int to) {
        List<Block> found = new ArrayList<>();
        for (int x = from; x <= to; x++) {
            for (int y = from; y <= to; y++) {
                for (int z = from; z <= to; z++) {
                    Block block = centre.getRelative(x, y, z);
                    if (!block.equals(centre) && generated(block) != null) {
                        found.add(block);
                    }
                }
            }
        }
        return found;
    }

    private List<Block> sphere(Block centre, int radius) {
        return cube(centre, -radius, radius).stream()
                .filter(b -> b.getLocation().distanceSquared(centre.getLocation()) <= radius * radius + 1).toList();
    }

    /** Touching blocks from the same summoner type, not counting the one being mined. */
    private List<Block> vein(Block start, PlacedSummoner record) {
        List<Block> found = new ArrayList<>();
        Set<Block> seen = new HashSet<>();
        Deque<Block> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty() && found.size() < VEIN_LIMIT) {
            Block block = queue.poll();
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        Block next = block.getRelative(x, y, z);
                        if (seen.add(next)) {
                            PlacedSummoner other = generated(next);
                            if (other != null && other.typeId.equals(record.typeId)) {
                                found.add(next);
                                queue.add(next);
                            }
                        }
                    }
                }
            }
        }
        return found;
    }

    /** Turns blocks to raw gold that remembers what it was, so that it drops what that would have. */
    private void crystallise(List<Block> blocks) {
        for (Block block : blocks) {
            PlacedSummoner record = generated(block);
            if (record != null && record.original == null) {
                record.original = record.material;
                record.material = Material.RAW_GOLD_BLOCK;
                block.setType(Material.RAW_GOLD_BLOCK, false);
                store.markUnsaved();
            }
        }
    }

    /** Mines blocks for the player on the next tick, as if by hand, so drops and XP work as usual. */
    private void breakLater(Player player, List<Block> blocks, Chain chain) {
        if (blocks.isEmpty()) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            UUID id = player.getUniqueId();
            if (!player.isOnline() || player.isDead() || !chaining.add(id)) {
                return;
            }
            chains.put(id, chain);
            try {
                for (Block block : blocks) {
                    if (generated(block) != null) {
                        player.breakBlock(block);
                    }
                }
            } finally {
                chains.remove(id);
                chaining.remove(id);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(BlockDamageEvent event) {
        PlacedSummoner record = generated(event.getBlock());
        if (record != null && (record.original != null
                || Abilities.worn(event.getPlayer()).equals("miner_flint") && chance(5))) {
            event.setInstaBreak(true);
        }
    }

    // Right-click abilities.

    private boolean ready(Player player, int seconds) {
        if (Bukkit.getCurrentTick() < readyAt.getOrDefault(player.getUniqueId(), 0)) {
            return false;
        }
        readyAt.put(player.getUniqueId(),
                Bukkit.getCurrentTick() + Enchants.armourCooldown(player, seconds * 20));
        return true;
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK || player.getGameMode() == GameMode.SPECTATOR
                || !player.getInventory().getItemInMainHand().getType().name().endsWith("_PICKAXE")) {
            return;
        }
        String worn = Abilities.worn(player);
        if (!RIGHT_CLICK.contains(worn) || !ready(player, 30)) {
            return;
        }
        Block feet = player.getLocation().getBlock();
        switch (worn) {
            case "miner_magma_vein" -> {
                player.getWorld().spawnParticle(Particle.LAVA, player.getLocation(), 80, 3, 1, 3);
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.8f);
                breakLater(player, sphere(feet, 5), new Chain(1, 0));
                ores.breakAround(player, feet, 5, 1, 0);
            }
            case "miner_starmetal" -> {
                Block target = player.getTargetBlockExact(20);
                Location eye = player.getEyeLocation();
                Vector step = eye.getDirection().multiply(0.5);
                double reach = target == null ? 20 : eye.distance(target.getLocation().add(0.5, 0.5, 0.5));
                for (double d = 0.5; d < reach; d += 0.5) {
                    player.getWorld().spawnParticle(Particle.END_ROD, eye.add(step), 1, 0, 0, 0, 0);
                }
                player.getWorld().playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1f, 0.7f);
                if (target != null) {
                    List<Block> hit = new ArrayList<>(cube(target, -2, 1));
                    if (generated(target) != null) {
                        hit.add(target);
                    }
                    breakLater(player, hit, new Chain(1, 150));
                    ores.breakAround(player, target, 2, 1, 150);
                }
            }
            default -> {
                for (double angle = 0; angle < 360; angle += 8) {
                    for (double r = 1; r <= 6; r++) {
                        Vector out = new Vector(0, 0, r).rotateAroundY(Math.toRadians(angle));
                        player.getWorld().spawnParticle(Particle.DUST, player.getLocation().add(out).add(0, 0.3, 0),
                                1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(0xD11A1A), 1.5f));
                    }
                }
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WARDEN_SONIC_BOOM, 0.7f, 0.8f);
                breakLater(player, sphere(feet, 6), new Chain(4, 0));
                ores.breakAround(player, feet, 6, 4, 0);
            }
        }
    }

    // Set bonuses that last while the set is worn.

    private static final Map<String, Double> SPEED_BONUS = Map.of("miner_clay", 0.10, "miner_granite", 0.15,
            "miner_stalactite", 0.20, "miner_amethyst", 0.25, "miner_ruby", 0.35);
    private static final NamespacedKey SPEED_KEY = new NamespacedKey("summoners", "miner_bonus");

    /** Runs twice a second. */
    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            String worn = Abilities.worn(player);
            AttributeInstance speed = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
            if (speed != null) {
                speed.removeModifier(new AttributeModifier(SPEED_KEY, 0, AttributeModifier.Operation.ADD_SCALAR));
                Double bonus = SPEED_BONUS.get(worn);
                if (bonus != null) {
                    speed.addTransientModifier(new AttributeModifier(SPEED_KEY, bonus,
                            AttributeModifier.Operation.ADD_SCALAR));
                }
            }
            if (worn.equals("miner_basalt")) {
                effect(player, PotionEffectType.FIRE_RESISTANCE, 40, 1);
            } else if (worn.equals("miner_lantern")) {
                highlight(player);
            }
            showCooldown(player, worn);
        }
    }

    private void highlight(Player player) {
        Location at = player.getLocation();
        UUID world = player.getWorld().getUID();
        if (ores != null) {
            for (Location top : ores.highlights(at)) {
                player.spawnParticle(Particle.END_ROD, top, 2, 0.25, 0.05, 0.25, 0);
            }
        }
        int shown = 0;
        for (BlockKey key : store.generated.keySet()) {
            if (key.world().equals(world) && Math.abs(key.x() - at.getBlockX()) <= 20
                    && Math.abs(key.y() - at.getBlockY()) <= 20 && Math.abs(key.z() - at.getBlockZ()) <= 20) {
                player.spawnParticle(Particle.END_ROD, key.x() + 0.5, key.y() + 1.15, key.z() + 0.5,
                        2, 0.25, 0.05, 0.25, 0);
                if (++shown >= 150) {
                    break;
                }
            }
        }
    }

    private void showCooldown(Player player, String worn) {
        if (!RIGHT_CLICK.contains(worn)) {
            counting.remove(player.getUniqueId());
            return;
        }
        int left = readyAt.getOrDefault(player.getUniqueId(), 0) - Bukkit.getCurrentTick();
        if (left > 0) {
            counting.add(player.getUniqueId());
            Hud.cooldown(player, Component.text("Mining ability ready in " + ((left + 19) / 20) + "s",
                    NamedTextColor.GRAY));
        } else if (counting.remove(player.getUniqueId())) {
            Hud.cooldown(player, Component.text("Mining ability ready!", NamedTextColor.GREEN));
        } else {
            Hud.cooldown(player, null);
        }
    }
}
