package dev.summoners;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.util.Vector;
import org.bukkit.entity.Arrow;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/** The abilities of drills and mining tools. */
final class ToolListener implements Listener, Runnable {

    private static final long COOLDOWN_MILLIS = 3000;
    private static final Set<Material> ORE_DROPS = Set.of(Material.COAL, Material.RAW_IRON, Material.RAW_COPPER,
            Material.RAW_GOLD, Material.GOLD_NUGGET, Material.REDSTONE, Material.LAPIS_LAZULI, Material.DIAMOND,
            Material.EMERALD, Material.QUARTZ, Material.AMETHYST_SHARD, Material.ANCIENT_DEBRIS);
    private static final Map<Material, Material> SMELTS = Map.of(Material.RAW_IRON, Material.IRON_INGOT,
            Material.RAW_GOLD, Material.GOLD_INGOT, Material.RAW_COPPER, Material.COPPER_INGOT,
            Material.ANCIENT_DEBRIS, Material.NETHERITE_SCRAP);

    private final SummonersPlugin plugin;
    private final Map<UUID, Long> lastUse = new HashMap<>();
    /** Players whose drill is currently breaking extra blocks, so those do not spread further. */
    final Set<UUID> drilling = new HashSet<>();
    /** The server tick at which each player's bow can shoot again. */
    private final Map<UUID, Double> nextShot = new HashMap<>();

    ToolListener(SummonersPlugin plugin) {
        this.plugin = plugin;
    }

    private static String idOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return "";
        }
        return stack.getItemMeta().getPersistentDataContainer()
                .getOrDefault(Catalogue.ID_KEY, PersistentDataType.STRING, "");
    }

    /** The lantern and magnet work just by being carried. */
    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getGameMode() == GameMode.SPECTATOR || player.isDead()) {
                continue;
            }
            if (idOf(player.getInventory().getItemInMainHand()).equals("tool_mining_lantern")
                    || idOf(player.getInventory().getItemInOffHand()).equals("tool_mining_lantern")) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 260, 0, true, false));
            }
            boolean magnet = idOf(player.getInventory().getItemInOffHand()).equals("tool_ore_magnet");
            for (int slot = 0; slot < 9 && !magnet; slot++) {
                magnet = idOf(player.getInventory().getItem(slot)).equals("tool_ore_magnet");
            }
            if (magnet) {
                for (Entity entity : player.getNearbyEntities(6, 6, 6)) {
                    if (entity instanceof Item item && item.getPickupDelay() <= 0
                            && ORE_DROPS.contains(item.getItemStack().getType())) {
                        item.teleport(player.getLocation());
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent event) {
        String id = idOf(event.getItem());
        if (!id.startsWith("tool_") || !event.getAction().isRightClick()) {
            return;
        }
        // Stops the lantern, chest and so on being placed or used in the normal way.
        event.setUseItemInHand(Event.Result.DENY);
        event.setUseInteractedBlock(Event.Result.DENY);
        Player player = event.getPlayer();
        if (event.getHand() == EquipmentSlot.HAND || player.getInventory().getItemInMainHand().isEmpty()) {
            use(player, id);
        }
    }

    private void use(Player player, String id) {
        if (id.equals("tool_mining_lantern") || id.equals("tool_ore_magnet")) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastUse.getOrDefault(player.getUniqueId(), 0L) < COOLDOWN_MILLIS) {
            tell(player, "That is still recharging.");
            return;
        }
        lastUse.put(player.getUniqueId(), now);
        switch (id) {
            case "tool_ore_scanner" -> scanOres(player);
            case "tool_geologists_compass" -> point(player, "ore", 24, ToolListener::isOre);
            case "tool_ancient_relic_finder" -> point(player, "ancient debris", 32,
                    m -> m == Material.ANCIENT_DEBRIS);
            case "tool_excavators_satchel" -> Bukkit.getScheduler().runTask(plugin,
                    () -> player.openInventory(player.getEnderChest()));
            case "tool_portable_refinery" -> refine(player);
            case "tool_seismic_detector" -> senseMobs(player);
            case "tool_treasure_detector" -> findContainers(player);
            case "tool_underground_surveyor" -> survey(player);
            default -> {
            }
        }
    }

    private static void tell(Player player, String text) {
        player.sendMessage(Component.text(text, NamedTextColor.AQUA));
    }

    private static boolean isOre(Material material) {
        return material.name().endsWith("_ORE") || material == Material.ANCIENT_DEBRIS;
    }

    private interface Visitor {
        void visit(int x, int y, int z, Material type);
    }

    /** Looks at every block in a cube around the player, skipping unloaded chunks. */
    private static void scan(Player player, int radius, Visitor visitor) {
        World world = player.getWorld();
        Location at = player.getLocation();
        int minY = Math.max(world.getMinHeight(), at.getBlockY() - radius);
        int maxY = Math.min(world.getMaxHeight() - 1, at.getBlockY() + radius);
        for (int x = at.getBlockX() - radius; x <= at.getBlockX() + radius; x++) {
            for (int z = at.getBlockZ() - radius; z <= at.getBlockZ() + radius; z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                    continue;
                }
                for (int y = minY; y <= maxY; y++) {
                    visitor.visit(x, y, z, world.getBlockAt(x, y, z).getType());
                }
            }
        }
    }

    private static String where(Player player, Location target) {
        Location at = player.getLocation();
        int dx = target.getBlockX() - at.getBlockX();
        int dy = target.getBlockY() - at.getBlockY();
        int dz = target.getBlockZ() - at.getBlockZ();
        return Math.abs(dx) + (dx >= 0 ? " east, " : " west, ")
                + Math.abs(dz) + (dz >= 0 ? " south, " : " north, ")
                + Math.abs(dy) + (dy >= 0 ? " up" : " down");
    }

    private static Location nearest(Player player, int radius, Predicate<Material> wanted) {
        Location at = player.getLocation();
        Location[] best = {null};
        scan(player, radius, (x, y, z, type) -> {
            if (wanted.test(type)) {
                Location found = new Location(player.getWorld(), x, y, z);
                if (best[0] == null || found.distanceSquared(at) < best[0].distanceSquared(at)) {
                    best[0] = found;
                }
            }
        });
        return best[0];
    }

    private void point(Player player, String what, int radius, Predicate<Material> wanted) {
        Location found = nearest(player, radius, wanted);
        if (found == null) {
            tell(player, "No " + what + " within " + radius + " blocks.");
        } else {
            Material type = found.getBlock().getType();
            tell(player, "Nearest " + type.name().toLowerCase().replace('_', ' ') + ": " + where(player, found));
        }
    }

    private void scanOres(Player player) {
        Map<String, Integer> counts = new TreeMap<>();
        scan(player, 12, (x, y, z, type) -> {
            if (isOre(type)) {
                counts.merge(type.name().replace("DEEPSLATE_", "").toLowerCase().replace('_', ' '), 1, Integer::sum);
            }
        });
        tell(player, counts.isEmpty() ? "No ores within 12 blocks." : "Ores within 12 blocks:");
        counts.forEach((name, count) -> tell(player, "  " + name + ": " + count));
    }

    private void refine(Player player) {
        int smelted = 0;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (ItemStack stack : contents) {
            // Only plain items, so renamed or custom ones are never turned into something else.
            if (stack != null && SMELTS.containsKey(stack.getType()) && !stack.hasItemMeta()) {
                Material result = SMELTS.get(stack.getType());
                int amount = stack.getAmount();
                stack.setAmount(0);
                player.getInventory().addItem(new ItemStack(result, amount)).values()
                        .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
                smelted += amount;
            }
        }
        tell(player, smelted == 0 ? "You have nothing to refine." : "Refined " + smelted + " item(s).");
    }

    private void senseMobs(Player player) {
        var mobs = player.getNearbyEntities(32, 32, 32).stream().filter(e -> e instanceof Monster).toList();
        Location at = player.getLocation();
        mobs.stream()
                .min(java.util.Comparator.comparingDouble(e -> e.getLocation().distanceSquared(at)))
                .ifPresentOrElse(
                        e -> tell(player, mobs.size() + " hostile mob(s) nearby. Closest: " + where(player, e.getLocation())),
                        () -> tell(player, "No hostile mobs within 32 blocks."));
    }

    private void findContainers(Player player) {
        World world = player.getWorld();
        Location at = player.getLocation();
        BlockState best = null;
        int count = 0;
        for (int cx = (at.getBlockX() >> 4) - 2; cx <= (at.getBlockX() >> 4) + 2; cx++) {
            for (int cz = (at.getBlockZ() >> 4) - 2; cz <= (at.getBlockZ() >> 4) + 2; cz++) {
                if (!world.isChunkLoaded(cx, cz)) {
                    continue;
                }
                for (BlockState state : world.getChunkAt(cx, cz).getTileEntities()) {
                    if (state instanceof Container) {
                        count++;
                        if (best == null || state.getLocation().distanceSquared(at)
                                < best.getLocation().distanceSquared(at)) {
                            best = state;
                        }
                    }
                }
            }
        }
        tell(player, best == null ? "No containers nearby."
                : count + " container(s) nearby. Closest: " + where(player, best.getLocation()));
    }

    private void survey(Player player) {
        Location cave = nearest(player, 24, m -> m == Material.CAVE_AIR);
        tell(player, cave == null ? "No caves within 24 blocks." : "Nearest cave passage: " + where(player, cave));
        // Group ores into 8-block cubes and report the richest one.
        Map<Location, Integer> areas = new HashMap<>();
        scan(player, 24, (x, y, z, type) -> {
            if (isOre(type)) {
                areas.merge(new Location(player.getWorld(), (x >> 3) * 8 + 4, (y >> 3) * 8 + 4, (z >> 3) * 8 + 4),
                        1, Integer::sum);
            }
        });
        areas.entrySet().stream().max(Map.Entry.comparingByValue()).ifPresentOrElse(
                e -> tell(player, "Richest ground (" + e.getValue() + " ores): " + where(player, e.getKey())),
                () -> tell(player, "No ore-rich ground nearby."));
    }

    /** Drills break a square facing the player. Each block goes through the normal break checks. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrill(BlockBreakEvent event) {
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        String id = idOf(held);
        if (!id.startsWith("drill_") || player.isSneaking() || drilling.contains(player.getUniqueId())) {
            return;
        }
        BlockFace face = player.getTargetBlockFace(6);
        if (face == null) {
            return;
        }
        Block centre = event.getBlock();
        int radius = Catalogue.DRILLS.stream().anyMatch(d -> idOf(d).equals(id)
                && d.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.EFFICIENCY) >= 5) ? 2 : 1;
        // One tick later, so the middle block has finished breaking.
        Bukkit.getScheduler().runTask(plugin, () -> {
            drilling.add(player.getUniqueId());
            try {
                for (int a = -radius; a <= radius; a++) {
                    for (int b = -radius; b <= radius; b++) {
                        if (a == 0 && b == 0 || !idOf(player.getInventory().getItemInMainHand()).equals(id)) {
                            continue;
                        }
                        Block block = face.getModX() != 0 ? centre.getRelative(0, a, b)
                                : face.getModY() != 0 ? centre.getRelative(a, 0, b) : centre.getRelative(a, b, 0);
                        if (Tag.MINEABLE_PICKAXE.isTagged(block.getType()) && block.getType().getHardness() >= 0
                                && !(block.getState() instanceof TileState)
                                && !plugin.store().placed.containsKey(BlockKey.of(block))) {
                            player.breakBlock(block);
                        }
                    }
                }
            } finally {
                drilling.remove(player.getUniqueId());
            }
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!idOf(event.getItemInHand()).isEmpty()) {
            event.setCancelled(true);
        }
    }

    /** Stops gear being used up as a crafting ingredient. */
    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack stack : event.getInventory().getMatrix()) {
            if (!idOf(stack).isEmpty()) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    /**
     * The bows need no arrows, so the game's draw, which only starts when the player has one, is replaced:
     * right-click shoots at once, and holding it keeps shooting.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onBowUse(PlayerInteractEvent event) {
        ItemStack bow = event.getItem();
        String id = idOf(bow);
        String pace = Catalogue.BOW_SPEEDS.get(id);
        // Already denied means the player's level is too low.
        if (pace == null || !event.getAction().isRightClick() || event.useItemInHand() == Event.Result.DENY) {
            return;
        }
        event.setUseItemInHand(Event.Result.DENY);
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.SPECTATOR || event.getClickedBlock() != null
                && !player.isSneaking() && event.getClickedBlock().getState() instanceof Container) {
            return;
        }
        // Held clicks arrive every 4 ticks, so these are multiples of 4.
        int wait = pace.equals("fast") ? 12 : pace.equals("mid") ? 16 : 24;
        int now = Bukkit.getCurrentTick();
        double next = nextShot.getOrDefault(player.getUniqueId(), 0.0);
        if (now < Math.floor(next)) {
            return;
        }
        // Faster attack speed shortens the wait. Part ticks carry over while the button stays held.
        double gap = wait / SpeedSets.haste(player);
        nextShot.put(player.getUniqueId(), (now - next < 4 ? next : now) + gap);

        // A full arrow flies at 3. Power added at the enchant table counts on top of the bow's own.
        int extraPower = Math.max(0, bow.getEnchantmentLevel(Enchantment.POWER) - Catalogue.BOW_TIERS.get(id));
        double damage = Catalogue.arrowDamage(id, wait / 20.0) / 3 + 0.5 * extraPower;
        Vector velocity = player.getLocation().getDirection().multiply(3);
        shoot(player, bow, velocity, damage);
        // Fletcher's armour has no arrows to save, so it sometimes fires a second one instead.
        if (Abilities.worn(player).equals("combat_fletchers") && ThreadLocalRandom.current().nextInt(10) == 0) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && !player.isDead()) {
                    shoot(player, bow, player.getLocation().getDirection().multiply(3), damage);
                }
            }, 6L);
        }
    }

    private static void shoot(Player player, ItemStack bow, Vector velocity, double damage) {
        Arrow arrow = player.launchProjectile(Arrow.class, velocity);
        arrow.setDamage(damage);
        arrow.setCritical(false);
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        if (bow.getEnchantmentLevel(Enchantment.FLAME) > 0) {
            arrow.setFireTicks(2000);
        }
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1f, 1.2f);
    }

    /**
     * Mobs ignore a second hit for half a second, which would waste most of a fast weapon's swings.
     * A fully charged swing with a catalogue weapon skips that wait.
     */
    @EventHandler(ignoreCancelled = true)
    public void onSwing(PrePlayerAttackEntityEvent event) {
        if (event.getAttacked() instanceof LivingEntity target && !(target instanceof Player)
                && event.getPlayer().getAttackCooldown() >= 0.9f
                && idOf(event.getPlayer().getInventory().getItemInMainHand()).startsWith("weapon_")) {
            target.setNoDamageTicks(0);
        }
    }
}
