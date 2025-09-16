package club.nankai.mc.mamizou.task.model;

import java.util.List;

/**
 * Task log snapshot entry (read-only DTO).
 * stageIndex:
 * - active task: current stage index
 * - completed task: equals total number of stages
 * stageDescription:
 * - active task: current stage description
 * - completed task: "(completed)"
 */
public record TaskLogEntry(
        String taskId,
        String title,
        int stageIndex,
        String stageDescription,
        List<String> objectivesProgress,
        boolean completed
) {
}