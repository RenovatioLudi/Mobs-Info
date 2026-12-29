package gtnhqol.mobsinfo.client;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.data.SyncData;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/** What the client knows: the data the server sent and which mobs this player has killed (hidden mode). */
public final class ClientState {

    public static SyncData sync = new SyncData();
    public static final Set<String> KILLED = new HashSet<>();
    /** Called on the client thread whenever the data or the killed list changed. The JEI plugin sets it. */
    public static Runnable onChange = () -> {};

    /** Opens the Mob Info pages in the recipe viewer. The JEI plugin sets it; without a viewer it does nothing. */
    public static Runnable open = () -> {};
    /** Opens every Mob Info page (the sword icon). */
    public static Runnable openMobs = () -> {};
    /** Opens every Villager Trades page (the same icon on those pages). */
    public static Runnable openVillagers = () -> {};

    /** Asks the server to count this mob's drops next. The loaders set it. */
    public static Consumer<String> ask = id -> {};
    private static final Set<String> ASKED = new HashSet<>();
    /** Mobs whose page the server has replaced since the pages were last built. */
    public static final Set<String> REPLACED = new HashSet<>();

    private ClientState() {}

    /** Called while a page that is not finished is on the screen; asks once per mob. */
    public static void want(String mobId) {
        if (ASKED.add(mobId)) ask.accept(mobId);
    }

    /** Entry point for the loaders: a payload from the server. Hops to the client thread. */
    public static void receive(byte[] data) {
        Minecraft.getInstance().execute(() -> {
            try {
                int kind = SyncData.kindOf(data);
                if (kind == SyncData.KIND_DATA) {
                    sync = SyncData.fromBytes(data);
                    ASKED.clear();
                    REPLACED.clear();
                } else if (kind == SyncData.KIND_MOB) {
                    SyncData.Mob mob = SyncData.mobFromBytes(data);
                    if (!lootingChecked(mob)) {
                        sync.mobs.replaceAll(m -> m.id.equals(mob.id) ? mob : m);
                        REPLACED.add(mob.id);
                    }
                } else if (kind == SyncData.KIND_KILLED) {
                    KILLED.clear();
                    KILLED.addAll(SyncData.killedFromBytes(data));
                }
                onChange.run();
            } catch (IOException | RuntimeException e) {
                MobsInfo.LOGGER.warn("Mobs Info could not read a payload from the server", e);
            }
        });
    }

    /**
     * A page that was already counted takes the answer to its Looting check into the drops it has, so the tooltips of an
     * open screen show it.
     */
    private static boolean lootingChecked(SyncData.Mob mob) {
        for (SyncData.Mob old : sync.mobs) {
            if (!old.id.equals(mob.id)) continue;
            if (old.pending || old.drops.size() != mob.drops.size()) return false;
            for (int i = 0; i < mob.drops.size(); i++) old.drops.get(i).lootable = mob.drops.get(i).lootable;
            old.lootingUnchecked = mob.lootingUnchecked;
            return true;
        }
        return false;
    }

    public static void disconnected() {
        sync = new SyncData();
        KILLED.clear();
        ASKED.clear();
        onChange.run();
    }

    public static boolean isUnlocked(String mobId) {
        return !sync.hidden || KILLED.contains(mobId);
    }

    /** Every place any mob spawns in: the "all known infos" of GTNH's SpawnInfo. */
    public static Set<String> allPlaces() {
        Set<String> all = new LinkedHashSet<>();
        for (SyncData.Mob m : sync.mobs) {
            // GTNH does not count events as places (SpawnInfo)
            for (String s : m.spawns) if (!s.startsWith("e:")) all.add(s);
        }
        return all;
    }

    /** The pages in GTNH's order: unlocked first, Minecraft's own mobs, then by mod, then by name (MobHandler.sortCachedRecipes). */
    public static List<MobPage> buildMobPages() {
        Set<String> places = allPlaces();
        List<MobPage> pages = new ArrayList<>();
        for (SyncData.Mob m : sync.mobs) {
            // GTNH applies the client's own blacklist on top of the server's
            if (!gtnhqol.mobsinfo.MobsInfoConfig.MOB_BLACKLIST.contains(m.id)) {
                pages.add(new MobPage(m, isUnlocked(m.id), places));
            }
        }
        pages.sort(Comparator.<MobPage, Boolean>comparing(p -> !p.unlocked)
                .thenComparing(p -> !p.modName.equals("Minecraft"))
                .thenComparing(p -> p.modName)
                .thenComparing(p -> p.name));
        return pages;
    }

    /** Villager professions: Minecraft's first, then by mod, then by name (VillagerTradesHandler.sortCachedRecipes). */
    public static List<VillagerPage> buildVillagerPages() {
        List<VillagerPage> pages = new ArrayList<>();
        for (SyncData.Villager v : sync.villagers) pages.add(new VillagerPage(v));
        pages.sort(Comparator.<VillagerPage, Boolean>comparing(p -> !p.modName.equals("Minecraft"))
                .thenComparing(p -> p.modName)
                .thenComparing(p -> p.name));
        return pages;
    }
}
