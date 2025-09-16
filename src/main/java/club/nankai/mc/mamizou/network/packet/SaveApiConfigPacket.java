package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> Server: Save AI configuration (includes additional VolcEngine/Volcano speech fields).
 * <p>
 * Note: When the protocol changes, bump the NetworkHandler protocol version.
 */
public record SaveApiConfigPacket(
        String provider,
        String baseUrl,
        String path,
        String model,
        String apiKey,
        int maxMessages,
        int maxChars,
        // VolcEngine additions
        String volcAppId,
        String volcToken,
        String volcCluster,
        String volcWorkflow,
        String volcResultType,
        boolean volcShowUtterances,
        int volcRecvTimeout
) implements CustomPacketPayload {

    public static final Type<SaveApiConfigPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "save_api_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SaveApiConfigPacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> {
                        buf.writeUtf(pkt.provider());
                        buf.writeUtf(pkt.baseUrl());
                        buf.writeUtf(pkt.path());
                        buf.writeUtf(pkt.model());
                        buf.writeUtf(pkt.apiKey());
                        buf.writeVarInt(pkt.maxMessages());
                        buf.writeVarInt(pkt.maxChars());
                        buf.writeUtf(pkt.volcAppId());
                        buf.writeUtf(pkt.volcToken());
                        buf.writeUtf(pkt.volcCluster());
                        buf.writeUtf(pkt.volcWorkflow());
                        buf.writeUtf(pkt.volcResultType());
                        buf.writeBoolean(pkt.volcShowUtterances());
                        buf.writeVarInt(pkt.volcRecvTimeout());
                    },
                    buf -> new SaveApiConfigPacket(
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readBoolean(),
                            buf.readVarInt()
                    ));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}