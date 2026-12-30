package gtnhqol.mobsinfo.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.MobsInfoConfig;
import gtnhqol.mobsinfo.data.Stacks;
import gtnhqol.mobsinfo.data.SyncData;
import java.io.Reader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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
     * The whole scan, cut into short runs so that a server can spread it over its ticks. First every mob's page is built
     * from its loot table, which is quick. Then the drops that exist only in code are counted mob by mob, which in a large
     * pack takes seconds for each; a mob whose page somebody is looking at goes first.
     */
    public static final class Scan {

        /** A mob whose code drops are not counted yet. */
        private static final class Job {
            SyncData.Mob page;
            /** The mob the page was read from. A new one could be another variant, with another loot table. */
            Mob mob;
            /** The page's drops from the loot table. */
            List<SyncData.Drop> table;
            CodeDrops code;
            MobEquipment equipment;
            /** The page is counted, and only its Looting check is left. */
            boolean lootingOnly;
        }

        private static final long SAVE_EVERY = 30_000_000_000L;

        private final MinecraftServer server;
        private final boolean recount;
        private final SyncData data = new SyncData();
        private final LootAnalyzer analyzer;
        private final Registry<Biome> biomes;
        private final Registry<net.minecraft.world.level.levelgen.structure.Structure> structures;
        private final Iterator<EntityType<?>> types;
        /** The mobs still to be counted, and the Looting checks of pages somebody opened; what was asked for last first. */
        private final Deque<Job> jobs = new ArrayDeque<>();
        /** Mobs somebody asked for that are not counted yet, and those counted since the last {@link #answered()}. */
        private final Set<String> wanted = new HashSet<>();
        private final List<SyncData.Mob> answered = new ArrayList<>();
        /** The mobs counted by this scan, for a page that was built before the count was in. */
        private final Map<String, SyncData.Mob> finished = new HashMap<>();
        /** The Looting checks left until somebody looks at the page. */
        private final Map<String, Job> unchecked = new HashMap<>();
        private boolean changed;
        private DropCache cache;
        private long work, savedAt;
        private int steps, counting, counted;
        private boolean ready, done;

        /** @param recount count every mob again instead of using what was saved */
        public Scan(MinecraftServer server, boolean recount) {
            this.server = server;
            this.recount = recount;
            data.mobEnabled = MobsInfoConfig.MOB_HANDLER_ENABLED;
            data.villagerEnabled = MobsInfoConfig.VILLAGER_ENABLED;
            data.fishingEnabled = MobsInfoConfig.FISHING_ENABLED;
            data.hidden = MobsInfoConfig.HIDDEN_MODE;
            Overrides.load(MobsInfo.configDir);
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

        /** Works for about {@code budget} nanoseconds (at least one step); true once every mob is counted. */
        public boolean run(long budget) {
            long start = System.nanoTime();
            WorldSearch.set(true);
            try {
                if (!ready) {
                    tables(start + budget);
                } else {
                    count(start + budget);
                }
            } finally {
                WorldSearch.set(false);
            }
            if (!done) {
                steps++;
                work += System.nanoTime() - start;
                if (ready && counted >= counting) finish();
            }
            return done;
        }

        /** Whether every mob is counted. */
        public boolean done() {
            return done;
        }

        /** Whether there is nothing to do until somebody opens a page again. */
        public boolean idle() {
            return done && jobs.isEmpty() && answered.isEmpty();
        }

        /** Builds every page from the loot tables now, for the commands that need the whole mob list. */
        public void finishTables() {
            if (ready) return;
            WorldSearch.set(true);
            try {
                tables(Long.MAX_VALUE);
            } finally {
                WorldSearch.set(false);
            }
        }

        /** Whether the pages are there, with or without their code drops. */
        public boolean ready() {
            return ready;
        }

        /** The pages; pages still to be counted are marked {@link SyncData.Mob#pending}. */
        public SyncData data() {
            return data;
        }

        /** Sends a counted mob again, and counts or checks next what its page still lacks. */
        public void want(String id) {
            SyncData.Mob already = finished.get(id);
            if (already != null) answered.add(already);
            Job next = unchecked.get(id);
            for (Job job : jobs) {
                if (next == null && job.page.id.equals(id)) next = job;
            }
            if (next == null) return;
            jobs.remove(next);
            jobs.addFirst(next);
            wanted.add(id);
        }

        private Job addCheck(SyncData.Mob page, CodeDrops code) {
            Job job = new Job();
            job.page = page;
            job.code = code;
            job.lootingOnly = true;
            page.lootingUnchecked = true;
            unchecked.put(page.id, job);
            return job;
        }

        /** Whether somebody is waiting for the mob being counted. */
        public boolean waitedFor() {
            return !jobs.isEmpty() && wanted.contains(jobs.peekFirst().page.id);
        }

        /** Whether any page changed since the last call. */
        public boolean changed() {
            boolean was = changed;
            changed = false;
            return was;
        }

        /** The asked-for mobs counted since the last call. */
        public List<SyncData.Mob> answered() {
            List<SyncData.Mob> out = new ArrayList<>(answered);
            answered.clear();
            return out;
        }

        /** Keeps what has been counted so far. */
        public void save() {
            if (cache != null) cache.save();
        }

        private void tables(long deadline) {
            if (cache == null && data.mobEnabled) cache = new DropCache(server, recount);
            if (cache != null && !cache.load(deadline)) return;
            while (types.hasNext()) {
                EntityType<?> type = types.next();
                try {
                    scanMob(type);
                } catch (RuntimeException | LinkageError e) {
                    // one mod's mob that cannot be read must not leave every page out
                    MobsInfo.LOGGER.warn("Mobs Info could not read {}", BuiltInRegistries.ENTITY_TYPE.getKey(type), e);
                }
                if (System.nanoTime() >= deadline) return;
            }
            data.mobs.sort(Comparator.comparing((SyncData.Mob x) -> x.id));
            if (data.fishingEnabled) scanFishing(data, analyzer, server);
            if (data.villagerEnabled) VillagerScanner.scan(server, data);
            ready = true;
            savedAt = System.nanoTime();
            if (counting > 0) {
                MobsInfo.LOGGER.info("Mobs Info: pages ready for {} mobs; counting the code drops of {}", data.mobs.size(),
                        counting);
            }
        }

        private void scanMob(EntityType<?> type) {
            String id = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(type));
            if (MobsInfoConfig.MOB_BLACKLIST.contains(id) || !type.canSummon()) return;
            Mob mob = create(server, type);
            if (mob == null) return;
            SyncData.Mob m = new SyncData.Mob();
            m.id = id;
            m.maxHealth = mob.getMaxHealth();
            m.peaceful = !(mob instanceof Enemy);
            m.boss = mob instanceof WitherBoss || mob instanceof EnderDragon || isBossTagged(type);
            JsonObject table = lootTableOf(server, type, mob);
            if (table != null) addDrops(m, analyzer.analyze(table));
            addSpawns(m, type, biomes, structures);
            DropCache.Entry saved = cache.get(id);
            if (saved != null) {
                complete(m, new ArrayList<>(m.drops), saved.code, saved.equipment);
                if (m.drops.isEmpty() && !MobsInfoConfig.INCLUDE_EMPTY_MOBS) return;
                if (saved.lootingItems != null) {
                    addCheck(m, new CodeDrops(id, saved.code, saved.lootingItems, mob, server.overworld()));
                }
            } else {
                Job job = new Job();
                job.page = m;
                job.mob = mob;
                job.table = new ArrayList<>(m.drops);
                jobs.add(job);
                counting++;
                addSizeRule(m);
                Overrides.apply(m);
                m.pending = true;
            }
            data.mobs.add(m);
            if (MobsInfoConfig.LOGGING_LEVEL > 0) MobsInfo.LOGGER.info("Mapped {}", id);
        }

        private void count(long deadline) {
            while (!jobs.isEmpty()) {
                Job job = jobs.peekFirst();
                try {
                    if (job.lootingOnly) {
                        if (!job.code.checkLooting(deadline)) break;
                        checked(job, !job.code.failed());
                    } else {
                        if (job.code == null) {
                            job.code = new CodeDrops(job.page.id, job.table, job.mob, server.overworld());
                            job.equipment = new MobEquipment(job.page.id, job.mob);
                        }
                        if (!job.code.run(deadline) || !job.equipment.run(deadline)) break;
                        finish(job, job.code.result(), job.equipment.result(),
                                !job.code.failed() && !job.equipment.failed());
                    }
                } catch (RuntimeException | LinkageError e) {
                    MobsInfo.LOGGER.warn("Mobs Info could not count the drops of {}", job.page.id, e);
                    if (job.lootingOnly) {
                        checked(job, false);
                    } else {
                        finish(job, List.of(), List.of(), false);
                    }
                }
                if (System.nanoTime() >= deadline) break;
            }
            // what is left unsaved goes out when the server stops
            if (System.nanoTime() - savedAt >= SAVE_EVERY) {
                save();
                savedAt = System.nanoTime();
                if (!done) MobsInfo.LOGGER.info("Mobs Info: counted the code drops of {} of {} mobs", counted, counting);
            }
        }

        private void checked(Job job, boolean keep) {
            jobs.remove(job);
            SyncData.Mob m = job.page;
            unchecked.remove(m.id);
            m.lootingUnchecked = false;
            if (keep && cache != null) cache.checked(m.id);
            finished.put(m.id, m);
            changed = true;
            if (wanted.remove(m.id)) answered.add(m);
        }

        private void finish(Job job, List<SyncData.Drop> code, List<SyncData.Drop> equipment, boolean keep) {
            jobs.remove(job);
            counted++;
            SyncData.Mob m = job.page;
            Set<String> lootingItems = job.code == null ? null : job.code.lootingItems();
            if (keep) cache.put(m.id, code, equipment, lootingItems);
            complete(m, job.table, code, equipment);
            // the Looting check triples the kills, so it waits until somebody looks at the page
            Job check = lootingItems != null && !code.isEmpty() ? addCheck(m, job.code) : null;
            finished.put(m.id, m);
            changed = true;
            if (wanted.remove(m.id)) {
                // the drops go to whoever is looking now, and the Looting line follows
                answered.add(m);
                if (check != null) {
                    jobs.addFirst(check);
                    wanted.add(m.id);
                }
            }
            if (m.drops.isEmpty() && !MobsInfoConfig.INCLUDE_EMPTY_MOBS) data.mobs.remove(m);
            if (MobsInfoConfig.LOGGING_LEVEL > 0 && job.equipment != null) {
                MobsInfo.LOGGER.info("Mobs Info: counted {}: {} ms of kills, {} ms of Looting III kills, {} ms of equipment",
                        m.id, job.code.deathNanos / 1000000, job.code.lootingNanos / 1000000,
                        job.equipment.nanos / 1000000);
            }
        }

        private void finish() {
            done = true;
            save();
            MobsInfo.LOGGER.info("Mobs Info: mapped {} mobs, {} fishing items, {} professions in {} ms over {} ticks",
                    data.mobs.size(), data.fishing.size(), data.villagers.size(), work / 1000000, steps);
        }
    }

    /** The finished page: the loot table's drops, then what the code adds, then what the mob may carry. */
    private static void complete(SyncData.Mob m, List<SyncData.Drop> table, List<SyncData.Drop> code,
            List<SyncData.Drop> equipment) {
        m.drops.clear();
        m.drops.addAll(table);
        if (!code.isEmpty()) {
            m.drops.addAll(code);
            m.drops.sort(Comparator.comparingInt((SyncData.Drop d) -> d.type));
        }
        addSizeRule(m);
        m.drops.addAll(equipment);
        Overrides.apply(m);
        m.pending = false;
    }

    /** A mob of this type that is in no world's entity list, or null when the type is no mob or cannot be made. */
    private static Mob create(MinecraftServer server, EntityType<?> type) {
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
            return null;
        }
        if (!(entity instanceof Mob mob)) return null;
        Stacks.size(mob);
        return mob;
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
            d.notes.remove(key);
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
        var table = mob.getLootTable();
        return table == null ? null : readTable(server, table.location().toString()); // some mods' mobs have none
        //#else
        var table = mob.getLootTable();
        return table == null ? null : readTable(server, table.toString()); // some mods' mobs have none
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
