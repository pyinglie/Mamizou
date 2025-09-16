package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> Server: Request a snapshot of the task log
 */
public record RequestTaskLogPacket() implements CustomPacketPayload {
    public static final Type<RequestTaskLogPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "request_task_log"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RequestTaskLogPacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> {
            }, buf -> new RequestTaskLogPacket());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}