package gtnhqol.mobsinfo.forge;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.MobsInfoConfig;
import gtnhqol.mobsinfo.server.ServerState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

/**
 * The Forge 1.20.1 entry point on both sides: the config, the one packet and the server's hooks. The packet is
 * optional: a client or a server without Mobs Info can still connect, and nothing is sent to a side that lacks it.
 */
@Mod(MobsInfo.MODID)
public final class ForgeEntry {

    public ForgeEntry() {
        // a server without Mobs Info does not turn the client away, and the other way round
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> IExtensionPoint.DisplayTest.IGNORESERVERONLY,
                        (remote, isServer) -> true));

        MobsInfo.configDir = FMLPaths.CONFIGDIR.get();
        MobsInfoConfig.load(MobsInfo.configDir);
        MobsInfo.modName = id -> ModList.get().getModContainerById(id).map(c -> c.getModInfo().getDisplayName()).orElse(id);
        ForgeNet.register();

        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener((ServerStartedEvent e) -> ServerState.onServerStarted(e.getServer()));
        bus.addListener((ServerStoppedEvent e) -> ServerState.onServerStopped());
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) ServerState.onLogin(p);
        });
        bus.addListener((LivingDeathEvent e) -> {
            if (e.getSource().getEntity() instanceof ServerPlayer p) ServerState.onKill(p, e.getEntity());
        });
        bus.addListener((RegisterCommandsEvent e) -> ServerState.registerCommands(e.getDispatcher()));

        // the client half is a class of its own so a dedicated server never loads it
        if (FMLEnvironment.dist == Dist.CLIENT) ForgeClient.init(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
