package gtnhqol.mobsinfo.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.client.ClientState;
import gtnhqol.mobsinfo.net.Payloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
//#if <=1.21.1
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
//#else
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//#endif
import net.minecraft.client.KeyMapping;

/** The Fabric client entry point (fabric.mod.json, "client"). */
public final class FabricClient implements ClientModInitializer {

    private static KeyMapping open;

    @Override
    public void onInitializeClient() {
        //#if <=1.21.1
        open = KeyBindingHelper.registerKeyBinding(new KeyMapping(MobsInfo.KEY_OPEN,
                InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), MobsInfo.CATEGORY));
        //#elif <=26.2
        KeyMapping.Category category = KeyMapping.Category.register(MobsInfo.id("main"));
        open = KeyMappingHelper.registerKeyMapping(new KeyMapping(MobsInfo.KEY_OPEN,
                InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), category));
        //#else
        KeyMapping.Category category = KeyMapping.Category.register(MobsInfo.id("main"));
        open = KeyMappingHelper.registerKeyMapping(new KeyMapping(MobsInfo.KEY_OPEN,
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));
        //#endif

        //#if >=1.21.1
        ClientPlayNetworking.registerGlobalReceiver(Payloads.Data.TYPE,
                (payload, context) -> ClientState.receive(payload.bytes()));
        //#else
        ClientPlayNetworking.registerGlobalReceiver(Payloads.ID, (mc, handler, buf, sender) -> {
            byte[] bytes = Payloads.Data.read(buf).bytes(); // read now: the buffer is released after this call
            ClientState.receive(bytes);
        });
        //#endif
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (open.consumeClick()) ClientState.open.run();
        });
        ScreenEvents.BEFORE_INIT.register((mc, screen, w, h) -> ScreenMouseEvents.allowMouseScroll(screen)
                .register((s, mx, my, horizontal, vertical) -> !gtnhqol.mobsinfo.client.Zoom.scroll(vertical)));
        ScreenEvents.BEFORE_INIT.register((mc, screen, w, h) -> ScreenMouseEvents.allowMouseClick(screen)
        //#if >=26.1.2
                .register((s, click) -> !gtnhqol.mobsinfo.client.SwordClick.click(click.button())));
        //#else
                .register((s, mx, my, button) -> !gtnhqol.mobsinfo.client.SwordClick.click(button)));
        //#endif
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> ClientState.disconnected());
    }
}
