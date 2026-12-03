package me.pandauprising.setspawn.test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * One sequential scenario: spawn point and the name-keyed cooldown are global, and every mock player is
 * named "test-mock-player", so parallel tests would race.
 * The test server ticks faster than real time while the cooldown is wall-clock based, so the cooldown is
 * driven explicitly through the config (0 = off, 9999 = always blocking) instead of waiting it out.
 * The countdown is tick-based (1 step per 20 ticks), so its timing is asserted in ticks.
 */
public class SetSpawnGameTest {
    private static final int COUNTDOWN = 3;
    private static final int COUNTDOWN_TICKS = COUNTDOWN * 20;
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("setspawn.json");

    private static void run(GameTestHelper helper, ServerPlayer player, String command, boolean op) {
        var source = player.createCommandSourceStack();
        if (op) source = source.withPermission(LevelBasedPermissionSet.GAMEMASTER);
        helper.getLevel().getServer().getCommands().performPrefixedCommand(source, command);
    }

    private static void setCooldown(GameTestHelper helper, ServerPlayer op, int seconds) {
        try {
            JsonObject json = JsonParser.parseString(Files.readString(CONFIG)).getAsJsonObject();
            json.addProperty("cooldown-time", seconds);
            json.addProperty("countdown-time", COUNTDOWN);
            Files.writeString(CONFIG, json.toString());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        run(helper, op, "setspawn reload", true);
    }

    private static void place(GameTestHelper helper, ServerPlayer player, int x, int z) {
        BlockPos p = helper.absolutePos(new BlockPos(x, 1, z));
        player.teleportTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
    }

    private static boolean at(ServerPlayer player, Vec3 pos) {
        return player.position().distanceTo(pos) < 0.01;
    }

    @GameTest(maxTicks = 1200)
    public void setSpawnScenario(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3[] spawn = new Vec3[1];
        ServerPlayer[] other = new ServerPlayer[1];

        helper.startSequence()
                // 1. /setspawn as op stores the current location
                .thenExecute(() -> {
                    setCooldown(helper, player, 0);
                    place(helper, player, 1, 1);
                    run(helper, player, "setspawn", true);
                    spawn[0] = player.position();
                })
                // 1b. disconnecting during a countdown: no teleport fires for the gone player, no crash
                .thenExecute(() -> {
                    ServerPlayer leaver = helper.makeMockServerPlayerInLevel(); // first join -> sent to spawn
                    place(helper, leaver, 6, 6);
                    run(helper, leaver, "spawn", false);
                    leaver.connection.onDisconnect(new DisconnectionDetails(Component.literal("test")));
                    other[0] = leaver;
                })
                .thenExecuteAfter(COUNTDOWN_TICKS + 20, () -> {
                    helper.assertTrue(helper.getLevel().getServer().getPlayerList().getPlayer(other[0].getUUID()) == null, "leaver still online");
                    helper.assertTrue(!at(other[0], spawn[0]), "countdown teleported a disconnected player");
                })
                // 2. non-op /setspawn is denied (verified by step 3 landing on the step-1 spot, not here)
                .thenExecute(() -> {
                    place(helper, player, 7, 7);
                    run(helper, player, "setspawn", false);
                })
                // 3. /spawn: still away one tick before the countdown ends, at spawn after it
                .thenExecute(() -> {
                    place(helper, player, 6, 6);
                    run(helper, player, "spawn", false);
                })
                .thenExecuteAfter(COUNTDOWN_TICKS - 5, () -> helper.assertTrue(!at(player, spawn[0]), "teleported before countdown ended"))
                .thenWaitUntil(() -> helper.assertTrue(at(player, spawn[0]), "not at spawn after countdown: " + player.position() + " vs " + spawn[0]))
                // 4. a /spawn during a running countdown is rejected by the cooldown and must NOT cancel
                //    the running countdown (upstream cancelled first, then hit the cooldown: teleport lost)
                .thenExecute(() -> {
                    setCooldown(helper, player, 9999);
                    place(helper, player, 6, 6);
                    run(helper, player, "spawn", false); // starts countdown + 9999s cooldown
                })
                .thenExecuteAfter(20, () -> run(helper, player, "spawn", false)) // blocked by cooldown
                .thenExecuteAfter(COUNTDOWN_TICKS - 25, () -> helper.assertTrue(!at(player, spawn[0]), "teleported early"))
                .thenWaitUntil(() -> helper.assertTrue(at(player, spawn[0]), "re-issued /spawn cancelled the teleport"))
                // 5. still within the cooldown: a new /spawn does nothing at all
                .thenExecute(() -> {
                    place(helper, player, 6, 6);
                    run(helper, player, "spawn", false);
                })
                .thenExecuteAfter(COUNTDOWN_TICKS + 20, () -> helper.assertTrue(!at(player, spawn[0]), "cooldown bypassed"))
                // 6. a first-time joiner (no leave-game stat) is sent to spawn
                .thenExecute(() -> other[0] = helper.makeMockServerPlayerInLevel())
                .thenWaitUntil(() -> helper.assertTrue(at(other[0], spawn[0]), "first join not at spawn: " + other[0].position()))
                .thenSucceed();
    }
}
