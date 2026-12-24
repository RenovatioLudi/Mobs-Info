package gtnhqol.mobsinfo.fabric;

import net.fabricmc.fabric.api.entity.FakePlayer;
import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.MobsInfoConfig;
import gtnhqol.mobsinfo.net.Payloads;
import gtnhqol.mobsinfo.server.ServerState;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
//#if >=1.21.1
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
//#else
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
//#endif
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

/**
 * The entry point on both sides: the config, the one packet, the server's hooks. The packet is optional: the server
 * checks {@code canSend} before it sends, so a client without Mobs Info is left alone.
 */
public final class FabricEntry implements ModInitializer {

    @Override
    public void onInitialize() {
        MobsInfo.configDir = FabricLoader.getInstance().getConfigDir();
        MobsInfoConfig.load(MobsInfo.configDir);
        MobsInfo.fakePlayer = FakePlayer::get;
        MobsInfo.mods = () -> FabricLoader.getInstance().getAllMods().stream()
                .map(m -> m.getMetadata().getId() + " " + m.getMetadata().getVersion().getFriendlyString()).toList();
        MobsInfo.modName = id -> FabricLoader.getInstance().getModContainer(id)
                .map(c -> c.getMetadata().getName()).orElse(id);

        //#if >=26.1.2
        PayloadTypeRegistry.clientboundPlay().register(Payloads.Data.TYPE, Payloads.Data.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Payloads.Want.TYPE, Payloads.Want.CODEC);
        //#elif >=1.21.1
        PayloadTypeRegistry.playS2C().register(Payloads.Data.TYPE, Payloads.Data.CODEC);
        PayloadTypeRegistry.playC2S().register(Payloads.Want.TYPE, Payloads.Want.CODEC);
        //#endif

        //#if >=1.21.1
        MobsInfo.toPlayer = (player, bytes) -> {
            Payloads.Data payload = new Payloads.Data(bytes);
            if (ServerPlayNetworking.canSend(player, payload.type())) ServerPlayNetworking.send(player, payload);
        };
        //#else
        MobsInfo.toPlayer = (player, bytes) -> {
            if (!ServerPlayNetworking.canSend(player, Payloads.ID)) return;
            FriendlyByteBuf buf = PacketByteBufs.create();
            new Payloads.Data(bytes).write(buf);
            ServerPlayNetworking.send(player, Payloads.ID, buf);
        };
        //#endif

        //#if >=1.21.1
        ServerPlayNetworking.registerGlobalReceiver(Payloads.Want.TYPE,
                (payload, context) -> ServerState.want(payload.mob()));
        //#else
        ServerPlayNetworking.registerGlobalReceiver(Payloads.ID, (server, player, handler, buf, sender) -> {
            String mob = Payloads.Want.read(buf).mob(); // read now: the buffer is released after this call
            server.execute(() -> ServerState.want(mob));
        });
        //#endif

        ServerLifecycleEvents.SERVER_STARTED.register(ServerState::onServerStarted);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> ServerState.onTick());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ServerState.onServerStopped());
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ServerState.onLogin(handler.getPlayer()));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (source.getEntity() instanceof ServerPlayer p) ServerState.onKill(p, entity);
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                ServerState.registerCommands(dispatcher));
    }
}
