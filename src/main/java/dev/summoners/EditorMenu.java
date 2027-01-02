package dev.summoners;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Edits one summoner type. */
final class EditorMenu extends Menu {

    private static final int DUPLICATE = 18;
    private static final int ORE = 2;
    private static final int ORE_SIZES = 6;
    private static final int PRICE = 4;
    private static final int ATTRIBUTES = 20;
    private static final int ORB_XP = 1;
    private static final int COMBAT_XP = 7;
    private static final int MODE = 3;
    private static final int DROP = 5;
    private static final int ITEM = 10;
    private static final int AMOUNT = 11;
    private static final int INTERVAL = 12;
    private static final int OFFSET = 13;
    private static final int BLOCK = 14;
    private static final int NAME = 15;
    private static final int COLOUR = 16;
    private static final int BOLD = 17;
    private static final int BACK = 22;
    private static final int BOSS_BAR = 24;
    private static final int AGGRESSIVE = 26;

    private final SummonerType type;

    EditorMenu(SummonersPlugin plugin, SummonerType type) {
        super(plugin);
        this.type = type;
        createInventory(27, "Edit: " + type.name);
        render();
    }

    private void render() {
        if (type.spawner) {
            renderMob();
        } else {
            renderItem();
        }
        inventory.setItem(AMOUNT, icon(Material.HOPPER, "Amount: " + type.amount, "Click to change"));
        inventory.setItem(INTERVAL, icon(Material.CLOCK, "Interval: " + type.interval + "s", "Click to change"));
        inventory.setItem(OFFSET, icon(Material.COMPASS,
                "Offset: " + type.offsetX + " " + type.offsetY + " " + type.offsetZ, "Click to change"));
        inventory.setItem(BLOCK, icon(type.block, "Block: " + type.block.name(),
                "Click to choose from a list,", "or click here holding a block."));
        inventory.setItem(NAME, icon(Material.NAME_TAG,
                (type.spawner ? "Mob name: " : "Item name: ") + (type.customName == null ? "default" : type.customName), "Click to change"));
        inventory.setItem(COLOUR, icon(Material.ORANGE_DYE,
                "Name colour: " + (type.colour == null ? "default" : type.colour), "Click to change"));
        inventory.setItem(BOLD, icon(type.bold ? Material.LIME_DYE : Material.GRAY_DYE,
                "Bold: " + (type.bold ? "on" : "off"), "Click to toggle"));
        inventory.setItem(BACK, icon(Material.ARROW, "Back to list"));
        inventory.setItem(DUPLICATE, icon(Material.WRITABLE_BOOK, "Duplicate",
                "Copy all these settings into", "a new " + type.noun()));
    }

    private void renderMob() {
        inventory.setItem(AGGRESSIVE, icon(type.aggressive ? Material.IRON_AXE : Material.GRAY_DYE,
                "Aggressive: " + (type.aggressive ? "on" : "off"),
                "Chases and attacks players", "Click to toggle"));
        inventory.setItem(BOSS_BAR, icon(type.bossBar ? Material.DRAGON_HEAD : Material.GRAY_DYE,
                "Boss bar: " + (type.bossBar ? "on" : "off"),
                "Health bar in the name's colour", "Click to toggle"));
        inventory.setItem(ATTRIBUTES, icon(Material.BLAZE_POWDER, "Attributes",
                "Damage, size, speed and view distance", "Click to edit"));
        inventory.setItem(ORB_XP, icon(Material.EXPERIENCE_BOTTLE,
                "XP dropped: " + (type.orbXp < 0 ? "normal" : type.orbXp),
                "Green experience orbs", "Click to change"));
        inventory.setItem(COMBAT_XP, icon(Material.DIAMOND_SWORD,
                "Combat XP: " + (type.combatXp < 0 ? "mob's health" : type.combatXp),
                "Counts towards combat level", "Click to change"));
        inventory.setItem(DROP, icon(type.announce ? Material.BELL : Material.GRAY_DYE,
                "Boss announcement: " + (type.announce ? "on" : "off"),
                "Says BOSS SPAWNED in chat", "Click to toggle"));
        inventory.setItem(MODE, icon(Material.ZOMBIE_HEAD, "Max mobs: " + type.maxMobs,
                "Most alive per spawner block", "Click to change"));
        inventory.setItem(PRICE, icon(Material.CHEST, "Equipment, health and drops",
                "Click to edit"));
        inventory.setItem(ITEM, icon(type.mob == null ? Material.BARRIER : MobMenu.iconFor(type.mob),
                "Mob: " + (type.mob == null ? "not set" : type.mob.name()), "Click to choose"));
    }

    private void renderItem() {
        inventory.setItem(ORB_XP, icon(Material.EXPERIENCE_BOTTLE,
                (type.placeBlock ? "XP when mined: " : "XP per spawn: ")
                        + (type.orbXp >= 0 ? type.orbXp : type.placeBlock ? "normal" : "none"),
                "Green experience orbs", "Click to change"));
        inventory.setItem(MODE, icon(type.placeBlock ? Material.BRICKS : Material.CHEST,
                "Mode: " + (type.placeBlock ? "place blocks" : "drop items"), "Click to switch"));
        int drops = type.loot.size();
        inventory.setItem(DROP, icon(Material.BUNDLE, "Drops: " + (drops == 0 ? "normal" : drops + " in the list"),
                type.placeBlock ? "What a mined block gives" : "What appears each time",
                "Pick items and their chances", "Click to edit"));
        inventory.setItem(ATTRIBUTES, !type.placeBlock ? null : icon(Material.OBSIDIAN,
                "Block toughness: " + (type.toughness == 1 ? "same as stone" : "x" + type.toughness),
                "How many times longer than stone it takes", "Click to change"));
        inventory.setItem(PRICE, icon(Material.GOLD_INGOT,
                "Sell price: " + (type.price == 0 ? "not sellable" : type.price + " coins each"), "Click to change"));
        inventory.setItem(ORE, !type.placeBlock ? null : icon(type.ore == null ? Material.GRAY_DYE : type.ore.drop,
                "Custom ore: " + (type.ore == null ? "none (ordinary blocks)" : type.ore.label),
                "Grows ores at the offset instead of blocks", "Interval is the regrow time", "Click to change"));
        inventory.setItem(ORE_SIZES, !type.growsOre() ? null : icon(Material.AMETHYST_CLUSTER,
                "Sizes: " + type.oreSizes[0] + " small, " + type.oreSizes[1] + " medium, " + type.oreSizes[2]
                        + " large", "How often each size grows", "Click to change"));
        if (type.item == null) {
            inventory.setItem(ITEM, icon(Material.BARRIER, "Item: not set",
                    "Click to choose from a list,", "or click here holding an item."));
        } else {
            ItemStack preview = type.createStack();
            ItemMeta meta = preview.getItemMeta();
            meta.lore(lines(!type.placeBlock && !type.loot.isEmpty() ? "Not used: the drops list replaces it"
                    : "Item to spawn", "Click to choose from a list,", "or click here holding an item."));
            preview.setItemMeta(meta);
            inventory.setItem(ITEM, preview);
        }
    }

    private boolean stillExists(Player player) {
        if (plugin.store().byId(type.id) != null) {
            return true;
        }
        player.sendMessage(line("That " + type.noun() + " has been deleted.", NamedTextColor.RED));
        openNextTick(player, new MainMenu(plugin, type.spawner, 0));
        return false;
    }

    @Override
    void click(Player player, int slot, ItemStack cursor) {
        if (!stillExists(player)) {
            return;
        }
        boolean holding = !cursor.isEmpty();
        switch (slot) {
            case ITEM -> {
                if (type.spawner) {
                    openNextTick(player, new MobMenu(plugin, type, 0));
                } else if (holding) {
                    setItem(player, cursor);
                } else {
                    openNextTick(player, new PickerMenu(plugin, type, false, false, 0));
                }
            }
            case ORE -> {
                if (!type.spawner && type.placeBlock) {
                    // None, then each kind of ore in turn.
                    int next = type.ore == null ? 0 : type.ore.ordinal() + 1;
                    boolean wasOre = type.ore != null;
                    type.ore = next < OreKind.values().length ? OreKind.values()[next] : null;
                    // Ores take 5 minutes to grow back unless the interval has been changed.
                    if (!wasOre && type.interval == 5) {
                        type.interval = 300;
                    } else if (type.ore == null && type.interval == 300) {
                        type.interval = 5;
                    }
                    plugin.store().save();
                    render();
                }
            }
            case ORE_SIZES -> {
                if (type.growsOre()) {
                    plugin.input().ask(player, type, ChatInput.Field.ORE_SIZES);
                }
            }
            case BLOCK -> {
                if (holding) {
                    setBlock(player, cursor.getType());
                } else {
                    openNextTick(player, new PickerMenu(plugin, type, true, false, 0));
                }
            }
            case AMOUNT -> plugin.input().ask(player, type, ChatInput.Field.AMOUNT);
            case INTERVAL -> plugin.input().ask(player, type, ChatInput.Field.INTERVAL);
            case OFFSET -> plugin.input().ask(player, type, ChatInput.Field.OFFSET);
            case NAME -> plugin.input().ask(player, type, ChatInput.Field.NAME);
            case COLOUR -> plugin.input().ask(player, type, ChatInput.Field.COLOUR);
            case PRICE -> {
                if (type.spawner) {
                    openNextTick(player, new EquipmentMenu(plugin, type));
                } else {
                    plugin.input().ask(player, type, ChatInput.Field.PRICE);
                }
            }
            case ORB_XP, COMBAT_XP -> {
                if (type.spawner || slot == ORB_XP) {
                    plugin.input().ask(player, type,
                            slot == ORB_XP ? ChatInput.Field.ORB_XP : ChatInput.Field.COMBAT_XP);
                }
            }
            case BOSS_BAR -> {
                if (type.spawner) {
                    type.bossBar = !type.bossBar;
                    plugin.store().save();
                    render();
                }
            }
            case AGGRESSIVE -> {
                if (type.spawner) {
                    type.aggressive = !type.aggressive;
                    plugin.store().save();
                    render();
                }
            }
            case ATTRIBUTES -> {
                if (type.spawner) {
                    openNextTick(player, new AttributeMenu(plugin, type));
                } else if (type.placeBlock) {
                    plugin.input().ask(player, type, ChatInput.Field.TOUGHNESS);
                }
            }
            case MODE -> {
                if (type.spawner) {
                    plugin.input().ask(player, type, ChatInput.Field.MAX_MOBS);
                } else {
                    type.placeBlock = !type.placeBlock;
                    plugin.store().save();
                    render();
                    if (type.placeBlock && type.item != null && !SummonerType.canBePlaced(type.item.getType())) {
                        player.sendMessage(line("Now choose a block to place.", NamedTextColor.YELLOW));
                    }
                }
            }
            case DROP -> {
                if (type.spawner) {
                    type.announce = !type.announce;
                    plugin.store().save();
                    render();
                } else {
                    openNextTick(player, new LootMenu(plugin, type));
                }
            }
            case BOLD -> {
                type.bold = !type.bold;
                plugin.store().save();
                render();
            }
            case DUPLICATE -> duplicate(player);
            case BACK -> openNextTick(player, new MainMenu(plugin, type.spawner, 0));
            default -> {
            }
        }
    }

    @Override
    void rightClick(Player player, int slot, ItemStack cursor) {
        click(player, slot, cursor);
    }

    @Override
    void shiftClick(Player player, ItemStack stack) {
        if (stillExists(player) && !type.spawner) {
            setItem(player, stack);
        }
    }

    /** Asks for a name, copies this type under it and opens the copy. */
    private void duplicate(Player player) {
        SummonerType[] copy = {null};
        plugin.input().prompt(player, "the name of the new " + type.noun(), text -> {
            String name = text.trim();
            if (!InputParser.isValidTypeName(name)) {
                throw new IllegalArgumentException("Names are 1-32 letters, numbers, _ or -.");
            }
            if (plugin.store().byName(type.spawner, name) != null) {
                throw new IllegalArgumentException("A " + type.noun() + " with that name already exists.");
            }
            if (plugin.store().byId(type.id) == null) {
                return;
            }
            copy[0] = plugin.store().duplicate(type, name);
            plugin.blocks().give(player, copy[0]);
            player.sendMessage(line("Created " + name + ".", NamedTextColor.GREEN));
        }, () -> copy[0] != null ? new EditorMenu(plugin, copy[0])
                : plugin.store().byId(type.id) != null ? new EditorMenu(plugin, type)
                : new MainMenu(plugin, type.spawner, 0));
    }

    private void setItem(Player player, ItemStack stack) {
        if (plugin.blocks().typeId(stack) != null) {
            player.sendMessage(line("A summoner cannot spawn summoner blocks.", NamedTextColor.RED));
            return;
        }
        if (type.placeBlock && !SummonerType.canBePlaced(stack.getType())) {
            player.sendMessage(line("In block mode, choose a single block.", NamedTextColor.RED));
            return;
        }
        type.item = stack.asOne();
        plugin.store().save();
        render();
    }

    private void setBlock(Player player, Material material) {
        if (!SummonerBlocks.isAllowedBlock(material)) {
            player.sendMessage(line("Choose a sturdy block: nothing that falls, explodes, is two blocks "
                    + "big or stores things.", NamedTextColor.RED));
            return;
        }
        // Loaded blocks change on the next tick; unloaded ones when their chunk loads.
        type.block = material;
        plugin.store().save();
        render();
    }
}
