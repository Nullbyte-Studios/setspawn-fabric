package me.pandauprising.setspawn.commands;

import me.pandauprising.setspawn.Compat;
import me.pandauprising.setspawn.SetSpawn;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SpawnCommand {
    private final SetSpawn plugin;
    private final HashMap<String, Long> cooldowns = new HashMap<>();
    /** Replaces upstream's BukkitTask map: one countdown per player, advanced once per second on the server thread. */
    private final Map<UUID, Countdown> activeCountdowns = new HashMap<>();

    public SpawnCommand(SetSpawn plugin) {
        this.plugin = plugin;
    }

    public void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (activeCountdowns.isEmpty()) return;
            // copy: a countdown finishing removes itself
            for (Countdown c : activeCountdowns.values().toArray(new Countdown[0])) c.serverTick();
        });
    }

    public void cancelAll() {
        activeCountdowns.clear();
    }

    public boolean onCommand(CommandSourceStack sender) {
        if(!(sender.getEntity() instanceof ServerPlayer player)) {
            sender.sendSystemMessage(Compat.format(plugin.getString("no-player")));
            return true;
        }

        if(!plugin.hasPermission(sender, "setspawn.spawn")) {
            plugin.send(player, "no-permission");
            return true;
        }

        SetSpawn.Location location = plugin.getSpawn();

        if(location == null) {
            plugin.send(player, "no-spawnpoint");
            return true;
        }

        // Cooldown first: upstream cancelled the running countdown before this check, so a second
        // /spawn during the countdown silently killed the player's own teleport.
        if(cooldowns.containsKey(player.getScoreboardName())) {
            long secondsLeft = ((cooldowns.get(player.getScoreboardName()) - System.currentTimeMillis()) / 1000);

            if(secondsLeft > 0) {
                player.sendSystemMessage(Compat.format(plugin.getString("cooldown-message").replace("%Time%", String.valueOf(secondsLeft))));
                return true;
            }
        }

        // Cancel any active countdown for this player
        activeCountdowns.remove(player.getUUID());

        teleportPlayer(player);
        return true;
    }

    private void teleportPlayer(ServerPlayer player) {
        int cooldownTime = plugin.getInt("cooldown-time");
        int countdownTime = plugin.getInt("countdown-time");

        cooldowns.put(player.getScoreboardName(), System.currentTimeMillis() + (cooldownTime * 1000L));

        Countdown countdown = new Countdown(player.getUUID(), countdownTime);
        activeCountdowns.put(player.getUUID(), countdown);
        countdown.tick(); // upstream's runTaskTimer had 0 delay: first message is immediate
    }

    /** Teleports the online player to the configured spawn. Returns false if the spawn world is missing. */
    public static boolean teleportToSpawn(SetSpawn plugin, ServerPlayer player) {
        SetSpawn.Location location = plugin.getSpawn();
        if (location == null || plugin.server == null) return false;
        var key = Compat.dimension(location.dimension());
        ServerLevel level = key == null ? null : plugin.server.getLevel(key);
        if (level == null) {
            SetSpawn.LOGGER.warn("Spawn world {} does not exist", location.dimension());
            return false;
        }
        Compat.teleport(player, level, location.x(), location.y(), location.z(), location.yaw(), location.pitch());
        return true;
    }

    // Countdown timer (upstream inner class)
    final class Countdown {
        private final UUID playerId;
        private int countdownTime;
        /** Own 20-tick period per countdown, like upstream's runTaskTimer(…, 0L, 20L); a shared counter would shorten the first second. */
        private int ticksUntilNext = 20;

        Countdown(UUID playerId, int countdownTime) {
            this.playerId = playerId;
            this.countdownTime = countdownTime;
        }

        void serverTick() {
            if (--ticksUntilNext > 0) return;
            ticksUntilNext = 20;
            tick();
        }

        void tick() {
            // A newer /spawn replaced this countdown
            if (activeCountdowns.get(playerId) != this) return;
            ServerPlayer p = plugin.server == null ? null : plugin.server.getPlayerList().getPlayer(playerId);
            if (p == null) { // player left: never teleport someone who is gone
                activeCountdowns.remove(playerId);
                return;
            }

            if (countdownTime <= 0) {
                activeCountdowns.remove(playerId);
                if (teleportToSpawn(plugin, p)) {
                    plugin.send(p, "spawn-arrival");
                } else {
                    plugin.send(p, "no-spawnpoint");
                }
                return;
            }

            p.sendSystemMessage(Compat.format(plugin.getString("countdown-message").replace("%Time%", String.valueOf(countdownTime))));
            this.countdownTime--;
        }
    }
}
