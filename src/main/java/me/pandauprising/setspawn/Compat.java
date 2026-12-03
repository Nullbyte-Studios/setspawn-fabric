package me.pandauprising.setspawn;

import eu.pb4.placeholders.api.parsers.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** Every Minecraft/library version difference lives here. */
public final class Compat {
    private Compat() {
    }

    /** MiniMessage-style tags (&lt;red&gt;, &lt;bold&gt;…) to a Component, via Text Placeholder API. */
    public static Component format(String text) {
        //? if >=26.1 {
        return TagParser.QUICK_TEXT_SAFE.parseNode(text).toComponent();
        //?} else
        /*return TagParser.QUICK_TEXT_SAFE.parseNode(text).toText();*/
    }

    public static ServerLevel level(ServerPlayer player) {
        //? if >=1.21.2 {
        return player.level();
        //?} else
        /*return player.serverLevel();*/
    }

    public static String dimensionId(ResourceKey<Level> dimension) {
        //? if >=1.21.11 {
        return dimension.identifier().toString();
        //?} else
        /*return dimension.location().toString();*/
    }

    /** null if the id is malformed. */
    public static ResourceKey<Level> dimension(String id) {
        //? if >=1.21.11 {
        var parsed = net.minecraft.resources.Identifier.tryParse(id);
        //?} else
        /*var parsed = net.minecraft.resources.ResourceLocation.tryParse(id);*/
        return parsed == null ? null : ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, parsed);
    }

    /** Node check falling back to vanilla op level 2 when no permission mod decides. */
    public static boolean checkOp(net.minecraft.commands.CommandSourceStack source, String node) {
        //? if >=1.21.11 {
        return me.lucko.fabric.api.permissions.v0.Permissions.check(source, node, net.minecraft.server.permissions.PermissionLevel.GAMEMASTERS);
        //?} else
        /*return me.lucko.fabric.api.permissions.v0.Permissions.check(source, node, 2);*/
    }

    public static void teleport(ServerPlayer player, ServerLevel level, double x, double y, double z, float yRot, float xRot) {
        //? if >=1.21.2 {
        player.teleportTo(level, x, y, z, java.util.Set.of(), yRot, xRot, true);
        //?} else
        /*player.teleportTo(level, x, y, z, yRot, xRot);*/
    }
}
