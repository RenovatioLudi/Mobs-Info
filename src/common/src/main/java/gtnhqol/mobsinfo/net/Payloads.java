package gtnhqol.mobsinfo.net;

import gtnhqol.mobsinfo.MobsInfo;
//#if >=1.21.1
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//#else
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//#endif

/**
 * The one packet of Mobs Info: the server sends a gzip byte array (see SyncData) to a client that has the mod. The
 * client sends nothing. From 1.21 on it is a payload with a stream codec; 1.20.1 has neither, so there it is a plain
 * record with {@code write} and a static {@code read}, sent on a channel named {@link #ID}.
 */
public final class Payloads {

    private Payloads() {}

    //#if >=1.21.1
    public record Data(byte[] bytes) implements CustomPacketPayload {
        public static final Type<Data> TYPE = new Type<>(MobsInfo.id("sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Data> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeByteArray(p.bytes()), buf -> new Data(buf.readByteArray()));

        @Override
        public Type<Data> type() {
            return TYPE;
        }
    }
    //#else
    public static final ResourceLocation ID = MobsInfo.id("sync");

    public record Data(byte[] bytes) {
        public void write(FriendlyByteBuf buf) {
            buf.writeByteArray(bytes);
        }

        public static Data read(FriendlyByteBuf buf) {
            return new Data(buf.readByteArray());
        }
    }
    //#endif
}
