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
 * The packets of Mobs Info. The server sends a gzip byte array (see SyncData) to a client that has the mod. The client
 * sends only the id of a mob whose page it is looking at, so that the server counts that mob's drops first. From 1.21
 * on each is a payload with a stream codec; 1.20.1 has neither, so there they are plain records with {@code write} and
 * a static {@code read}, both on a channel named {@link #ID}. The number in the data's id goes up when its format does,
 * so that a client and a server of different versions send each other nothing.
 */
public final class Payloads {

    private Payloads() {}

    //#if >=1.21.1
    public record Data(byte[] bytes) implements CustomPacketPayload {
        public static final Type<Data> TYPE = new Type<>(MobsInfo.id("sync3"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Data> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeByteArray(p.bytes()), buf -> new Data(buf.readByteArray()));

        @Override
        public Type<Data> type() {
            return TYPE;
        }
    }

    public record Want(String mob) implements CustomPacketPayload {
        public static final Type<Want> TYPE = new Type<>(MobsInfo.id("want"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Want> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeUtf(p.mob(), 256), buf -> new Want(buf.readUtf(256)));

        @Override
        public Type<Want> type() {
            return TYPE;
        }
    }
    //#else
    public static final ResourceLocation ID = MobsInfo.id("sync3");

    public record Data(byte[] bytes) {
        public void write(FriendlyByteBuf buf) {
            buf.writeByteArray(bytes);
        }

        public static Data read(FriendlyByteBuf buf) {
            return new Data(buf.readByteArray());
        }
    }

    public record Want(String mob) {
        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(mob, 256);
        }

        public static Want read(FriendlyByteBuf buf) {
            return new Want(buf.readUtf(256));
        }
    }
    //#endif
}
