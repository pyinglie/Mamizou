package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> Client: push updated available task labels for a dialog NPC.
 */
public record TaskListUpdatePacket(String npcId, List<String> tasks) implements CustomPacketPayload {
    public static final Type<TaskListUpdatePacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "task_list_update"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TaskListUpdatePacket> STREAM_CODEC = StreamCodec.of(
            (buf, pkt) -> {
                buf.writeUtf(pkt.npcId());
                buf.writeVarInt(pkt.tasks().size());
                for (String s : pkt.tasks()) buf.writeUtf(s);
            },
            buf -> {
                String id = buf.readUtf();
                int size = buf.readVarInt();
                List<String> list = new ArrayList<>(size);
                for (int i = 0; i < size; i++) list.add(buf.readUtf());
                return new TaskListUpdatePacket(id, list);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

