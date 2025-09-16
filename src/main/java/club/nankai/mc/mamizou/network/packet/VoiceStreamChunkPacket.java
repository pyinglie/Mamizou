package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> Server: Send a chunk of audio data
 */
public record VoiceStreamChunkPacket(String sessionId,
                                     int sequence,
                                     boolean last,
                                     byte[] audio) implements CustomPacketPayload {

    public static final Type<VoiceStreamChunkPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "voice_stream_chunk"));

    public static final StreamCodec<RegistryFriendlyByteBuf, VoiceStreamChunkPacket> STREAM_CODEC =
            StreamCodec.of((buf, p) -> {
                        buf.writeUtf(p.sessionId());
                        buf.writeVarInt(p.sequence());
                        buf.writeBoolean(p.last());
                        buf.writeVarInt(p.audio().length);
                        buf.writeBytes(p.audio());
                    },
                    buf -> {
                        String sid = buf.readUtf();
                        int seq = buf.readVarInt();
                        boolean last = buf.readBoolean();
                        int len = buf.readVarInt();
                        byte[] a = new byte[len];
                        buf.readBytes(a);
                        return new VoiceStreamChunkPacket(sid, seq, last, a);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}