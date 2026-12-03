package me.pandauprising.setspawn;

import com.google.gson.*;
import me.lucko.fabric.api.permissions.v0.Permissions;
import me.pandauprising.setspawn.commands.SetSpawnCommand;
import me.pandauprising.setspawn.commands.SpawnCommand;
import me.pandauprising.setspawn.listeners.SpawnListener;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class SetSpawn implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("SetSpawn");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Same keys and defaults as upstream config.yml. */
    private static final Map<String, Object> DEFAULTS = new LinkedHashMap<>();
    static {
        DEFAULTS.put("spawn-arrival", "<gray>[<blue>SetSpawn<gray>] <green>You have been teleported to the spawn-point!");
        DEFAULTS.put("no-spawnpoint", "<gray>[<blue>SetSpawn<gray>] <red>No spawn-point has been set yet!");
        DEFAULTS.put("spawn-set", "<gray>[<blue>SetSpawn<gray>] <green>Spawn-point has been set successfully!");
        DEFAULTS.put("no-permission", "<gray>[<blue>SetSpawn<gray>] <red>You do not have permission to use this command!");
        DEFAULTS.put("no-player", "<gray>[<blue>SetSpawn<gray>] <red>This command can only be executed by a player!");
        DEFAULTS.put("countdown-message", "<gray>[<blue>SetSpawn<gray>] <green>You will be teleported to the spawn-point in <bold>%Time%</bold> second(s)!");
        DEFAULTS.put("cooldown-message", "<gray>[<blue>SetSpawn<gray>] <red>This command is on cooldown! Please wait <bold>%Time%</bold> second(s)!");
        DEFAULTS.put("cooldown-time", 10);
        DEFAULTS.put("countdown-time", 3);
    }

    /** Bukkit's Location, flattened; stored under "spawn" in the config. */
    public record Location(String dimension, double x, double y, double z, float yaw, float pitch) {
    }

    private Path configFile;
    private JsonObject config = new JsonObject();
    public MinecraftServer server;

    @Override
    public void onInitialize() {
        configFile = FabricLoader.getInstance().getConfigDir().resolve("setspawn.json");
        // Initialize config
        reloadConfig();

        SpawnCommand spawnCommand = new SpawnCommand(this);
        SetSpawnCommand setSpawnCommand = new SetSpawnCommand(this);

        // Register commands (+ upstream aliases ss / sp)
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> {
            for (String name : new String[]{"setspawn", "ss"}) {
                dispatcher.register(Commands.literal(name)
                        .executes(ctx -> setSpawnCommand.onCommand(ctx.getSource()) ? 1 : 0)
                        // Fabric has no /reload for plugins: reload config/setspawn.json in place
                        .then(Commands.literal("reload")
                                .requires(source -> Compat.checkOp(source, "setspawn.reload"))
                                .executes(ctx -> {
                                    reloadConfig();
                                    ctx.getSource().sendSystemMessage(Compat.format("<gray>[<blue>SetSpawn<gray>] <green>Config reloaded."));
                                    return 1;
                                })));
            }
            for (String name : new String[]{"spawn", "sp"}) {
                dispatcher.register(Commands.literal(name)
                        .executes(ctx -> spawnCommand.onCommand(ctx.getSource()) ? 1 : 0));
            }
        });

        ServerLifecycleEvents.SERVER_STARTED.register(s -> server = s);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            spawnCommand.cancelAll();
            server = null;
        });

        // Register event listeners
        new SpawnListener(this).register();
        spawnCommand.register();

        LOGGER.info("SetSpawn enabled");
    }

    /**
     * Bukkit treats undeclared nodes as op-only. /setspawn keeps that; /spawn defaults to everyone,
     * since letting players return to spawn is the point of the mod (documented in README).
     */
    /** Checked on the command source (like Bukkit's sender.hasPermission), so /execute and op levels apply. */
    public boolean hasPermission(net.minecraft.commands.CommandSourceStack source, String node) {
        return node.equals("setspawn.setspawn") ? Compat.checkOp(source, node) : Permissions.check(source, node, true);
    }

    // ---- config (replaces Bukkit getConfig()) ----

    public synchronized void reloadConfig() {
        JsonObject loaded = new JsonObject();
        boolean readable = true;
        if (Files.exists(configFile)) {
            try {
                JsonElement parsed = JsonParser.parseString(Files.readString(configFile, StandardCharsets.UTF_8));
                if (parsed.isJsonObject()) loaded = parsed.getAsJsonObject();
                else readable = false;
            } catch (IOException | JsonParseException e) {
                readable = false;
            }
            if (!readable) LOGGER.warn("Could not read {}, using defaults until it is fixed.", configFile);
        }
        for (Map.Entry<String, Object> e : DEFAULTS.entrySet()) {
            if (!loaded.has(e.getKey())) {
                if (e.getValue() instanceof Number n) loaded.addProperty(e.getKey(), n);
                else loaded.addProperty(e.getKey(), e.getValue().toString());
            }
        }
        config = loaded;
        // never overwrite a file we could not parse: that would destroy the admin's edits
        if (readable) saveConfig();
    }

    public synchronized void saveConfig() {
        try {
            Files.createDirectories(configFile.getParent());
            Path tmp = configFile.resolveSibling(configFile.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(config), StandardCharsets.UTF_8);
            Files.move(tmp, configFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            LOGGER.warn("Could not save {}: {}", configFile, e.getMessage());
        }
    }

    public String getString(String key) {
        JsonElement e = config.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : String.valueOf(DEFAULTS.get(key));
    }

    public int getInt(String key) {
        JsonElement e = config.get(key);
        try {
            return e != null && e.isJsonPrimitive() ? e.getAsInt() : (Integer) DEFAULTS.get(key);
        } catch (NumberFormatException ex) {
            return (Integer) DEFAULTS.get(key);
        }
    }

    public synchronized void setSpawn(Location location) {
        config.add("spawn", GSON.toJsonTree(location));
        saveConfig();
    }

    /** null if unset or malformed. */
    public Location getSpawn() {
        JsonElement e = config.get("spawn");
        if (e == null || !e.isJsonObject()) return null;
        try {
            Location l = GSON.fromJson(e, Location.class);
            return l.dimension() == null ? null : l;
        } catch (JsonParseException ex) {
            return null;
        }
    }

    public void send(ServerPlayer player, String key) {
        player.sendSystemMessage(Compat.format(getString(key)));
    }
}
