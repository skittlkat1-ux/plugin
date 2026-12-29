package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Parties of up to five, who share combat XP when close together. They end with a restart. */
final class Parties implements Listener {

    private static final int MAX = 5;
    private static final double RANGE = 30;

    private record Invite(UUID from, int expires) {
    }

    private final Economy economy;
    /** Each member's party. The first in the list is the leader. */
    private static final Map<UUID, List<UUID>> parties = new HashMap<>();
    private final Map<UUID, Invite> invites = new HashMap<>();

    Parties(Economy economy) {
        this.economy = economy;
    }

    private static void tell(Player player, String text) {
        player.sendMessage(Component.text(text, NamedTextColor.AQUA));
    }

    private void tellAll(List<UUID> party, String text) {
        party.stream().map(Bukkit::getPlayer).filter(p -> p != null).forEach(p -> tell(p, text));
    }

    /** The other online members of this player's party. */
    static List<Player> others(Player player) {
        return parties.getOrDefault(player.getUniqueId(), List.of()).stream()
                .filter(id -> !id.equals(player.getUniqueId()))
                .map(Bukkit::getPlayer).filter(member -> member != null).map(Player.class::cast).toList();
    }

    void command(Player player, String[] args) {
        String action = args.length > 0 ? args[0].toLowerCase(java.util.Locale.ROOT) : "";
        Player other = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
        List<UUID> party = parties.get(player.getUniqueId());
        boolean leader = party != null && party.get(0).equals(player.getUniqueId());
        switch (action) {
            case "invite" -> {
                if (other == null || other == player) {
                    tell(player, "Use /party invite <player> with someone who is online.");
                } else if (party != null && !leader) {
                    tell(player, "Only the leader can invite.");
                } else if (parties.containsKey(other.getUniqueId())
                        || !Settings.on(other, Settings.Option.PARTY_INVITES)) {
                    tell(player, other.getName() + " is in a party or has invites turned off.");
                } else {
                    invites.put(other.getUniqueId(), new Invite(player.getUniqueId(), Bukkit.getCurrentTick() + 1200));
                    tell(player, "Invited " + other.getName() + ".");
                    tell(other, player.getName() + " invited you to a party. Type /party accept within a minute.");
                }
            }
            case "accept" -> {
                Invite invite = invites.remove(player.getUniqueId());
                Player from = invite == null ? null : Bukkit.getPlayer(invite.from());
                if (from == null || invite.expires() < Bukkit.getCurrentTick() || party != null) {
                    tell(player, "You have no invite you can accept.");
                    return;
                }
                List<UUID> joined = parties.computeIfAbsent(from.getUniqueId(),
                        id -> new ArrayList<>(List.of(id)));
                if (joined.size() >= MAX) {
                    tell(player, "That party is full.");
                    return;
                }
                joined.add(player.getUniqueId());
                parties.put(player.getUniqueId(), joined);
                tellAll(joined, player.getName() + " joined the party.");
            }
            case "leave" -> {
                if (party == null) {
                    tell(player, "You are not in a party.");
                } else {
                    leave(player);
                    tell(player, "You left the party.");
                }
            }
            case "kick" -> {
                if (leader && other != null && other != player && party.contains(other.getUniqueId())) {
                    leave(other);
                    tell(other, "You were removed from the party.");
                } else {
                    tell(player, "Only the leader can use /party kick <member>.");
                }
            }
            case "chat" -> {
                if (party != null) {
                    tellAll(party, "[Party] " + player.getName() + ": "
                            + String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)));
                }
            }
            default -> {
                tell(player, "/party invite <player>, accept, leave, kick <player>, chat <message>");
                if (party != null) {
                    tell(player, "Members: " + String.join(", ", party.stream()
                            .map(id -> Bukkit.getOfflinePlayer(id).getName()).toList()));
                }
            }
        }
    }

    private void leave(Player player) {
        List<UUID> party = parties.remove(player.getUniqueId());
        if (party == null) {
            return;
        }
        party.remove(player.getUniqueId());
        tellAll(party, player.getName() + " left the party.");
        if (party.size() < 2) {
            party.forEach(parties::remove);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        invites.remove(event.getPlayer().getUniqueId());
        leave(event.getPlayer());
    }

    /** The others nearby get half as much again as the mob is worth. */
    @EventHandler
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || !(event.getEntity() instanceof Mob mob)
                || mob.getPersistentDataContainer().has(DamageSets.MINION)) {
            return;
        }
        for (UUID id : parties.getOrDefault(killer.getUniqueId(), List.of())) {
            Player member = Bukkit.getPlayer(id);
            if (member != null && member != killer && member.getWorld() == mob.getWorld()
                    && member.getLocation().distance(mob.getLocation()) <= RANGE) {
                economy.addCombatXp(id, Math.max(1, Economy.combatReward(mob) / 2));
            }
        }
    }
}
