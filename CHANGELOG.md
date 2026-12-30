# Changelog

## 0.1.3
- Joining a world no longer freezes it. Reading the cartographer's trades searched the world for structures, which
  could generate chunks and, in some packs, never came back. It also saved a new map for every look and marked those
  structures as already found. Mobs Info now lists the map trades without searching or saving anything.

## 0.1.2
- "Open Mobs Info GUI" now opens the Fishing tab too.
- Chances are written with GTNH's precision: two decimals as a rule, more for very rare drops.
- In hidden mode, a locked page no longer cuts off its "you have to kill the mob" line.
- In hidden mode, looking up a locked mob's spawn egg or spawner now finds its page.
- New `config/mobsinfo-overrides.json`, GTNH's MobOverrides.json: take drops off a mob's page or add your own.
- Resource packs can change the text colours of the pages with GTNH's lang entries.
- A client's own mob blacklist now hides those pages on a server too.
- The zoom of a mob or villager preview is remembered until you close the game.

## 0.1.1
- With NEI Rewrite, each Mob Info and Villager Trades page is only as tall as its own contents, as in GTNH.
- NEI Rewrite gets the drop and catch chances as numbers, so its recipe chains can count them.
- If you use NEI Rewrite, it now has to be 1.5.0 or newer. Plain JEI works as before.
- Each jar now loads only on the Minecraft version in its file name.
- Large packs no longer freeze while the drops are counted. The pages show up first with the loot table drops, the
  server then counts the drops that mods add in code a little each tick, and the mob you are looking at goes first.
  Whether Looting adds to one of those drops is worked out when you open its page.
- The counted drops are saved, so they are counted again only when your mods, data packs or pack scripts change.
- A mod's mob with no loot table no longer leaves every page empty.
- Counting drops no longer lets other mods announce them in chat.
- On Forge, using a mod's spawn egg now opens that mob's page, as vanilla eggs already did.

## 0.1.0
- The Mob Info page: mob preview, max health, boss and peaceful lines, spawn places, and the drops with their chances,
  including drops that other mods add in code.
- The Villager Trades and Fishing pages, and mouse wheel zoom on the previews. With plain JEI, the wheel scrolls
  villager pages that are taller than the screen.
- Hidden mode, `/mobsinfo` and `/mi`.
