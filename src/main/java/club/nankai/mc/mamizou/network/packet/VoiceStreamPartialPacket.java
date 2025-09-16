package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> Client: Incremental/final text from streaming speech recognition
 */
public record VoiceStreamPartialPacket(String npcId,
                                       String sessionId,
                                       String text,
                                       boolean isFinal) implements CustomPacketPayload {

    public static final Type<VoiceStreamPartialPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "voice_stream_partial"));

    public static final StreamCodec<RegistryFriendlyByteBuf, VoiceStreamPartialPacket> STREAM_CODEC =
            StreamCodec.of((buf, p) -> {
                        buf.writeUtf(p.npcId());
                        buf.writeUtf(p.sessionId());
                        buf.writeUtf(p.text());
                        buf.writeBoolean(p.isFinal());
                    },
                    buf -> new VoiceStreamPartialPacket(
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readBoolean()
                    ));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}