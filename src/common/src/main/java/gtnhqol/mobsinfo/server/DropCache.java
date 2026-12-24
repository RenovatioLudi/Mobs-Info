package gtnhqol.mobsinfo.server;

import com.google.gson.Gson;
import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.data.SyncData;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.level.storage.LevelResource;

/**
 * The counted code drops and equipment of each mob, saved in the config folder, so that they are counted once and not on
 * every start (GTNH keeps its whole result in config/MobRecipeLoader.cache). They are counted again when the mods, the
 * loot data, the difficulty, the pack's scripts or the world's server configs change, and by /mobsinfo config reload.
 */
final class DropCache {

    private static final Gson GSON = new Gson();

    /** What counting one mob gave. */
    static final class Entry {
        List<SyncData.Drop> code;
        List<SyncData.Drop> equipment;
    }

    private static final class Saved {
        String key;
        Map<String, Entry> mobs;
    }

    private static final String[] FOLDERS = {"loot_table", "loot_tables", "loot_modifiers", "predicate", "predicates",
            "item_modifier", "item_modifiers", "enchantment", "data_maps", "tags/item", "tags/items", "tags/entity_type",
            "tags/entity_types", "tags/enchantment"};

    private final Path file;
    private final boolean recount;
    private final MessageDigest digest;
    /** What still has to go into the key, in pieces small enough to spread over ticks. */
    private final Deque<Runnable> unread = new ArrayDeque<>();
    private String key;
    private final Map<String, Entry> mobs = new TreeMap<>();
    private boolean dirty;
    private boolean warned;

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
        unread.add(() -> packs(server));
        Path game = MobsInfo.configDir.toAbsolutePath().getParent();
        for (String scripts : new String[] {"scripts", "kubejs/server_scripts", "kubejs/startup_scripts"}) {
            unread.add(() -> files(game.resolve(scripts)));
        }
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
            try {
                unread.pollFirst().run();
            } catch (RuntimeException | LinkageError e) { // another mod's pack or patch
                if (!warned) MobsInfo.LOGGER.warn("Left some loot data out when checking the saved drop counts", e);
                warned = true;
                add("unreadable");
            }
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

    /**
     * Asks each data pack for its own files. The resource manager's merged listing is left alone because mods patch it,
     * and Infernal Expansion's patch throws when loot folders are listed with every pack's copy.
     */
    private void packs(MinecraftServer server) {
        server.getResourceManager().listPacks().forEach(pack -> unread.add(() -> {
            add(pack.packId());
            var meta = pack.getRootResource("pack.mcmeta"); // a pack's filter can hide other packs' files
            if (meta != null) read(meta);
            for (String namespace : pack.getNamespaces(PackType.SERVER_DATA).stream().sorted().toList()) {
                for (String folder : FOLDERS) unread.add(() -> resources(pack, namespace, folder));
            }
        }));
    }

    private void resources(PackResources pack, String namespace, String folder) {
        List<Map.Entry<String, IoSupplier<InputStream>>> found = new ArrayList<>();
        pack.listResources(PackType.SERVER_DATA, namespace, folder,
                (location, data) -> found.add(Map.entry(location.toString(), data)));
        found.sort(Map.Entry.comparingByKey());
        for (var file : found) {
            unread.add(() -> {
                add(file.getKey());
                read(file.getValue());
            });
        }
    }

    private void read(IoSupplier<InputStream> data) {
        try (InputStream in = data.get()) {
            digest.update(in.readAllBytes());
        } catch (IOException e) {
            add("unreadable");
        }
    }

    private void files(Path folder) {
        if (!Files.isDirectory(folder)) return;
        try {
            Path real = folder.toRealPath(); // a linked folder is not walked into
            try (Stream<Path> found = Files.walk(real)) {
                for (Path one : found.filter(Files::isRegularFile).sorted().toList()) {
                    unread.add(() -> {
                        add(folder.getFileName() + "/" + real.relativize(one));
                        try {
                            digest.update(Files.readAllBytes(one));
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

    private void add(String text) {
        digest.update(text.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
    }

    Entry get(String id) {
        Entry e = mobs.get(id);
        return e == null || e.code == null || e.equipment == null ? null : e;
    }

    void put(String id, List<SyncData.Drop> code, List<SyncData.Drop> equipment) {
        Entry e = new Entry();
        e.code = code;
        e.equipment = equipment;
        mobs.put(id, e);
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
