package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> Server: Request full conversation history (persistent).
 */
public record RequestConversationHistoryPacket(String npcId) implements CustomPacketPayload {

    public static final Type<RequestConversationHistoryPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "request_conv_history"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RequestConversationHistoryPacket> STREAM_CODEC =
            StreamCodec.of((buf, p) -> buf.writeUtf(p.npcId(), 256),
                    buf -> new RequestConversationHistoryPacket(buf.readUtf(256)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}