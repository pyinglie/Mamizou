package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> Server: request the current API configuration (safe snapshot without secrets)
 */
public record RequestApiConfigPacket() implements CustomPacketPayload {
    public static final Type<RequestApiConfigPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "request_api_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RequestApiConfigPacket> STREAM_CODEC =
            StreamCodec.of((buf, p) -> {
            }, buf -> new RequestApiConfigPacket());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}