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
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Reads typed values from chat. */
public final class ChatInput implements Listener {

    enum Field {
        AMOUNT("the amount per spawn (1-" + InputParser.MAX_AMOUNT + ")"),
        INTERVAL("the interval in seconds (1 or more)"),
        OFFSET("the offset as X Y Z, for example 0 1 0"),
        PRICE("the coins paid per item, or 'none' to make it unsellable"),
        MAX_MOBS("the most mobs one spawner block can have alive (1-100)"),
        ORB_XP("the XP dropped (0-100000), or 'none' for normal"),
        COMBAT_XP("the combat XP (0-100000), or 'none' to use the mob's health"),
        DAMAGE("the attack damage, 0.5 to 2048 (2 is one heart), or 'none' for normal"),
        SIZE("the size from 0.1 to 16 (1 is normal), or 'none' for normal"),
        SPEED("the speed from 0.1 to 5 (1 is normal), or 'none' for normal"),
        SIGHT("how many blocks away the mob notices players (1-128), or 'none' for normal"),
        HEALTH("the health from 1 to 50000 (20 is 10 hearts), or 'none' for normal"),
        CHANCE("the drop chance as a percentage, 0.01 to 100"),
        TOUGHNESS("the block toughness from 1 to 1000 (1 mines like stone, 3 takes three times as long), or 'none' for stone"),
        ORE_SIZES("how often each ore size grows, as three numbers: small medium large (for example 60 30 10)"),
        NAME("the name, or 'none' for the default"),
        COLOUR("a hex colour such as #FF8800, or 'none' for the default");

        final String prompt;

        Field(String prompt) {
            this.prompt = prompt;
        }
    }

    private record Request(UUID typeId, Field field, Loot loot, Consumer<String> apply, Supplier<Menu> back) {
    }

    private final SummonersPlugin plugin;
    private final Map<UUID, Request> waiting = new ConcurrentHashMap<>();

    ChatInput(SummonersPlugin plugin) {
        this.plugin = plugin;
    }

    void ask(Player player, SummonerType type, Field field) {
        ask(player, type, field, null);
    }

    void askChance(Player player, SummonerType type, Loot loot) {
        ask(player, type, Field.CHANCE, loot);
    }

    private void ask(Player player, SummonerType type, Field field, Loot loot) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.closeInventory();
            waiting.put(player.getUniqueId(), new Request(type.id, field, loot, null, null));
            player.sendMessage(Component.text("Type " + (field == Field.AMOUNT && type.spawner
                    ? "the mobs per spawn (1-10)" : field.prompt) + " in chat, or 'cancel' to go back.",
                    NamedTextColor.AQUA));
        });
    }

    /** A question not tied to a summoner. apply throws IllegalArgumentException to reject the answer. */
    void prompt(Player player, String prompt, Consumer<String> apply, Supplier<Menu> back) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.closeInventory();
            waiting.put(player.getUniqueId(), new Request(null, null, null, apply, back));
            player.sendMessage(Component.text("Type " + prompt + " in chat, or 'cancel' to go back.",
                    NamedTextColor.AQUA));
        });
    }

    private void handlePrompt(Player player, Request request, String text) {
        if (!player.hasPermission(SummonersPlugin.PERMISSION)) {
            waiting.remove(player.getUniqueId());
            return;
        }
        if (!text.equalsIgnoreCase("cancel")) {
            try {
                request.apply().accept(text);
            } catch (IllegalArgumentException e) {
                player.sendMessage(Component.text(e.getMessage() + " Try again, or type 'cancel'.",
                        NamedTextColor.RED));
                return;
            }
        }
        waiting.remove(player.getUniqueId());
        player.openInventory(request.back().get().getInventory());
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
        if (request.apply() != null) {
            handlePrompt(player, request, text);
            return;
        }
        SummonerType type = plugin.store().byId(request.typeId());
        if (type == null || !player.hasPermission(SummonersPlugin.PERMISSION)) {
            waiting.remove(player.getUniqueId());
            player.sendMessage(Component.text("That can no longer be edited.", NamedTextColor.RED));
            return;
        }
        if (!text.equalsIgnoreCase("cancel")) {
            try {
                if (request.field() == Field.CHANCE) {
                    request.loot().chance = InputParser.parseChance(text);
                } else {
                    apply(type, request.field(), text);
                }
            } catch (IllegalArgumentException e) {
                player.sendMessage(Component.text(e.getMessage() + " Try again, or type 'cancel'.",
                        NamedTextColor.RED));
                return;
            }
            plugin.store().save();
            player.sendMessage(Component.text("Saved.", NamedTextColor.GREEN));
        }
        waiting.remove(player.getUniqueId());
        Menu next = switch (request.field()) {
            case CHANCE -> new LootMenu(plugin, type);
            case HEALTH -> new EquipmentMenu(plugin, type);
            case DAMAGE, SIZE, SPEED, SIGHT -> new AttributeMenu(plugin, type);
            default -> new EditorMenu(plugin, type);
        };
        player.openInventory(next.getInventory());
    }

    private void apply(SummonerType type, Field field, String text) {
        boolean none = text.equalsIgnoreCase("none");
        switch (field) {
            case AMOUNT -> type.amount = type.spawner
                    ? InputParser.parseMobAmount(text) : InputParser.parseAmount(text);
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
            case MAX_MOBS -> type.maxMobs = InputParser.parseMaxMobs(text);
            case ORB_XP -> type.orbXp = none ? -1 : InputParser.parseXp(text);
            case COMBAT_XP -> type.combatXp = none ? -1 : InputParser.parseXp(text);
            case DAMAGE -> type.damage = none ? 0 : InputParser.parseDecimal(text, 0.5, 2048, "Damage");
            case SIZE -> type.size = none ? 0 : InputParser.parseDecimal(text, 0.1, 16, "Size");
            case SPEED -> type.speed = none ? 0 : InputParser.parseDecimal(text, 0.1, 5, "Speed");
            case TOUGHNESS -> type.toughness = none ? 1 : InputParser.parseDecimal(text, 1, 1000, "Toughness");
            case ORE_SIZES -> type.oreSizes = oreSizes(text);
            case HEALTH -> type.health = none ? 0 : InputParser.parseHealth(text);
            case SIGHT -> type.sight = none ? 0
                    : (int) Math.round(InputParser.parseDecimal(text, 1, 128, "View distance"));
            case CHANCE -> throw new IllegalStateException("Chances are handled by the caller");
        }
    }

    private static int[] oreSizes(String text) {
        String[] parts = text.trim().split("[ ,]+");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Type three numbers, such as 60 30 10.");
        }
        int[] sizes = new int[3];
        for (int i = 0; i < 3; i++) {
            sizes[i] = (int) InputParser.parseDecimal(parts[i], 0, 1000, "Each size");
        }
        if (sizes[0] + sizes[1] + sizes[2] == 0) {
            throw new IllegalArgumentException("At least one size must be above 0.");
        }
        return sizes;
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
