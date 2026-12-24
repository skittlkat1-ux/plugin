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

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The healing items. Using any one of them starts its cooldown on all of them. */
final class Healing implements Listener {

    private static final NamespacedKey KEY = new NamespacedKey("summoners", "healing");

    /** Health is in half hearts, and 0 means all of it. */
    private enum Kind {
        BANDAGE("Bandage", "WHITE_DYE", "#FF7B7B", 6, 3),
        SHIELD("Healing Shield", "HEART_POTTERY_SHERD", "#FF3B3B", 10, 5),
        TOKEN("Health Token", "COPPER_GOLEM_SPAWN_EGG", "#B30000", 0, 30);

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

    /** One of each, for /allgear. */
    static List<ItemStack> items() {
        return Arrays.stream(Kind.values()).map(Healing::create).toList();
    }

    private static ItemStack create(Kind kind) {
        ItemStack stack = new ItemStack(kind.material);
        ItemMeta meta = stack.getItemMeta();
        meta.customName(Component.text(kind.title, TextColor.fromHexString(kind.colour))
                .decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, true));
        meta.lore(List.of(
                grey(kind.health == 0 ? "Heals all health" : "Heals " + (int) (kind.health / 2) + " hearts"),
                grey(kind.seconds + " second cooldown, shared by all healing items"),
                grey("Right-click to use")));
        CustomModelDataComponent model = meta.getCustomModelDataComponent();
        model.setStrings(List.of("heal_" + kind.name().toLowerCase(java.util.Locale.ROOT)));
        meta.setCustomModelDataComponent(model);
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, kind.name());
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
        if (player.getGameMode() != GameMode.CREATIVE) {
            stack.setAmount(stack.getAmount() - 1);
            player.getInventory().setItem(hand, stack);
        }
        readyAt.put(player.getUniqueId(), now + kind.seconds * 20);
        // The grey sweep over the hotbar, on all three.
        for (Kind other : Kind.values()) {
            player.setCooldown(other.material, kind.seconds * 20);
        }
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.8f);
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
