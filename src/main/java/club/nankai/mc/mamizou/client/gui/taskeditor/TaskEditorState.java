package club.nankai.mc.mamizou.client.gui.taskeditor;

import club.nankai.mc.mamizou.storage.TaskStorage;

import java.util.*;

/**
 * Step 5: 支持阶段多目标
 * - StageState.objectiveModels List
 * - 读取：优先 StageDef.objectives；为空则用 legacy objective
 * - 写回：objectives 列表；若 size==1 仍保持 legacy objective 填充（TaskStorage.saveAll 会处理）
 */
public final class TaskEditorState {

    private final Map<String, TaskState> tasks = new LinkedHashMap<>();

    private TaskEditorState() {
    }

    public static TaskEditorState build(Collection<TaskStorage.TaskDef> defs) {
        TaskEditorState state = new TaskEditorState();
        if (defs == null) return state;
        for (TaskStorage.TaskDef def : defs) {
            if (def == null || def.id == null || def.id.isBlank()) continue;
            TaskState ts = new TaskState(def);
            ts.finalRewards = RewardModels.parseRewardMap(def.rewards);

            if (def.stages != null) {
                for (TaskStorage.StageDef sdef : def.stages) {
                    if (sdef == null) continue;
                    StageState ss = new StageState(sdef);
                    // objectives
                    if (sdef.objectives != null && !sdef.objectives.isEmpty()) {
                        for (Map<String, Object> m : sdef.objectives) {
                            ss.objectiveModels.add(ObjectiveModels.parse(m));
                        }
                    } else {
                        // fallback legacy
                        ss.objectiveModels.add(ObjectiveModels.parse(sdef.objective));
                    }
                    ss.stageRewards = RewardModels.parseRewardMap(sdef.reward);
                    ts.stages.add(ss);
                }
            }
            state.tasks.put(def.id, ts);
        }
        return state;
    }

    public TaskState get(String taskId) {
        return tasks.get(taskId);
    }

    public Collection<TaskState> all() {
        return tasks.values();
    }

    public void writeBackToDefs() {
        for (TaskState ts : tasks.values()) {
            if (ts.finalRewards != null) {
                ts.def.rewards = RewardModels.toRewardMap(ts.finalRewards);
            }
            for (StageState ss : ts.stages) {
                // objectives
                ss.def.objectives = new ArrayList<>();
                for (ObjectiveModels.ObjectiveModel om : ss.objectiveModels) {
                    ss.def.objectives.add(om.toMap());
                }
                // legacy field：留给 TaskStorage.saveAll 决定如何处理
                if (ss.objectiveModels.size() == 1) {
                    ss.def.objective = ss.objectiveModels.getFirst().toMap();
                } else {
                    ss.def.objective = new LinkedHashMap<>();
                }

                if (ss.stageRewards != null) {
                    ss.def.reward = RewardModels.toRewardMap(ss.stageRewards);
                }
            }
        }
    }

    public static final class TaskState {
        public final TaskStorage.TaskDef def;
        public final List<StageState> stages = new ArrayList<>();
        public List<RewardModels.RewardEntry> finalRewards;

        TaskState(TaskStorage.TaskDef def) {
            this.def = def;
        }
    }

    public static final class StageState {
        public final TaskStorage.StageDef def;
        public final List<ObjectiveModels.ObjectiveModel> objectiveModels = new ArrayList<>();
        public List<RewardModels.RewardEntry> stageRewards;

        StageState(TaskStorage.StageDef def) {
            this.def = def;
        }
    }
}