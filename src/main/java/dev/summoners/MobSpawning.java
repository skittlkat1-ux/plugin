package dev.summoners;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.util.HSVLike;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.SlimeSplitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Spawns mobs for spawner blocks and controls what they hold and drop. */
public final class MobSpawning implements Listener {

    private final Store store;
    private final NamespacedKey typeKey;
    /** Which placed spawner a mob came from. */
    private final NamespacedKey sourceKey;
    private final Set<Mob> alive = new HashSet<>();
    final MossGolem golem = new MossGolem();
    final Flintjaw flintjaw = new Flintjaw();
    final Claymother claymother = new Claymother();
    final TinTinker tinker = new TinTinker();
    final Gritmaw gritmaw = new Gritmaw();
    final IronForeman foreman = new IronForeman();
    final PaleSpire spire = new PaleSpire();
    final Dripfang dripfang = new Dripfang();
    final RedcoreEngine redcore = new RedcoreEngine();
    final NightglassKnight knight = new NightglassKnight();
    final EmeraldHoarder hoarder = new EmeraldHoarder();
    final CrimsonDuelist duelist = new CrimsonDuelist();
    final CinderBrute brute = new CinderBrute();
    final AshenWarlord warlord = new AshenWarlord();
    final HollowQueen queen = new HollowQueen();
    final MountainHeart heart = new MountainHeart();
    /** How close a player must be to see a mob's boss bar. */
    private static final double BAR_RANGE = 64;
    private final Map<Mob, BossBar> bars = new HashMap<>();
    /** How far an aggressive mob looks for a player. */
    private static final double SIGHT = 24;
    /** When each aggressive mob may next hit, in server ticks. */
    private final Map<Mob, Integer> nextHit = new HashMap<>();

    MobSpawning(SummonersPlugin plugin, Store store) {
        this.store = store;
        this.typeKey = new NamespacedKey(plugin, "mob_type");
        this.sourceKey = new NamespacedKey(plugin, "mob_source");
    }

    void spawn(Block block, Location target, SummonerType type) {
        String source = BlockKey.of(block).toString();
        alive.removeIf(mob -> !mob.isValid());
        long existing = alive.stream()
                .filter(mob -> source.equals(mob.getPersistentDataContainer().get(sourceKey, PersistentDataType.STRING)))
                .count();
        Class<? extends Mob> mobClass = type.mob.getEntityClass().asSubclass(Mob.class);
        boolean announced = false;
        for (long i = 0; i < Math.min(type.amount, type.maxMobs - existing); i++) {
            // No random extras, which would add riders and random equipment.
            boolean isGolem = type.name.equalsIgnoreCase(MossGolem.NAME)
                    || type.name.equalsIgnoreCase(Flintjaw.NAME)
                    || type.name.equalsIgnoreCase(Claymother.NAME)
                    || type.name.equalsIgnoreCase(TinTinker.NAME)
                    || type.name.equalsIgnoreCase(Gritmaw.NAME)
                    || type.name.equalsIgnoreCase(IronForeman.NAME)
                    || type.name.equalsIgnoreCase(PaleSpire.NAME)
                    || type.name.equalsIgnoreCase(Dripfang.NAME)
                    || type.name.equalsIgnoreCase(RedcoreEngine.NAME)
                    || type.name.equalsIgnoreCase(NightglassKnight.NAME)
                    || type.name.equalsIgnoreCase(EmeraldHoarder.NAME)
                    || type.name.equalsIgnoreCase(CrimsonDuelist.NAME)
                    || type.name.equalsIgnoreCase(CinderBrute.NAME)
                    || type.name.equalsIgnoreCase(AshenWarlord.NAME)
                    || type.name.equalsIgnoreCase(HollowQueen.NAME)
                    || type.name.equalsIgnoreCase(MountainHeart.NAME);
            Mob spawned = block.getWorld().spawn(scatter(target, isGolem ? 5 : 2), mobClass, false, mob -> {
                mob.getPersistentDataContainer().set(sourceKey, PersistentDataType.STRING, source);
                prepare(mob, type);
            });
            if (spawned.isValid()) {
                alive.add(spawned);
                dress(spawned);
                // One message per spawn, even when several mobs appear together.
                if (type.announce && !announced) {
                    announce(type, spawned);
                    announced = true;
                }
            }
        }
    }

    /** How far from the spawner's spot a mob can appear, in blocks. */
    private static final int SPREAD = 5;

    /**
     * A random spot near the target with ground underneath and room to stand, not through a wall.
     * The target itself if none turns up.
     */
    private static Location scatter(Location target, int height) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        org.bukkit.World world = target.getWorld();
        for (int attempt = 0; attempt < 20; attempt++) {
            double angle = random.nextDouble(Math.PI * 2);
            double distance = 1 + random.nextDouble(SPREAD - 1);
            int x = (int) Math.floor(target.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(target.getZ() + Math.sin(angle) * distance);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }
            for (int y = target.getBlockY() + 2; y >= target.getBlockY() - 4; y--) {
                if (y <= world.getMinHeight() || y >= world.getMaxHeight() - 2) {
                    continue;
                }
                Block floor = world.getBlockAt(x, y - 1, z);
                if (!floor.isSolid() || !world.getBlockAt(x, y, z).isPassable()
                        || !open(world, x, y, z, height) || world.getBlockAt(x, y, z).isLiquid()) {
                    continue;
                }
                Location spot = new Location(world, x + 0.5, y, z + 0.5, random.nextFloat(360), 0);
                if (clear(target, spot.clone().add(0, 1, 0))) {
                    return spot;
                }
            }
        }
        return target;
    }

    /** True if a mob this many blocks tall fits above the spot. */
    private static boolean open(org.bukkit.World world, int x, int y, int z, int height) {
        for (int up = 1; up < height; up++) {
            if (!world.getBlockAt(x, y + up, z).isPassable()) {
                return false;
            }
        }
        return true;
    }

    /** Gives the mobs of a custom boss spawner their looks and attacks. */
    private void dress(Mob mob) {
        SummonerType type = typeOf(mob);
        if (type != null && type.spawner && type.name.equalsIgnoreCase(MossGolem.NAME)) {
            golem.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(Flintjaw.NAME)) {
            flintjaw.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(Claymother.NAME)) {
            claymother.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(TinTinker.NAME)) {
            tinker.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(Gritmaw.NAME)) {
            gritmaw.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(IronForeman.NAME)) {
            foreman.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(PaleSpire.NAME)) {
            spire.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(Dripfang.NAME)) {
            dripfang.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(RedcoreEngine.NAME)) {
            redcore.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(NightglassKnight.NAME)) {
            knight.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(EmeraldHoarder.NAME)) {
            hoarder.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(CrimsonDuelist.NAME)) {
            duelist.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(CinderBrute.NAME)) {
            brute.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(AshenWarlord.NAME)) {
            warlord.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(HollowQueen.NAME)) {
            queen.attach(mob);
        } else if (type != null && type.spawner && type.name.equalsIgnoreCase(MountainHeart.NAME)) {
            heart.attach(mob);
        }
    }

    /** True if no wall stands between the two spots. The spawner block itself does not count. */
    private static boolean clear(Location from, Location to) {
        org.bukkit.util.Vector way = to.toVector().subtract(from.toVector().add(new org.bukkit.util.Vector(0, 1, 0)));
        double length = way.length();
        if (length < 0.5) {
            return true;
        }
        return from.getWorld().rayTraceBlocks(from.clone().add(0, 1, 0), way.normalize(), length,
                org.bukkit.FluidCollisionMode.NEVER, true) == null;
    }

    /** One mob of a spawner type for an arena. It never despawns while the player is away from it. */
    Mob spawnBoss(Location target, SummonerType type) {
        Class<? extends Mob> mobClass = type.mob.getEntityClass().asSubclass(Mob.class);
        Mob boss = target.getWorld().spawn(target, mobClass, false, mob -> {
            prepare(mob, type);
            mob.setRemoveWhenFarAway(false);
        });
        if (boss.isValid()) {
            alive.add(boss);
            dress(boss);
        }
        return boss;
    }

    /** The furthest a mob wanders from its spawner block unless a player has hit it. */
    private static final double LEASH = 15;
    /** A returning mob is left alone again once this close to home. */
    private static final double HOME = 8;
    /** How long a mob stays angry after a player last hit it. */
    private static final int ANGRY_TICKS = 20 * 20;
    private final Map<Mob, Integer> angryUntil = new HashMap<>();
    private final Set<Mob> returning = new HashSet<>();
    private static final Pattern SOURCE = Pattern.compile("world=([^,]+), x=(-?\\d+), y=(-?\\d+), z=(-?\\d+)");

    private boolean angry(Mob mob) {
        return angryUntil.getOrDefault(mob, 0) > Bukkit.getCurrentTick();
    }

    /** The middle of the spawner block a mob came from, or null for an arena boss or another world. */
    private Location home(Mob mob) {
        String source = mob.getPersistentDataContainer().get(sourceKey, PersistentDataType.STRING);
        Matcher found = source == null ? null : SOURCE.matcher(source);
        if (found == null || !found.find() || !mob.getWorld().getUID().toString().equals(found.group(1))) {
            return null;
        }
        return new Location(mob.getWorld(), Integer.parseInt(found.group(2)) + 0.5,
                Integer.parseInt(found.group(3)) + 1, Integer.parseInt(found.group(4)) + 0.5);
    }

    /** Walks mobs that have strayed back towards their spawner. */
    private void leash() {
        angryUntil.keySet().removeIf(mob -> !mob.isValid() || mob.isDead());
        returning.removeIf(mob -> !mob.isValid() || mob.isDead());
        for (Mob mob : alive) {
            // A boss in the middle of an attack is not aware; it is moved on a later run.
            Location home = mob.isValid() && !mob.isDead() && mob.isAware() ? home(mob) : null;
            if (home == null) {
                continue;
            }
            double distance = mob.getLocation().distance(home);
            if (angry(mob) || distance <= HOME) {
                returning.remove(mob);
                continue;
            }
            if (distance > LEASH) {
                returning.add(mob);
            }
            if (!returning.contains(mob)) {
                continue;
            }
            mob.setTarget(null);
            // If there is no way to walk back from a long way off, it is brought back instead.
            if (!mob.getPathfinder().moveTo(home, 1.0) && distance > LEASH * 1.5) {
                MossGolem.letGo(mob);
                mob.teleport(scatter(home, 2));
                returning.remove(mob);
            }
        }
    }

    /** True if a calm mob should ignore this player, who is too far from the mob's spawner. */
    private boolean outOfBounds(Mob mob, Player player) {
        Location home = angry(mob) ? null : home(mob);
        return home != null && (returning.contains(mob) || player.getWorld() != home.getWorld()
                || player.getLocation().distanceSquared(home) > LEASH * LEASH);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnger(org.bukkit.event.entity.EntityDamageByEntityEvent event) {
        Object source = event.getDamager() instanceof org.bukkit.entity.Projectile shot
                ? shot.getShooter() : event.getDamager();
        if (source instanceof Player && event.getEntity() instanceof Mob mob && isOurs(mob)) {
            angryUntil.put(mob, Bukkit.getCurrentTick() + ANGRY_TICKS);
        }
    }

    /** Sends aggressive mobs after the nearest player. Run a few times a second. */
    void updateAggression() {
        leash();
        nextHit.keySet().removeIf(mob -> !mob.isValid() || mob.isDead());
        for (Mob mob : alive) {
            SummonerType type = mob.isValid() && !mob.isDead() ? typeOf(mob) : null;
            if (type == null || !type.aggressive) {
                continue;
            }
            Player target = nearestPlayer(mob, type.sight > 0 ? type.sight : SIGHT);
            if (target == null || outOfBounds(mob, target)) {
                continue;
            }
            mob.setTarget(target);
            // Hostile mobs attack by themselves once they have a target. Others have to be walked over.
            if (mob instanceof Enemy) {
                continue;
            }
            mob.getPathfinder().moveTo(target, 1.2);
            double reach = mob.getWidth() / 2 + 1.5;
            if (mob.getLocation().distanceSquared(target.getLocation()) <= reach * reach
                    && Bukkit.getCurrentTick() >= nextHit.getOrDefault(mob, 0) && mob.hasLineOfSight(target)) {
                AttributeInstance attack = mob.getAttribute(Attribute.ATTACK_DAMAGE);
                double damage = type.damage > 0 ? type.damage : attack != null ? attack.getValue() : 2;
                mob.swingMainHand();
                target.damage(damage, mob);
                nextHit.put(mob, Bukkit.getCurrentTick() + 20);
            }
        }
    }

    /** The closest player who can be hurt, or null if none is in sight range. */
    private static Player nearestPlayer(Mob mob, double sight) {
        Player nearest = null;
        double best = sight * sight;
        for (Player player : mob.getWorld().getPlayers()) {
            if (player.isDead() || player.getGameMode() != GameMode.SURVIVAL
                    && player.getGameMode() != GameMode.ADVENTURE) {
                continue;
            }
            double distance = player.getLocation().distanceSquared(mob.getLocation());
            if (distance <= best) {
                best = distance;
                nearest = player;
            }
        }
        return nearest;
    }

    /** Stops a mob with a set view distance noticing players further off. Being hit still angers it. */
    @EventHandler(ignoreCancelled = true)
    public void onNotice(org.bukkit.event.entity.EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player player) || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        org.bukkit.event.entity.EntityTargetEvent.TargetReason reason = event.getReason();
        if (reason != org.bukkit.event.entity.EntityTargetEvent.TargetReason.CLOSEST_PLAYER
                && reason != org.bukkit.event.entity.EntityTargetEvent.TargetReason.CLOSEST_ENTITY) {
            return;
        }
        if (isOurs(mob) && outOfBounds(mob, player)) {
            event.setCancelled(true);
            return;
        }
        SummonerType type = typeOf(mob);
        if (type != null && type.sight > 0 && player.getWorld() == mob.getWorld()
                && player.getLocation().distanceSquared(mob.getLocation()) > (double) type.sight * type.sight) {
            event.setCancelled(true);
        }
    }

    /** Shows, updates and removes boss bars. Run a few times a second. */
    void updateBars() {
        for (Mob mob : alive) {
            SummonerType type = mob.isValid() && !mob.isDead() ? typeOf(mob) : null;
            if (type != null && type.bossBar) {
                bars.computeIfAbsent(mob, m -> BossBar.bossBar(Component.empty(), 1,
                        BossBar.Color.WHITE, BossBar.Overlay.PROGRESS));
            }
        }
        for (Iterator<Map.Entry<Mob, BossBar>> it = bars.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Mob, BossBar> entry = it.next();
            Mob mob = entry.getKey();
            BossBar bar = entry.getValue();
            SummonerType type = mob.isValid() && !mob.isDead() ? typeOf(mob) : null;
            if (type == null || !type.bossBar) {
                hide(bar);
                it.remove();
                continue;
            }
            Component name = type.mobName();
            bar.name(name != null ? name : Component.translatable(type.mob.translationKey()));
            bar.color(barColour(type.colour));
            AttributeInstance max = mob.getAttribute(Attribute.MAX_HEALTH);
            double full = max == null ? mob.getHealth() : max.getValue();
            bar.progress((float) Math.clamp(mob.getHealth() / Math.max(1, full), 0, 1));
            // Showing or hiding a bar twice does nothing, so there is no list of viewers to keep.
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getWorld() == mob.getWorld()
                        && player.getLocation().distanceSquared(mob.getLocation()) <= BAR_RANGE * BAR_RANGE) {
                    player.showBossBar(bar);
                } else {
                    player.hideBossBar(bar);
                }
            }
        }
    }

    private static void hide(BossBar bar) {
        Bukkit.getOnlinePlayers().forEach(player -> player.hideBossBar(bar));
    }

    void removeBars() {
        bars.values().forEach(MobSpawning::hide);
        bars.clear();
    }

    /** Bars only come in seven colours, so take the closest one by hue. */
    private static BossBar.Color barColour(String hex) {
        if (hex == null) {
            return BossBar.Color.WHITE;
        }
        TextColor colour = TextColor.fromHexString(hex);
        if (colour == null) {
            return BossBar.Color.WHITE;
        }
        HSVLike hsv = colour.asHSV();
        if (hsv.s() < 0.25f || hsv.v() < 0.2f) {
            return BossBar.Color.WHITE;
        }
        float degrees = hsv.h() * 360;
        if (degrees < 30 || degrees >= 345) {
            return BossBar.Color.RED;
        }
        if (degrees < 75) {
            return BossBar.Color.YELLOW;
        }
        if (degrees < 165) {
            return BossBar.Color.GREEN;
        }
        if (degrees < 255) {
            return BossBar.Color.BLUE;
        }
        return degrees < 295 ? BossBar.Color.PURPLE : BossBar.Color.PINK;
    }

    private void prepare(Mob mob, SummonerType type) {
        mob.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, type.id.toString());
        mob.setCanPickupItems(false);
        equip(mob, type);
        setHealth(mob, type.health);
        setAttributes(mob, type);
        if (type.isStyled()) {
            mob.customName(type.mobName());
            mob.setCustomNameVisible(true);
        }
    }

    /** Mobs without an attribute, such as a cow with attack damage, are left as they are. */
    private static void setAttributes(Mob mob, SummonerType type) {
        AttributeInstance damage = mob.getAttribute(Attribute.ATTACK_DAMAGE);
        if (type.damage > 0 && damage != null) {
            damage.setBaseValue(type.damage);
        }
        AttributeInstance size = mob.getAttribute(Attribute.SCALE);
        if (type.size > 0 && size != null) {
            size.setBaseValue(type.size);
        }
        AttributeInstance speed = mob.getAttribute(Attribute.MOVEMENT_SPEED);
        if (type.speed > 0 && speed != null) {
            speed.setBaseValue(speed.getBaseValue() * type.speed);
        }
        AttributeInstance sight = mob.getAttribute(Attribute.FOLLOW_RANGE);
        if (type.sight > 0 && sight != null) {
            // Zombies and others add their own random bonus, which would blur the distance asked for.
            sight.getModifiers().forEach(sight::removeModifier);
            sight.setBaseValue(type.sight);
        }
    }

    /** Players the teleport button will not move, set once arenas are ready. */
    java.util.function.Predicate<Player> busy = player -> false;

    private void announce(SummonerType type, Mob boss) {
        // The custom mob name if there is one, in ordinary chat styling.
        Component name = type.customName != null ? Component.text(type.customName)
                : Component.translatable(type.mob.translationKey());
        Component prefix = Component.text("BOSS SPAWNED ", NamedTextColor.GOLD).decorate(TextDecoration.BOLD);
        UUID id = boss.getUniqueId();
        Component button = Component.text("[TELEPORT]", NamedTextColor.GREEN).decorate(TextDecoration.BOLD)
                .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(
                        Component.text("Click to teleport to the boss")))
                .clickEvent(net.kyori.adventure.text.event.ClickEvent.callback(audience -> {
                    if (audience instanceof Player player) {
                        visit(player, id);
                    }
                }, options -> options.uses(net.kyori.adventure.text.event.ClickCallback.UNLIMITED_USES)
                        .lifetime(java.time.Duration.ofHours(1))));
        // Appending to an empty parent stops the gold and bold carrying on to the name.
        Bukkit.broadcast(Component.text().append(prefix).append(name).append(Component.text("  "))
                .append(button).build());
    }

    /** Takes a player to a safe spot a few blocks from a boss that is still alive. */
    private void visit(Player player, UUID id) {
        if (!(Bukkit.getEntity(id) instanceof Mob boss) || boss.isDead()) {
            player.sendMessage(Component.text("That boss is gone.", NamedTextColor.RED));
            return;
        }
        if (busy.test(player)) {
            player.sendMessage(Component.text("Finish your boss fight first.", NamedTextColor.RED));
            return;
        }
        Location spot = boss.getLocation();
        // Arrives a little way off, so there is a moment to get ready.
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * i / 8;
            Location near = boss.getLocation().add(Math.cos(angle) * 8, 0, Math.sin(angle) * 8);
            if (near.getBlock().isPassable() && near.clone().add(0, 1, 0).getBlock().isPassable()
                    && !near.clone().subtract(0, 1, 0).getBlock().isPassable()) {
                spot = near;
                break;
            }
        }
        spot.setDirection(boss.getLocation().toVector().subtract(spot.toVector()).setY(0));
        if (!Float.isFinite(spot.getYaw())) {
            spot.setYaw(0);
        }
        spot.setPitch(0);
        player.teleport(spot);
    }

    private void equip(Mob mob, SummonerType type) {
        EntityEquipment equipment = mob.getEquipment();
        if (equipment == null) {
            return;
        }
        equipment.clear();
        type.equipment.forEach((slot, item) -> equipment.setItem(slot, item.clone()));
    }

    /** The most health the server lets a mob have. */
    private static final int HEALTH_CAP = 1024;
    /** Marks a mob with more health than the cap, holding how much of each hit it takes. */
    private static final NamespacedKey DAMAGE_SCALE = NamespacedKey.fromString("summoners:damage_scale");

    /**
     * Gives a mob this many times the health, by having it take that much less of each hit. Its health bar reads
     * the same, and the cap on real health does not matter.
     */
    static void multiplyHealth(Mob mob, double times) {
        double scale = mob.getPersistentDataContainer().getOrDefault(DAMAGE_SCALE, PersistentDataType.DOUBLE, 1.0);
        mob.getPersistentDataContainer().set(DAMAGE_SCALE, PersistentDataType.DOUBLE, scale / times);
    }

    /** Mobs above the cap get the capped health and take proportionally less damage. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onToughDamage(EntityDamageEvent event) {
        Double scale = event.getEntity().getPersistentDataContainer().get(DAMAGE_SCALE, PersistentDataType.DOUBLE);
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (scale != null && cause != EntityDamageEvent.DamageCause.KILL && cause != EntityDamageEvent.DamageCause.VOID) {
            event.setDamage(event.getDamage() * scale);
        }
    }

    private static void setHealth(Mob mob, int health) {
        AttributeInstance max = mob.getAttribute(Attribute.MAX_HEALTH);
        if (health > 0 && max != null) {
            max.setBaseValue(Math.min(health, HEALTH_CAP));
            mob.setHealth(max.getValue());
            if (health > HEALTH_CAP) {
                mob.getPersistentDataContainer().set(DAMAGE_SCALE, PersistentDataType.DOUBLE,
                        (double) HEALTH_CAP / health);
            }
        }
    }

    private SummonerType typeOf(Entity entity) {
        String id = entity.getPersistentDataContainer().get(typeKey, PersistentDataType.STRING);
        return id == null ? null : store.byId(UUID.fromString(id));
    }

    private boolean isOurs(Entity entity) {
        return entity.getPersistentDataContainer().has(typeKey, PersistentDataType.STRING);
    }

    /** Replaces the normal drops. A deleted type leaves its mobs with no drops at all. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(EntityDeathEvent event) {
        if (!isOurs(event.getEntity())) {
            return;
        }
        event.getDrops().clear();
        SummonerType type = typeOf(event.getEntity());
        if (type == null) {
            return;
        }
        if (type.orbXp >= 0 && event.getEntity().getKiller() != null) {
            event.setDroppedExp(type.orbXp);
        }
        if (type.combatXp >= 0) {
            // Read by Economy, which handles this event after us.
            event.getEntity().getPersistentDataContainer()
                    .set(Economy.COMBAT_XP_KEY, PersistentDataType.INTEGER, type.combatXp);
        }
        for (Loot loot : type.loot) {
            if (ThreadLocalRandom.current().nextDouble(100) < loot.chance) {
                ItemStack drop = loot.item.clone();
                event.getDrops().add(drop);
            }
        }
    }

    /** Split slimes would be untagged and drop normal loot. */
    @EventHandler(ignoreCancelled = true)
    public void onSplit(SlimeSplitEvent event) {
        if (isOurs(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** Keeps the tags when a mob turns into another, such as a zombie drowning. */
    @EventHandler(ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (!isOurs(event.getEntity())) {
            return;
        }
        PersistentDataContainer old = event.getEntity().getPersistentDataContainer();
        for (Entity result : event.getTransformedEntities()) {
            for (NamespacedKey key : List.of(typeKey, sourceKey)) {
                String value = old.get(key, PersistentDataType.STRING);
                if (value != null) {
                    result.getPersistentDataContainer().set(key, PersistentDataType.STRING, value);
                }
            }
            if (result instanceof Mob mob) {
                alive.add(mob);
            }
        }
    }

    private void track(Iterable<? extends Entity> entities) {
        for (Entity entity : entities) {
            if (entity instanceof Mob mob && isOurs(mob)) {
                alive.add(mob);
                dress(mob);
            }
        }
    }

    void trackLoaded() {
        for (World world : Bukkit.getWorlds()) {
            track(world.getEntitiesByClass(Mob.class));
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        track(event.getEntities());
    }
}
