package club.nankai.mc.mamizou.client.task;

import club.nankai.mc.mamizou.network.packet.TaskStageAdvancePacket;

import java.util.ArrayList;
import java.util.List;

/**
 * 轻量客户端缓存：记录最近收到的任务阶段推进事件。
 * 后续 TaskLogScreen 可引用此数据。当前无并发场景（主线程调用），无需同步。
 */
public final class TaskClientCache {

    private static final List<TaskStageUpdate> UPDATES = new ArrayList<>();

    private TaskClientCache() {
    }

    public static void add(TaskStageAdvancePacket pkt) {
        UPDATES.add(new TaskStageUpdate(
                pkt.taskId(),
                pkt.newStageIndex(),
                pkt.completed(),
                pkt.rewardSummary(),
                System.currentTimeMillis()
        ));
        // 可在此添加剪裁策略：例如只保留最近 200 条
        if (UPDATES.size() > 200) {
            UPDATES.removeFirst();
        }
    }

    public static List<TaskStageUpdate> getAll() {
        return List.copyOf(UPDATES);
    }

    public static TaskStageUpdate getLatestFor(String taskId) {
        for (int i = UPDATES.size() - 1; i >= 0; i--) {
            var u = UPDATES.get(i);
            if (u.taskId.equals(taskId)) return u;
        }
        return null;
    }

    public record TaskStageUpdate(String taskId, int newStageIndex, boolean completed, String rewardSummary,
                                  long timestamp) {
    }
}