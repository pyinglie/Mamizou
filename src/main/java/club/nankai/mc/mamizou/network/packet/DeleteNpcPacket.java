package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DeleteNpcPacket(String npcId) implements CustomPacketPayload {
    public static final Type<DeleteNpcPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "delete_npc"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DeleteNpcPacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> buf.writeUtf(pkt.npcId()),
                    buf -> new DeleteNpcPacket(buf.readUtf()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

