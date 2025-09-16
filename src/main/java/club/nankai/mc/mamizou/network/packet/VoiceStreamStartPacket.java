package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * Client -> Server: Start a streaming voice session
 */
public record VoiceStreamStartPacket(String npcId,
                                     UUID player,
                                     String sessionId,
                                     int sampleRate,
                                     String audioFormat) implements CustomPacketPayload {

    public static final Type<VoiceStreamStartPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "voice_stream_start"));

    public static final StreamCodec<RegistryFriendlyByteBuf, VoiceStreamStartPacket> STREAM_CODEC =
            StreamCodec.of((buf, p) -> {
                        buf.writeUtf(p.npcId());
                        buf.writeUUID(p.player());
                        buf.writeUtf(p.sessionId());
                        buf.writeVarInt(p.sampleRate());
                        buf.writeUtf(p.audioFormat());
                    },
                    buf -> new VoiceStreamStartPacket(
                            buf.readUtf(),
                            buf.readUUID(),
                            buf.readUtf(),
                            buf.readVarInt(),
                            buf.readUtf()
                    ));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}