package gtnhqol.mobsinfo.server;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.data.SyncData;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.world.level.storage.LevelResource;

/**
 * The counted code drops and equipment of each mob, saved in the config folder, so that they are counted once and not on
 * every start (GTNH keeps its whole result in config/MobRecipeLoader.cache). They are counted again when the mods, the
 * data packs, the difficulty, the pack's scripts or the world's server configs change, and by /mobsinfo config reload.
 * The data inside the mods is not read, since their versions already say what it is: some mods write it anew at every
 * start in another order, and others patch the calls that read it.
 */
final class DropCache {

    private static final Gson GSON = new Gson();

    /** What counting one mob gave. */
    static final class Entry {
        List<SyncData.Drop> code;
        List<SyncData.Drop> equipment;
        /** Set while nobody has looked at the page yet: the items its Looting check has to decide on. */
        Set<String> lootingItems;
    }

    private static final class Saved {
        String key;
        Map<String, Entry> mobs;
    }

    /** Where packs keep what they change, seen from the game folder. */
    private static final String[] FOLDERS = {"datapacks", "global_packs", "config/openloader/data",
            "config/openloader/packs", "config/paxi/datapacks", "kubejs/data", "kubejs/server_scripts",
            "kubejs/startup_scripts", "scripts"};

    private final Path file;
    private final boolean recount;
    private final MessageDigest digest;
    /** What still has to go into the key, in pieces small enough to spread over ticks. */
    private final Deque<Runnable> unread = new ArrayDeque<>();
    private String key;
    private final Map<String, Entry> mobs = new TreeMap<>();
    private boolean dirty;

    /**
     * {@link #load} has to finish before the saved counts can be asked for.
     *
     * @param recount forget what was saved before
     */
    DropCache(MinecraftServer server, boolean recount) {
        this.recount = recount;
        file = MobsInfo.configDir.resolve(MobsInfo.MODID + "-drops.json");
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        MobsInfo.mods.get().stream().sorted().forEach(this::add);
        add("difficulty " + server.overworld().getDifficulty());
        // which data packs are on, the mods' own included, in the order in which they override each other
        server.getResourceManager().listPacks().map(PackResources::packId).forEach(this::add);
        Path game = MobsInfo.configDir.toAbsolutePath().getParent();
        for (String folder : FOLDERS) unread.add(() -> files(game.resolve(folder)));
        unread.add(() -> files(server.getWorldPath(LevelResource.DATAPACK_DIR)));
        // Forge's and NeoForge's per-world mod settings
        unread.add(() -> files(server.getWorldPath(LevelResource.ROOT).resolve("serverconfig")));
    }

    /**
     * Works out the key of this set of mods and data until {@code deadline} ({@link System#nanoTime}); true once it is
     * done and the saved counts that belong to it are read.
     */
    boolean load(long deadline) {
        if (key != null) return true;
        while (!unread.isEmpty()) {
            unread.pollFirst().run();
            if (System.nanoTime() >= deadline && !unread.isEmpty()) return false;
        }
        key = HexFormat.of().formatHex(digest.digest());
        try {
            if (recount) {
                Files.deleteIfExists(file);
            } else if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file)) {
                    Saved saved = GSON.fromJson(r, Saved.class);
                    if (saved != null && key.equals(saved.key) && saved.mobs != null) mobs.putAll(saved.mobs);
                }
            }
        } catch (IOException | RuntimeException e) {
            MobsInfo.LOGGER.warn("Could not read {}", file, e);
        }
        return true;
    }

    private void files(Path folder) {
        if (!Files.isDirectory(folder)) return;
        try {
            Path real = folder.toRealPath();
            try (Stream<Path> found = Files.walk(real, FileVisitOption.FOLLOW_LINKS)) {
                for (Path one : found.filter(Files::isRegularFile).sorted().toList()) {
                    unread.add(() -> {
                        add(folder.getFileName() + "/" + real.relativize(one));
                        try {
                            digest.update(unordered(one.getFileName().toString(), Files.readAllBytes(one)));
                        } catch (IOException e) {
                            add("unreadable");
                        }
                    });
                }
            }
        } catch (IOException | RuntimeException e) {
            add("unreadable");
        }
    }

    /**
     * A data or settings file with its parts in one fixed order, since some mods shuffle them every time they write it.
     * A value stays with its entry or table, so moving it elsewhere still counts as a change.
     */
    private static byte[] unordered(String name, byte[] bytes) {
        boolean json = name.endsWith(".json") || name.endsWith(".mcmeta");
        if (!json && !name.endsWith(".toml")) return bytes;
        String text = new String(bytes, StandardCharsets.UTF_8);
        try {
            return (json ? sortedJson(JsonParser.parseString(text)) : sortedToml(text)).getBytes(StandardCharsets.UTF_8);
        } catch (JsonParseException e) {
            return bytes;
        }
    }

    private static String sortedJson(JsonElement json) {
        if (json.isJsonObject()) {
            return "{" + json.getAsJsonObject().entrySet().stream()
                    .map(e -> new JsonPrimitive(e.getKey()) + ":" + sortedJson(e.getValue())).sorted()
                    .collect(Collectors.joining(",")) + "}";
        }
        if (json.isJsonArray()) {
            return "[" + StreamSupport.stream(json.getAsJsonArray().spliterator(), false).map(DropCache::sortedJson)
                    .sorted().collect(Collectors.joining(",")) + "]";
        }
        return json.toString();
    }

    private static String sortedToml(String text) {
        List<String> settings = new ArrayList<>();
        String table = "";
        StringBuilder setting = new StringBuilder(); // a list can go on over several lines
        for (String raw : text.split("\\R")) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (setting.isEmpty() && line.startsWith("[")) {
                table = line;
                continue;
            }
            setting.append(line);
            if (setting.chars().filter(c -> c == '[').count() > setting.chars().filter(c -> c == ']').count()) continue;
            settings.add(table + " " + sortedList(setting.toString()));
            setting.setLength(0);
        }
        if (!setting.isEmpty()) settings.add(table + " " + setting);
        Collections.sort(settings);
        return String.join("\n", settings);
    }

    private static String sortedList(String setting) {
        int from = setting.indexOf('['), to = setting.lastIndexOf(']');
        if (from < 0 || to < from) return setting;
        String items = Arrays.stream(setting.substring(from + 1, to).split(",")).map(String::strip)
                .filter(item -> !item.isEmpty()).sorted().collect(Collectors.joining(","));
        return setting.substring(0, from + 1) + items + setting.substring(to);
    }

    private void add(String text) {
        digest.update(text.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
    }

    Entry get(String id) {
        Entry e = mobs.get(id);
        return e == null || e.code == null || e.equipment == null ? null : e;
    }

    void put(String id, List<SyncData.Drop> code, List<SyncData.Drop> equipment, Set<String> lootingItems) {
        Entry e = new Entry();
        e.code = code;
        e.equipment = equipment;
        e.lootingItems = lootingItems;
        mobs.put(id, e);
        dirty = true;
    }

    /** The Looting check of a saved mob is done; its drops, which the page shares, are marked. */
    void checked(String id) {
        Entry e = mobs.get(id);
        if (e == null) return;
        e.lootingItems = null;
        dirty = true;
    }

    void save() {
        if (!dirty) return;
        Saved saved = new Saved();
        saved.key = key;
        saved.mobs = mobs;
        Path part = file.resolveSibling(file.getFileName() + ".part");
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(part)) {
                GSON.toJson(saved, w);
            }
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (IOException | RuntimeException e) {
            MobsInfo.LOGGER.warn("Could not write {}", file, e);
        }
    }
}
