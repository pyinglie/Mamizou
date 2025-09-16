package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import club.nankai.mc.mamizou.task.model.TaskLogEntry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> Client: Return a snapshot of the task log (active + completed)
 */
public record TaskLogSnapshotPacket(List<TaskLogEntry> entries) implements CustomPacketPayload {
    public static final Type<TaskLogSnapshotPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "task_log_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TaskLogSnapshotPacket> STREAM_CODEC =
            StreamCodec.of(TaskLogSnapshotPacket::write, TaskLogSnapshotPacket::read);

    private static void write(RegistryFriendlyByteBuf buf, TaskLogSnapshotPacket pkt) {
        List<TaskLogEntry> list = pkt.entries();
        buf.writeVarInt(list.size());
        for (TaskLogEntry e : list) {
            buf.writeUtf(e.taskId());
            buf.writeUtf(e.title() == null ? "" : e.title());
            buf.writeVarInt(e.stageIndex());
            buf.writeUtf(e.stageDescription() == null ? "" : e.stageDescription());
            // objectives
            buf.writeVarInt(e.objectivesProgress().size());
            for (String s : e.objectivesProgress()) buf.writeUtf(s);
            buf.writeBoolean(e.completed());
        }
    }

    private static TaskLogSnapshotPacket read(RegistryFriendlyByteBuf buf) {
        int n = buf.readVarInt();
        List<TaskLogEntry> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            String taskId = buf.readUtf();
            String title = buf.readUtf();
            int stageIdx = buf.readVarInt();
            String stageDesc = buf.readUtf();
            int m = buf.readVarInt();
            List<String> obj = new ArrayList<>(m);
            for (int j = 0; j < m; j++) obj.add(buf.readUtf());
            boolean completed = buf.readBoolean();
            list.add(new TaskLogEntry(taskId, title, stageIdx, stageDesc, obj, completed));
        }
        return new TaskLogSnapshotPacket(list);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}