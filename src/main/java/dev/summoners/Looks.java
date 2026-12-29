package dev.summoners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;

/**
 * Makes each weapon and mining tool look like a different game item, so they can be told apart without a
 * resource pack. Only the look changes: what the item is and does stays the same.
 */
final class Looks implements Listener {

    private static final Map<String, Material> LOOKS = new HashMap<>();

    /** Each kind's looks, weakest first, matching the order the items are declared in. */
    private static void looks(String prefix, String names, Material... models) {
        String[] ids = names.split(";");
        for (int i = 0; i < ids.length; i++) {
            LOOKS.put(prefix + Catalogue.slug(ids[i]), models[i]);
        }
    }

    static {
        looks("sword_", "Mossy Shiv;Cave Cutlass;Goblin Cleaver;Bone Sabre;Venom Fang Blade;Frostbite Edge;"
                        + "Crypt Reaver;Magma Brand;Dread Edge;Wyrmslayer;Void Render;Titan's Oath;Worldsplitter",
                Material.WOODEN_SWORD, Material.IRON_SWORD, Material.STONE_SWORD, Material.BONE,
                Material.COPPER_SWORD, Material.DIAMOND_SWORD, Material.NETHERITE_SWORD, Material.GOLDEN_SWORD,
                Material.DISC_FRAGMENT_5, Material.FEATHER, Material.PRISMARINE_SHARD, Material.NETHERITE_INGOT,
                Material.END_CRYSTAL);
        looks("axe_", "Flint Hatchet;Rootchopper;Raider's Axe;Crabclaw Axe;Trollhide Splitter;Bloodbite;"
                        + "Minotaur's Labrys;Soulharvester;Hydra's Bite;Dragonscale Axe;Abyss Headsman;"
                        + "Infernal Greataxe;Ragnarok's Edge",
                Material.STONE_AXE, Material.WOODEN_AXE, Material.IRON_AXE, Material.COPPER_AXE,
                Material.WOODEN_HOE, Material.STONE_HOE, Material.GOLDEN_AXE, Material.IRON_HOE,
                Material.COPPER_HOE, Material.DIAMOND_AXE, Material.NETHERITE_HOE, Material.NETHERITE_AXE,
                Material.DIAMOND_HOE);
        looks("hammer_", "Stone Mallet;Mudcrusher;Boulder Maul;Ogre Knocker;Iron Pounder;Frostshatter;"
                        + "Cyclops Maul;Tombquake;Granite Sledge;Behemoth's Fist;Molten Warhammer;Voidfall Maul;"
                        + "Mountain's Wrath",
                Material.STONE_SHOVEL, Material.WOODEN_SHOVEL, Material.COPPER_SHOVEL, Material.BRICK,
                Material.IRON_SHOVEL, Material.DIAMOND_SHOVEL, Material.PISTON, Material.BELL,
                Material.MACE, Material.HEAVY_CORE, Material.GOLDEN_SHOVEL, Material.NETHERITE_SHOVEL,
                Material.ANVIL);
        looks("spear_", "Sharpened Stick;Bonetip Spear;Copper Pike;Stalactite Lance;Serpent Fang;Crystal Javelin;"
                        + "Basilisk Spine;Runic Glaive;Thunderlance;Lich's Pike;Phoenix Lance;Umbral Trident;"
                        + "Skyrender",
                Material.STICK, Material.WOODEN_SPEAR, Material.COPPER_SPEAR, Material.POINTED_DRIPSTONE,
                Material.STONE_SPEAR, Material.DIAMOND_SPEAR, Material.ARROW, Material.IRON_SPEAR,
                Material.SPECTRAL_ARROW, Material.NETHERITE_SPEAR, Material.GOLDEN_SPEAR, Material.TRIDENT,
                Material.END_ROD);
        looks("bow_", "Twig Bow;Sinew Shortbow;Bat Wing Bow;Marauder's Longbow;Widow's Sting;Echo Bow;"
                        + "Stormcaller;Emberstring;Wraithwood Bow;Eclipse Arc;Astral Longbow;Riftpiercer;Sunfall",
                Material.BOW, Material.FISHING_ROD, Material.PHANTOM_MEMBRANE, Material.CROSSBOW,
                Material.COBWEB, Material.GOAT_HORN, Material.LIGHTNING_ROD, Material.CARROT_ON_A_STICK,
                Material.WARPED_FUNGUS_ON_A_STICK, Material.SPYGLASS, Material.NAUTILUS_SHELL,
                Material.ENDER_EYE, Material.SUNFLOWER);
        String picks = "Chipped Pick;Flint Pick;Copper Pick;Tin Biter;Iron Prospector;Lapis Pick;Quartz Splitter;"
                + "Amethyst Cleaver;Redstone Pulse;Obsidian Fang;Geode Cracker;Emerald Excavator;Ruby Render;"
                + "Magma Pick;Diamond Sovereign;Netherite Ravager;Starfall Pick;Core Breaker;The Motherlode";
        Material[] pickLooks = {Material.WOODEN_PICKAXE, Material.FLINT, Material.COPPER_PICKAXE,
                Material.STONE_PICKAXE, Material.IRON_PICKAXE, Material.LAPIS_LAZULI, Material.QUARTZ,
                Material.SMALL_AMETHYST_BUD, Material.REDSTONE_TORCH, Material.CRYING_OBSIDIAN,
                Material.AMETHYST_CLUSTER, Material.EMERALD, Material.RESIN_CLUMP, Material.MAGMA_CREAM,
                Material.DIAMOND_PICKAXE, Material.NETHERITE_PICKAXE, Material.GOLDEN_PICKAXE, Material.RAW_IRON,
                Material.RAW_GOLD};
        String drills = "Sapphire Surge;Amber Turbine;Magma Core Drill;Diamond Devastator;Netherite Maw;"
                + "Crystal Cataclysm;Worldcore Drill;The Deep Engine";
        Material[] drillLooks = {Material.HOPPER_MINECART, Material.FURNACE_MINECART, Material.TNT_MINECART,
                Material.MINECART, Material.GRINDSTONE, Material.CONDUIT, Material.DISPENSER, Material.OBSERVER};
        String[] pickNames = picks.split(";");
        for (int i = 0; i < pickNames.length; i++) {
            LOOKS.put(Catalogue.slug(pickNames[i]), pickLooks[i]);
        }
        String[] drillNames = drills.split(";");
        for (int i = 0; i < drillNames.length; i++) {
            LOOKS.put(Catalogue.slug(drillNames[i]), drillLooks[i]);
        }
    }

    /** Gives the item with this id its look, if it has one. */
    static void apply(String id, ItemMeta meta) {
        Material look = LOOKS.get(id);
        // Mining tools have longer ids that end in the tool's name.
        if (look == null) {
            for (MiningGear.ToolSpec tool : MiningGear.TOOLS.values()) {
                if (tool.id().equals(id)) {
                    look = LOOKS.get(Catalogue.slug(tool.name()));
                }
            }
        }
        if (look != null) {
            meta.setItemModel(look.getKey());
        }
    }

    /** Updates items that were made before they had their own look. */
    static void refresh(Inventory inventory) {
        ItemStack[] contents = inventory.getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack stack = contents[slot];
            if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
                continue;
            }
            ItemMeta meta = stack.getItemMeta();
            String id = meta.getPersistentDataContainer().get(Catalogue.ID_KEY, PersistentDataType.STRING);
            if (id != null) {
                ItemStack updated = stack.clone();
                apply(id, meta);
                updated.setItemMeta(meta);
                if (!updated.equals(stack)) {
                    inventory.setItem(slot, updated);
                }
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        refresh(event.getPlayer().getInventory());
        refresh(event.getPlayer().getEnderChest());
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player) {
            refresh(player.getInventory());
        }
    }
}
