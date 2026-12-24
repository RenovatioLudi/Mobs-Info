package gtnhqol.mobsinfo.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.client.ClientState;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;

/** The NeoForge client entry point: the unbound key that opens the pages, and the reset on disconnect. */
@Mod(value = MobsInfo.MODID, dist = Dist.CLIENT)
public final class NeoForgeClient {

    //#if <=1.21.1
    private static final String CATEGORY = MobsInfo.CATEGORY;
    //#else
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(MobsInfo.id("main"));
    //#endif

    private static KeyMapping open;

    public NeoForgeClient(IEventBus modBus) {
        //#if <=26.2
        open = new KeyMapping(MobsInfo.KEY_OPEN, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
                InputConstants.UNKNOWN.getValue(), CATEGORY);
        //#else
        open = new KeyMapping(MobsInfo.KEY_OPEN, KeyConflictContext.IN_GAME, InputConstants.Type.KEYBOARD,
                InputConstants.UNKNOWN.getValue(), CATEGORY);
        //#endif
        //#if <=1.21.1
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(open));
        //#else
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.registerCategory(CATEGORY);
            e.register(open);
        });
        //#endif
        ClientState.ask = mob -> {
            var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
            var payload = new gtnhqol.mobsinfo.net.Payloads.Want(mob);
            //#if >=26.1.2
            if (connection != null && connection.hasChannel(payload.type())) {
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(payload);
            }
            //#else
            if (connection != null && connection.hasChannel(payload.type().id())) {
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(payload);
            }
            //#endif
        };
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            while (open.consumeClick()) ClientState.open.run();
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> ClientState.disconnected());
    }
}
