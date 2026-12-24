# Mobs Info

Mobs Info adds Mob Info, Villager Trades and Fishing pages to JEI (or NEI Rewrite) for Minecraft 1.20.1 (Forge, Fabric) and 1.21.1, 26.1.2, 26.2,
26.3 and 26.4 (NeoForge, Fabric). It is a port of GTNewHorizons/Mobs-Info at tag 0.6.0-GTNH. Not affiliated with the
GTNH team.

## Guide
Open the recipe viewer and look for the Mob Info, Villager Trades and Fishing categories, or bind "Open Mobs Info GUI" in the controls (it has no
default key). Each page shows the mob, its max health, where it spawns and what it drops, with the chance of each drop
in the item tooltip. The mouse wheel over a mob or villager preview zooms it. With plain JEI, a villager with more trades than fit the screen scrolls them with the wheel.

The server works the drops out from the loot tables and the mobs' drop code, so the mod has to be on the server too. A client without the
server side shows no pages. Single player needs no extra setup.

The pages appear soon after the world starts, with the drops from the loot tables. Drops that only exist in code take
longer to count, which can take several hours of play in a very large pack and carries on the next time you play. A page that is still waiting says so, and opening it moves
that mob to the front. Whether Looting adds to one of those drops is only worked out once you open the page, so the
Looting line can appear a few seconds later. The results are saved in `config/mobsinfo-drops.json` and counted again when your mods, data
packs, difficulty, the world's serverconfig folder or CraftTweaker and KubeJS scripts change. If you change a setting in another mod that alters drops, run
`/mobsinfo config reload`.

Hidden mode (`HiddenMode=true` in `config/mobsinfo.properties`) locks a mob's page until you have killed one.
`/mobsinfo` (or `/mi`) has `help` and, for operators, `config reload` and `hidden <player> unlock|lock|reset|unlockall [mob]`.

## What is not the same as GTNH
- Drops come from the loot tables, split into Normal and Rare at 5 %. Drops that another mod adds in code are found
  by running the mob's drop code 10,000 times, as GTNH's custom drops command does. A Fabric mod that adds its drop
  somewhere outside the drop code, for example after the death, is not picked up.
- Equipment drops come from rolling each mob's equipment code 100,000 times.
- Plain JEI, and NEI Rewrite up to 1.4.2, give all pages of a category one height, so every page is as tall as the
  tallest one in its category. A newer NEI Rewrite gives each page its own height, as GTNH does.
- With NEI Rewrite 1.4.2 the Mobs Info tabs can stay empty after you join a world. `/reload` brings them up, with the drops
  counted up to that moment.
- The config is a properties file, and MobOverrides.json, custom drops and the Java API are not ported.

## Building
The build compiles against NEI Rewrite's API. Point `NEI_DEV_DIR` at a folder with its
`notenoughitems-DEV-<mc>-<loader>.jar` files, from a NEI Rewrite newer than 1.4.2.

`tools/build.sh all` builds every version. The jars to test land in `dist/dev/`. `tools/build.sh 26.2` builds one.

License: LGPL-3.0-or-later.
