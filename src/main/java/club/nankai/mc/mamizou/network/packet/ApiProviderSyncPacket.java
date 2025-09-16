package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> Client: sync the currently configured Provider (used by clients to decide whether to enable streaming voice)
 */
public record ApiProviderSyncPacket(String providerName) implements CustomPacketPayload {
    public static final Type<ApiProviderSyncPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "api_provider_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ApiProviderSyncPacket> STREAM_CODEC =
            StreamCodec.of((buf, p) -> buf.writeUtf(p.providerName()),
                    buf -> new ApiProviderSyncPacket(buf.readUtf()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}