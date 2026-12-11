# FireGuard 1.2.0 (Fabric, Minecraft 26.4)

Stops chosen players from **picking up, crafting, using or carrying** TNT, flint and steel
and other fire/explosive items. **Server-side only**: install it on the server (or in
single-player). Players do not need it on their client.

Requires: Fabric Loader 0.20.1+, Fabric API, Java 25.

## Install
Put `build/libs/fireguard-1.0.0.jar` and Fabric API in the server's `mods/` folder.

## Commands (op level 2)
| Command | Effect |
|---|---|
| `/fireguard restrict <players>` | Always restrict these players (works for offline players by name too) |
| `/fireguard unrestrict <players>` | Never restrict these players (overrides the default) |
| `/fireguard reset <players>` | Remove them from both lists, so they follow the default again |
| `/fireguard check <players>` | Show whether each player is restricted |
| `/fireguard default <true\|false>` | `true` = everyone is restricted unless unrestricted |
| `/fireguard item add <id or #tag>` | Add an item (`minecraft:lava_bucket`) or tag (`#minecraft:logs`) |
| `/fireguard item remove <entry>` | Remove an entry |
| `/fireguard set <option> <true\|false>` | Turn any setting below on or off without editing the file |
| `/fireguard list` | Show settings, player lists and items |
| `/fireguard reload` | Re-read `config/fireguard.json` after editing it by hand |

## Config: `config/fireguard.json`
```json
{
  "restrictByDefault": false,
  "blockPickup": true,          // can't pick restricted items up off the ground
  "blockCrafting": true,        // can't take them out of the crafting result slot (ingredients are kept)
  "blockUse": true,             // can't right-click/place them (light fires, place TNT, ...)
  "dropFromInventory": true,    // if they get one anyway (/give, creative, ...) it's dropped on the ground
  "blockContainerHandling": true, // can't move restricted items in ANY slot (chest -> dispenser on the cursor, etc)
  "blockBedExplosions": true,   // can't use beds where they explode (Nether, End)
  "blockAnchorExplosions": true,// can't use charged respawn anchors where they explode (outside the Nether)
  "blockFireEnchantments": true,// can't attack/shoot with items that have a restrictedEnchantments enchantment
  "blockCrafterRecipes": true,  // Crafter blocks refuse to craft restricted items (applies to everyone)
  "showMessage": true,          // red action-bar message when something is blocked
  "restrictedEnchantments": ["minecraft:fire_aspect", "minecraft:flame", "minecraft:channeling"],
  "restrictedItems": ["minecraft:tnt", "minecraft:tnt_minecart", "minecraft:flint_and_steel",
                      "minecraft:fire_charge", "minecraft:lava_bucket", "minecraft:end_crystal"],
  "restrictedPlayers": { "<uuid>": "<name>" },
  "exemptPlayers":     { "<uuid>": "<name>" }
}
```
(The real file has no comments.)

## Known gaps (not blocked)
- Hoppers can still move TNT into dispensers (restricted players can still open and use dispensers/hoppers,
  they just can't move restricted items by hand).
- Luring creepers/ghasts, or setting off TNT someone else placed with redstone.
- Useful vanilla gamerules to pair with this: `doFireTick false` (fire doesn't spread),
  `mobGriefing false` (creepers/ghasts don't break blocks; also affects endermen, villagers, ...).

## Releasing a new version
GitHub Actions builds the mod on every push. To publish a release with the jar attached, either:
- on GitHub, go to Releases -> "Draft a new release", create a new tag (any name, e.g. `26.4` or `v1.2.0`),
  and click Publish (the jar is attached automatically a couple of minutes later), or
- push a tag from your computer:
  ```bash
  git tag v1.2.0
  git push origin v1.2.0
  ```

A tag like `v1.2.0` sets the version (the jar becomes `fireguard-1.2.0.jar`); any other tag name
uses the `version=` in `gradle.properties`. Builds from normal pushes appear under the Actions tab as downloadable artifacts.

## Building / updating to a new Minecraft version
1. Get the new versions from https://fabricmc.net/develop and update `gradle.properties`
   (`minecraft_version`, `loader_version`, `loom_version`, `fabric_api_version`), and the
   `"minecraft"` range in `src/main/resources/fabric.mod.json`.
2. `./gradlew build` (needs JDK 25). The jar is written to `build/libs/`.

The mod hooks only a few vanilla methods (`ItemEntity.playerTouch`, `Slot.mayPickup`) plus
Fabric API events, so it usually only needs those version numbers bumped.
