package gtnhqol.mobsinfo.forge;

import gtnhqol.mobsinfo.MobsInfo;
import gtnhqol.mobsinfo.client.ClientState;
import gtnhqol.mobsinfo.net.Payloads;
import gtnhqol.mobsinfo.server.ServerState;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraftforge.network.ICustomPacket;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.event.EventNetworkChannel;
import org.apache.commons.lang3.tuple.Pair;

/**
 * The packets on Forge 1.20.1: one event channel named after their id. It accepts any remote version and a
 * missing channel too, so a client or a server without Mobs Info still connects.
 */
final class ForgeNet {

    private static final String PROTOCOL = "1";
    static EventNetworkChannel channel;

    private ForgeNet() {}

    static void register() {
        channel = NetworkRegistry.newEventChannel(Payloads.ID, () -> PROTOCOL, v -> true, v -> true);
        channel.addListener((NetworkEvent.ServerCustomPayloadEvent event) -> {
            NetworkEvent.Context context = event.getSource().get();
            context.setPacketHandled(true);
            byte[] bytes = Payloads.Data.read(event.getPayload()).bytes(); // read now: the buffer is released after this call
            context.enqueueWork(() -> ClientState.receive(bytes));
        });
        channel.addListener((NetworkEvent.ClientCustomPayloadEvent event) -> {
            NetworkEvent.Context context = event.getSource().get();
            context.setPacketHandled(true);
            String mob = Payloads.Want.read(event.getPayload()).mob(); // read now, as above
            context.enqueueWork(() -> ServerState.want(mob));
        });
        MobsInfo.toPlayer = (player, bytes) -> {
            if (!channel.isRemotePresent(player.connection.connection)) return;
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            new Payloads.Data(bytes).write(buf);
            ICustomPacket<Packet<?>> custom = NetworkDirection.PLAY_TO_CLIENT.buildPacket(Pair.of(buf, 0), Payloads.ID);
            player.connection.send(custom.getThis());
        };
    }
}
