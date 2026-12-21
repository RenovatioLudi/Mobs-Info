package gtnhqol.mobsinfo.neoforge;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.MobsInfoConfig;
import gtnhqol.mobsinfo.net.Payloads;
import gtnhqol.mobsinfo.server.ServerState;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The entry point on both sides: the config, the one packet, the server's hooks. The packet is optional: a client or a
 * server without Mobs Info can still connect, and nothing is sent to a side that lacks the channel.
 */
@Mod(MobsInfo.MODID)
public final class NeoForgeEntry {

    public NeoForgeEntry(IEventBus modBus) {
        MobsInfo.configDir = FMLPaths.CONFIGDIR.get();
        MobsInfoConfig.load(MobsInfo.configDir);
        MobsInfo.modName = id -> ModList.get().getModContainerById(id).map(c -> c.getModInfo().getDisplayName()).orElse(id);
        MobsInfo.toPlayer = (player, bytes) -> {
            Payloads.Data payload = new Payloads.Data(bytes);
            //#if >=26.1.2
            if (player.connection.hasChannel(payload.type())) PacketDistributor.sendToPlayer(player, payload);
            //#else
            if (player.connection.hasChannel(payload.type().id())) PacketDistributor.sendToPlayer(player, payload);
            //#endif
        };
        modBus.addListener(NeoForgeEntry::registerPayloads);

        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> ServerState.onServerStarted(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> ServerState.onServerStopped());
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) ServerState.onLogin(p);
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (e.getSource().getEntity() instanceof ServerPlayer p) ServerState.onKill(p, e.getEntity());
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> ServerState.registerCommands(e.getDispatcher()));
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToClient(Payloads.Data.TYPE, Payloads.Data.CODEC,
                (payload, context) -> ClientHandlers.receive(payload.bytes()));
    }
}
