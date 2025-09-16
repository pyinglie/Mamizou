package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * Client -> Server: player sends an input message to an NPC.
 * - requestId: client-generated incremental request id; used to match AIResponsePacket and to ignore
 * out-of-order / cancelled responses.
 * <p>
 * Phase 0 notes:
 * - The server ignores the provided player field and uses ctx.player().getUUID() to prevent spoofing.
 * (Field retained for backward compatibility with older client protocols.)
 */
public record PlayerInputPacket(String npcId, UUID player, String message, int requestId)
        implements CustomPacketPayload {

    public static final Type<PlayerInputPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "player_input"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerInputPacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> {
                        buf.writeUtf(pkt.npcId());
                        buf.writeUUID(pkt.player());
                        buf.writeUtf(pkt.message());
                        buf.writeVarInt(pkt.requestId());
                    },
                    buf -> new PlayerInputPacket(
                            buf.readUtf(),
                            buf.readUUID(),
                            buf.readUtf(),
                            buf.readVarInt()
                    ));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}