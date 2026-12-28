package dev.summoners;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntConsumer;

/** Quests that admins write, and how far each player has got, saved to quests.yml. */
final class Quests implements Listener {

    enum Type {
        KILL("Kill mobs", Material.IRON_SWORD),
        MINE("Mine blocks", Material.IRON_PICKAXE),
        CRAFT("Craft items", Material.CRAFTING_TABLE);

        final String label;
        final Material icon;

        Type(String label, Material icon) {
            this.label = label;
            this.icon = icon;
        }
    }

    private final YamlFile file;
    private final Economy economy;

    Quests(YamlFile file, Economy economy) {
        this.file = file;
        this.economy = economy;
    }

    private List<String> ids() {
        ConfigurationSection section = file.yaml.getConfigurationSection("quests");
        return section == null ? List.of() : new ArrayList<>(section.getKeys(false));
    }

    private Type type(String id) {
        return Type.valueOf(file.yaml.getString("quests." + id + ".type", "KILL"));
    }

    private int number(String id, String what) {
        return file.yaml.getInt("quests." + id + "." + what);
    }

    private String name(String id) {
        return file.yaml.getString("quests." + id + ".name", "Quest");
    }

    private void set(String path, Object value) {
        file.yaml.set(path, value);
        file.unsaved = true;
        file.save();
    }

    void crafted(UUID player) {
        file.yaml.set("crafts." + player, file.yaml.getLong("crafts." + player) + 1);
        file.unsaved = true;
    }

    private long total(Player player, Type type) {
        return switch (type) {
            case KILL -> player.getStatistic(Statistic.MOB_KILLS);
            case MINE -> economy.blocksMined(player.getUniqueId());
            case CRAFT -> file.yaml.getLong("crafts." + player.getUniqueId());
        };
    }

    /** Progress counts from the first time the player and the quest meet. */
    private void start(Player player) {
        for (String id : ids()) {
            String path = "progress." + player.getUniqueId() + "." + id + ".start";
            if (!file.yaml.contains(path)) {
                file.yaml.set(path, total(player, type(id)));
                file.unsaved = true;
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        start(event.getPlayer());
    }

    static final class QuestMenu extends Menu {

        private static final int NEW = 49;

        private final Quests quests;
        private final boolean editing;
        private final List<String> shown;

        QuestMenu(SummonersPlugin plugin, Quests quests, Player player, boolean editing) {
            super(plugin);
            this.quests = quests;
            this.editing = editing;
            quests.start(player);
            List<String> ids = quests.ids();
            this.shown = ids.subList(0, Math.min(45, ids.size()));
            createInventory(54, editing ? "Edit quests" : "Quests");
            render(player);
        }

        private void render(Player player) {
            inventory.clear();
            for (int i = 0; i < shown.size(); i++) {
                String id = shown.get(i);
                Type type = quests.type(id);
                String path = "progress." + player.getUniqueId() + "." + id;
                boolean done = quests.file.yaml.getBoolean(path + ".done");
                long goal = quests.number(id, "goal");
                long got = Math.clamp(quests.total(player, type)
                        - quests.file.yaml.getLong(path + ".start"), 0, goal);
                int shard = quests.number(id, "shard");
                inventory.setItem(i, icon(!editing && done ? Material.LIME_DYE : type.icon, quests.name(id),
                        type.label + ": " + (editing ? Economy.number(goal)
                                : Economy.number(done ? goal : got) + " / " + Economy.number(goal)),
                        "Reward: " + Economy.number(quests.number(id, "coins")) + " coins"
                                + (shard > 0 ? " and a tier " + shard + " shard" : ""),
                        editing ? "Click to edit" : done ? "Claimed" : got >= goal ? "Click to claim!" : "Keep going"));
            }
            if (editing) {
                inventory.setItem(NEW, icon(Material.EMERALD, "New quest"));
            } else if (shown.isEmpty()) {
                inventory.setItem(22, icon(Material.PAPER, "No quests yet"));
            }
        }

        @Override
        boolean adminOnly() {
            return editing;
        }

        @Override
        void click(Player player, int slot, ItemStack cursor) {
            if (editing && slot == NEW && shown.size() < 45) {
                String id = "q" + Long.toString(System.currentTimeMillis(), 36);
                quests.set("quests." + id + ".name", "New quest");
                quests.set("quests." + id + ".type", "KILL");
                quests.set("quests." + id + ".goal", 20);
                quests.set("quests." + id + ".coins", 100);
                Bukkit.getOnlinePlayers().forEach(quests::start);
                openNextTick(player, new EditMenu(plugin, quests, id));
                return;
            }
            if (slot >= shown.size() || !quests.ids().contains(shown.get(slot))) {
                return;
            }
            String id = shown.get(slot);
            if (editing) {
                openNextTick(player, new EditMenu(plugin, quests, id));
                return;
            }
            String path = "progress." + player.getUniqueId() + "." + id;
            long got = quests.total(player, quests.type(id)) - quests.file.yaml.getLong(path + ".start");
            if (!quests.file.yaml.getBoolean(path + ".done") && got >= quests.number(id, "goal")) {
                quests.set(path + ".done", true);
                quests.economy.add(player.getUniqueId(), quests.number(id, "coins"));
                int shard = quests.number(id, "shard");
                if (shard > 0) {
                    player.getInventory().addItem(Shards.create(shard)).values()
                            .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
                }
                player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
                render(player);
            }
        }
    }

    private static final class EditMenu extends Menu {

        private final Quests quests;
        private final String id;

        EditMenu(SummonersPlugin plugin, Quests quests, String id) {
            super(plugin);
            this.quests = quests;
            this.id = id;
            createInventory(9, "Edit quest");
            render();
        }

        private void render() {
            inventory.setItem(0, icon(Material.NAME_TAG, "Name: " + quests.name(id)));
            inventory.setItem(1, icon(quests.type(id).icon, "Type: " + quests.type(id).label, "Click to change"));
            inventory.setItem(2, icon(Material.TARGET, "Goal: " + quests.number(id, "goal")));
            inventory.setItem(3, icon(Material.GOLD_INGOT, "Coins: " + quests.number(id, "coins")));
            inventory.setItem(4, icon(Material.AMETHYST_SHARD, "Shard tier: " + quests.number(id, "shard"),
                    "0 means no shard. Click to change"));
            inventory.setItem(7, icon(Material.BARRIER, "Delete quest"));
            inventory.setItem(8, icon(Material.ARROW, "Back"));
        }

        private void ask(Player player, String question, int min, int max, IntConsumer apply) {
            plugin.input().prompt(player, question, text -> {
                String value = text.trim();
                if (!value.matches("\\d{1,9}") || Integer.parseInt(value) < min || Integer.parseInt(value) > max) {
                    throw new IllegalArgumentException("Enter a whole number from " + min + " to " + max + ".");
                }
                apply.accept(Integer.parseInt(value));
            }, () -> new EditMenu(plugin, quests, id));
        }

        @Override
        void click(Player player, int slot, ItemStack cursor) {
            String path = "quests." + id + ".";
            if (slot == 0) {
                plugin.input().prompt(player, "the name of the quest",
                        text -> quests.set(path + "name", CraftMenu.sectionName(text)),
                        () -> new EditMenu(plugin, quests, id));
            } else if (slot == 1) {
                quests.set(path + "type", Type.values()[(quests.type(id).ordinal() + 1) % 3].name());
                // A different type counts a different thing, so everyone starts it again.
                ConfigurationSection progress = quests.file.yaml.getConfigurationSection("progress");
                if (progress != null) {
                    progress.getKeys(false).forEach(who -> quests.set("progress." + who + "." + id, null));
                }
                Bukkit.getOnlinePlayers().forEach(quests::start);
                render();
            } else if (slot == 2) {
                ask(player, "the goal", 1, 1_000_000, value -> quests.set(path + "goal", value));
            } else if (slot == 3) {
                ask(player, "the coin reward", 0, 10_000_000, value -> quests.set(path + "coins", value));
            } else if (slot == 4) {
                quests.set(path + "shard", (quests.number(id, "shard") + 1) % (Shards.TIERS + 1));
                render();
            } else if (slot == 7) {
                quests.set("quests." + id, null);
                openNextTick(player, new QuestMenu(plugin, quests, player, true));
            } else if (slot == 8) {
                openNextTick(player, new QuestMenu(plugin, quests, player, true));
            }
        }
    }
}
