package gtnhqol.mobsinfo;

import com.mojang.logging.LogUtils;
import net.minecraft.client.KeyMapping;
import org.slf4j.Logger;

/**
 * The shared part of the mod: plain Minecraft code, compiled into every loader's jar. The loader modules
 * (fabric/, neoforge/, and forge/ for 1.20.1) create the key, register it, and call the two hooks below.
 *
 * Replace this placeholder with the real feature. Keep loader calls out of common/: when the shared code needs
 * something from the loader, add a small hook here and fill it in from each loader module.
 */
public final class MobsInfo {

    public static final String MODID = "mobsinfo";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** The translation key of the example key (see assets/mobsinfo/lang/en_us.json). */
    public static final String KEY_HELLO = "key." + MODID + ".hello";
    //#if <=1.21.1
    /** The controls screen section: a translation key before 26.1, a KeyMapping.Category made by the loader after. */
    public static final String CATEGORY = "key.categories." + MODID;
    //#endif

    /** Set by the loader module before key registration. */
    public static KeyMapping hello;

    private MobsInfo() {
    }

    /** Called once when the client has started. {@code neiLoaded}: whether NEI Rewrite (mod id notenoughitems) is installed. */
    public static void onClientStarted(boolean neiLoaded) {
        // NeiCompat is only touched when NEI is there, so its classes are never loaded without it
        String nei = neiLoaded ? NeiCompat.describe() : "NEI Rewrite not installed";
        LOGGER.info("{} started ({})", MODID, nei);
    }

    /** Called at the end of every client tick. */
    public static void onClientTick() {
        if (hello == null) return;
        while (hello.consumeClick()) {
            LOGGER.info("{}: hello key pressed", MODID);
        }
    }
}
