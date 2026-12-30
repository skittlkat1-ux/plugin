package dev.summoners;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Player-shaped NPCs that run a command when clicked. Everything about one is kept on the entity. */
final class Npcs implements Listener {

    private static final NamespacedKey NPC = new NamespacedKey("summoners", "npc");
    private static final NamespacedKey COMMAND = new NamespacedKey("summoners", "npc_command");
    private static final NamespacedKey SKIN = new NamespacedKey("summoners", "npc_skin");

    private final SummonersPlugin plugin;
    private final Map<UUID, Integer> clicked = new HashMap<>();

    Npcs(SummonersPlugin plugin) {
        this.plugin = plugin;
    }

    void command(Player player, String[] args) {
        String action = args.length > 0 ? args[0].toLowerCase(java.util.Locale.ROOT) : "";
        if (action.equals("create") && args.length > 1) {
            String name = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
            Mannequin made = player.getWorld().spawn(player.getLocation(), Mannequin.class, npc -> {
                npc.getPersistentDataContainer().set(NPC, PersistentDataType.BOOLEAN, true);
                npc.customName(Component.text(name, NamedTextColor.YELLOW));
                npc.setCustomNameVisible(true);
                npc.setDescription(null);
                npc.setImmovable(true);
                npc.setInvulnerable(true);
                npc.setPersistent(true);
            });
            player.openInventory(new EditMenu(plugin, made).getInventory());
            return;
        }
        if (action.equals("edit") || action.equals("remove")) {
            Entity target = player.getTargetEntity(6);
            if (target instanceof Mannequin npc && isNpc(npc)) {
                if (action.equals("remove")) {
                    npc.remove();
                    player.sendMessage(Component.text("NPC removed.", NamedTextColor.GREEN));
                } else {
                    player.openInventory(new EditMenu(plugin, npc).getInventory());
                }
                return;
            }
        }
        player.sendMessage(Component.text("/npc create <name>, or look at an NPC and use /npc edit or /npc remove."
                + " Sneak and right-click one to edit it.", NamedTextColor.YELLOW));
    }

    private static boolean isNpc(Entity entity) {
        return entity.getPersistentDataContainer().has(NPC);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Mannequin npc) || !isNpc(npc)) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        int now = Bukkit.getCurrentTick();
        if (event.getHand() != EquipmentSlot.HAND || now - clicked.getOrDefault(player.getUniqueId(), -100) < 10) {
            return;
        }
        clicked.put(player.getUniqueId(), now);
        if (player.isSneaking() && player.hasPermission(SummonersPlugin.PERMISSION)) {
            Bukkit.getScheduler().runTask(plugin,
                    () -> player.openInventory(new EditMenu(plugin, npc).getInventory()));
            return;
        }
        String command = npc.getPersistentDataContainer().get(COMMAND, PersistentDataType.STRING);
        if (command == null) {
            return;
        }
        // Next tick, so that a command which opens a menu is not opened inside this click.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (command.startsWith("console:")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                        command.substring(8).trim().replace("{player}", player.getName()));
            } else {
                player.performCommand(command);
            }
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (isNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    private static final class EditMenu extends Menu {

        private final Mannequin npc;

        EditMenu(SummonersPlugin plugin, Mannequin npc) {
            super(plugin);
            this.npc = npc;
            createInventory(9, "Edit NPC");
            String command = npc.getPersistentDataContainer().get(COMMAND, PersistentDataType.STRING);
            String skin = npc.getPersistentDataContainer().get(SKIN, PersistentDataType.STRING);
            inventory.setItem(0, icon(Material.NAME_TAG, "Name"));
            inventory.setItem(1, icon(Material.IRON_CHESTPLATE, "Items and armour",
                    "What it wears and holds"));
            inventory.setItem(2, icon(Material.COMMAND_BLOCK, "Command on click",
                    command == null ? "None" : "/" + command,
                    "Start with console: to run it from", "the console, using {player}."));
            inventory.setItem(4, icon(Material.PLAYER_HEAD, "Skin", skin == null ? "Default" : skin,
                    "Type a Minecraft username to copy."));
            inventory.setItem(6, icon(Material.ENDER_PEARL, "Move here"));
            inventory.setItem(8, icon(Material.BARRIER, "Remove NPC"));
        }

        private EditMenu again() {
            return new EditMenu(plugin, npc);
        }

        @Override
        void click(Player player, int slot, ItemStack cursor) {
            if (!npc.isValid()) {
                return;
            }
            if (slot == 1) {
                openNextTick(player, new GearMenuNpc(plugin, npc));
            } else if (slot == 0) {
                plugin.input().prompt(player, "the NPC's name", text ->
                        npc.customName(Component.text(CraftMenu.sectionName(text), NamedTextColor.YELLOW)),
                        this::again);
            } else if (slot == 2) {
                plugin.input().prompt(player, "the command it runs", text -> {
                    String command = text.trim().replaceFirst("^/", "");
                    npc.getPersistentDataContainer().set(COMMAND, PersistentDataType.STRING, command);
                }, this::again);
            } else if (slot == 4) {
                plugin.input().prompt(player, "a Minecraft username", text -> {
                    String name = text.trim();
                    if (!name.matches("[A-Za-z0-9_]{1,16}")) {
                        throw new IllegalArgumentException("That is not a Minecraft username.");
                    }
                    npc.setProfile(ResolvableProfile.resolvableProfile().name(name).build());
                    npc.getPersistentDataContainer().set(SKIN, PersistentDataType.STRING, name);
                }, this::again);
            } else if (slot == 6) {
                npc.teleport(player.getLocation());
            } else if (slot == 8) {
                npc.remove();
                Bukkit.getScheduler().runTask(plugin, () -> player.closeInventory());
            }
        }
    }

    /** What an NPC wears and holds. Works like the spawner's equipment menu; you keep your own item. */
    private static final class GearMenuNpc extends Menu {

        private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};
        private static final String[] NAMES = {"Helmet", "Chestplate", "Leggings", "Boots", "Main hand",
                "Off hand"};
        private static final int[] POSITIONS = {10, 11, 12, 13, 15, 16};
        private static final int BACK = 18;

        private final Mannequin npc;

        GearMenuNpc(SummonersPlugin plugin, Mannequin npc) {
            super(plugin);
            this.npc = npc;
            createInventory(27, "NPC items and armour");
            render();
        }

        private void render() {
            for (int i = 0; i < SLOTS.length; i++) {
                ItemStack equipped = npc.getEquipment().getItem(SLOTS[i]);
                inventory.setItem(POSITIONS[i] - 9, icon(Material.LIGHT_GRAY_STAINED_GLASS_PANE, NAMES[i]));
                if (equipped.isEmpty()) {
                    inventory.setItem(POSITIONS[i], icon(Material.GRAY_DYE, NAMES[i] + ": empty",
                            "Pick up an item and click here,", "or shift-click it in your inventory."));
                    continue;
                }
                ItemStack preview = equipped.clone();
                org.bukkit.inventory.meta.ItemMeta meta = preview.getItemMeta();
                meta.lore(lines(NAMES[i], "Right-click to remove"));
                preview.setItemMeta(meta);
                inventory.setItem(POSITIONS[i], preview);
            }
            inventory.setItem(BACK, icon(Material.ARROW, "Back"));
        }

        private void equip(EquipmentSlot slot, ItemStack stack) {
            npc.getEquipment().setItem(slot, stack.asOne());
            render();
        }

        @Override
        void click(Player player, int position, ItemStack cursor) {
            if (!npc.isValid()) {
                return;
            }
            if (position == BACK) {
                openNextTick(player, new EditMenu(plugin, npc));
                return;
            }
            for (int i = 0; i < SLOTS.length && !cursor.isEmpty(); i++) {
                if (position == POSITIONS[i]) {
                    equip(SLOTS[i], cursor);
                }
            }
        }

        @Override
        void rightClick(Player player, int position, ItemStack cursor) {
            if (cursor.isEmpty() && npc.isValid()) {
                for (int i = 0; i < SLOTS.length; i++) {
                    if (position == POSITIONS[i]) {
                        npc.getEquipment().setItem(SLOTS[i], null);
                        render();
                        return;
                    }
                }
            }
            click(player, position, cursor);
        }

        /** Shift-clicking puts armour in its own slot; anything else goes to a free hand. */
        @Override
        void shiftClick(Player player, ItemStack stack) {
            if (!npc.isValid()) {
                return;
            }
            EquipmentSlot slot = stack.getType().getEquipmentSlot();
            if (slot == EquipmentSlot.HAND && !npc.getEquipment().getItem(EquipmentSlot.HAND).isEmpty()) {
                slot = EquipmentSlot.OFF_HAND;
            }
            if (java.util.List.of(SLOTS).contains(slot)) {
                equip(slot, stack);
            }
        }
    }
}
