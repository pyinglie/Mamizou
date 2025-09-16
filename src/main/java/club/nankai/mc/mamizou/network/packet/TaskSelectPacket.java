package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> Server: player selected a task on an NPC dialog screen.
 * Server side should validate task availability and transition dialog into task mode.
 */
public record TaskSelectPacket(String npcId, String taskId) implements CustomPacketPayload {
    public static final Type<TaskSelectPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "task_select"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TaskSelectPacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> {
                        buf.writeUtf(pkt.npcId());
                        buf.writeUtf(pkt.taskId());
                    },
                    buf -> new TaskSelectPacket(buf.readUtf(), buf.readUtf())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

