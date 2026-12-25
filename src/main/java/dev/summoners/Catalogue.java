package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Every piece of equipment in /allgear. */
final class Catalogue {

    /** Holds an item's catalogue id, which decides what abilities it has. */
    static final NamespacedKey ID_KEY = new NamespacedKey("summoners", "catalogue_id");

    private static final String[] RARITIES = {"Common", "Uncommon", "Rare", "Epic", "Legendary", "Mythic"};
    private static final NamedTextColor[] RARITY_COLOURS = {NamedTextColor.WHITE, NamedTextColor.GREEN,
            NamedTextColor.BLUE, NamedTextColor.DARK_PURPLE, NamedTextColor.GOLD, NamedTextColor.LIGHT_PURPLE};

    /** One armour set: helmet, chestplate, leggings, boots. */
    record ArmourSet(String name, String style, List<ItemStack> pieces) {
    }

    static final List<ArmourSet> MINING_SETS = new ArrayList<>();
    static final List<ArmourSet> COMBAT_SETS = new ArrayList<>();
    /** How quickly each bow reaches full power, "fast", "mid" or "slow", by catalogue id. */
    static final java.util.Map<String, String> BOW_SPEEDS = new java.util.HashMap<>();
    /** Damage a second for each rarity. Change these to rebalance every weapon. */
    private static final double[] DPS = {5, 10, 18, 30, 52, 65};
    /** Rarity of each bow, by catalogue id. */
    static final java.util.Map<String, Integer> BOW_TIERS = new java.util.HashMap<>();
    static final List<ItemStack> WEAPONS = new ArrayList<>();
    static final List<ItemStack> PICKAXES = new ArrayList<>();
    static final List<ItemStack> DRILLS = new ArrayList<>();
    static final List<ItemStack> TOOLS = new ArrayList<>();

    private Catalogue() {
    }

    /** Fills the lists. Called once the server is running. */
    static void build() {
        if (!MINING_SETS.isEmpty()) {
            return;
        }
        // Name, leather colour. Five sets per rarity, in order.
        sets(MINING_SETS, true, """
                Copperbound:C87F4A;Ironclad Miner:B8BEC4;Emberstone:D9542B;Deepstone:55585E;Silverlight:DDE6F0
                Goldseeker:F2C230;Amethyst:9B59D0;Obsidian:2B1B45;Cobalt:1F5FBF;Emeraldheart:1FA85A
                Frostbite:8FD8F2;Magmaforged:B83A14;Quartzweave:EDE6DC;Lapis Seeker:2746A8;Bloodstone:8C1020
                Titanium:8A9BA8;Platinum:CFD8DC;Diamondcore:45D6D0;Voidstone:241538;Soulcrystal:5CE0C0
                Radiant:FFE680;Glacium:6FB8FF;Stormforged:4B5D8C;Dragonstone:6E2A8C;Ancient Relic:A8884A
                Celestial Miner:BFD4FF;Astral:5B4BD1;Primordial:4C7A2A;Eternal Core:FF7A3C;Worldbreaker:3A0A0A""");
        // Name, colour, rarity and style. New sets go at the end so that older ones keep their trims.
        sets(COMBAT_SETS, false, """
                Iron Vanguard:9EA7B0:1:tank;Copperguard:B86B3C:1:tank;Hunter's:5B6E32:1:balanced;Bone Reaper:D8D2BC:1:damage;Bandit's:4A3A2C:1:balanced
                Berserker:A32B1D:2:damage;Guardian:2F6E8F:2:tank;Scout:7A8F4A:2:balanced;Venomfang:4FA32B:2:balanced;Bloodletter:7A0A1F:2:damage
                Frostwarden:A6E4FF:3:tank;Stormcaller:3C55B8:3:balanced;Flamekeeper:F26A1B:3:damage;Shadowstalker:1E1E28:3:balanced;Paladin:F1E3A0:3:tank
                Warlord:6B1D1D:4:tank;Necromancer:3B5E3A:4:damage;Crystal Knight:9FF0F0:4:tank;Dreadnought:3D434C:4:tank;Phantom:6A6FA8:4:balanced
                Dragon Knight:8E1B4B:5:damage;Soulforged:2FB8A0:5:tank;Voidwalker:2A0E4F:5:balanced;Thunderlord:E8D23A:5:damage;Infernal Champion:C2200A:5:damage
                Celestial Guardian:FFF4C2:6:tank;Abyssal King:07233F:6:damage;Chronomancer:B06CE8:6:balanced;World Eater:1A0505:6:damage;Eternal Sovereign:FFD24A:6:balanced
                Featherstep:E8F5E9:1:speed;Fletcher's:8D6E3F:1:speed;Windrunner:9FE8D8:2:speed;Falconer:C28E4E:2:speed;Swiftwind:5FD6FF:3:speed
                Moonlit Ranger:7C8CD9:3:speed;Galehunter:2FBF9F:4:speed;Tempest Archer:3D7BFF:4:speed;Skypiercer:B8E1FF:5:speed;Starstrider:FF9CF0:6:speed""");

        weapons(1, "Sword:Ironfang:C9D1D9;Spear:Ironspike:AEB8C2;Hammer:Stonebreaker:9A9A9A;Gauntlets:Iron Fists:BCC4CC;"
                + "Dagger:Shadowfang:6C6C8A;Axe:Iron Reaver:B0A8A0;Battlestaff:Apprentice Staff:C49A6C");
        weapons(2, "Sword:Bloodmoon Blade:D1203A;Spear:Venom Javelin:5FD13A;Hammer:Earthshatter:A87B45;"
                + "Gauntlets:Emberclaws:FF6A2B;Dagger:Venomfang:7BE04A;Axe:Frostbite Axe:8FD8F2;Battlestaff:Emberstaff:FF8C32");
        weapons(3, "Sword:Frostmourne Shard:7FDBFF;Spear:Thunder Lance:FFE23A;Hammer:Magma Maul:E8481C;"
                + "Gauntlets:Stormfists:6C8CFF;Dagger:Bloodletter:B3122E;Axe:Executioner:8A8F99;"
                + "Battlestaff:Frostweaver:A6ECFF;Bow:Hunter's Longbow:6E8B3D");
        weapons(4, "Sword:Void Edge:8A4FFF;Spear:Glacial Spear:B8F0FF;Hammer:Bonecrusher:E5DFC8;"
                + "Gauntlets:Soul Grips:3FE0C5;Dagger:Phantom Edge:9AA0E8;Axe:Thundercleaver:FFD93A;"
                + "Battlestaff:Voidcaller:7A3BD1;Bow:Venomstring:66CC33");
        weapons(5, "Sword:Dragon's Wrath:E0245E;Spear:Titan's Impaler:D4A84B;Hammer:Worldender:FF3B1F;"
                + "Gauntlets:Titan Hands:E0B45C;Dagger:Soulpiercer:2FE6B0;Axe:Dragonbone Axe:EFE3C0;"
                + "Battlestaff:Celestial Staff:BFE0FF;Bow:Stormbow:5A8CFF");
        weapons(6, "Bow:Frostpiercer:9FEFFF;Bow:Dragonheart Bow:FF2D55");

        picks(PICKAXES, false, "Copper Pickaxe:D98A55:1;Ironbreaker:C9D1D9:2;Golden Fortune:FFD23A:2;"
                + "Amethyst Shard:B87BFF:3;Obsidian Cleaver:6A4C93:3;Cobalt Crusher:2F7BFF:3;"
                + "Emerald Extractor:2EDB7C:4;Frostbite Pick:8FD8F2:4;Magma Splitter:FF5A1F:4;"
                + "Diamond Devourer:4EF0E6:5;Voidbreaker:8A4FFF:5;Stormstrike:FFE23A:5;"
                + "Dragon's Tooth:FF2D55:6;Celestial Shard:CFE3FF:6;Worldsplitter:FF7A1F:6");
        picks(DRILLS, true, "Basic Bore:B8B8B8:1;Iron Auger:C9D1D9:2;Copper Dynamo:D98A55:2;"
                + "Goldspinner:FFD23A:3;Cobalt Engine:2F7BFF:3;Obsidian Borer:6A4C93:3;"
                + "Frost Drill:8FD8F2:4;Magma Engine:FF5A1F:4;Crystal Core Drill:9FF0F0:4;"
                + "Titan Borer:E0B45C:5;Void Engine:8A4FFF:5;Thunder Drill:FFE23A:5;"
                + "Dragonfire Drill:FF2D55:6;Astral Excavator:7D6BFF:6;World Eater Drill:D11A1A:6");

        tool("Mining Lantern", 1, Material.LANTERN, "FFC04D", "Hold for night vision");
        tool("Ore Scanner", 2, Material.ECHO_SHARD, "3FE0C5", "Right-click: count ores nearby");
        tool("Geologist's Compass", 2, Material.COMPASS, "C89B6D", "Right-click: find the nearest ore");
        tool("Excavator's Satchel", 3, Material.ENDER_CHEST, "8B5A2B", "Right-click: open your ender chest");
        tool("Ore Magnet", 3, Material.HEART_OF_THE_SEA, "FF4D4D", "Carry in hotbar to pull in ores");
        tool("Seismic Detector", 4, Material.SCULK_SENSOR, "2AA8A0", "Right-click: sense hostile mobs");
        tool("Portable Refinery", 4, Material.BLAST_FURNACE, "FF8C32", "Right-click: smelt your raw ores");
        tool("Treasure Detector", 5, Material.CLOCK, "FFD700", "Right-click: find hidden containers");
        tool("Ancient Relic Finder", 6, Material.RECOVERY_COMPASS, "B06CE8", "Right-click: find ancient debris");
        tool("Underground Surveyor", 3, Material.PAPER, "7FBF5F", "Right-click: find caves and rich ground");
    }

    private static void sets(List<ArmourSet> into, boolean mining, String data) {
        TrimPattern[] patterns = {TrimPattern.SENTRY, TrimPattern.DUNE, TrimPattern.COAST, TrimPattern.WILD,
                TrimPattern.WARD, TrimPattern.EYE, TrimPattern.VEX, TrimPattern.TIDE, TrimPattern.SNOUT,
                TrimPattern.RIB, TrimPattern.SPIRE, TrimPattern.WAYFINDER, TrimPattern.SHAPER,
                TrimPattern.SILENCE, TrimPattern.RAISER, TrimPattern.HOST, TrimPattern.FLOW, TrimPattern.BOLT};
        TrimMaterial[] materials = {TrimMaterial.COPPER, TrimMaterial.IRON, TrimMaterial.REDSTONE,
                TrimMaterial.NETHERITE, TrimMaterial.QUARTZ, TrimMaterial.GOLD, TrimMaterial.AMETHYST,
                TrimMaterial.DIAMOND, TrimMaterial.EMERALD, TrimMaterial.LAPIS, TrimMaterial.RESIN};
        String[] entries = Arrays.stream(data.split("[;\n]")).map(String::trim).toArray(String[]::new);
        Material[] armour = {Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS,
                Material.LEATHER_BOOTS};
        String[] pieceNames = {"Helmet", "Chestplate", "Leggings", "Boots"};
        EquipmentSlotGroup[] slots = {EquipmentSlotGroup.HEAD, EquipmentSlotGroup.CHEST,
                EquipmentSlotGroup.LEGS, EquipmentSlotGroup.FEET};

        for (int i = 0; i < entries.length; i++) {
            String[] parts = entries[i].split(":");
            int tier = mining ? i / 5 + 1 : Integer.parseInt(parts[2]);
            String style_ = mining ? "mining" : parts[3];
            // Offset the combat sets so they do not repeat the mining trims.
            int style = mining ? i : i + 7;
            List<ItemStack> pieces = new ArrayList<>();
            for (int p = 0; p < 4; p++) {
                String id = (mining ? "mining_" : "combat_") + slug(parts[0]) + "_" + slug(pieceNames[p]);
                ItemStack stack = new ItemStack(armour[p]);
                ItemMeta meta = stack.getItemMeta();
                ((LeatherArmorMeta) meta).setColor(Color.fromRGB(Integer.parseInt(parts[1], 16)));
                ((ArmorMeta) meta).setTrim(new ArmorTrim(materials[style % materials.length],
                        patterns[style % patterns.length]));

                boolean heavy = mining ? tier >= 4 : style_.equals("tank") || tier >= 3 && !style_.equals("speed");
                double[] defence = style_.equals("speed") ? new double[] {1, 4, 3, 1}
                        : heavy ? new double[] {3, 8, 6, 3}
                        : mining ? new double[] {2, 5, 4, 1} : new double[] {2, 6, 5, 2};
                modifier(meta, Attribute.ARMOR, id + "_armor", defence[p], slots[p]);
                String bonus;
                if (mining) {
                    meta.addAttributeModifier(Attribute.BLOCK_BREAK_SPEED, new AttributeModifier(
                            new NamespacedKey("summoners", id + "_speed"), 0.05 * tier,
                            AttributeModifier.Operation.ADD_SCALAR, slots[p]));
                    bonus = "+" + 5 * tier + "% mining speed";
                } else {
                    bonus = combatStats(meta, id, slots[p], style_, tier);
                }
                finish(stack, meta, id, parts[0] + " " + pieceNames[p], parts[1], tier,
                        "+" + (int) defence[p] + " armour", bonus);
                addSetBonus(stack, Abilities.describe((mining ? "mining_" : "combat_") + slug(parts[0])));
                pieces.add(stack);
            }
            into.add(new ArmourSet(parts[0], style_, pieces));
        }
    }

    /** Adds one piece's bonuses for its style and describes them. */
    private static String combatStats(ItemMeta meta, String id, EquipmentSlotGroup slot, String style, int tier) {
        double toughness = 0;
        double health = 0;
        int damage = 0;
        int speed = 0;
        int knockback = 0;
        switch (style) {
            case "tank" -> {
                toughness = Math.max(1, tier - 2);
                health = tier;
                knockback = 2 * tier;
            }
            case "damage" -> {
                toughness = Math.max(0, tier - 3);
                health = Math.max(0, tier - 4);
                damage = 2 + 2 * tier;
            }
            case "speed" -> speed = 2 + tier;
            default -> {
                toughness = Math.max(0, tier - 2);
                health = Math.max(0, tier - 3);
                damage = (tier + 1) / 2 + 1;
                speed = (tier + 1) / 2;
            }
        }
        modifier(meta, Attribute.ARMOR_TOUGHNESS, id + "_tough", toughness, slot);
        modifier(meta, Attribute.MAX_HEALTH, id + "_health", health, slot);
        modifier(meta, Attribute.KNOCKBACK_RESISTANCE, id + "_knockback", knockback / 100.0, slot);
        percent(meta, Attribute.ATTACK_DAMAGE, id + "_damage", damage, slot);
        percent(meta, Attribute.MOVEMENT_SPEED, id + "_move", speed, slot);

        List<String> parts = new ArrayList<>();
        if (toughness > 0) {
            parts.add("+" + (int) toughness + " toughness");
        }
        if (health > 0) {
            parts.add("+" + (int) health + " health");
        }
        if (damage > 0) {
            parts.add("+" + damage + "% melee damage");
        }
        if (speed > 0) {
            parts.add("+" + speed + "% speed");
        }
        if (knockback > 0) {
            parts.add("+" + knockback + "% knockback resistance");
        }
        return String.join(", ", parts);
    }

    private static void percent(ItemMeta meta, Attribute attribute, String key, int percent,
                                EquipmentSlotGroup slot) {
        if (percent != 0) {
            meta.addAttributeModifier(attribute, new AttributeModifier(new NamespacedKey("summoners", key),
                    percent / 100.0, AttributeModifier.Operation.ADD_SCALAR, slot));
        }
    }

    private static void weapons(int tier, String data) {
        for (String entry : data.split(";")) {
            String[] parts = entry.split(":");
            String kind = parts[0];
            String id = "weapon_" + slug(kind) + "_" + slug(parts[1]);
            Material spear = Material.getMaterial("NETHERITE_SPEAR");
            Material material = switch (kind) {
                case "Spear" -> spear != null ? spear : Material.TRIDENT;
                case "Hammer" -> Material.MACE;
                case "Gauntlets" -> Material.NETHERITE_HOE;
                case "Axe" -> Material.NETHERITE_AXE;
                case "Battlestaff" -> Material.NETHERITE_SHOVEL;
                case "Bow" -> Material.BOW;
                default -> Material.NETHERITE_SWORD;
            };
            ItemStack stack = new ItemStack(material);
            ItemMeta meta = stack.getItemMeta();
            String stats;
            if (kind.equals("Bow")) {
                meta.addEnchant(Enchantment.POWER, tier, true);
                if (tier >= 5) {
                    meta.addEnchant(Enchantment.FLAME, 1, true);
                }
                String pace = switch (parts[1]) {
                    case "Stormbow", "Venomstring" -> "fast";
                    case "Frostpiercer" -> "mid";
                    default -> "slow";
                };
                BOW_SPEEDS.put(id, pace);
                BOW_TIERS.put(id, tier);
                stats = "No arrows needed, Power " + tier + (tier >= 5 ? ", Flame" : "") + ", " + (int) DPS[tier - 1] + " damage a second" + switch (pace) {
                    case "fast" -> ", fast shots";
                    case "mid" -> ", medium shots";
                    default -> ", slow shots, big hits";
                };
            } else {
                double speed = switch (kind) {
                    case "Spear", "Axe" -> 1.0;
                    case "Hammer" -> 0.8;
                    case "Gauntlets" -> 3.0;
                    case "Dagger" -> 2.6;
                    case "Battlestaff" -> 2.4;
                    default -> 1.6;
                };
                // Slow weapons hit much harder, so every type of one rarity does the same damage a second.
                double damage = Math.round(10 * DPS[tier - 1] / speed) / 10.0;
                // Players already have 1 damage and 4 attack speed without any item.
                modifier(meta, Attribute.ATTACK_DAMAGE, id + "_damage", damage - 1, EquipmentSlotGroup.MAINHAND);
                meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                        new NamespacedKey("summoners", id + "_speed"), speed - 4,
                        AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
                stats = damage + " damage, " + speed + " attack speed, " + (int) DPS[tier - 1] + " a second";
            }
            finish(stack, meta, id, parts[1], parts[2], tier, kind, stats);
            WEAPONS.add(stack);
        }
    }

    /** Damage one full-power arrow from this bow should deal. */
    static double arrowDamage(String id, double drawSeconds) {
        return DPS[BOW_TIERS.get(id) - 1] * drawSeconds;
    }

    private static void picks(List<ItemStack> into, boolean drill, String data) {
        for (String entry : data.split(";")) {
            String[] parts = entry.split(":");
            int tier = Integer.parseInt(parts[2]);
            String id = (drill ? "drill_" : "pickaxe_") + slug(parts[0]);
            ItemStack stack = new ItemStack(Material.NETHERITE_PICKAXE);
            ItemMeta meta = stack.getItemMeta();
            int efficiency = tier + (drill ? 0 : 1);
            int fortune = parts[0].equals("Golden Fortune") ? 3 : Math.max(0, tier - 3);
            meta.addEnchant(Enchantment.EFFICIENCY, efficiency, true);
            if (fortune > 0) {
                meta.addEnchant(Enchantment.FORTUNE, fortune, true);
            }
            String stats = "Efficiency " + efficiency + (fortune > 0 ? ", Fortune " + fortune : "");
            String area = tier >= 5 ? "5x5" : "3x3";
            finish(stack, meta, id, parts[0], parts[1], tier, stats,
                    drill ? "Mines " + area + " (sneak for one block)" : "Pickaxe");
            into.add(stack);
        }
    }

    private static void tool(String name, int tier, Material material, String colour, String use) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setMaxStackSize(1);
        finish(stack, meta, "tool_" + slug(name), name, colour, tier, use);
        TOOLS.add(stack);
    }

    private static void modifier(ItemMeta meta, Attribute attribute, String key, double amount,
                                 EquipmentSlotGroup slot) {
        if (amount != 0) {
            meta.addAttributeModifier(attribute, new AttributeModifier(new NamespacedKey("summoners", key),
                    amount, AttributeModifier.Operation.ADD_NUMBER, slot));
        }
    }

    /** Puts the full set bonus in red, straight under the rarity. */
    private static void addSetBonus(ItemStack stack, String ability) {
        ItemMeta meta = stack.getItemMeta();
        List<Component> lore = new ArrayList<>(meta.lore());
        lore.add(1, Component.text("Full set bonus: " + ability, NamedTextColor.RED)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        stack.setItemMeta(meta);
    }

    private static void finish(ItemStack stack, ItemMeta meta, String id, String name, String colour, int tier,
                               String... details) {
        meta.customName(Component.text(name, TextColor.fromHexString("#" + colour))
                .decoration(TextDecoration.BOLD, true)
                .decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text(RARITIES[tier - 1], RARITY_COLOURS[tier - 1])
                .decoration(TextDecoration.ITALIC, false));
        for (String detail : details) {
            lore.add(Component.text(detail, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(lore);
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.values());

        // A resource pack can pick textures by this string. Without one the item looks normal.
        CustomModelDataComponent model = meta.getCustomModelDataComponent();
        model.setStrings(List.of(id));
        meta.setCustomModelDataComponent(model);

        meta.getPersistentDataContainer().set(ID_KEY, PersistentDataType.STRING, id);
        meta.getPersistentDataContainer().set(GearDraft.GEAR_KEY, PersistentDataType.BYTE, (byte) 1);
        stack.setItemMeta(meta);
    }

    private static String slug(String name) {
        return name.toLowerCase(Locale.ROOT).replace("'", "").replaceAll("[^a-z0-9]+", "_");
    }
}
