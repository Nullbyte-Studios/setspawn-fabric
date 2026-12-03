# SetSpawn for Fabric

Fabric port of [SetSpawn](https://github.com/PandaUprising/SetSpawn) by PandaUprising.
Set your server's spawn point and let players teleport back to it.
Server-side only: vanilla clients can join, and it also works in singleplayer/LAN.

Supported Minecraft versions: **1.21–1.21.1**, **1.21.11**, **26.3**.

Requires [Fabric API](https://modrinth.com/mod/fabric-api). Bundled: [fabric-permissions-api](https://github.com/lucko/fabric-permissions-api) (LuckPerms support) and [Text Placeholder API](https://placeholders.pb4.eu/) (message formatting).

## Commands

| Command | Aliases | Permission | Default |
|---|---|---|---|
| `/setspawn`: set the spawn point to your location | `/ss` | `setspawn.setspawn` | op |
| `/setspawn reload`: reload `config/setspawn.json` | `/ss reload` | `setspawn.reload` | op |
| `/spawn`: teleport to the spawn point after a countdown | `/sp` | `setspawn.spawn` | everyone |

New players are sent to the spawn point on their first join.

## Config

`config/setspawn.json`, same keys as the original `config.yml`:

| Key | Default | Meaning |
|---|---|---|
| `cooldown-time` | 10 | Seconds between `/spawn` uses |
| `countdown-time` | 3 | Seconds before the teleport happens |
| `spawn-arrival`, `no-spawnpoint`, `spawn-set`, `no-permission`, `no-player`, `countdown-message`, `cooldown-message` | | Messages. Use [QuickText tags](https://placeholders.pb4.eu/user/quicktext/) like `<red>`, `<bold>`, `<gray>`, the same style as MiniMessage. `%Time%` is replaced in the countdown and cooldown messages |
| `spawn` | | Written by `/setspawn` |

## Differences from the Paper plugin

- `/spawn` is open to everyone by default. On Paper it needed a permissions plugin, because undeclared permissions default to op.
- New `/setspawn reload` command, since Fabric has no `/reload`.
- Running `/spawn` again during the countdown no longer cancels your own teleport. The original cancelled the countdown first and then refused the new one because of the cooldown.
- A player who disconnects during the countdown is not teleported.

## Building

```bash
JAVA_HOME=/path/to/jdk-25 ./gradlew build            # jars in versions/<mc>/build/libs
```

## Branches

- `fabric` (default): the Fabric port.
- `master`: mirrors upstream. Upstream changes are merged into `fabric` and ported there.

## License

MIT, same as upstream. Original work © 2022 PandaUprising.
