package gtnhqol.mobsinfo;

import com.mojang.logging.LogUtils;
import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.function.Function;
//#if >=26.1.2
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.resources.ResourceLocation;
//#endif
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

/**
 * The shared part of Mobs Info. Each loader module fills in the hooks below before the game starts: where the config
 * lives, how a packet reaches one player, and how a mod id becomes the name the page shows.
 */
public final class MobsInfo {

    public static final String MODID = "mobsinfo";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** The translation key of the key that opens the pages. */
    public static final String KEY_OPEN = "key." + MODID + ".open";
    //#if <=1.21.1
    /** The controls screen section: a translation key before 26.1, a KeyMapping.Category made by the loader after. */
    public static final String CATEGORY = "key.categories." + MODID;
    //#endif

    /** The folder the config file goes in. Set by the loader. */
    public static Path configDir;
    /** Sends a payload (see {@link gtnhqol.mobsinfo.net.Payloads}) to one player, or does nothing when the player lacks the mod. */
    public static BiConsumer<ServerPlayer, byte[]> toPlayer = (player, data) -> {};
    /** Turns a mod id into the display name of the mod ("minecraft" gives "Minecraft"). Set by the loader. */
    public static Function<String, String> modName = id -> id;
    /** Every installed mod as "id version", the game and the loader included. Set by the loader. */
    public static java.util.function.Supplier<java.util.List<String>> mods = java.util.List::of;
    /** The player a simulated kill is credited to. Set by the loader. */
    public static Function<net.minecraft.server.level.ServerLevel, ServerPlayer> fakePlayer;
    //#if >=26.1.2
    //#else
    /** A mob's spawn egg, or null. Forge keeps the eggs of other mods apart from the game's own. */
    public static Function<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.item.SpawnEggItem> spawnEgg =
            net.minecraft.world.item.SpawnEggItem::byId;
    //#endif
    /** Runs a mob's drop code with the loader's death-drop event around it, if the loader has one. */
    public static DropEvent dropEvent = (mob, source, drop) -> drop.run();

    public interface DropEvent {
        void run(net.minecraft.world.entity.LivingEntity mob, net.minecraft.world.damagesource.DamageSource source,
                Runnable drop);
    }

    private MobsInfo() {
    }

    /** EntityType.VILLAGER is not a constant of EntityType in every version, so it is looked up. */
    @SuppressWarnings("unchecked")
    public static net.minecraft.world.entity.EntityType<
            //#if >=26.1.2
            net.minecraft.world.entity.npc.villager.Villager
            //#else
            net.minecraft.world.entity.npc.Villager
            //#endif
            > villagerType() {
        return (net.minecraft.world.entity.EntityType<
                //#if >=26.1.2
                net.minecraft.world.entity.npc.villager.Villager
                //#else
                net.minecraft.world.entity.npc.Villager
                //#endif
                >) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id("minecraft", "villager")).orElseThrow();
    }

    //#if >=26.1.2
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }

    public static Identifier id(String namespace, String path) {
        return Identifier.fromNamespaceAndPath(namespace, path);
    }

    public static Identifier parse(String id) {
        return Identifier.parse(id);
    }
    //#elif >=1.21.1
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    public static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    public static ResourceLocation parse(String id) {
        return ResourceLocation.parse(id);
    }
    //#else
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }

    public static ResourceLocation id(String namespace, String path) {
        return new ResourceLocation(namespace, path);
    }

    public static ResourceLocation parse(String id) {
        return new ResourceLocation(id);
    }
    //#endif
}
