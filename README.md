# Mobs Info

Mobs Info adds Mob Info, Villager Trades and Fishing pages to JEI (or NEI Rewrite) for Minecraft 1.20.1 (Forge, Fabric) and 1.21.1, 26.1.2, 26.2,
26.3 and 26.4 (NeoForge, Fabric). It is a port of GTNewHorizons/Mobs-Info at tag 0.6.0-GTNH. Not affiliated with the
GTNH team.

## Guide
Open the recipe viewer and look for the Mob Info, Villager Trades and Fishing categories, or bind "Open Mobs Info GUI" in the controls (it has no
default key). Each page shows the mob, its max health, where it spawns and what it drops, with the chance of each drop
in the item tooltip. The mouse wheel over a mob or villager preview zooms it.

The server works the drops out from the loot tables and the mobs' drop code, so the mod has to be on the server too. A client without the
server side shows no pages. Single player needs no extra setup.

Hidden mode (`HiddenMode=true` in `config/mobsinfo.properties`) locks a mob's page until you have killed one.
`/mobsinfo` (or `/mi`) has `help`, `config reload` and, for operators, `hidden <player> unlock|lock|reset|unlockall [mob]`.

## What is not the same as GTNH
- Drops come from the loot tables, split into Normal and Rare at 5 %. Drops that another mod adds in code are found
  by running the mob's drop code 10,000 times when the server starts, as GTNH does. A Fabric mod that adds its drop
  somewhere outside the drop code, for example after the death, is not picked up.
- Equipment drops come from rolling each mob's equipment code 100,000 times. Random enchants, damage and stack sizes
  change every half second, as in GTNH; hold Shift to stop them.
- JEI gives all pages of a category one height, so every page is as tall as the tallest one in its category.
- The config is a properties file, and MobOverrides.json, custom drops and the Java API are not ported.

## Building
`tools/build.sh all` builds every version. The jars to test land in `dist/dev/`. `tools/build.sh 26.2` builds one.

License: LGPL-3.0-or-later.
