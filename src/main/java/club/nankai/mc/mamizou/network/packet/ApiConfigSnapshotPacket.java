package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> Client: API configuration snapshot (does not include plaintext secrets).
 * <p>
 * hasApiKey/hasVolcToken: indicate whether the server has configured the corresponding secret.
 * secretsEditable/configEditable: flags for the current client's permissions (used by the GUI).
 */
public record ApiConfigSnapshotPacket(
        String provider,
        String baseUrl,
        String providerPath,
        String model,
        int maxMessages,
        int maxChars,
        String volcAppId,
        String volcCluster,
        String volcWorkflow,
        String volcResultType,
        boolean volcShowUtterances,
        int volcRecvTimeoutSec,
        boolean hasApiKey,
        boolean hasVolcToken,
        boolean secretsEditable,
        boolean configEditable
) implements CustomPacketPayload {

    public static final Type<ApiConfigSnapshotPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "api_config_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ApiConfigSnapshotPacket> STREAM_CODEC =
            StreamCodec.of(ApiConfigSnapshotPacket::write, ApiConfigSnapshotPacket::read);

    private static void write(RegistryFriendlyByteBuf buf, ApiConfigSnapshotPacket p) {
        buf.writeUtf(p.provider);
        buf.writeUtf(p.baseUrl);
        buf.writeUtf(p.providerPath);
        buf.writeUtf(p.model);
        buf.writeVarInt(p.maxMessages);
        buf.writeVarInt(p.maxChars);
        buf.writeUtf(p.volcAppId);
        buf.writeUtf(p.volcCluster);
        buf.writeUtf(p.volcWorkflow);
        buf.writeUtf(p.volcResultType);
        buf.writeBoolean(p.volcShowUtterances);
        buf.writeVarInt(p.volcRecvTimeoutSec);
        buf.writeBoolean(p.hasApiKey);
        buf.writeBoolean(p.hasVolcToken);
        buf.writeBoolean(p.secretsEditable);
        buf.writeBoolean(p.configEditable);
    }

    private static ApiConfigSnapshotPacket read(RegistryFriendlyByteBuf buf) {
        return new ApiConfigSnapshotPacket(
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
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readBoolean()
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}