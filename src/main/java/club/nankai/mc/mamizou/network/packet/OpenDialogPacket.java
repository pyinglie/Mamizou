package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public record OpenDialogPacket(String npcId, List<String> tasks) implements CustomPacketPayload {
    public static final Type<OpenDialogPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "open_dialog"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenDialogPacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> {
                        buf.writeUtf(pkt.npcId());
                        buf.writeVarInt(pkt.tasks().size());
                        for (String s : pkt.tasks()) buf.writeUtf(s);
                    },
                    buf -> {
                        String id = buf.readUtf();
                        int sz = buf.readVarInt();
                        java.util.List<String> list = new java.util.ArrayList<>(sz);
                        for (int i = 0; i < sz; i++) list.add(buf.readUtf());
                        return new OpenDialogPacket(id, list);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
