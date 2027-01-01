package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Old Digby, a giant mole leaning out of a tunnel in a wall. He gives the tutorial, and shows the quests to
 * anyone who right-clicks him. Only his head and paws are built. Run every few ticks.
 */
final class MoleGuide implements Listener, Runnable {

    private static final String NAME = "Old Digby";
    private static final float SCALE = 0.9f;
    /** How often the model moves, and how long each movement takes. */
    static final int STEP = 2;
    private static final int LINE_TICKS = 140;

    /** Which parts move together. */
    private enum Group { ROCK, BODY, HEAD, EYE, NOSE, JAW, LEFT_PAW, RIGHT_PAW }

    private record Part(Group group, Material block, float x, float y, float z, float wide, float tall, float deep,
                        float tiltX, float tiltZ, boolean lit) {
    }

    private record Line(String title, String subtitle, String chat) {
    }

    private static final List<Line> LINES = List.of(
            new Line("Welcome to DepthFall", "I'm Old Digby. Listen up!",
                    "Oi, new face! I'm Old Digby. I keep these tunnels standing. Let me show you the ropes."),
            new Line("Your Menu", "The star in your last hotbar slot",
                    "That nether star in your ninth slot is your Menu. Right-click it, or type /menu."),
            new Line("The Shop", "/shop to buy, /sell to earn",
                    "Need supplies? /shop sells them. Got things to get rid of? /sell turns them into coins."),
            new Line("Daily Rewards", "/daily, once a day",
                    "Come back every day and claim /daily. Free goods, no digging required."),
            new Line("Quests", "Right-click me, or /quests",
                    "I've always got jobs going. Right-click me or type /quests, then claim your reward."),
            new Line("Mining", "Dig to raise your Mining level",
                    "Dig with your pick to raise your Mining level. The bar at the bottom shows your progress."),
            new Line("Combat", "Your health is the number by your hotbar",
                    "Fighting raises your Combat level. Mind that number: wounds don't heal by themselves down here."),
            new Line("Bosses", "/boss, and watch the ground",
                    "Big beasts lurk below. Type /boss to face them. When the ground lights up, move!"),
            new Line("Enchants", "/etable and enchant shards",
                    "Find enchant shards and take them to /etable to power up your gear."),
            new Line("Reforging", "/reforge your weapon",
                    "Spare coins? /reforge gives your weapon a new title and new strengths."),
            new Line("The Moss Golem", "It has been terrorising our miners",
                    "Now, a favour. A Moss Golem has been terrorising the local miners. Go and defeat it!"));

    private static final List<Part> PARTS = build();

    private static final class Session {
        int line;
        int next;
    }

    private final SummonersPlugin plugin;
    private final YamlFile file;
    private final NamespacedKey mobType;
    private final List<BlockDisplay> blocks = new ArrayList<>();
    private final List<Entity> extras = new ArrayList<>();
    private final Map<UUID, Session> sessions = new HashMap<>();
    /** Players sent after the golem, to be thanked when it dies. */
    private final Set<UUID> hunting = new HashSet<>();
    private int time;
    private int talkUntil;
    /** 0 at rest and 1 talking, eased between so that nothing jumps. */
    private float chat;

    MoleGuide(SummonersPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin.getDataFolder(), "mole.yml", plugin.getLogger());
        this.mobType = new NamespacedKey(plugin, "mob_type");
        try {
            file.load();
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException e) {
            plugin.getLogger().warning("Could not read mole.yml: " + e.getMessage());
        }
    }

    // The command.

    void command(Player player, String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("mole")) {
            if (!player.hasPermission(SummonersPlugin.PERMISSION)) {
                error(player, "Only admins can move " + NAME + ".");
            } else if (args.length == 2 && args[1].equalsIgnoreCase("remove")) {
                remove();
                player.sendMessage(Component.text(NAME + " has been removed.", NamedTextColor.YELLOW));
            } else {
                place(player);
            }
        } else if (args.length == 1 && args[0].equalsIgnoreCase("skip")) {
            player.sendMessage(Component.text(sessions.remove(player.getUniqueId()) != null
                    ? "Tutorial skipped. /tutorial starts it again." : "You are not in the tutorial.",
                    NamedTextColor.YELLOW));
            player.clearTitle();
        } else {
            start(player);
        }
    }

    private static void error(Player player, String text) {
        player.sendMessage(Component.text(text, NamedTextColor.RED));
    }

    /** Sets him against the wall the player is looking at, standing on the floor below. */
    private void place(Player player) {
        RayTraceResult hit = player.rayTraceBlocks(10);
        BlockFace face = hit == null ? null : hit.getHitBlockFace();
        if (face == null || hit.getHitBlock() == null || face.getModY() != 0) {
            error(player, "Look at the side of a wall, within 10 blocks, then use /tutorial mole.");
            return;
        }
        Block open = hit.getHitBlock().getRelative(face);
        for (int i = 0; i < 8 && open.getRelative(BlockFace.DOWN).isPassable(); i++) {
            open = open.getRelative(BlockFace.DOWN);
        }
        Location at = open.getLocation().add(0.5 - face.getModX() * 0.5, 0, 0.5 - face.getModZ() * 0.5);
        float yaw = switch (face) {
            case WEST -> 90;
            case NORTH -> 180;
            case EAST -> -90;
            default -> 0;
        };
        remove();
        file.yaml.set("world", at.getWorld().getName());
        file.yaml.set("x", at.getX());
        file.yaml.set("y", at.getY());
        file.yaml.set("z", at.getZ());
        file.yaml.set("yaw", (double) yaw);
        // His headlamp really lights the tunnel, where there is room for the light.
        Block lamp = at.clone().add(face.getModX() * 2.5, 3, face.getModZ() * 2.5).getBlock();
        if (lamp.getType() == Material.AIR) {
            lamp.setType(Material.LIGHT, false);
            file.yaml.set("lamp", List.of(lamp.getX(), lamp.getY(), lamp.getZ()));
        }
        file.unsaved = true;
        file.save();
        player.sendMessage(Component.text(NAME + " has moved in. Use /tutorial mole again to move him.",
                NamedTextColor.GREEN));
    }

    private void remove() {
        despawn();
        World world = Bukkit.getWorld(file.yaml.getString("world", ""));
        List<Integer> lamp = file.yaml.getIntegerList("lamp");
        if (world != null && lamp.size() == 3) {
            Block block = world.getBlockAt(lamp.get(0), lamp.get(1), lamp.get(2));
            if (block.getType() == Material.LIGHT) {
                block.setType(Material.AIR, false);
            }
        }
        file.yaml.set("world", null);
        file.yaml.set("lamp", null);
        file.unsaved = true;
        file.save();
    }

    /** Where he is, facing out of the wall, or null if he has not been placed. */
    private Location home() {
        World world = Bukkit.getWorld(file.yaml.getString("world", ""));
        return world == null ? null : new Location(world, file.yaml.getDouble("x"), file.yaml.getDouble("y"),
                file.yaml.getDouble("z"), (float) file.yaml.getDouble("yaw"), 0);
    }

    // The tutorial.

    void start(Player player) {
        Location home = home();
        if (home != null) {
            Location front = home.clone().add(home.getDirection().multiply(6));
            front.setYaw(home.getYaw() + 180);
            front.setPitch(-8);
            player.teleport(front);
        }
        Session session = new Session();
        session.next = Bukkit.getCurrentTick() + 20;
        sessions.put(player.getUniqueId(), session);
        hunting.remove(player.getUniqueId());
        player.sendMessage(Component.text("Tutorial started. /tutorial skip to leave it.", NamedTextColor.GRAY));
    }

    private void speak(Player player, String title, String subtitle, String chat) {
        player.showTitle(Title.title(Component.text(title, NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text(subtitle, NamedTextColor.YELLOW),
                Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(6000), Duration.ofMillis(500))));
        player.sendMessage(Component.text(NAME + ": ", NamedTextColor.GOLD)
                .append(Component.text(chat, NamedTextColor.WHITE)));
        talkUntil = Bukkit.getCurrentTick() + 80;
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_AMBIENT, 1, 0.55f);
    }

    private void talk(int now) {
        for (Iterator<Map.Entry<UUID, Session>> it = sessions.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Session> entry = it.next();
            Player player = Bukkit.getPlayer(entry.getKey());
            Session session = entry.getValue();
            if (player == null) {
                it.remove();
            } else if (now >= session.next) {
                if (session.line < LINES.size()) {
                    Line line = LINES.get(session.line++);
                    speak(player, line.title(), line.subtitle(), line.chat());
                    session.next = now + LINE_TICKS;
                } else {
                    it.remove();
                    sendToGolem(player);
                }
            }
        }
    }

    private void sendToGolem(Player player) {
        hunting.add(player.getUniqueId());
        if (!plugin.fightTutorialBoss(player, MossGolem.NAME)) {
            player.sendMessage(Component.text("There is no Moss Golem arena yet, so the fight has to wait.",
                    NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        String id = event.getEntity().getPersistentDataContainer().get(mobType, PersistentDataType.STRING);
        SummonerType golem = plugin.store().byName(true, MossGolem.NAME);
        if (id == null || golem == null || !id.equals(golem.id.toString())) {
            return;
        }
        for (Player player : event.getEntity().getWorld().getPlayers()) {
            if (player.getLocation().distanceSquared(event.getEntity().getLocation()) <= 64 * 64
                    && hunting.remove(player.getUniqueId())) {
                speak(player, "Golem defeated!", "The miners can breathe again",
                        "Ha! You flattened it. The miners owe you one. Come and see me for more work.");
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        sessions.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onClick(PlayerInteractEntityEvent event) {
        if (!extras.contains(event.getRightClicked())) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) {
            Player player = event.getPlayer();
            talkUntil = Bukkit.getCurrentTick() + 30;
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_TRADE, 1, 0.55f);
            player.openInventory(new Quests.QuestMenu(plugin, plugin.features().quests, player, false).getInventory());
        }
    }

    // The model.

    @Override
    public void run() {
        int now = Bukkit.getCurrentTick();
        talk(now);
        time += STEP;
        Location home = home();
        if (home == null || !home.getWorld().isChunkLoaded(home.getBlockX() >> 4, home.getBlockZ() >> 4)) {
            despawn();
            return;
        }
        if (blocks.isEmpty() || blocks.stream().anyMatch(b -> !b.isValid())
                || extras.stream().anyMatch(e -> !e.isValid())) {
            spawn(home);
            return;
        }
        chat = Math.clamp(chat + (now < talkUntil ? 0.08f : -0.08f), 0, 1);
        for (int i = 0; i < PARTS.size(); i++) {
            Part part = PARTS.get(i);
            if (part.group() != Group.ROCK) {
                blocks.get(i).setInterpolationDelay(0);
                blocks.get(i).setTransformation(pose(part));
            }
        }
    }

    private void spawn(Location home) {
        despawn();
        World world = home.getWorld();
        for (Part part : PARTS) {
            blocks.add(world.spawn(home, BlockDisplay.class, display -> {
                display.setPersistent(false);
                display.setBlock(part.block().createBlockData());
                display.setInterpolationDuration(STEP + 1);
                display.setTransformation(pose(part));
                if (part.lit()) {
                    display.setBrightness(new Display.Brightness(15, 15));
                }
            }));
        }
        Location front = home.clone().add(home.getDirection().multiply(1.4));
        extras.add(world.spawn(front, Interaction.class, box -> {
            box.setPersistent(false);
            box.setInteractionWidth(3.0f);
            box.setInteractionHeight(3.0f);
        }));
        extras.add(world.spawn(front.clone().add(0, 4.3, 0), TextDisplay.class, text -> {
            text.setPersistent(false);
            text.setBillboard(Display.Billboard.CENTER);
            text.text(Component.text(NAME, NamedTextColor.GOLD, TextDecoration.BOLD).appendNewline()
                    .append(Component.text("Right-click for quests", NamedTextColor.GRAY)
                            .decoration(TextDecoration.BOLD, false)));
        }));
    }

    private void despawn() {
        blocks.forEach(Entity::remove);
        blocks.clear();
        extras.forEach(Entity::remove);
        extras.clear();
    }

    void shutdown() {
        despawn();
    }

    /** One block as it is just now: breathing and looking about, or nodding and gesturing as he talks. */
    private Transformation pose(Part part) {
        Quaternionf turn = new Quaternionf()
                .rotateX((float) Math.toRadians(part.tiltX()))
                .rotateZ((float) Math.toRadians(part.tiltZ()));
        Vector3f size = new Vector3f(part.wide(), part.tall(), part.deep());
        // He blinks every few seconds.
        if (part.group() == Group.EYE && time % 96 < 4) {
            size.y *= 0.15f;
        }
        Vector3f corner = turn.transform(new Vector3f(size).mul(-0.5f)).add(part.x(), part.y(), part.z());
        float breath = (float) Math.sin(time * 0.07);
        Group group = part.group();
        boolean head = group == Group.HEAD || group == Group.EYE || group == Group.NOSE || group == Group.JAW;
        if (group == Group.NOSE) {
            // A sniff.
            corner.y += swell(time % 60, 20) * (float) Math.sin(time * 0.6) * 0.05f;
        }
        if (group == Group.JAW) {
            float open = chat * (float) Math.abs(Math.sin(time * 0.3)) * 0.35f;
            turn = turned(corner, turn, new Vector3f(0, 1.35f, 1.5f), new Quaternionf().rotateX(open));
        }
        if (head) {
            float nod = mix(breath * 0.025f, (float) Math.sin(time * 0.2) * 0.08f);
            float look = mix((float) Math.sin(time * 0.025) * 0.2f, (float) Math.sin(time * 0.06) * 0.08f);
            turn = turned(corner, turn, new Vector3f(0, 1.6f, 0.4f),
                    new Quaternionf().rotateY(look).rotateX(nod));
            corner.y += breath * 0.04f;
        }
        if (group == Group.BODY) {
            corner.y += breath * 0.03f;
        }
        if (group == Group.RIGHT_PAW) {
            // Rises and falls gently with his breathing, and waves slowly as he explains.
            float lift = mix(-0.035f - breath * 0.035f, -0.26f - (float) Math.sin(time * 0.11) * 0.16f);
            turn = turned(corner, turn, new Vector3f(-1.5f, 1.1f, 0.9f), new Quaternionf().rotateX(lift));
        }
        if (group == Group.LEFT_PAW) {
            // Now and then he raises it a little and sets it down again.
            float lift = -0.035f - breath * 0.035f - (1 - chat) * swell(time % 200, 48) * 0.16f;
            turn = turned(corner, turn, new Vector3f(1.5f, 1.1f, 0.9f), new Quaternionf().rotateX(lift));
        }
        return new Transformation(corner.mul(SCALE), turn, size.mul(SCALE), new Quaternionf());
    }

    private float mix(float rest, float talking) {
        return rest + (talking - rest) * chat;
    }

    /** Rises smoothly from nothing to one and back over this many ticks, then stays at nothing. */
    private static float swell(int at, int length) {
        return at >= length ? 0 : (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * at / length));
    }

    private static Quaternionf turned(Vector3f corner, Quaternionf turn, Vector3f pivot, Quaternionf by) {
        corner.sub(pivot);
        by.transform(corner);
        corner.add(pivot);
        return new Quaternionf(by).mul(turn);
    }

    private static void add(List<Part> parts, Group group, Material block, double x, double y, double z,
                            double wide, double tall, double deep, double tiltX, double tiltZ) {
        parts.add(new Part(group, block, (float) x, (float) y, (float) z, (float) wide, (float) tall, (float) deep,
                (float) tiltX, (float) tiltZ, false));
    }

    private static void box(List<Part> parts, Group group, Material block, double x, double y, double z,
                            double wide, double tall, double deep) {
        add(parts, group, block, x, y, z, wide, tall, deep, 0, 0);
    }

    private static void rock(List<Part> parts, Random random, double x, double y, double z, double size) {
        Material[] rocks = {Material.DEEPSLATE, Material.COBBLED_DEEPSLATE, Material.TUFF, Material.COBBLESTONE,
                Material.DRIPSTONE_BLOCK, Material.COBBLED_DEEPSLATE, Material.BROWN_TERRACOTTA};
        add(parts, Group.ROCK, rocks[random.nextInt(rocks.length)], x, y, z,
                size * (0.85 + random.nextDouble() * 0.3), size * (0.85 + random.nextDouble() * 0.3), size * 0.8,
                random.nextDouble() * 24 - 12, random.nextDouble() * 24 - 12);
    }

    /** x is to his left, y up and z out from the wall. */
    private static List<Part> build() {
        List<Part> parts = new ArrayList<>();
        Random random = new Random(7);
        Material fur = Material.BLACK_WOOL;
        Material brown = Material.BROWN_WOOL;
        Material skin = Material.PINK_TERRACOTTA;

        // The dark mouth of the tunnel, ringed with rock.
        box(parts, Group.ROCK, Material.BLACK_CONCRETE, 0, 1.8, 0.03, 5.2, 3.3, 0.04);
        for (int side : new int[] {1, -1}) {
            for (double y = 0.4; y < 2.9; y += 0.62) {
                rock(parts, random, side * 2.85, y, 0.4, 0.85);
                rock(parts, random, side * 3.4, y + 0.3, 0.15, 0.7);
            }
        }
        for (int degrees = 10; degrees <= 170; degrees += 16) {
            double angle = Math.toRadians(degrees);
            rock(parts, random, Math.cos(angle) * 2.75, 2.85 + Math.sin(angle) * 1.15, 0.45, 0.95);
            rock(parts, random, Math.cos(angle) * 3.3, 2.9 + Math.sin(angle) * 1.55, 0.18, 0.75);
        }
        // A ledge of rubble for his paws.
        for (double x = -2.6; x <= 2.7; x += 0.58) {
            rock(parts, random, x, 0.3, 1.75 + random.nextDouble() * 0.2, 0.65);
            rock(parts, random, x + 0.25, 0.4, 1.15, 0.7);
            rock(parts, random, x, 0.35, 0.5, 0.7);
        }

        // Shoulders, mostly still in the tunnel.
        box(parts, Group.BODY, fur, 0, 1.5, 0.35, 3.1, 1.7, 0.6);
        box(parts, Group.BODY, fur, 0, 1.65, 0.55, 2.4, 2.0, 0.8);
        // Head, cheeks and shaggy tufts.
        box(parts, Group.HEAD, fur, 0, 1.75, 1.1, 1.75, 1.35, 1.1);
        box(parts, Group.HEAD, fur, 0, 2.3, 1.05, 1.35, 0.45, 0.95);
        for (int side : new int[] {1, -1}) {
            add(parts, Group.HEAD, brown, side * 0.8, 1.5, 1.1, 0.5, 0.85, 0.85, 0, side * 12);
        }
        for (int i = 0; i < 22; i++) {
            int side = i % 2 == 0 ? 1 : -1;
            add(parts, Group.HEAD, i % 3 == 0 ? brown : Material.BLACK_TERRACOTTA,
                    side * (0.6 + random.nextDouble() * 0.35), 1.2 + random.nextDouble() * 1.15,
                    0.65 + random.nextDouble() * 0.75, 0.24, 0.32, 0.38,
                    random.nextDouble() * 50 - 25, side * random.nextDouble() * 40);
        }
        // Snout and pink nose.
        box(parts, Group.HEAD, Material.BROWN_TERRACOTTA, 0, 1.6, 1.85, 1.1, 0.8, 0.6);
        box(parts, Group.NOSE, skin, 0, 1.6, 2.28, 0.74, 0.58, 0.45);
        box(parts, Group.NOSE, Material.PINK_CONCRETE_POWDER, 0, 1.63, 2.57, 0.54, 0.42, 0.26);
        for (int side : new int[] {1, -1}) {
            box(parts, Group.NOSE, Material.BLACK_CONCRETE, side * 0.12, 1.63, 2.71, 0.1, 0.13, 0.05);
            // Small eyes under grizzled brows.
            box(parts, Group.EYE, Material.BLACK_CONCRETE, side * 0.6, 1.98, 1.68, 0.22, 0.2, 0.08);
            box(parts, Group.EYE, Material.QUARTZ_BLOCK, side * 0.56, 2.02, 1.73, 0.06, 0.06, 0.03);
            add(parts, Group.HEAD, Material.LIGHT_GRAY_WOOL, side * 0.6, 2.19, 1.7, 0.46, 0.12, 0.12, 0,
                    side * 16);
            for (int i = 0; i < 3; i++) {
                add(parts, Group.NOSE, Material.QUARTZ_BLOCK, side * 0.85, 1.7 - i * 0.16, 2.15,
                        0.85, 0.022, 0.022, 0, side * (14 - i * 14));
            }
        }
        box(parts, Group.HEAD, Material.BLACK_CONCRETE, 0, 1.24, 1.8, 0.7, 0.1, 0.75);
        box(parts, Group.JAW, Material.BROWN_TERRACOTTA, 0, 1.12, 1.82, 0.76, 0.18, 0.85);
        // Hard hat and its lamp.
        box(parts, Group.HEAD, Material.YELLOW_TERRACOTTA, 0, 2.57, 1.25, 1.9, 0.14, 1.8);
        box(parts, Group.HEAD, Material.HONEYCOMB_BLOCK, 0, 2.85, 1.15, 1.45, 0.45, 1.35);
        box(parts, Group.HEAD, Material.HONEYCOMB_BLOCK, 0, 3.13, 1.1, 1.05, 0.18, 1.0);
        box(parts, Group.HEAD, Material.GOLD_BLOCK, 0, 3.25, 1.1, 0.24, 0.1, 1.15);
        box(parts, Group.HEAD, Material.YELLOW_TERRACOTTA, 0, 2.9, 1.92, 0.62, 0.62, 0.3);
        parts.add(new Part(Group.HEAD, Material.OCHRE_FROGLIGHT, 0, 2.9f, 2.1f, 0.44f, 0.44f, 0.1f, 0, 0, true));
        box(parts, Group.HEAD, Material.BROWN_TERRACOTTA, 0, 2.9, 2.17, 0.05, 0.46, 0.03);
        box(parts, Group.HEAD, Material.BROWN_TERRACOTTA, 0, 2.9, 2.17, 0.46, 0.05, 0.03);
        // Big digging paws draped over the ledge.
        for (int side : new int[] {1, -1}) {
            Group paw = side > 0 ? Group.LEFT_PAW : Group.RIGHT_PAW;
            add(parts, paw, fur, side * 1.5, 1.2, 1.05, 0.85, 0.7, 1.1, 14, side * -10);
            box(parts, paw, skin, side * 1.8, 0.98, 1.7, 1.05, 0.42, 0.8);
            for (int finger = 0; finger < 4; finger++) {
                double x = side * 1.8 + (finger - 1.5) * 0.25;
                add(parts, paw, skin, x, 0.94, 2.17, 0.21, 0.24, 0.42, 22, 0);
                add(parts, paw, Material.WHITE_TERRACOTTA, x, 0.74, 2.43, 0.16, 0.19, 0.4, 50, 0);
                add(parts, paw, Material.WHITE_TERRACOTTA, x, 0.48, 2.56, 0.1, 0.27, 0.11, -12, 0);
            }
        }
        return List.copyOf(parts);
    }
}
