package gtnhqol.mobsinfo;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * The settings GTNH Mobs Info keeps in config/mobsinfo/mobsinfo.cfg, read from config/mobsinfo.properties. The server
 * reads it and sends the page switches to each client.
 */
public final class MobsInfoConfig {
    public static boolean MOB_HANDLER_ENABLED = true;
    public static boolean INCLUDE_EMPTY_MOBS = true;
    public static List<String> MOB_BLACKLIST = new ArrayList<>(List.of("minecraft:giant"));
    public static boolean HIDDEN_MODE = false;
    public static boolean VILLAGER_ENABLED = true;
    public static boolean FISHING_ENABLED = true;
    public static boolean SHOW_RENDER_ERRORS = false;
    public static int LOGGING_LEVEL = 0;

    private MobsInfoConfig() {}

    public static void load(Path configDir) {
        Path file = configDir.resolve(MobsInfo.MODID + ".properties");
        Properties p = new Properties();
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                p.load(r);
            } catch (IOException e) {
                MobsInfo.LOGGER.warn("Could not read {}", file, e);
            }
        }
        MOB_HANDLER_ENABLED = getBool(p, "MobHandler.Enabled", true);
        INCLUDE_EMPTY_MOBS = getBool(p, "MobHandler.IncludeEmptyMobs", true);
        MOB_BLACKLIST = new ArrayList<>();
        for (String s : p.getProperty("MobHandler.MobBlacklist", "minecraft:giant").split(",")) {
            if (!s.isBlank()) MOB_BLACKLIST.add(s.trim());
        }
        HIDDEN_MODE = getBool(p, "MobHandler.HiddenMode", false);
        VILLAGER_ENABLED = getBool(p, "VillagerTradesHandler.Enabled", true);
        FISHING_ENABLED = getBool(p, "FishingHandler.Enabled", true);
        SHOW_RENDER_ERRORS = getBool(p, "Debug.ShowRenderErrors", false);
        LOGGING_LEVEL = Math.max(0, Math.min(1, getInt(p, "Debug.LoggingLevel", 0)));
        save(file);
    }

    private static int getInt(Properties p, String key, int def) {
        try {
            return Integer.parseInt(p.getProperty(key, Integer.toString(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean getBool(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }

    private static void save(Path file) {
        String text = "# Mobs Info settings\n"
                + "# Enable the \"Mob Info\" recipe viewer page\nMobHandler.Enabled=" + MOB_HANDLER_ENABLED + "\n"
                + "# Include mobs that have no drops\nMobHandler.IncludeEmptyMobs=" + INCLUDE_EMPTY_MOBS + "\n"
                + "# Mobs that are skipped, registry ids separated by commas\nMobHandler.MobBlacklist=" + String.join(",", MOB_BLACKLIST) + "\n"
                + "# Hidden mode makes all mobs hidden in the recipe viewer until you kill them\nMobHandler.HiddenMode=" + HIDDEN_MODE + "\n"
                + "# Show villager trades in the recipe viewer\nVillagerTradesHandler.Enabled=" + VILLAGER_ENABLED + "\n"
                + "# Show fishing drops in the recipe viewer\nFishingHandler.Enabled=" + FISHING_ENABLED + "\n"
                + "# Log GL errors from the mob preview\nDebug.ShowRenderErrors=" + SHOW_RENDER_ERRORS + "\n"
                + "# 0 - log only basic, summary information. 1 - more detailed logs\nDebug.LoggingLevel=" + LOGGING_LEVEL + "\n";
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text);
        } catch (IOException e) {
            MobsInfo.LOGGER.warn("Could not write {}", file, e);
        }
    }
}
