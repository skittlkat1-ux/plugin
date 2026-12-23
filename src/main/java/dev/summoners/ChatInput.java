package dev.summoners;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Reads typed values from chat. */
public final class ChatInput implements Listener {

    enum Field {
        AMOUNT("the amount per spawn (1-" + InputParser.MAX_AMOUNT + ")"),
        INTERVAL("the interval in seconds (1 or more)"),
        OFFSET("the offset as X Y Z, for example 0 1 0"),
        PRICE("the coins paid per item, or 'none' to make it unsellable"),
        NAME("the item name, or 'none' for the default"),
        COLOUR("a hex colour such as #FF8800, or 'none' for the default");

        final String prompt;

        Field(String prompt) {
            this.prompt = prompt;
        }
    }

    private record Request(UUID typeId, Field field) {
    }

    private final SummonersPlugin plugin;
    private final Map<UUID, Request> waiting = new ConcurrentHashMap<>();

    ChatInput(SummonersPlugin plugin) {
        this.plugin = plugin;
    }

    void ask(Player player, SummonerType type, Field field) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.closeInventory();
            waiting.put(player.getUniqueId(), new Request(type.id, field));
            player.sendMessage(Component.text("Type " + field.prompt + " in chat, or 'cancel' to go back.",
                    NamedTextColor.AQUA));
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        Request request = waiting.get(player.getUniqueId());
        if (request == null) {
            return;
        }
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        // Chat is off the main thread; the Bukkit API is not safe there.
        Bukkit.getScheduler().runTask(plugin, () -> handle(player, request, text));
    }

    private void handle(Player player, Request request, String text) {
        if (!player.isOnline() || waiting.get(player.getUniqueId()) != request) {
            return;
        }
        SummonerType type = plugin.store().byId(request.typeId());
        if (type == null || !player.hasPermission(SummonersPlugin.PERMISSION)) {
            waiting.remove(player.getUniqueId());
            player.sendMessage(Component.text("That summoner can no longer be edited.", NamedTextColor.RED));
            return;
        }
        if (!text.equalsIgnoreCase("cancel")) {
            try {
                apply(type, request.field(), text);
            } catch (IllegalArgumentException e) {
                player.sendMessage(Component.text(e.getMessage() + " Try again, or type 'cancel'.",
                        NamedTextColor.RED));
                return;
            }
            plugin.store().save();
            player.sendMessage(Component.text("Saved.", NamedTextColor.GREEN));
        }
        waiting.remove(player.getUniqueId());
        player.openInventory(new EditorMenu(plugin, type).getInventory());
    }

    private void apply(SummonerType type, Field field, String text) {
        boolean none = text.equalsIgnoreCase("none");
        switch (field) {
            case AMOUNT -> type.amount = InputParser.parseAmount(text);
            case INTERVAL -> type.interval = InputParser.parseInterval(text);
            case OFFSET -> {
                int[] offset = InputParser.parseOffset(text);
                type.offsetX = offset[0];
                type.offsetY = offset[1];
                type.offsetZ = offset[2];
            }
            case PRICE -> type.price = none ? 0 : InputParser.parsePrice(text);
            case NAME -> type.customName = none ? null : InputParser.parseItemName(text);
            case COLOUR -> type.colour = none ? null : InputParser.parseHex(text);
        }
    }

    /** Opening another inventory abandons the pending question. */
    @EventHandler(ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        waiting.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        waiting.remove(event.getPlayer().getUniqueId());
    }
}
