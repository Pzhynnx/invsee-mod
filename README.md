# InvSee — Fabric 26.4

Server-side Fabric mod providing OP-only editable inventory and Ender Chest inspection.

## Commands

- `/invsee <player>` — open a player's inventory.
- `/ecsee <player>` — open a player's Ender Chest.

Both commands require permission level 2 (operator). Players do not need the mod installed on their clients; install it on the server.

## Offline-player behavior

For an offline player, the mod loads the saved player data, displays the stored inventory in a vanilla chest screen, and writes the edited item list back when the screen closes. The inventory screen shows the 36 main slots followed by armor and offhand in the remaining visible slots. Empty slots are preserved as empty.

**Important:** Stop the server and make a world backup before installing or testing. Do not open an offline player's data with external NBT editors while this menu is open. Only one admin should edit a given offline player's data at a time.

## Build

Minecraft 26.4 requires Java 25. The CI workflow uses Gradle 9.9.4. From this folder run:

```bash
gradle build
```

The output JAR will be in `build/libs/`.

## Compatibility

- Minecraft Java 26.4
- Fabric Loader 0.20.1+
- Fabric API 0.169.4+26.4
- Java 25+