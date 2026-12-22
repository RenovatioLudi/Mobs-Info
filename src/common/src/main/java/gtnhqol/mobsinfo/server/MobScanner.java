package gtnhqol.mobsinfo.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.MobsInfoConfig;
import gtnhqol.mobsinfo.data.Stacks;
import gtnhqol.mobsinfo.data.SyncData;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
//#if >=26.1.2
import net.minecraft.world.entity.EntitySpawnReason;
//#endif
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Builds the mob pages' data on the server: every mob, its loot table analysed into average
 * drops, its health, whether it is a boss and where it spawns.
 */
public final class MobScanner {

    private MobScanner() {}

    /**
     * The whole scan, cut into steps of one mob each so that a server can spread it over its ticks instead of holding
     * up the world's start. The steps run in the same order either way, so the result is the same.
     */
    public static final class Scan {

        private final MinecraftServer server;
        private final SyncData data = new SyncData();
        private final LootAnalyzer analyzer;
        private final Registry<Biome> biomes;
        private final Registry<net.minecraft.world.level.levelgen.structure.Structure> structures;
        private final Iterator<EntityType<?>> types;
        private long work;
        private int steps;
        private boolean done;

        public Scan(MinecraftServer server) {
            this.server = server;
            data.mobEnabled = MobsInfoConfig.MOB_HANDLER_ENABLED;
            data.villagerEnabled = MobsInfoConfig.VILLAGER_ENABLED;
            data.fishingEnabled = MobsInfoConfig.FISHING_ENABLED;
            data.hidden = MobsInfoConfig.HIDDEN_MODE;
            analyzer = new LootAnalyzer(new LootAnalyzer.Resolver() {
                @Override
                public JsonObject table(String id) {
                    return readTable(server, id);
                }

                @Override
                public List<String> tag(String id) {
                    return itemTag(id);
                }
            });
            biomes = biomes(server);
            structures = structures(server);
            types = data.mobEnabled ? BuiltInRegistries.ENTITY_TYPE.iterator() : Collections.emptyIterator();
        }

        /** Works for about {@code budget} nanoseconds (at least one step) and returns the data once it is complete. */
        public SyncData run(long budget) {
            long start = System.nanoTime();
            steps++;
            while (!done) {
                if (types.hasNext()) {
                    scanMob(server, data, analyzer, types.next(), biomes, structures);
                } else {
                    data.mobs.sort(Comparator.comparing((SyncData.Mob x) -> x.id));
                    if (data.fishingEnabled) scanFishing(data, analyzer, server);
                    if (data.villagerEnabled) VillagerScanner.scan(server, data);
                    done = true;
                }
                if (System.nanoTime() - start >= budget) break;
            }
            work += System.nanoTime() - start;
            if (!done) return null;
            MobsInfo.LOGGER.info("Mobs Info: mapped {} mobs, {} fishing items, {} professions in {} ms over {} ticks",
                    data.mobs.size(), data.fishing.size(), data.villagers.size(), work / 1000000, steps);
            return data;
        }
    }

    private static void scanMob(MinecraftServer server, SyncData data, LootAnalyzer analyzer, EntityType<?> type,
            Registry<Biome> biomes, Registry<net.minecraft.world.level.levelgen.structure.Structure> structures) {
        String id = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(type));
        if (MobsInfoConfig.MOB_BLACKLIST.contains(id) || !type.canSummon()) return;
        Entity entity;
        try {
            //#if >=26.2
            // ignoring the spawn checks: on Peaceful they refuse every hostile mob
            entity = type.create(server.overworld(),
                    new net.minecraft.world.entity.EntitySpawnRequest(EntitySpawnReason.LOAD, true));
            //#elif >=26.1.2
            entity = type.create(server.overworld(), EntitySpawnReason.LOAD);
            //#else
            entity = type.create(server.overworld());
            //#endif
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        if (!(entity instanceof Mob mob)) return;
        Stacks.size(mob);
        SyncData.Mob m = new SyncData.Mob();
        m.id = id;
        m.maxHealth = mob.getMaxHealth();
        m.peaceful = !(mob instanceof Enemy);
        m.boss = mob instanceof WitherBoss || mob instanceof EnderDragon || isBossTagged(type);
        JsonObject table = lootTableOf(server, type, mob);
        if (table != null) addDrops(m, analyzer.analyze(table));
        CodeDrops.add(m, mob, server.overworld());
        addSizeRule(m);
        MobEquipment.add(m, mob);
        if (m.drops.isEmpty() && !MobsInfoConfig.INCLUDE_EMPTY_MOBS) return;
        addSpawns(m, type, biomes, structures);
        data.mobs.add(m);
        if (MobsInfoConfig.LOGGING_LEVEL > 0) MobsInfo.LOGGER.info("Mapped {}", id);
    }

    /** The three fishing categories, each a table of its own (GTNH: FishingHooks.fish, junk, treasure; 85, 10 and 5 %). */
    private static void scanFishing(SyncData data, LootAnalyzer analyzer, MinecraftServer server) {
        String[] names = {"fish", "junk", "treasure"};
        double[] share = {0.85, 0.10, 0.05};
        for (int c = 0; c < 3; c++) {
            JsonObject table = readTable(server, "minecraft:gameplay/fishing/" + names[c]);
            if (table == null) continue;
            for (LootAnalyzer.Item it : analyzer.analyze(table)) {
                if (!BuiltInRegistries.ITEM.containsKey(MobsInfo.parse(it.id)) || it.base <= 1e-9) continue;
                SyncData.Fish f = new SyncData.Fish();
                f.item = it.id;
                f.potion = it.potion;
                // the stack size the table gives (GTNH shows the fished stack itself: 10 ink sacs)
                f.count = (int) Math.max(1, Math.round(it.base / Math.max(1e-9, it.baseProbability)));
                f.type = c;
                f.chance = share[c] * it.baseProbability;
                f.enchant = it.enchant;
                f.damage = it.damage;
                f.damageMin = it.damageMin;
                f.damageMax = it.damageMax;
                f.notes.addAll(it.notes);
                data.fishing.add(f);
            }
        }
    }

    private static void addDrops(SyncData.Mob m, List<LootAnalyzer.Item> items) {
        List<SyncData.Drop> drops = new ArrayList<>();
        for (LootAnalyzer.Item it : items) {
            double e = Math.max(it.base, it.noPlayer);
            if (e <= 1e-6 && it.looting3 <= 1e-6) continue;
            if (e <= 1e-6) e = it.looting3;
            if (!BuiltInRegistries.ITEM.containsKey(MobsInfo.parse(it.id))) continue;
            SyncData.Drop d = new SyncData.Drop();
            d.item = it.id;
            d.potion = it.potion;
            int chance = (int) Math.round(e * 10000d);
            int count = 1;
            if (chance > 10000) {
                int div = (int) Math.ceil(chance / 10000d);
                count *= div;
                chance /= div;
            }
            d.count = count;
            d.chance = chance;
            d.type = e >= 0.05 ? SyncData.Drop.NORMAL : SyncData.Drop.RARE;
            d.playerOnly = it.noPlayer <= 1e-9 && it.base > 0;
            d.lootable = it.looting3 > Math.max(it.base, it.noPlayer) * 1.0001 + 1e-9;
            d.enchant = it.enchant;
            d.randomDamage = it.damage;
            d.damageMin = it.damageMin;
            d.damageMax = it.damageMax;
            d.notes.addAll(it.notes);
            drops.add(d);
        }
        drops.sort(Comparator.comparingInt((SyncData.Drop d) -> d.type));
        m.drops.addAll(drops);
    }

    /** GTNH's extras/Minecraft: the slime ball and magma cream say which size drops them. */
    private static void addSizeRule(SyncData.Mob m) {
        String key, item;
        if (m.id.equals("minecraft:slime")) {
            key = "mobsinfo.extras.minecraft_slime";
            item = "minecraft:slime_ball";
        } else if (m.id.equals("minecraft:magma_cube")) {
            key = "mobsinfo.extras.minecraft_magma_cube";
            item = "minecraft:magma_cream";
        } else {
            return;
        }
        for (SyncData.Drop d : m.drops) {
            if (!d.item.equals(item)) continue;
            // the table states the size as an entity condition, which this line replaces
            d.notes.removeIf(n -> n.startsWith("mobsinfo.note.entity"));
            d.notes.add(0, key);
            // GTNH lists it first
            m.drops.remove(d);
            m.drops.add(0, d);
            return;
        }
    }

    private static void addSpawns(SyncData.Mob m, EntityType<?> type, Registry<Biome> biomes,
            Registry<net.minecraft.world.level.levelgen.structure.Structure> structures) {
        Set<String> places = new LinkedHashSet<>();
        for (Biome biome : biomes) {
            //#if >=26.3
            MobSpawnSettings settings = biome.getAttributes().applyModifier(
                    net.minecraft.world.attribute.EnvironmentAttributes.NATURAL_MOB_SPAWNS, MobSpawnSettings.EMPTY);
            //#else
            MobSpawnSettings settings = biome.getMobSettings();
            //#endif
            for (MobCategory category : MobCategory.values()) {
                //#if >=26.3
                var list = settings.getMobsInCategory(category); // null when the biome has none of the category
                if (list == null) continue;
                //#else
                var list = settings.getMobs(category);
                //#endif
                for (var entry : list.unwrap()) {
                    //#if >=26.1.2
                    EntityType<?> t = entry.value().type();
                    //#else
                    EntityType<?> t = entry.type;
                    //#endif
                    if (t == type) places.add("b:" + biomes.getKey(biome));
                }
            }
        }
        for (var structure : structures) {
            for (var override : structure.spawnOverrides().values()) {
                for (var entry : override.spawns().unwrap()) {
                    //#if >=26.1.2
                    EntityType<?> t = entry.value().type();
                    //#else
                    EntityType<?> t = entry.type;
                    //#endif
                    String path = structures.getKey(structure).getPath();
                    // GTNH calls the one vanilla fortress by its full name
                    if (t == type) places.add("s:" + (path.equals("fortress") ? "Nether Fortress" : title(path)));
                }
            }
        }
        m.spawns.addAll(places);
        String id = m.id;
        if (id.equals("minecraft:villager") || id.equals("minecraft:iron_golem")) m.spawns.add("s:Village");
        if (id.equals("minecraft:ender_dragon")) m.spawns.add("e:Enter END");
    }

    /** "ocean_monument" as "Ocean Monument", the way GTNH names its structures. */
    private static String title(String path) {
        StringBuilder out = new StringBuilder();
        for (String word : path.split("_")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word, 1, word.length());
        }
        return out.toString();
    }

    private static Registry<net.minecraft.world.level.levelgen.structure.Structure> structures(MinecraftServer server) {
        //#if >=26.1.2
        return server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        //#else
        return server.registryAccess().registryOrThrow(Registries.STRUCTURE);
        //#endif
    }

    private static Registry<Biome> biomes(MinecraftServer server) {
        //#if >=26.1.2
        return server.registryAccess().lookupOrThrow(Registries.BIOME);
        //#else
        return server.registryAccess().registryOrThrow(Registries.BIOME);
        //#endif
    }

    private static boolean isBossTagged(EntityType<?> type) {
        TagKey<EntityType<?>> tag = TagKey.create(Registries.ENTITY_TYPE, MobsInfo.id("c", "bosses"));
        return BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(type).is(tag);
    }

    @SuppressWarnings("unchecked")
    private static JsonObject lootTableOf(MinecraftServer server, EntityType<?> type, Mob mob) {
        //#if >=26.1.2
        Optional<ResourceKey<LootTable>> key = type.getDefaultLootTable();
        if (key.isEmpty()) return null;
        return readTable(server, key.get().identifier().toString());
        //#elif >=1.21.1
        // asked of the mob itself: before 26 a sheep's table goes by its colour
        return readTable(server, mob.getLootTable().location().toString());
        //#else
        return readTable(server, mob.getLootTable().toString());
        //#endif
    }

    /** The raw table JSON from the data packs, or null. */
    static JsonObject readTable(MinecraftServer server, String id) {
        int colon = id.indexOf(':');
        String ns = colon < 0 ? "minecraft" : id.substring(0, colon);
        String path = colon < 0 ? id : id.substring(colon + 1);
        //#if >=1.21.1
        String folder = "loot_table";
        //#else
        String folder = "loot_tables";
        //#endif
        try {
            Optional<Resource> res = server.getResourceManager().getResource(MobsInfo.id(ns, folder + "/" + path + ".json"));
            if (res.isEmpty()) return null;
            try (Reader r = res.get().openAsReader()) {
                return JsonParser.parseReader(r).getAsJsonObject();
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static List<String> itemTag(String id) {
        List<String> out = new ArrayList<>();
        TagKey<net.minecraft.world.item.Item> tag = TagKey.create(Registries.ITEM, MobsInfo.parse(id));
        //#if >=26.1.2
        BuiltInRegistries.ITEM.get(tag).ifPresent(set -> set.forEach(h -> out.add(String.valueOf(BuiltInRegistries.ITEM.getKey(h.value())))));
        //#else
        BuiltInRegistries.ITEM.getTag(tag).ifPresent(set -> set.forEach(h -> out.add(String.valueOf(BuiltInRegistries.ITEM.getKey(h.value())))));
        //#endif
        return out;
    }
}
