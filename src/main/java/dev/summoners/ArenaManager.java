package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.ItemStack;
import org.bukkit.structure.Structure;
import org.bukkit.util.BlockVector;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Runs boss fights. Each fight gets its own pasted copy of an arena in an empty world: one row per arena,
 * one column per fight, far enough apart that players never meet.
 */
final class ArenaManager implements Listener, Runnable {

    private static final String WORLD = "summoners_arenas";
    private static final int SPACING = 1000;
    private static final int HEIGHT = 100;
    /** A player this far from their copy has left the fight. */
    private static final int LEAVE_DISTANCE = 300;

    private static final class Fight {
        Arena arena;
        int column;
        Location origin;
        final List<Mob> bosses = new ArrayList<>();
        /** Runs left before a won fight sends the player back, or -1 while fighting. */
        int leaving = -1;
        /** Everyone still in the fight. */
        final List<UUID> members = new ArrayList<>();
        /** Drops that did not fit in a member's inventory. */
        final Map<UUID, List<ItemStack>> overflow = new HashMap<>();
    }

    /** An empty world. */
    private static final class EmptyGenerator extends ChunkGenerator {
        @Override
        public Location getFixedSpawnLocation(World world, Random random) {
            return new Location(world, 0.5, HEIGHT, 0.5);
        }
    }

    private final SummonersPlugin plugin;
    private final ArenaStore arenas;
    private final Economy economy;
    private final MobSpawning mobs;
    private final Map<UUID, Fight> fights = new HashMap<>();
    private World world;

    ArenaManager(SummonersPlugin plugin, ArenaStore arenas, Economy economy, MobSpawning mobs) {
        this.plugin = plugin;
        this.arenas = arenas;
        this.economy = economy;
        this.mobs = mobs;
    }

    ArenaStore arenas() {
        return arenas;
    }

    /** Creates or loads the arena world. Returns null if the server refuses. */
    World world() {
        if (world == null) {
            world = new WorldCreator(WORLD).generator(new EmptyGenerator()).createWorld();
        }
        return world;
    }

    private boolean inArenaWorld(Entity entity) {
        return entity.getWorld().getName().equals(WORLD);
    }

    // Saving arenas.

    /** Saves the blocks of an arena's build area. Returns an error message, or null. */
    String capture(Arena arena) {
        World source = arena.world == null ? null : Bukkit.getWorld(UUID.fromString(arena.world));
        if (source == null) {
            return "The world this arena was built in is not loaded.";
        }
        try {
            Structure structure = Bukkit.getStructureManager().createStructure();
            structure.fill(new Location(source, arena.minX, arena.minY, arena.minZ),
                    new BlockVector(arena.sizeX, arena.sizeY, arena.sizeZ), true);
            File file = arenas.structureFile(arena);
            Files.createDirectories(file.getParentFile().toPath());
            Bukkit.getStructureManager().saveStructure(file, structure);
            return null;
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save arena " + arena.name, e);
            return "Could not save the arena. See the server console.";
        }
    }

    // Starting and ending fights.

    void start(Player player, Arena arena) {
        start(player, arena, false);
    }

    /** The first arena with this boss in it that is ready to fight in, or null. */
    Arena withBoss(String boss) {
        return arenas.all().stream().filter(a -> a.ready() && a.bosses.stream().anyMatch(boss::equalsIgnoreCase))
                .findFirst().orElse(null);
    }

    /** The tutorial fight is open to new players whatever the arena's level or cooldown. */
    void start(Player player, Arena arena, boolean tutorial) {
        UUID id = player.getUniqueId();
        if (fights.containsKey(id) || inArenaWorld(player)) {
            error(player, "You are already in an arena. Use /boss leave first.");
            return;
        }
        List<SummonerType> types = new ArrayList<>();
        for (String name : arena.bosses) {
            types.add(plugin.store().byName(true, name));
        }
        if (!arena.ready() || types.isEmpty() || types.stream().anyMatch(t -> t == null || t.mob == null)) {
            error(player, "That arena is not set up yet.");
            return;
        }
        String barred = tutorial ? null : barred(player, arena);
        if (barred != null) {
            error(player, barred);
            return;
        }
        if (player.isDead() || world() == null) {
            error(player, "The arena could not be opened.");
            return;
        }

        if (world.getDifficulty() == Difficulty.PEACEFUL) {
            error(player, "Bosses cannot spawn on peaceful difficulty.");
            return;
        }

        Fight fight = new Fight();
        fight.arena = arena;
        while (taken(arena, fight.column)) {
            fight.column++;
        }
        fight.origin = new Location(world, fight.column * SPACING, HEIGHT, arena.row * SPACING);
        try {
            Structure structure = Bukkit.getStructureManager().loadStructure(arenas.structureFile(arena));
            tickets(fight, true);
            clear(fight);
            structure.place(fight.origin, true, StructureRotation.NONE, Mirror.NONE, 0, 1.0f, new Random());
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not paste arena " + arena.name, e);
            tickets(fight, false);
            error(player, "The arena could not be loaded.");
            return;
        }
        // Any mobs that were standing in the build when it was saved.
        entities(fight).stream().filter(entity -> entity instanceof Mob).forEach(Entity::remove);

        if (!join(player, fight)) {
            tickets(fight, false);
            error(player, "You could not be moved to the arena.");
            return;
        }
        for (SummonerType type : types) {
            Mob boss = mobs.spawnBoss(spot(fight, arena.bossSpot), type);
            if (boss == null || !boss.isValid()) {
                error(player, "A boss could not be spawned.");
                end(player, true);
                return;
            }
            boss.setTarget(player);
            fight.bosses.add(boss);
        }
        arenas.startCooldown(arena, id);
        player.sendMessage(Component.text("Fight! Use /boss leave to give up.", NamedTextColor.GOLD));

        // The rest of the party comes too, if they could have started this fight themselves.
        for (Player member : Parties.others(player)) {
            String reason = fights.containsKey(member.getUniqueId()) || inArenaWorld(member)
                    ? "You are already in an arena."
                    : member.isDead() ? "You are dead." : barred(member, arena);
            if (reason == null && !join(member, fight)) {
                reason = "You could not be moved to the arena.";
            }
            if (reason == null) {
                arenas.startCooldown(arena, member.getUniqueId());
                member.sendMessage(Component.text("You joined " + player.getName()
                        + "'s boss fight. Use /boss leave to give up.", NamedTextColor.GOLD));
            } else {
                error(member, "You could not join your party's boss fight. " + reason);
                error(player, member.getName() + " could not join.");
            }
        }
        scaleToParty(fight);
    }

    /** How much more health a boss has for each player after the first. */
    private static final double EXTRA_PLAYER = 0.75;

    /** Set once, from everyone who got in, so that the boss does not weaken as players fall. */
    private void scaleToParty(Fight fight) {
        int players = fight.members.size();
        if (players < 2) {
            return;
        }
        double times = 1 + EXTRA_PLAYER * (players - 1);
        fight.bosses.forEach(boss -> MobSpawning.multiplyHealth(boss, times));
        fight.members.stream().map(Bukkit::getPlayer).filter(member -> member != null).forEach(member ->
                member.sendMessage(Component.text("The boss has " + Math.round(times * 100) + "% health for "
                        + players + " players.", NamedTextColor.YELLOW)));
    }

    /** Why this player may not fight in this arena yet, or null if they may. */
    private String barred(Player player, Arena arena) {
        long level = Economy.level(economy.combatXp(player.getUniqueId()));
        if (level < arena.level) {
            return "You need combat level " + arena.level + " for this boss. You are level " + level + ".";
        }
        long wait = arenas.cooldownLeft(arena, player.getUniqueId());
        return wait > 0 ? "You can fight this boss again in " + (wait / 60) + "m " + (wait % 60) + "s." : null;
    }

    private boolean join(Player player, Fight fight) {
        UUID id = player.getUniqueId();
        player.leaveVehicle();
        arenas.setReturn(id, player.getLocation());
        Location start = spot(fight, fight.arena.playerSpot);
        start.setYaw(fight.arena.playerYaw);
        if (!player.teleport(start)) {
            arenas.clearReturn(id);
            return false;
        }
        fight.members.add(id);
        fights.put(id, fight);
        return true;
    }

    private boolean taken(Arena arena, int column) {
        return fights.values().stream().anyMatch(f -> f.arena.row == arena.row && f.column == column);
    }

    private static Location spot(Fight fight, Vector offset) {
        return fight.origin.clone().add(offset);
    }

    private List<Entity> entities(Fight fight) {
        Location o = fight.origin;
        BoundingBox box = new BoundingBox(o.getX(), o.getY(), o.getZ(), o.getX() + fight.arena.sizeX,
                o.getY() + fight.arena.sizeY, o.getZ() + fight.arena.sizeZ).expand(16);
        return new ArrayList<>(o.getWorld().getNearbyEntities(box, entity -> !(entity instanceof Player)));
    }

    private void clear(Fight fight) {
        entities(fight).forEach(Entity::remove);
    }

    private void tickets(Fight fight, boolean add) {
        int minX = fight.origin.getBlockX() >> 4;
        int minZ = fight.origin.getBlockZ() >> 4;
        int maxX = (fight.origin.getBlockX() + fight.arena.sizeX) >> 4;
        int maxZ = (fight.origin.getBlockZ() + fight.arena.sizeZ) >> 4;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (add) {
                    fight.origin.getWorld().addPluginChunkTicket(x, z, plugin);
                } else {
                    fight.origin.getWorld().removePluginChunkTicket(x, z, plugin);
                }
            }
        }
    }

    /** Ends a fight and, if asked, sends the player back to where they started. */
    void end(Player player, boolean sendBack) {
        Fight fight = fights.remove(player.getUniqueId());
        // Read before sendBack forgets it.
        Location home = arenas.returnPlace(player.getUniqueId());
        if (fight != null) {
            fight.members.remove(player.getUniqueId());
            // The copy stays while anyone else is still in it.
            if (fight.members.isEmpty()) {
                clear(fight);
                tickets(fight, false);
            }
        }
        if (sendBack && !player.isDead()) {
            sendBack(player);
        }
        if (fight != null) {
            fight.overflow.getOrDefault(player.getUniqueId(), List.of()).forEach(item -> home.getWorld().dropItem(home, item));
        }
    }

    private void sendBack(Player player) {
        player.leaveVehicle();
        if (player.teleport(arenas.returnPlace(player.getUniqueId()))) {
            player.setFallDistance(0);
            player.setFireTicks(0);
            arenas.clearReturn(player.getUniqueId());
        }
    }

    /** Ends every fight in an arena, before it is changed or deleted. */
    void endAll(Arena arena) {
        fights.entrySet().stream().filter(e -> arena == null || e.getValue().arena == arena)
                .map(Map.Entry::getKey).toList().forEach(id -> {
                    Player player = Bukkit.getPlayer(id);
                    if (player != null) {
                        end(player, true);
                    }
                });
    }

    boolean fighting(Player player) {
        return fights.containsKey(player.getUniqueId());
    }

    /** Runs twice a second. */
    @Override
    public void run() {
        // Once per fight, however many are in it.
        for (Fight fight : fights.values().stream().distinct().toList()) {
            if (fight.leaving > 0) {
                fight.leaving--;
            }
        }
        for (UUID id : List.copyOf(fights.keySet())) {
            Player player = Bukkit.getPlayer(id);
            Fight fight = fights.get(id);
            if (player == null || fight == null || player.isDead()) {
                continue;
            }
            if (player.getWorld() != fight.origin.getWorld()
                    || Math.abs(player.getLocation().getX() - fight.origin.getX()) > LEAVE_DISTANCE
                    || Math.abs(player.getLocation().getZ() - fight.origin.getZ()) > LEAVE_DISTANCE) {
                // Teleported away by something else, so leave them where they are.
                end(player, false);
                arenas.clearReturn(id);
            } else if (fight.leaving >= 0) {
                if (fight.leaving == 0) {
                    end(player, true);
                }
            } else if (fight.bosses.stream().anyMatch(boss -> !boss.isValid() && !boss.isDead())) {
                error(player, "A boss disappeared, so your cooldown has been reset.");
                for (UUID member : List.copyOf(fight.members)) {
                    arenas.clearCooldown(fight.arena, member);
                    Player other = Bukkit.getPlayer(member);
                    if (other != null) {
                        end(other, true);
                    }
                }
            } else {
                for (Mob boss : fight.bosses) {
                    if (boss.isDead()) {
                        continue;
                    }
                    if (boss.getLocation().getY() < HEIGHT - 5) {
                        // Knocking a boss into the void must not count as a win.
                        MossGolem.letGo(boss);
                        boss.teleport(spot(fight, fight.arena.bossSpot));
                        boss.setFallDistance(0);
                    }
                    // Keeps neutral mobs, such as golems, attacking.
                    if (!(boss.getTarget() instanceof Player target)
                            || !fight.members.contains(target.getUniqueId()) || target.isDead()) {
                        boss.setTarget(player);
                    }
                }
            }
        }
    }

    /** Gives the drops straight to the player, as they are about to leave the arena. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBossDeath(EntityDeathEvent event) {
        for (Map.Entry<UUID, Fight> entry : fights.entrySet()) {
            Fight fight = entry.getValue();
            Player player = Bukkit.getPlayer(entry.getKey());
            if (indexOf(fight, event.getEntity()) < 0 || fight.leaving >= 0 || player == null || player.isDead()) {
                continue;
            }
            // Everyone in the fight gets the drops and XP, as each has used up their own cooldown.
            List<Player> members = fight.members.stream().map(Bukkit::getPlayer)
                    .filter(member -> member != null && !member.isDead()).map(Player.class::cast).toList();
            for (Player member : members) {
                for (ItemStack drop : event.getDrops()) {
                    fight.overflow.computeIfAbsent(member.getUniqueId(), key -> new ArrayList<>())
                            .addAll(member.getInventory().addItem(drop.clone()).values());
                }
                member.giveExp(event.getDroppedExp());
            }
            event.getDrops().clear();
            event.setDroppedExp(0);
            fight.bosses.remove(indexOf(fight, event.getEntity()));
            if (fight.bosses.isEmpty()) {
                fight.leaving = 10;
                members.forEach(member -> member.sendMessage(
                        Component.text("Victory! Going back in 5 seconds.", NamedTextColor.GREEN)));
            } else {
                members.forEach(member -> member.sendMessage(Component.text(
                        "Boss defeated! " + fight.bosses.size() + " to go.", NamedTextColor.YELLOW)));
            }
            return;
        }
    }

    /** Where this entity is in the fight's list of bosses, or -1. */
    private static int indexOf(Fight fight, Entity entity) {
        for (int i = 0; i < fight.bosses.size(); i++) {
            if (fight.bosses.get(i).getUniqueId().equals(entity.getUniqueId())) {
                return i;
            }
        }
        return -1;
    }

    @EventHandler(ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (event.getTransformedEntity() instanceof Mob changed) {
            for (Fight fight : fights.values()) {
                int index = indexOf(fight, event.getEntity());
                if (index >= 0) {
                    fight.bosses.set(index, changed);
                }
            }
        }
    }

    // Players dying, leaving and coming back.

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (!inArenaWorld(player)) {
            return;
        }
        event.setKeepInventory(true);
        event.getDrops().clear();
        event.setKeepLevel(true);
        event.setDroppedExp(0);
        end(player, false);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (inArenaWorld(player)) {
            event.setRespawnLocation(arenas.returnPlace(player.getUniqueId()));
            arenas.clearReturn(player.getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (fighting(event.getPlayer())) {
            end(event.getPlayer(), true);
        }
    }

    /** Covers a crash or restart in the middle of a fight. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (inArenaWorld(player) && !player.isDead() && arenas.hasReturn(player.getUniqueId())) {
            sendBack(player);
        }
    }

    // The arenas themselves cannot be changed.

    private void protect(Cancellable event, World where) {
        if (where.getName().equals(WORLD)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        protect(event, event.getBlock().getWorld());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        protect(event, event.getBlock().getWorld());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        protect(event, event.getBlock().getWorld());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        protect(event, event.getBlock().getWorld());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        protect(event, event.getBlock().getWorld());
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent event) {
        protect(event, event.getBlock().getWorld());
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent event) {
        protect(event, event.getBlock().getWorld());
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (inArenaWorld(event.getEntity())) {
            event.blockList().clear();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (event.getBlock().getWorld().getName().equals(WORLD)) {
            event.blockList().clear();
        }
    }

    // The mobs in an arena, including any a boss summons, never fight each other.

    @EventHandler(ignoreCancelled = true)
    public void onMobTarget(EntityTargetEvent event) {
        // Players' summoned helpers are the exception: fighting mobs is what they are for.
        if (event.getEntity() instanceof Mob && event.getTarget() instanceof Mob && inArenaWorld(event.getEntity())
                && !event.getEntity().getPersistentDataContainer().has(DamageSets.MINION)) {
            event.setCancelled(true);
        }
    }

    /** Covers stray arrows, fireballs and explosions, which would otherwise start a fight. */
    @EventHandler(ignoreCancelled = true)
    public void onMobDamage(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Mob && inArenaWorld(event.getEntity())
                && source(event.getDamager()) instanceof Mob) {
            event.setCancelled(true);
        }
    }

    /** Who is behind a hit: the shooter of an arrow, for example, rather than the arrow. */
    private static Object source(Entity damager) {
        if (damager instanceof Projectile projectile) {
            return projectile.getShooter();
        }
        if (damager instanceof EvokerFangs fangs) {
            return fangs.getOwner();
        }
        if (damager instanceof AreaEffectCloud cloud) {
            return cloud.getSource();
        }
        if (damager instanceof TNTPrimed tnt) {
            return tnt.getSource();
        }
        return damager;
    }

    /** Stops undead bosses burning in daylight. Fire from players, lava and so on still works. */
    @EventHandler(ignoreCancelled = true)
    public void onCombust(EntityCombustEvent event) {
        if (!(event instanceof EntityCombustByEntityEvent) && !(event instanceof EntityCombustByBlockEvent)
                && event.getEntity() instanceof Mob && inArenaWorld(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onNaturalSpawn(CreatureSpawnEvent event) {
        CreatureSpawnEvent.SpawnReason reason = event.getSpawnReason();
        if (inArenaWorld(event.getEntity()) && (reason == CreatureSpawnEvent.SpawnReason.NATURAL
                || reason == CreatureSpawnEvent.SpawnReason.PATROL)) {
            event.setCancelled(true);
        }
    }

    private static void error(Player player, String text) {
        player.sendMessage(Component.text(text, NamedTextColor.RED));
    }
}
