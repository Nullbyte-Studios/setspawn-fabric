package me.pandauprising.setspawn.commands;

import me.pandauprising.setspawn.Compat;
import me.pandauprising.setspawn.SetSpawn;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

public class SetSpawnCommand {
    private final SetSpawn plugin;

    public SetSpawnCommand(SetSpawn plugin) {
        this.plugin = plugin;
    }

    public boolean onCommand(CommandSourceStack sender) {
        if(!(sender.getEntity() instanceof ServerPlayer player)) {
            sender.sendSystemMessage(Compat.format(plugin.getString("no-player")));
            return true;
        }

        if(!plugin.hasPermission(sender, "setspawn.setspawn")) {
            plugin.send(player, "no-permission");
            return true;
        }

        plugin.setSpawn(new SetSpawn.Location(
                Compat.dimensionId(Compat.level(player).dimension()),
                player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot()
        ));

        plugin.send(player, "spawn-set");
        return true;
    }
}
