package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Container;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The magic items. Using any healing item starts its cooldown on all of them; the booster and travel staff have their own. */
final class Healing implements Listener {

    private static final NamespacedKey KEY = new NamespacedKey("summoners", "healing");

    /** Health is in half hearts, and 0 means all of it. */
    private enum Kind {
        BANDAGE("Bandage", "WHITE_DYE", "#FF7B7B", 6, 3),
        SHIELD("Healing Shield", "HEART_POTTERY_SHERD", "#FF3B3B", 10, 5),
        TOKEN("Health Token", "COPPER_GOLEM_SPAWN_EGG", "#B30000", 0, 30),
        BOOSTER("Booster", "SLIME_BALL", "#55FF55", 0, 3),
        TRAVEL_STAFF("Travel Staff", "BREEZE_ROD", "#7FD4FF", 0, 2);

        boolean heals() {
            return this != BOOSTER && this != TRAVEL_STAFF;
        }

        final String title;
        final Material material;
        final String colour;
        final double health;
        final int seconds;

        Kind(String title, String material, String colour, double health, int seconds) {
            this.title = title;
            Material found = Material.getMaterial(material);
            this.material = found != null ? found : Material.RED_DYE;
            this.colour = colour;
            this.health = health;
            this.seconds = seconds;
        }
    }

    /** The server tick at which each player may heal again. */
    private final Map<UUID, Integer> readyAt = new HashMap<>();

    private final Map<UUID, Integer> boostReadyAt = new HashMap<>();
    private final Map<UUID, Integer> dashReadyAt = new HashMap<>();
    private final SummonersPlugin plugin;

    Healing(SummonersPlugin plugin) {
        this.plugin = plugin;
    }

    /** One of each, for /allgear. */
    static List<ItemStack> items() {
        return Arrays.stream(Kind.values()).map(Healing::create).toList();
    }

    private static ItemStack create(Kind kind) {
        ItemStack stack = new ItemStack(kind.material);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Component.text(kind.title, TextColor.fromHexString(kind.colour))
                .decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, true));
        meta.lore(kind == Kind.BOOSTER ? List.of(
                grey("Launches you 4 blocks up"),
                grey(kind.seconds + " second cooldown"),
                grey("Right-click to use")) : kind == Kind.TRAVEL_STAFF ? List.of(
                grey("Dashes you 10 blocks where you look"),
                grey(kind.seconds + " second cooldown"),
                grey("Right-click to use")) : List.of(
                grey(kind.health == 0 ? "Heals all health" : "Heals " + (int) (kind.health / 2) + " hearts"),
                grey(kind.seconds + " second cooldown, shared by all healing items"),
                grey("Right-click to use")));
        CustomModelDataComponent model = meta.getCustomModelDataComponent();
        model.setStrings(List.of("heal_" + kind.name().toLowerCase(java.util.Locale.ROOT)));
        meta.setCustomModelDataComponent(model);
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, kind.name());
        if (kind == Kind.TRAVEL_STAFF) {
            meta.setMaxStackSize(1);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private static Component grey(String text) {
        return Component.text(text, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }

    private static Kind kind(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return null;
        }
        String name = stack.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
        return name == null ? null : Kind.valueOf(name);
    }

    private void use(Player player, EquipmentSlot hand) {
        ItemStack stack = player.getInventory().getItem(hand);
        Kind kind = kind(stack);
        if (kind == null || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        if (kind == Kind.BOOSTER) {
            boost(player, hand, stack);
            return;
        }
        if (kind == Kind.TRAVEL_STAFF) {
            dash(player);
            return;
        }
        int now = Bukkit.getCurrentTick();
        int ready = readyAt.getOrDefault(player.getUniqueId(), 0);
        if (now < ready) {
            player.sendActionBar(Component.text("Healing is ready in " + ((ready - now + 19) / 20) + "s",
                    NamedTextColor.RED));
            return;
        }
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        double full = max == null ? 20 : max.getValue();
        if (player.getHealth() >= full) {
            player.sendActionBar(Component.text("You are already at full health", NamedTextColor.YELLOW));
            return;
        }
        player.setHealth(kind.health == 0 ? full : Math.min(full, player.getHealth() + kind.health));
        takeOne(player, hand, stack);
        readyAt.put(player.getUniqueId(), now + kind.seconds * 20);
        // The grey sweep over the hotbar, on all three.
        for (Kind other : Kind.values()) {
            if (other.heals()) {
                player.setCooldown(other.material, kind.seconds * 20);
            }
        }
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.8f);
    }

    private static void takeOne(Player player, EquipmentSlot hand, ItemStack stack) {
        if (player.getGameMode() != GameMode.CREATIVE) {
            stack.setAmount(stack.getAmount() - 1);
            player.getInventory().setItem(hand, stack);
        }
    }

    /** Upwards for about 4 blocks, with a small push forwards to help spear attacks. */
    private void boost(Player player, EquipmentSlot hand, ItemStack stack) {
        int now = Bukkit.getCurrentTick();
        if (now < boostReadyAt.getOrDefault(player.getUniqueId(), 0)) {
            return;
        }
        boostReadyAt.put(player.getUniqueId(), now + Kind.BOOSTER.seconds * 20);
        takeOne(player, hand, stack);
        Vector forward = player.getLocation().getDirection().setY(0);
        if (forward.lengthSquared() > 0.001) {
            forward.normalize().multiply(0.4);
        }
        player.setVelocity(forward.setY(0.8));
        player.setFallDistance(0);
        player.setCooldown(Kind.BOOSTER.material, Kind.BOOSTER.seconds * 20);
        player.playSound(player.getLocation(), Sound.ENTITY_SLIME_JUMP, 1f, 1.2f);
    }

    /** Pushes the player along their view for 8 ticks at 1.25 blocks a tick, which is 10 blocks. */
    private void dash(Player player) {
        int now = Bukkit.getCurrentTick();
        if (now < dashReadyAt.getOrDefault(player.getUniqueId(), 0)) {
            return;
        }
        dashReadyAt.put(player.getUniqueId(), now + Kind.TRAVEL_STAFF.seconds * 20);
        player.leaveVehicle();
        Vector step = player.getLocation().getDirection().multiply(1.25);
        int[] ticks = {0};
        // Velocity rather than a teleport, so walls still stop the player.
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (!player.isOnline() || player.isDead()) {
                task.cancel();
                return;
            }
            if (ticks[0]++ < 8) {
                player.setVelocity(step);
            } else {
                player.setVelocity(step.clone().multiply(0.2));
                task.cancel();
            }
            player.setFallDistance(0);
        }, 0L, 1L);
        player.setCooldown(Kind.TRAVEL_STAFF.material, Kind.TRAVEL_STAFF.seconds * 20);
        player.playSound(player.getLocation(), Sound.ENTITY_BREEZE_SHOOT, 1f, 1.2f);
    }

    /** Clicks on air arrive already cancelled, so cancelled events are handled too. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() == null || kind(event.getItem()) == null
                || event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        // Never dye a sign, fill a pot or spawn a golem.
        event.setUseItemInHand(Event.Result.DENY);
        if (event.getClickedBlock() != null && !event.getPlayer().isSneaking()
                && event.getClickedBlock().getState() instanceof Container) {
            // Let chests and the like open.
            return;
        }
        event.setUseInteractedBlock(Event.Result.DENY);
        use(event.getPlayer(), event.getHand());
    }

    /** Also stops dye colouring sheep and the egg making a baby golem. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onUseOnEntity(PlayerInteractEntityEvent event) {
        if (kind(event.getPlayer().getInventory().getItem(event.getHand())) != null) {
            event.setCancelled(true);
            use(event.getPlayer(), event.getHand());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        if (kind(event.getItem()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        if (Arrays.stream(event.getInventory().getMatrix()).anyMatch(stack -> kind(stack) != null)) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent event) {
        if (event.getBlock().getState() instanceof org.bukkit.block.Crafter crafter
                && Arrays.stream(crafter.getInventory().getContents()).anyMatch(stack -> kind(stack) != null)) {
            event.setCancelled(true);
        }
    }
}
