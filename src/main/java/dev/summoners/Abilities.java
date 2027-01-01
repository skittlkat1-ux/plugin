package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** The full-set ability of every /allgear armour set. A set works only with all four pieces worn. */
final class Abilities implements Listener, Runnable {

    /** Ability text by set, which is also printed on each piece. */
    private static final Map<String, String> TEXT = new HashMap<>();

    static {
        String[] lines = """
                mining_copperbound=1% chance of a Haste II burst
                mining_ironclad_miner=1% chance to vein mine an ore
                mining_emberstone=Mining non-stop builds up to +20% speed
                mining_deepstone=Haste below Y 0
                mining_silverlight=Night vision underground
                mining_goldseeker=1% chance per block to gain 1% of your coins
                mining_amethyst=1% chance to show nearby ores
                mining_obsidian=Mines obsidian 3x faster
                mining_cobalt=Speed below sea level
                mining_emeraldheart=1% chance of a bonus emerald
                mining_frostbite=Mining turns nearby lava to obsidian
                mining_magmaforged=1% chance to break stone instantly for 5s
                mining_quartzweave=Double XP orbs from blocks
                mining_lapis_seeker=+25% mining XP
                mining_bloodstone=Haste for 3s after mining an ore
                mining_titanium=2% chance to break 3x3
                mining_platinum=5% chance of double drops
                mining_diamondcore=0.5% chance of a bonus diamond
                mining_voidstone=2% chance to bore 5 blocks ahead
                mining_soulcrystal=Haste III every 100 blocks
                mining_radiant=Night vision and nearby monsters glow
                mining_glacium=No fall damage
                mining_stormforged=2% chance of a 5x5 lightning blast
                mining_dragonstone=Always vein mines ores
                mining_ancient_relic=0.2% chance of ancient debris
                mining_celestial_miner=Slow falling and 10% double drops
                mining_astral=2% chance of a Haste V burst
                mining_primordial=Double mining XP
                mining_eternal_core=5% chance a mined ore reappears
                mining_worldbreaker=Sneak while mining to break 3x3x3
                combat_featherstep=Double sneak: short dash
                combat_fletchers=10% chance to fire a second arrow
                combat_windrunner=Double sneak in the air: double jump
                combat_falconer=Arrows make targets glow
                combat_swiftwind=Double sneak: long dash
                combat_moonlit_ranger=Extra speed at night
                combat_galehunter=Arrows knock back hard
                combat_tempest_archer=Every 5th arrow hit calls lightning
                combat_skypiercer=+40% damage while airborne
                combat_starstrider=Double sneak: three dashes
                combat_iron_vanguard=5% chance to block a hit
                combat_copperguard=Reflects 10% of damage
                combat_guardian=Resistance while sneaking
                combat_frostwarden=Slows attackers
                combat_paladin=Regenerate below half health
                combat_warlord=Double sneak: shockwave
                combat_crystal_knight=20% chance to deflect arrows
                combat_dreadnought=No knockback
                combat_soulforged=Survive a fatal hit every 5 minutes
                combat_celestial_guardian=4 bonus hearts every 30s
                combat_bone_reaper=Kills heal 1 heart
                combat_berserker=+50% damage below half health
                combat_bloodletter=10% chance to cause bleeding
                combat_flamekeeper=Sets targets on fire
                combat_necromancer=5% chance to wither
                combat_thunderlord=5% chance of lightning
                combat_dragon_knight=10% chance of a fire burst
                combat_infernal_champion=Fire immunity, +30% damage while burning
                combat_abyssal_king=10% chance to blind and weaken
                combat_world_eater=Every 10th hit sends a shockwave
                combat_hunters=+20% damage to animals
                combat_bandits=5 bonus coins per kill
                combat_scout=Sneak to see mobs
                combat_venomfang=10% chance to poison
                combat_stormcaller=3% chance of chain damage
                combat_shadowstalker=Invisible for 3s after a kill
                combat_phantom=10% chance to dodge
                combat_voidwalker=Double sneak: teleport 6 blocks
                combat_chronomancer=5% chance to slow nearby mobs
                combat_eternal_sovereign=+25% combat XP
                """.split("\n");
        for (String line : lines) {
            String[] parts = line.split("=", 2);
            TEXT.put(parts[0], parts[1]);
        }
    }

    static String describe(String set) {
        return TEXT.getOrDefault(set, "none");
    }

    private static final Set<Material> STONE = Set.of(Material.STONE, Material.COBBLESTONE, Material.DEEPSLATE,
            Material.COBBLED_DEEPSLATE, Material.GRANITE, Material.DIORITE, Material.ANDESITE, Material.TUFF,
            Material.NETHERRACK, Material.BASALT, Material.BLACKSTONE, Material.END_STONE);
    private static final int VEIN_LIMIT = 40;

    private final SummonersPlugin plugin;
    private final Economy economy;
    /** Players whose tool or armour is breaking extra blocks, so that those break nothing further. */
    private final Set<UUID> chaining;
    /** Cooldowns by "name player", as server ticks. */
    private final Map<String, Integer> timers = new HashMap<>();
    private final Map<String, Integer> counts = new HashMap<>();
    /** Blocks being broken right now that a player or summoner put there. */
    private final Set<BlockKey> notNatural = new HashSet<>();
    /** The set each player was wearing when last checked. */
    private final Map<UUID, String> lastSet = new HashMap<>();
    /** True while an ability is dealing damage, so that it cannot set off another. */
    private boolean dealing;

    Abilities(SummonersPlugin plugin, Economy economy, Set<UUID> chaining) {
        this.plugin = plugin;
        this.economy = economy;
        this.chaining = chaining;
    }

    // Which set is worn.

    private static String setOf(ItemStack piece) {
        if (piece == null || piece.isEmpty() || !piece.hasItemMeta()) {
            return null;
        }
        String id = piece.getItemMeta().getPersistentDataContainer()
                .get(Catalogue.ID_KEY, PersistentDataType.STRING);
        int last = id == null ? -1 : id.lastIndexOf('_');
        return last < 0 ? null : id.substring(0, last);
    }

    /** The set all four armour pieces belong to, or an empty string. */
    static String worn(Player player) {
        EntityEquipment equipment = player.getEquipment();
        String set = setOf(equipment.getHelmet());
        if (set != null && set.equals(setOf(equipment.getChestplate())) && set.equals(setOf(equipment.getLeggings()))
                && set.equals(setOf(equipment.getBoots()))) {
            return set;
        }
        return "";
    }

    private static boolean chance(double percent) {
        return ThreadLocalRandom.current().nextDouble(100) < percent;
    }

    /** True, and starts the wait, if this player's timer has run out. */
    private boolean ready(Player player, String name, int ticks) {
        String key = name + " " + player.getUniqueId();
        int now = Bukkit.getCurrentTick();
        if (now < timers.getOrDefault(key, 0)) {
            return false;
        }
        timers.put(key, now + Enchants.armourCooldown(player, ticks));
        return true;
    }

    private int count(Player player, String name) {
        return counts.merge(name + " " + player.getUniqueId(), 1, Integer::sum);
    }

    private static void effect(LivingEntity who, PotionEffectType type, int ticks, int level) {
        who.addPotionEffect(new PotionEffect(type, ticks, level - 1, true, false, true));
    }

    // Attribute changes that last only while they are wanted.

    private static void boost(Player player, Attribute attribute, String name, double amount,
                              AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier modifier = new AttributeModifier(new NamespacedKey("summoners", "ability_" + name),
                amount, operation);
        instance.removeModifier(modifier);
        if (amount != 0) {
            instance.addTransientModifier(modifier);
        }
    }

    private static void unboost(Player player, Attribute attribute, String name) {
        boost(player, attribute, name, 0, AttributeModifier.Operation.ADD_NUMBER);
    }

    /** Sets whose ability has a wait: the timer it uses and what to call it. */
    private static final Map<String, String[]> COOLDOWNS = Map.of(
            "combat_featherstep", new String[] {"dash", "Dash"},
            "combat_swiftwind", new String[] {"dash", "Dash"},
            "combat_starstrider", new String[] {"refill", "Dashes"},
            "combat_windrunner", new String[] {"jump", "Air jump"},
            "combat_warlord", new String[] {"shockwave", "Shockwave"},
            "combat_voidwalker", new String[] {"blink", "Blink"},
            "combat_soulforged", new String[] {"soul", "Soul save"});
    /** Players who have been shown a countdown and not yet told it finished. */
    private final Set<String> counting = new HashSet<>();

    private void showCooldown(Player player, String set) {
        String[] cooldown = COOLDOWNS.get(set);
        if (set.startsWith("damage_") || set.startsWith("miner_") || set.startsWith("speed_")
                || set.startsWith("tank_")) {
            // Those sets show their own.
            return;
        }
        if (cooldown == null) {
            Hud.cooldown(player, null);
            return;
        }
        String id = " " + player.getUniqueId();
        int left = timers.getOrDefault(cooldown[0] + id, 0) - Bukkit.getCurrentTick();
        // Starstrider only waits once all three dashes are spent.
        if (set.equals("combat_starstrider") && counts.getOrDefault("dashes" + id, 0) < 3) {
            left = 0;
        }
        String key = cooldown[0] + id;
        if (left > 0) {
            counting.add(key);
            Hud.cooldown(player, Component.text(cooldown[1] + " ready in " + ((left + 19) / 20) + "s",
                    NamedTextColor.GRAY));
        } else if (counting.remove(key)) {
            Hud.cooldown(player, Component.text(cooldown[1] + " ready!", NamedTextColor.GREEN));
        } else {
            Hud.cooldown(player, null);
        }
    }

    // Passive abilities.

    /** Runs twice a second. */
    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            String set = worn(player);
            String id = " " + player.getUniqueId();
            String before = lastSet.put(player.getUniqueId(), set);
            showCooldown(player, set);
            if (before != null && !before.equals(set)) {
                // The longer effects end as soon as the set is broken up.
                if (before.equals("combat_celestial_guardian")) {
                    player.removePotionEffect(PotionEffectType.ABSORPTION);
                } else if (before.equals("mining_silverlight") || before.equals("mining_radiant")) {
                    player.removePotionEffect(PotionEffectType.NIGHT_VISION);
                }
            }
            if (!set.equals("mining_emberstone")
                    || Bukkit.getCurrentTick() > timers.getOrDefault("momentum" + id, 0)) {
                counts.remove("momentum" + id);
                unboost(player, Attribute.BLOCK_BREAK_SPEED, "momentum");
            }
            if (set.equals("combat_dreadnought")) {
                boost(player, Attribute.KNOCKBACK_RESISTANCE, "steady", 1, AttributeModifier.Operation.ADD_NUMBER);
            } else {
                unboost(player, Attribute.KNOCKBACK_RESISTANCE, "steady");
            }
            if (set.isEmpty()) {
                continue;
            }
            double y = player.getLocation().getY();
            boolean dark = player.getLocation().getBlock().getLightFromSky() == 0;
            double max = maxHealth(player);
            switch (set) {
                case "mining_deepstone" -> {
                    if (y < 0) {
                        effect(player, PotionEffectType.HASTE, 40, 1);
                    }
                }
                case "mining_silverlight" -> {
                    if (dark) {
                        effect(player, PotionEffectType.NIGHT_VISION, 300, 1);
                    }
                }
                case "mining_cobalt" -> {
                    if (y < 63) {
                        effect(player, PotionEffectType.SPEED, 40, 1);
                    }
                }
                case "mining_radiant" -> {
                    effect(player, PotionEffectType.NIGHT_VISION, 300, 1);
                    glow(player, 10, true);
                }
                case "mining_celestial_miner" -> {
                    if (player.getFallDistance() > 2) {
                        effect(player, PotionEffectType.SLOW_FALLING, 30, 1);
                    }
                }
                case "combat_moonlit_ranger" -> {
                    long time = player.getWorld().getTime();
                    if (time >= 13000 && time < 23000) {
                        effect(player, PotionEffectType.SPEED, 40, 2);
                    }
                }
                case "combat_guardian" -> {
                    if (player.isSneaking()) {
                        effect(player, PotionEffectType.RESISTANCE, 30, 1);
                    }
                }
                case "combat_paladin" -> {
                    // A longer effect that is not topped up, as renewing it would stop it ever healing.
                    if (player.getHealth() < max / 2 && !player.hasPotionEffect(PotionEffectType.REGENERATION)) {
                        effect(player, PotionEffectType.REGENERATION, 100, 1);
                    }
                }
                case "combat_celestial_guardian" -> {
                    if (ready(player, "absorb", 600)) {
                        effect(player, PotionEffectType.ABSORPTION, 600, 2);
                    }
                }
                case "combat_infernal_champion" -> effect(player, PotionEffectType.FIRE_RESISTANCE, 40, 1);
                case "combat_scout" -> {
                    if (player.isSneaking()) {
                        glow(player, 16, false);
                    }
                }
                default -> {
                }
            }
        }
    }

    private static void glow(Player player, double range, boolean monstersOnly) {
        for (Entity entity : player.getNearbyEntities(range, range, range)) {
            if (entity instanceof Mob mob && (!monstersOnly || entity instanceof Monster)) {
                effect(mob, PotionEffectType.GLOWING, 30, 1);
            }
        }
    }

    private static double maxHealth(LivingEntity entity) {
        AttributeInstance max = entity.getAttribute(Attribute.MAX_HEALTH);
        return max == null ? 20 : max.getValue();
    }

    // Mining.

    private static NamespacedKey placedKey(Block block) {
        return new NamespacedKey("summoners", "placed/" + block.getX() + "/" + block.getY() + "/" + block.getZ());
    }

    /** Remembered with the chunk, so that placing and mining one block again and again earns nothing. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlock();
        block.getChunk().getPersistentDataContainer().set(placedKey(block), PersistentDataType.BYTE, (byte) 1);
    }

    /** Looked up before the summoner listener forgets about the block. */
    @EventHandler(priority = EventPriority.LOW)
    public void beforeBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        BlockKey key = BlockKey.of(block);
        PersistentDataContainer chunk = block.getChunk().getPersistentDataContainer();
        if (chunk.has(placedKey(block)) || plugin.store().generated.containsKey(key)
                || plugin.store().placed.containsKey(key)) {
            notNatural.add(key);
        } else {
            notNatural.remove(key);
        }
    }

    private static boolean isOre(Material type) {
        return type.name().endsWith("_ORE") || type == Material.ANCIENT_DEBRIS;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMine(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        boolean natural = !notNatural.remove(BlockKey.of(block));
        block.getChunk().getPersistentDataContainer().remove(placedKey(block));
        unboost(player, Attribute.BLOCK_BREAK_SPEED, "obsidian");
        Material type = block.getType();
        if (player.getGameMode() == GameMode.CREATIVE || type.getHardness() <= 0) {
            return;
        }
        String set = worn(player);
        if (!set.startsWith("mining_")) {
            return;
        }
        boolean ore = isOre(type);
        UUID id = player.getUniqueId();
        ItemStack tool = player.getInventory().getItemInMainHand();
        switch (set.substring("mining_".length())) {
            case "copperbound" -> {
                if (chance(1)) {
                    effect(player, PotionEffectType.HASTE, 100, 2);
                }
            }
            case "ironclad_miner" -> {
                if (ore && chance(1)) {
                    vein(player, block);
                }
            }
            case "dragonstone" -> {
                if (ore) {
                    vein(player, block);
                }
            }
            case "emberstone" -> {
                int stacks = Math.min(20, count(player, "momentum"));
                timers.put("momentum " + id, Bukkit.getCurrentTick() + 60);
                boost(player, Attribute.BLOCK_BREAK_SPEED, "momentum", stacks / 100.0,
                        AttributeModifier.Operation.ADD_SCALAR);
            }
            case "goldseeker" -> {
                long balance = economy.balance(id);
                if (natural && balance > 0 && chance(1)) {
                    long gain = Math.max(1, balance / 100);
                    economy.add(id, gain);
                    player.sendActionBar(Component.text("Goldseeker: +" + gain + " coins", NamedTextColor.GOLD));
                }
            }
            case "amethyst" -> {
                if (chance(1)) {
                    showOres(player, block);
                }
            }
            case "emeraldheart" -> bonus(block, natural, 1, Material.EMERALD);
            case "diamondcore" -> bonus(block, natural, 0.5, Material.DIAMOND);
            case "ancient_relic" -> bonus(block, natural, 0.2, Material.ANCIENT_DEBRIS);
            case "frostbite" -> {
                // Turning lava to stone changes the world, which only Owner and Mod may do.
                if (plugin.protection().exempt(player)) {
                    freezeLava(block);
                }
            }
            case "magmaforged" -> {
                if (chance(1)) {
                    timers.put("overheat " + id, Bukkit.getCurrentTick() + 100);
                    player.sendActionBar(Component.text("Overheated! Stone breaks instantly", NamedTextColor.RED));
                }
            }
            case "quartzweave" -> {
                if (natural) {
                    event.setExpToDrop(event.getExpToDrop() * 2);
                }
            }
            case "lapis_seeker" -> {
                if (natural) {
                    // A quarter extra, rounded up or down by chance so that it averages out.
                    double extra = (ore ? 5 : 1) * 0.25;
                    economy.addMiningXp(id, (long) extra + (chance(100 * (extra % 1)) ? 1 : 0));
                }
            }
            case "primordial" -> {
                if (natural) {
                    economy.addMiningXp(id, ore ? 5 : 1);
                }
            }
            case "bloodstone" -> {
                if (ore) {
                    effect(player, PotionEffectType.HASTE, 60, 1);
                }
            }
            case "titanium" -> {
                if (chance(2)) {
                    square(player, block, 1, 0);
                }
            }
            case "stormforged" -> {
                if (chance(2)) {
                    block.getWorld().strikeLightningEffect(block.getLocation());
                    square(player, block, 2, 0);
                }
            }
            case "worldbreaker" -> {
                if (player.isSneaking()) {
                    square(player, block, 1, 2);
                }
            }
            case "voidstone" -> {
                if (chance(2)) {
                    bore(player, block);
                }
            }
            case "platinum", "celestial_miner" -> {
                if (natural && event.isDropItems() && chance(set.endsWith("platinum") ? 5 : 10)) {
                    block.getDrops(tool, player).forEach(drop ->
                            block.getWorld().dropItemNaturally(block.getLocation(), drop));
                }
            }
            case "soulcrystal" -> {
                if (count(player, "blocks") % 100 == 0) {
                    effect(player, PotionEffectType.HASTE, 200, 3);
                }
            }
            case "astral" -> {
                if (chance(2)) {
                    effect(player, PotionEffectType.HASTE, 100, 5);
                }
            }
            case "eternal_core" -> {
                if (ore && natural && chance(5)) {
                    BlockData data = block.getBlockData();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (block.getType().isAir()) {
                            block.setBlockData(data);
                        }
                    });
                }
            }
            default -> {
            }
        }
    }

    private static void bonus(Block block, boolean natural, double percent, Material material) {
        if (natural && chance(percent)) {
            block.getWorld().dropItemNaturally(block.getLocation(), new ItemStack(material));
        }
    }

    private static void showOres(Player player, Block centre) {
        for (int x = -6; x <= 6; x++) {
            for (int y = -6; y <= 6; y++) {
                for (int z = -6; z <= 6; z++) {
                    Block block = centre.getRelative(x, y, z);
                    if (isOre(block.getType())) {
                        player.spawnParticle(Particle.HAPPY_VILLAGER, block.getLocation().add(0.5, 0.5, 0.5),
                                8, 0.4, 0.4, 0.4);
                    }
                }
            }
        }
    }

    private static void freezeLava(Block centre) {
        for (int x = -2; x <= 2; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -2; z <= 2; z++) {
                    Block block = centre.getRelative(x, y, z);
                    if (block.getType() == Material.LAVA && block.getBlockData() instanceof Levelled lava) {
                        block.setType(lava.getLevel() == 0 ? Material.OBSIDIAN : Material.COBBLESTONE);
                    }
                }
            }
        }
    }

    /** Runs a tick later, after the first block has gone, and stops any of these breaks setting off more. */
    private void chain(Player player, Runnable breaking) {
        UUID id = player.getUniqueId();
        if (chaining.contains(id)) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && chaining.add(id)) {
                try {
                    breaking.run();
                } finally {
                    chaining.remove(id);
                }
            }
        });
    }

    private void breakExtra(Player player, Block block) {
        if (Tag.MINEABLE_PICKAXE.isTagged(block.getType()) && block.getType().getHardness() >= 0
                && !(block.getState() instanceof TileState)
                && !plugin.store().placed.containsKey(BlockKey.of(block))) {
            player.breakBlock(block);
        }
    }

    /** Every touching block of the same ore, up to a limit. */
    private void vein(Player player, Block start) {
        Material type = start.getType();
        chain(player, () -> {
            Deque<Block> next = new ArrayDeque<>();
            Set<Block> seen = new HashSet<>();
            next.add(start);
            seen.add(start);
            int broken = 0;
            while (!next.isEmpty() && broken < VEIN_LIMIT) {
                Block from = next.poll();
                for (int x = -1; x <= 1; x++) {
                    for (int y = -1; y <= 1; y++) {
                        for (int z = -1; z <= 1; z++) {
                            Block block = from.getRelative(x, y, z);
                            if (seen.add(block) && block.getType() == type && broken < VEIN_LIMIT) {
                                next.add(block);
                                breakExtra(player, block);
                                broken++;
                            }
                        }
                    }
                }
            }
        });
    }

    /** A square facing the player, repeated to the given depth behind the first block. */
    private void square(Player player, Block centre, int radius, int depth) {
        BlockFace face = player.getTargetBlockFace(6);
        if (face == null) {
            return;
        }
        chain(player, () -> {
            for (int d = 0; d <= depth; d++) {
                Block middle = centre.getRelative(face.getOppositeFace(), d);
                for (int a = -radius; a <= radius; a++) {
                    for (int b = -radius; b <= radius; b++) {
                        breakExtra(player, face.getModX() != 0 ? middle.getRelative(0, a, b)
                                : face.getModY() != 0 ? middle.getRelative(a, 0, b) : middle.getRelative(a, b, 0));
                    }
                }
            }
        });
    }

    private void bore(Player player, Block start) {
        BlockFace face = player.getTargetBlockFace(6);
        if (face == null) {
            return;
        }
        chain(player, () -> {
            for (int d = 1; d <= 5; d++) {
                breakExtra(player, start.getRelative(face.getOppositeFace(), d));
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onStartMining(BlockDamageEvent event) {
        Player player = event.getPlayer();
        unboost(player, Attribute.BLOCK_BREAK_SPEED, "obsidian");
        String set = worn(player);
        Material type = event.getBlock().getType();
        if (set.equals("mining_obsidian") && (type == Material.OBSIDIAN || type == Material.CRYING_OBSIDIAN)) {
            boost(player, Attribute.BLOCK_BREAK_SPEED, "obsidian", 2, AttributeModifier.Operation.ADD_SCALAR);
        } else if (set.equals("mining_magmaforged") && STONE.contains(type)
                && Bukkit.getCurrentTick() < timers.getOrDefault("overheat " + player.getUniqueId(), 0)
                && !plugin.store().placed.containsKey(BlockKey.of(event.getBlock()))) {
            event.setInstaBreak(true);
        }
    }

    @EventHandler
    public void onStopMining(BlockDamageAbortEvent event) {
        unboost(event.getPlayer(), Attribute.BLOCK_BREAK_SPEED, "obsidian");
    }

    // Movement moves: sneak twice.

    @EventHandler(ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        if (!event.isSneaking() || player.getGameMode() == GameMode.SPECTATOR || player.isInsideVehicle()) {
            return;
        }
        String id = "sneak " + player.getUniqueId();
        int now = Bukkit.getCurrentTick();
        if (now > timers.getOrDefault(id, 0)) {
            // The first tap: wait briefly for a second.
            timers.put(id, now + 8);
            return;
        }
        timers.remove(id);
        switch (worn(player)) {
            case "combat_featherstep" -> {
                if (ready(player, "dash", 100)) {
                    dash(player, 0.9);
                }
            }
            case "combat_swiftwind" -> {
                if (ready(player, "dash", 100)) {
                    dash(player, 1.8);
                }
            }
            case "combat_starstrider" -> {
                // Three dashes, then ten seconds to get them back.
                if (ready(player, "refill", 200)) {
                    counts.remove("dashes " + player.getUniqueId());
                }
                if (count(player, "dashes") <= 3) {
                    dash(player, 1.2);
                }
            }
            case "combat_windrunner" -> {
                if (!standing(player) && ready(player, "jump", 60)) {
                    player.setVelocity(player.getVelocity().setY(0.7));
                    player.setFallDistance(0);
                }
            }
            case "combat_warlord" -> {
                if (ready(player, "shockwave", 200)) {
                    for (Mob mob : mobsNear(player, 5)) {
                        Vector away = mob.getLocation().toVector().subtract(player.getLocation().toVector()).setY(0);
                        if (away.lengthSquared() > 0.001) {
                            mob.setVelocity(away.normalize().multiply(1.4).setY(0.5));
                        }
                    }
                    player.getWorld().spawnParticle(Particle.EXPLOSION, player.getLocation(), 6, 2, 0.2, 2);
                }
            }
            case "combat_voidwalker" -> {
                if (ready(player, "blink", 100)) {
                    blink(player);
                }
            }
            default -> {
            }
        }
    }

    private static boolean standing(Player player) {
        return !player.getLocation().subtract(0, 0.1, 0).getBlock().isPassable();
    }

    private static void dash(Player player, double speed) {
        Vector forward = player.getLocation().getDirection().setY(0);
        if (forward.lengthSquared() > 0.001) {
            player.setVelocity(forward.normalize().multiply(speed).setY(0.25));
        }
    }

    /** Moves up to 6 blocks along the view, stopping before anything solid. */
    private static void blink(Player player) {
        Location start = player.getLocation();
        Vector step = start.getDirection().multiply(0.5);
        Location best = start.clone();
        Location probe = start.clone();
        for (int i = 0; i < 12; i++) {
            probe.add(step);
            if (!probe.getBlock().isPassable() || !probe.clone().add(0, 1, 0).getBlock().isPassable()) {
                break;
            }
            best = probe.clone();
        }
        player.teleport(best);
        player.setFallDistance(0);
    }

    // Combat.

    private static java.util.List<Mob> mobsNear(Entity centre, double range) {
        return centre.getNearbyEntities(range, range, range).stream()
                .filter(e -> e instanceof Mob).map(e -> (Mob) e).toList();
    }

    /** Extra damage from an ability, a tick later so that the first hit does not swallow it. */
    private void hurt(Player player, LivingEntity target, double amount) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (target.isValid() && !target.isDead() && player.isOnline()) {
                target.setNoDamageTicks(0);
                dealing = true;
                try {
                    target.damage(amount * DamageSets.ABILITY_SCALE * Enchants.overcharge(player), player);
                } finally {
                    dealing = false;
                }
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        boolean arrow = event.getDamager() instanceof AbstractArrow;
        Object source = event.getDamager() instanceof AbstractArrow shot ? shot.getShooter() : event.getDamager();
        if (dealing || !(source instanceof Player player) || !(event.getEntity() instanceof LivingEntity target)
                || target == player) {
            return;
        }
        String set = worn(player);
        if (!set.startsWith("combat_")) {
            return;
        }
        switch (set.substring("combat_".length())) {
            case "falconer" -> {
                if (arrow) {
                    effect(target, PotionEffectType.GLOWING, 100, 1);
                }
            }
            case "galehunter" -> {
                if (arrow) {
                    Vector push = event.getDamager().getVelocity().setY(0);
                    if (push.lengthSquared() > 0.001) {
                        Bukkit.getScheduler().runTask(plugin,
                                () -> target.setVelocity(push.normalize().multiply(1.5).setY(0.4)));
                    }
                }
            }
            case "tempest_archer" -> {
                if (arrow && count(player, "arrows") % 5 == 0) {
                    target.getWorld().strikeLightningEffect(target.getLocation());
                    hurt(player, target, 8);
                }
            }
            case "skypiercer" -> {
                if (!standing(player)) {
                    event.setDamage(event.getDamage() * 1.4);
                }
            }
            case "berserker" -> {
                if (player.getHealth() < maxHealth(player) / 2) {
                    event.setDamage(event.getDamage() * 1.5);
                }
            }
            case "bloodletter" -> {
                if (chance(10)) {
                    for (int second = 1; second <= 4; second++) {
                        Bukkit.getScheduler().runTaskLater(plugin, () -> hurt(player, target, 2), second * 20L);
                    }
                }
            }
            case "flamekeeper" -> target.setFireTicks(80);
            case "necromancer" -> {
                if (chance(5)) {
                    effect(target, PotionEffectType.WITHER, 80, 2);
                }
            }
            case "thunderlord" -> {
                if (chance(5)) {
                    target.getWorld().strikeLightningEffect(target.getLocation());
                    hurt(player, target, 10);
                }
            }
            case "dragon_knight" -> {
                if (chance(10)) {
                    target.getWorld().spawnParticle(Particle.FLAME, target.getLocation(), 60, 1.5, 0.5, 1.5, 0.05);
                    for (Mob mob : mobsNear(target, 3)) {
                        mob.setFireTicks(80);
                        hurt(player, mob, 4);
                    }
                }
            }
            case "infernal_champion" -> {
                if (player.getFireTicks() > 0) {
                    event.setDamage(event.getDamage() * 1.3);
                }
            }
            case "abyssal_king" -> {
                if (chance(10)) {
                    effect(target, PotionEffectType.BLINDNESS, 60, 1);
                    effect(target, PotionEffectType.WEAKNESS, 60, 1);
                }
            }
            case "world_eater" -> {
                if (count(player, "hits") % 10 == 0) {
                    target.getWorld().spawnParticle(Particle.EXPLOSION, target.getLocation(), 8, 2, 0.5, 2);
                    mobsNear(target, 4).forEach(mob -> hurt(player, mob, 10));
                }
            }
            case "hunters" -> {
                if (target instanceof Animals) {
                    event.setDamage(event.getDamage() * 1.2);
                }
            }
            case "venomfang" -> {
                if (chance(10)) {
                    effect(target, PotionEffectType.POISON, 80, 2);
                }
            }
            case "stormcaller" -> {
                if (chance(3)) {
                    mobsNear(target, 5).stream().limit(3).forEach(mob -> {
                        mob.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, mob.getLocation().add(0, 1, 0), 20);
                        hurt(player, mob, 6);
                    });
                }
            }
            case "chronomancer" -> {
                if (chance(5)) {
                    mobsNear(player, 6).forEach(mob -> effect(mob, PotionEffectType.SLOWNESS, 60, 3));
                }
            }
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        Entity attacker = null;
        boolean arrow = false;
        if (event instanceof EntityDamageByEntityEvent hit) {
            arrow = hit.getDamager() instanceof AbstractArrow;
            attacker = hit.getDamager() instanceof AbstractArrow shot && shot.getShooter() instanceof Entity shooter
                    ? shooter : hit.getDamager();
        }
        switch (worn(player)) {
            case "mining_glacium" -> {
                if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
                    event.setCancelled(true);
                }
            }
            case "combat_iron_vanguard" -> {
                if (attacker != null && chance(5)) {
                    event.setCancelled(true);
                }
            }
            case "combat_phantom" -> {
                if (attacker != null && chance(10)) {
                    event.setCancelled(true);
                }
            }
            case "combat_crystal_knight" -> {
                if (arrow && chance(20)) {
                    event.setCancelled(true);
                }
            }
            case "combat_copperguard" -> {
                if (attacker instanceof Mob mob) {
                    hurt(player, mob, event.getDamage() * 0.1);
                }
            }
            case "combat_frostwarden" -> {
                if (attacker instanceof LivingEntity living) {
                    effect(living, PotionEffectType.SLOWNESS, 60, 2);
                }
            }
            default -> {
            }
        }
    }

    /** Last, so that only a hit that really would kill uses it up. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFatal(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && event.getFinalDamage() >= player.getHealth()
                && event.getCause() != EntityDamageEvent.DamageCause.KILL
                && event.getCause() != EntityDamageEvent.DamageCause.VOID
                && worn(player).equals("combat_soulforged") && ready(player, "soul", 6000)) {
            event.setCancelled(true);
            player.setHealth(Math.min(6, maxHealth(player)));
            effect(player, PotionEffectType.RESISTANCE, 60, 3);
            player.sendMessage(Component.text("Your Soulforged armour saved you!", NamedTextColor.AQUA));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent event) {
        Player player = event.getEntity().getKiller();
        if (player == null || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        switch (worn(player)) {
            case "combat_bone_reaper" -> player.setHealth(Math.min(maxHealth(player), player.getHealth() + 2));
            case "combat_shadowstalker" -> effect(player, PotionEffectType.INVISIBILITY, 60, 1);
            case "combat_bandits" -> economy.add(player.getUniqueId(), 5);
            case "combat_eternal_sovereign" -> economy.addCombatXp(player.getUniqueId(),
                    Math.max(1, Economy.combatReward(mob) / 4));
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player player && event.getProjectile() instanceof AbstractArrow arrow
                && worn(player).equals("combat_fletchers") && event.shouldConsumeItem() && chance(10)) {
            event.setConsumeItem(false);
            // The kept arrow must not also be picked up off the ground.
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            Bukkit.getScheduler().runTask(plugin, player::updateInventory);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        String end = " " + event.getPlayer().getUniqueId();
        // Long waits are kept, so that rejoining does not reset them.
        counts.keySet().removeIf(key -> key.endsWith(end));
        timers.keySet().removeIf(key -> key.endsWith(end) && !key.startsWith("soul ")
                && !key.startsWith("absorb "));
    }
}
