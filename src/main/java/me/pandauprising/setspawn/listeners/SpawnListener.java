package me.pandauprising.setspawn.listeners;

import me.pandauprising.setspawn.SetSpawn;
import me.pandauprising.setspawn.commands.SpawnCommand;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;

public class SpawnListener {
    private final SetSpawn plugin;

    public SpawnListener(SetSpawn plugin) {
        this.plugin = plugin;
    }

    public void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onPlayerJoin(handler.getPlayer()));
    }

    /** Bukkit hasPlayedBefore(): the leave-game stat is only written once a player has quit at least once. */
    public static boolean hasPlayedBefore(ServerPlayer player) {
        return player.getStats().getValue(Stats.CUSTOM.get(Stats.LEAVE_GAME)) > 0;
    }

    private void onPlayerJoin(ServerPlayer player) {
        if(hasPlayedBefore(player)) return;

        if(plugin.getSpawn() == null) {
            plugin.send(player, "no-spawnpoint");
            return;
        }

        if (SpawnCommand.teleportToSpawn(plugin, player)) {
            plugin.send(player, "spawn-arrival");
        }
    }
}
