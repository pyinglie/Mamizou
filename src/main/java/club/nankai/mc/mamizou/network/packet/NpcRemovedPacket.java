package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> Client: notify that an NPC (npcId) has been removed.
 * Uses:
 * - instruct client to remove cached NPC definitions
 * - invalidate related skin caches
 * - close any open edit/dialog UI related to the NPC (the client UI may decide how to handle this)
 * <p>
 * Protocol compatibility: adding this channel requires bumping PROTOCOL_VERSION (currently v5).
 */
public record NpcRemovedPacket(String npcId) implements CustomPacketPayload {

    public static final Type<NpcRemovedPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "npc_removed"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NpcRemovedPacket> STREAM_CODEC =
            StreamCodec.of((buf, p) -> buf.writeUtf(p.npcId()),
                    buf -> new NpcRemovedPacket(buf.readUtf()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}