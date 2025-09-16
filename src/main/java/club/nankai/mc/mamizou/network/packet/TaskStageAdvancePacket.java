package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> Client: Notify a single player that a task stage has advanced or the task is completed.
 * newStageIndex: when completed == false this is the advanced stage index; when completed == true this is the final stage count (i.e. task.stages.size()).
 * rewardSummary: if non-empty, may be JSON (stage reward / final reward), otherwise an empty string.
 */
public record TaskStageAdvancePacket(String taskId, int newStageIndex, boolean completed, String rewardSummary)
        implements CustomPacketPayload {

    public static final Type<TaskStageAdvancePacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "task_stage_advance"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TaskStageAdvancePacket> STREAM_CODEC =
            StreamCodec.of(
                    (buf, pkt) -> {
                        buf.writeUtf(pkt.taskId());
                        buf.writeVarInt(pkt.newStageIndex());
                        buf.writeBoolean(pkt.completed());
                        buf.writeUtf(pkt.rewardSummary());
                    },
                    buf -> new TaskStageAdvancePacket(
                            buf.readUtf(),
                            buf.readVarInt(),
                            buf.readBoolean(),
                            buf.readUtf()
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}