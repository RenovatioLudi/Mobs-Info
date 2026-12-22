package gtnhqol.mobsinfo.forge;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.client.ClientState;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/** The client half of the entry point; only {@link ForgeEntry} calls it, and only on the client. */
final class ForgeClient {

    private ForgeClient() {}

    static void init(IEventBus modBus) {
        KeyMapping open = new KeyMapping(MobsInfo.KEY_OPEN, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
                InputConstants.UNKNOWN.getValue(), MobsInfo.CATEGORY);
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(open));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) while (open.consumeClick()) ClientState.open.run();
        });
        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.MouseButtonPressed.Pre e) -> {
            if (gtnhqol.mobsinfo.client.SwordClick.click(e.getButton())) e.setCanceled(true);
        });
        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.MouseScrolled.Pre e) -> {
            if (gtnhqol.mobsinfo.client.Zoom.scroll(e.getScrollDelta())) e.setCanceled(true);
        });
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> ClientState.disconnected());
    }
}
