package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Set;

/**
 * Server-wide rules: no PvP, breaking or placing, except for the Owner and Mod ranks. The rank second in the
 * list may build too. Blocks that a summoner placed can be mined by anyone. Mobs and bosses are untouched.
 */
final class Protection implements Listener {

    private static final Set<PotionEffectType> HARMFUL = Set.of(PotionEffectType.POISON,
            PotionEffectType.INSTANT_DAMAGE, PotionEffectType.WITHER, PotionEffectType.SLOWNESS,
            PotionEffectType.WEAKNESS);

    private final Store store;
    private final RankStore ranks;

    Protection(Store store, RankStore ranks) {
        this.store = store;
        this.ranks = ranks;
    }

    boolean exempt(Player player) {
        Rank rank = ranks.of(player.getUniqueId());
        return rank != null && (rank.name.equalsIgnoreCase("Owner") || rank.name.equalsIgnoreCase("Mod"));
    }

    /** Whether they may break and place: Owner, Mod, or whichever rank is second in the list. */
    boolean builder(Player player) {
        if (exempt(player)) {
            return true;
        }
        Rank rank = ranks.of(player.getUniqueId());
        // Never Member, which every new player is given.
        return rank != null && ranks.ranks().size() > 1 && ranks.ranks().get(1) == rank
                && !rank.name.equalsIgnoreCase("Member");
    }

    private void refuse(Cancellable event, Player player, String what) {
        if (player != null && !builder(player)) {
            event.setCancelled(true);
            player.sendActionBar(Component.text("You cannot " + what + " here.", NamedTextColor.RED));
        }
    }

    /** A block a summoner put there, which is still the block it put. */
    private boolean summoned(Block block) {
        PlacedSummoner record = store.generated.get(BlockKey.of(block));
        return record != null && record.material == block.getType();
    }

    // Cancelled first, so that nothing later rewards a break or place that never happens.

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (!summoned(event.getBlock())) {
            refuse(event, event.getPlayer(), "break blocks");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        refuse(event, event.getPlayer(), "place blocks");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        refuse(event, event.getPlayer(), "place blocks");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        refuse(event, event.getPlayer(), "break blocks");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        refuse(event, event.getPlayer(), "start fires");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent event) {
        refuse(event, event.getPlayer(), "place blocks");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        refuse(event, playerBehind(event.getRemover()), "break blocks");
    }

    /** Stripping logs, making paths and the like. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent event) {
        if (event.getEntity() instanceof Player player && !summoned(event.getBlock())) {
            refuse(event, player, "change blocks");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onTrample(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL && event.getClickedBlock() != null
                && event.getClickedBlock().getType() == Material.FARMLAND && !builder(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** The player responsible for something, such as an arrow's shooter or a wolf's owner. */
    private static Player playerBehind(Entity entity) {
        if (entity instanceof Player player) {
            return player;
        }
        if (entity instanceof Projectile projectile && projectile.getShooter() instanceof Player player) {
            return player;
        }
        if (entity instanceof TNTPrimed tnt && tnt.getSource() instanceof Player player) {
            return player;
        }
        if (entity instanceof AreaEffectCloud cloud && cloud.getSource() instanceof Player player) {
            return player;
        }
        return entity instanceof Tameable pet && pet.getOwner() instanceof Player player ? player : null;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent event) {
        Player attacker = playerBehind(event.getDamager());
        if (event.getEntity() instanceof Player victim && attacker != null && attacker != victim
                && !exempt(attacker)) {
            event.setCancelled(true);
        }
    }

    /** Poison and the like hurt without the damage counting as the thrower's. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent event) {
        Player thrower = playerBehind(event.getEntity());
        if (thrower == null || exempt(thrower)
                || event.getPotion().getEffects().stream().map(PotionEffect::getType).noneMatch(HARMFUL::contains)) {
            return;
        }
        for (LivingEntity hit : event.getAffectedEntities()) {
            if (hit instanceof Player && hit != thrower) {
                event.setIntensity(hit, 0);
            }
        }
    }
}
