package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * Client -> Server: notify cancellation of an ongoing AI request.
 * <p>
 * Phase 0 notes:
 * - The server ignores the packet.player() field and uses ctx.player().getUUID() to verify session ownership.
 * - The preserved player field exists only for protocol compatibility and may be removed in a future version
 * (which would require bumping the protocol version).
 */
public record CancelAIRequestPacket(String npcId, UUID player, int requestId) implements CustomPacketPayload {

    public static final Type<CancelAIRequestPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "cancel_ai_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CancelAIRequestPacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> {
                        buf.writeUtf(pkt.npcId());
                        buf.writeUUID(pkt.player());
                        buf.writeVarInt(pkt.requestId());
                    },
                    buf -> new CancelAIRequestPacket(buf.readUtf(), buf.readUUID(), buf.readVarInt())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}