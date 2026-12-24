package gtnhqol.mobsinfo.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.client.ClientState;
import gtnhqol.mobsinfo.net.Payloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
//#if <=1.20.1
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
//#endif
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
        //#if >=1.21.1
        ClientState.ask = mob -> {
            if (ClientPlayNetworking.canSend(Payloads.Want.TYPE)) ClientPlayNetworking.send(new Payloads.Want(mob));
        };
        //#else
        ClientState.ask = mob -> {
            if (!ClientPlayNetworking.canSend(Payloads.ID)) return;
            FriendlyByteBuf buf = PacketByteBufs.create();
            new Payloads.Want(mob).write(buf);
            ClientPlayNetworking.send(Payloads.ID, buf);
        };
        //#endif
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (open.consumeClick()) ClientState.open.run();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> ClientState.disconnected());
    }
}
