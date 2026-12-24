package gtnhqol.mobsinfo.forge;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.client.ClientState;
import gtnhqol.mobsinfo.net.Payloads;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraftforge.network.ICustomPacket;
import net.minecraftforge.network.NetworkDirection;
import org.apache.commons.lang3.tuple.Pair;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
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
        ClientState.ask = ForgeClient::ask;
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(open));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) while (open.consumeClick()) ClientState.open.run();
        });
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> ClientState.disconnected());
    }

    /** Tells the server which mob's page is being looked at. */
    private static void ask(String mob) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null || !ForgeNet.channel.isRemotePresent(connection.getConnection())) return;
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new Payloads.Want(mob).write(buf);
        ICustomPacket<Packet<?>> custom = NetworkDirection.PLAY_TO_SERVER.buildPacket(Pair.of(buf, 0), Payloads.ID);
        connection.send(custom.getThis());
    }
}
