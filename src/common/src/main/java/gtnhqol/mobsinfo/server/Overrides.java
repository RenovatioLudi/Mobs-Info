package gtnhqol.mobsinfo.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.data.SyncData;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * GTNH's MobOverrides.json, as config/mobsinfo-overrides.json: for any mob, drops to take off its page and drops to
 * add. Only the pages change, not what the mob drops.
 */
final class Overrides {

    private static final class Override_ {
        boolean removeAll;
        List<Removal> removals = new ArrayList<>();
        List<Addition> additions = new ArrayList<>();
    }

    private static final class Removal {
        String item;
    }

    /** One added line; {@code chance} is in hundredths of a percent, 10000 is 100 %, as in GTNH's file. */
    private static final class Addition {
        String item;
        int count = 1;
        String potion = "";
        String type = "Normal";
        int chance = 10000;
        Integer enchantable;
        /** Remaining durability, 0 to 1. */
        Float damageMin, damageMax;
        boolean lootable, playerOnly;
        List<String> additionalInfo = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<String> TYPES = List.of("Normal", "Rare", "Additional");

    private static Map<String, Override_> overrides = Map.of();

    private Overrides() {}

    static void load(Path configDir) {
        Path file = configDir.resolve(MobsInfo.MODID + "-overrides.json");
        try {
            if (!Files.exists(file)) writeExample(file);
            try (Reader r = Files.newBufferedReader(file)) {
                Map<String, Override_> read = GSON.fromJson(r, new TypeToken<LinkedHashMap<String, Override_>>() {}.getType());
                if (read == null) read = new LinkedHashMap<>();
                read.remove("ExampleMob");
                read.values().removeIf(o -> o == null);
                read.forEach(Overrides::check);
                overrides = read;
            }
        } catch (IOException | RuntimeException e) {
            // as in GTNH, a file with a mistake in it leaves what was read before
            MobsInfo.LOGGER.warn("Could not read {}", file, e);
        }
    }

    /** Takes out the lines that cannot be shown, so that one typo does not cost any page. */
    private static void check(String mob, Override_ o) {
        if (o.removals == null) o.removals = new ArrayList<>();
        o.removals.removeIf(r -> r == null || r.item == null);
        if (o.additions == null) o.additions = new ArrayList<>();
        o.additions.removeIf(a -> {
            // GTNH's mob page never lists infernal drops
            if (a != null && "Infernal".equals(a.type)) return true;
            if (a != null && known(a)) return false;
            MobsInfo.LOGGER.warn("Mobs Info overrides: {} adds an unknown item or potion: {}", mob,
                    a == null ? null : a.item + " " + a.potion);
            return true;
        });
    }

    private static boolean known(Addition a) {
        try {
            if (a.potion != null && !a.potion.isEmpty()) MobsInfo.parse(a.potion);
            return a.item != null && BuiltInRegistries.ITEM.getOptional(MobsInfo.parse(full(a.item))).isPresent();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Changes a finished page the way the file says. Safe to call again only on a freshly built page. */
    static void apply(SyncData.Mob m) {
        Override_ o = overrides.get(m.id);
        if (o == null) return;
        if (o.removeAll) {
            m.drops.clear();
        } else {
            // as in GTNH, a removal takes every line of that item
            for (Removal r : o.removals) m.drops.removeIf(d -> d.item.equals(full(r.item)));
        }
        for (Addition a : o.additions) m.drops.add(drop(a));
        m.drops.sort(Comparator.comparingInt((SyncData.Drop d) -> d.type));
    }

    private static String full(String item) {
        return item.indexOf(':') < 0 ? "minecraft:" + item : item;
    }

    private static SyncData.Drop drop(Addition a) {
        SyncData.Drop d = new SyncData.Drop();
        d.item = full(a.item);
        d.count = Math.max(1, a.count);
        d.potion = a.potion == null ? "" : a.potion;
        d.type = a.type == null ? 0 : Math.max(0, TYPES.indexOf(a.type));
        d.chance = a.chance;
        d.enchant = a.enchantable == null ? -1 : a.enchantable;
        d.randomDamage = a.damageMin != null || a.damageMax != null;
        if (d.randomDamage) {
            d.damageMin = a.damageMin == null ? 0 : a.damageMin;
            d.damageMax = a.damageMax == null ? 1 : a.damageMax;
        }
        d.lootable = a.lootable;
        d.playerOnly = a.playerOnly;
        if (a.additionalInfo != null) {
            for (String line : a.additionalInfo) if (line != null) d.notes.add(line);
        }
        return d;
    }

    private static void writeExample(Path file) throws IOException {
        Removal rotten = new Removal();
        rotten.item = "minecraft:rotten_flesh";
        Addition sword = new Addition();
        sword.item = "minecraft:diamond_sword";
        sword.type = "Rare";
        sword.chance = 500;
        sword.enchantable = 20;
        sword.damageMin = 0.1f;
        sword.damageMax = 0.9f;
        sword.lootable = true;
        sword.additionalInfo.add("Extra tooltip line");
        Override_ example = new Override_();
        example.removals.add(rotten);
        example.additions.add(sword);
        Files.createDirectories(file.getParent());
        Files.writeString(file, GSON.toJson(Map.of("ExampleMob", example)));
    }
}
