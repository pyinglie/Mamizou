package club.nankai.mc.mamizou.task.runtime;

import club.nankai.mc.mamizou.entity.NPCEntity;
import club.nankai.mc.mamizou.network.packet.TaskStageAdvancePacket;
import club.nankai.mc.mamizou.storage.JsonUtils;
import club.nankai.mc.mamizou.storage.PlayerProgressStorage;
import club.nankai.mc.mamizou.storage.TaskStorage;
import club.nankai.mc.mamizou.task.api.TaskObjective;
import club.nankai.mc.mamizou.task.model.Task;
import club.nankai.mc.mamizou.task.model.TaskStage;
import club.nankai.mc.mamizou.task.objective.CollectObjective;
import club.nankai.mc.mamizou.task.objective.DialogueObjective;
import club.nankai.mc.mamizou.task.objective.KillObjective;
import club.nankai.mc.mamizou.util.Log;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TaskManager (multi-objective version)
 * <p>
 * NOTE: Added missing convenience wrapper:
 * public List<Task> getAvailableTasks(ServerPlayer player, NPCEntity npc)
 * to restore compatibility with existing NPCEntity code that still calls
 * TaskManager.get().getAvailableTasks(player, npc).
 * <p>
 * If you later refactor NPCEntity to call getAvailableTasksForNpc directly,
 * you may keep or remove this wrapper; it's harmless.
 */
public final class TaskManager {
    private static final TaskManager INSTANCE = new TaskManager();
    private final Map<String, Task> runtime = new ConcurrentHashMap<>();
    private Map<String, TaskStorage.TaskDef> raw = new LinkedHashMap<>();

    private TaskManager() {
        TaskObjectiveRegistry.registerBuiltins();
        DialogueTaskBridge.init();
    }

    public static TaskManager get() {
        return INSTANCE;
    }

    /* ====================== Load / Build ====================== */

    public void reload() {
        raw = TaskStorage.loadAll();
        runtime.clear();

        for (Map.Entry<String, TaskStorage.TaskDef> entry : raw.entrySet()) {
            String keyId = entry.getKey();
            TaskStorage.TaskDef def = entry.getValue();
            if (def == null) continue;
            if (def.id == null || def.id.isBlank()) def.id = keyId;
            if (def.id == null || def.id.isBlank()) {
                Log.warn("Skip task because id still null after fallback key={}", keyId);
                continue;
            }
            Task rt = buildRuntime(def);
            if (rt != null && rt.id != null) runtime.put(rt.id, rt);
        }
        Log.info("TaskManager.reload loaded {} tasks (runtime={})", raw.size(), runtime.size());
    }

    public Collection<Task> allTasks() {
        return runtime.values();
    }

    public Task getTask(String id) {
        return runtime.get(id);
    }

    private Task buildRuntime(TaskStorage.TaskDef def) {
        if (def == null || def.id == null) return null;
        Task t = new Task();
        t.id = def.id;
        t.title = def.display;
        t.prerequisites = def.prerequisites == null ? List.of() : new ArrayList<>(def.prerequisites);
        t.rewards = def.rewards == null ? new LinkedHashMap<>() : new LinkedHashMap<>(def.rewards);
        t.isMultiNPC = def.isMultiNPC;

        int idx = 0;
        if (def.stages != null) {
            for (TaskStorage.StageDef sdef : def.stages) {
                if (sdef == null) continue;
                TaskStage st = new TaskStage();
                st.index = idx++;
                st.description = sdef.display == null ? "" : sdef.display;
                st.npcId = sdef.npc;
                st.response = sdef.response == null ? "" : sdef.response;
                st.requiresMultipleInteractions = sdef.requires_multiple_interactions;
                st.reward = sdef.reward == null ? new LinkedHashMap<>() : new LinkedHashMap<>(sdef.reward);

                // Multi objectives (new)
                List<Map<String, Object>> rawObjs;
                if (sdef.objectives != null && !sdef.objectives.isEmpty()) {
                    rawObjs = sdef.objectives;
                } else if (sdef.objective != null && !sdef.objective.isEmpty()) {
                    rawObjs = List.of(sdef.objective);
                } else {
                    rawObjs = List.of();
                }
                for (Map<String, Object> om : rawObjs) {
                    TaskObjective obj = TaskObjectiveRegistry.parse(om);
                    if (obj != null) st.objectives.add(obj);
                }

                // Enforce multi-interaction dialogue minimum
                if (st.requiresMultipleInteractions) {
                    for (TaskObjective obj : st.objectives) {
                        if (obj instanceof DialogueObjective dobj && dobj.times <= 1) {
                            dobj.times = 2;
                        }
                    }
                }
                t.stages.add(st);
            }
        }
        return t;
    }

    /* ====================== External progression hooks ====================== */

    public void onDialogueInteraction(ServerPlayer player, String npcId) {
        var data = PlayerProgressStorage.get(player);
        for (Task task : runtime.values()) {
            int stageIdx = PlayerProgressStorage.getStageIndex(data, task.id);
            if (stageIdx >= task.stages.size()) continue;
            TaskStage st = task.stages.get(stageIdx);

            if (st.npcId != null && !Objects.equals(st.npcId, npcId)) continue;

            boolean changed = false;
            for (TaskObjective obj : st.objectives) {
                if (obj instanceof DialogueObjective dobj) {
                    if (!dialogueMatches(dobj, st, npcId)) continue;
                    String key = "dialogue:" + dialogueTargetKey(dobj, st);
                    incrementObjectiveCount(data, task.id, st.index, key, 1);
                    changed = true;
                }
            }
            if (changed && isStageCompleted(data, task, st)) {
                advanceStage(player, data, task, st);
            }
        }
        PlayerProgressStorage.save(player.getUUID());
    }

    public void onEntityKilled(ServerPlayer player, EntityType<?> type) {
        var data = PlayerProgressStorage.get(player);
        for (Task task : runtime.values()) {
            int stageIdx = PlayerProgressStorage.getStageIndex(data, task.id);
            if (stageIdx >= task.stages.size()) continue;
            TaskStage st = task.stages.get(stageIdx);
            boolean changed = false;
            for (TaskObjective obj : st.objectives) {
                if (obj instanceof KillObjective k && k.matches(type)) {
                    incrementObjectiveCount(data, task.id, st.index, "kill:" + k.targetEntityId, 1);
                    changed = true;
                }
            }
            if (changed && isStageCompleted(data, task, st)) {
                advanceStage(player, data, task, st);
            }
        }
        PlayerProgressStorage.save(player.getUUID());
    }

    public void onInventoryChange(ServerPlayer player) {
        var data = PlayerProgressStorage.get(player);
        for (Task task : runtime.values()) {
            int stageIdx = PlayerProgressStorage.getStageIndex(data, task.id);
            if (stageIdx >= task.stages.size()) continue;
            TaskStage st = task.stages.get(stageIdx);
            boolean changed = false;
            for (TaskObjective obj : st.objectives) {
                if (obj instanceof CollectObjective cobj) {
                    for (Map.Entry<String, Integer> req : cobj.requirements.entrySet()) {
                        int have = countItem(player, req.getKey());
                        setObjectiveCount(data, task.id, st.index,
                                "collect:" + req.getKey(), Math.min(have, req.getValue()));
                    }
                    changed = true;
                }
            }
            if (changed && isStageCompleted(data, task, st)) {
                advanceStage(player, data, task, st);
            }
        }
        PlayerProgressStorage.save(player.getUUID());
    }

    /* ====================== Availability ====================== */

    // ADDED wrapper for legacy call sites (e.g. NPCEntity)
    public List<Task> getAvailableTasks(ServerPlayer player, NPCEntity npc) {
        return getAvailableTasksForNpc(player, npc == null ? null : npc.getNpcId());
    }

    public List<Task> getAvailableTasksForNpc(ServerPlayer player, String npcId) {
        var data = PlayerProgressStorage.get(player);
        List<Task> result = new ArrayList<>();
        for (Task t : runtime.values()) {
            if (canStartForNpcId(data, t, npcId)) result.add(t);
        }
        return result;
    }

    public ValidationResult validateTaskStart(ServerPlayer player, String taskId, String npcId) {
        if (taskId == null || taskId.isBlank()) {
            return new ValidationResult(false, "Task id missing");
        }
        Task task = runtime.get(taskId);
        if (task == null) return new ValidationResult(false, "Task not found");
        var data = PlayerProgressStorage.get(player);
        if (data.completedTasks.contains(task.id)) return new ValidationResult(false, "Task already completed");
        if (data.activeStages.containsKey(task.id)) return new ValidationResult(false, "Task already active");
        if (task.stages.isEmpty()) return new ValidationResult(false, "Task has no stages");
        TaskStage first = task.stages.getFirst();
        if (first.npcId != null && !Objects.equals(first.npcId, npcId)) {
            return new ValidationResult(false, "First stage NPC mismatch");
        }
        List<String> missing = new ArrayList<>();
        for (String pre : task.prerequisites) if (!data.completedTasks.contains(pre)) missing.add(pre);
        if (!missing.isEmpty())
            return new ValidationResult(false, "Missing prerequisites: " + String.join(", ", missing));
        return new ValidationResult(true, "");
    }

    private boolean canStartForNpcId(PlayerProgressStorage.Data data, Task task, String npcId) {
        if (task == null || task.id == null) return false;
        if (data.completedTasks.contains(task.id)) return false;
        if (data.activeStages.containsKey(task.id)) return false;
        for (String pre : task.prerequisites) if (!data.completedTasks.contains(pre)) return false;
        if (task.stages.isEmpty()) return false;
        TaskStage first = task.stages.get(0);
        return first.npcId == null || Objects.equals(first.npcId, npcId);
    }

    private boolean isStageCompleted(PlayerProgressStorage.Data data, Task task, TaskStage st) {
        for (TaskObjective obj : st.objectives) {
            if (obj instanceof DialogueObjective dobj) {
                String targetKey = dialogueTargetKey(dobj, st);
                int need = Math.max(1, dobj.times);
                int have = getObjectiveCount(data, task.id, st.index, "dialogue:" + targetKey);
                if (have < need) return false;
            } else if (obj instanceof KillObjective k) {
                int have = getObjectiveCount(data, task.id, st.index, "kill:" + k.targetEntityId);
                if (have < k.count) return false;
            } else if (obj instanceof CollectObjective c) {
                for (Map.Entry<String, Integer> req : c.requirements.entrySet()) {
                    int have = getObjectiveCount(data, task.id, st.index, "collect:" + req.getKey());
                    if (have < req.getValue()) return false;
                }
            }
        }
        return true;
    }

    /* ====================== Stage completion ====================== */

    private void advanceStage(ServerPlayer player, PlayerProgressStorage.Data data, Task task, TaskStage st) {
        giveReward(player, st.reward);
        String stageRewardJson = (st.reward != null && !st.reward.isEmpty()) ? JsonUtils.GSON.toJson(st.reward) : "";

        int next = st.index + 1;
        if (next >= task.stages.size()) {
            completeTask(player, data, task);
        } else {
            PlayerProgressStorage.setStageIndex(data, task.id, next);
            PlayerProgressStorage.clearObjectiveProgress(data, task.id, st.index);
            TaskStage nextStage = task.stages.get(next);
            PacketDistributor.sendToPlayer(player, new TaskStageAdvancePacket(
                    task.id,
                    next,
                    false,
                    stageRewardJson
            ));
            if (nextStage.response != null && !nextStage.response.isBlank()) {
                player.sendSystemMessage(Component.literal("[Task] " + nextStage.response));
            }
        }
    }

    private void completeTask(ServerPlayer player, PlayerProgressStorage.Data data, Task task) {
        giveReward(player, task.rewards);
        data.completedTasks.add(task.id);
        PlayerProgressStorage.setStageIndex(data, task.id, task.stages.size());

        String finalRewardJson = (task.rewards != null && !task.rewards.isEmpty())
                ? JsonUtils.GSON.toJson(task.rewards)
                : "";

        PacketDistributor.sendToPlayer(player, new TaskStageAdvancePacket(
                task.id,
                task.stages.size(),
                true,
                finalRewardJson
        ));
    }

    private boolean dialogueMatches(DialogueObjective dobj, TaskStage st, String npcId) {
        if (dobj.npcId != null) return Objects.equals(dobj.npcId, npcId);
        if (st.npcId != null) return Objects.equals(st.npcId, npcId);
        return true;
    }

    /* ====================== Dialogue helpers ====================== */

    private String dialogueTargetKey(DialogueObjective dobj, TaskStage st) {
        if (dobj.npcId != null && !dobj.npcId.isBlank()) return dobj.npcId;
        if (st.npcId != null && !st.npcId.isBlank()) return st.npcId;
        return "*";
    }

    private void giveReward(ServerPlayer player, Map<String, Object> reward) {
        if (reward == null || reward.isEmpty() || player == null) return;

        String type = Objects.toString(reward.get("type"), "").toLowerCase(Locale.ROOT);
        switch (type) {
            case "item" -> {
                String itemId = Objects.toString(reward.get("item"), "minecraft:stone");
                int count = 1;
                Object c = reward.get("count");
                if (c instanceof Number n) count = n.intValue();
                var rl = ResourceLocation.tryParse(itemId);
                if (rl != null) {
                    var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(rl);
                    if (item != Items.AIR) {
                        int remaining = count;
                        while (remaining > 0) {
                            int stackSize = Math.min(remaining, new ItemStack(item).getMaxStackSize());
                            ItemStack stack = new ItemStack(item, stackSize);
                            player.addItem(stack);
                            remaining -= stackSize;
                        }
                    }
                }
            }
            case "xp" -> {
                int amount = 0;
                Object v = reward.get("value");
                if (v instanceof Number n) amount = n.intValue();
                if (amount > 0) player.giveExperiencePoints(amount);
            }
            case "command" -> {
                Object cmdObj = reward.get("cmd");
                if (!(cmdObj instanceof String rawCmd) || rawCmd.isBlank()) break;
                String cmd = rawCmd.trim();
                if (cmd.startsWith("/")) cmd = cmd.substring(1).trim();
                if (cmd.isEmpty()) break;
                cmd = cmd.replace("{player}", player.getGameProfile().getName());
                String lower = " " + cmd.toLowerCase(Locale.ROOT) + " ";
                String[] banned = {" op ", "deop", " stop", " reload", " whitelist", " ban", " pardon", " kick"};
                for (String b : banned) if (lower.contains(b)) return;
                var server = player.getServer();
                if (server == null) return;
                boolean asPlayer = false;
                Object ap = reward.get("as_player");
                if (ap instanceof Boolean b) asPlayer = b;
                try {
                    if (asPlayer) server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), cmd);
                    else server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), cmd);
                } catch (Exception ignored) {
                }
            }
            default -> {
            }
        }
    }

    /* ====================== Rewards ====================== */

    private int countItem(ServerPlayer player, String itemId) {
        ResourceLocation rl = ResourceLocation.tryParse(itemId);
        if (rl == null) return 0;
        int total = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.isEmpty()) continue;
            if (stack.getItem().builtInRegistryHolder().key().location().equals(rl)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /* ====================== Progress helpers ====================== */

    private void incrementObjectiveCount(PlayerProgressStorage.Data data, String taskId, int stageIdx, String key, int delta) {
        Map<String, Integer> map = PlayerProgressStorage.getObjectiveProgress(data, taskId, stageIdx);
        map.put(key, map.getOrDefault(key, 0) + delta);
    }

    private void setObjectiveCount(PlayerProgressStorage.Data data, String taskId, int stageIdx, String key, int value) {
        Map<String, Integer> map = PlayerProgressStorage.getObjectiveProgress(data, taskId, stageIdx);
        map.put(key, value);
    }

    private int getObjectiveCount(PlayerProgressStorage.Data data, String taskId, int stageIdx, String key) {
        Map<String, Integer> map = PlayerProgressStorage.getObjectiveProgress(data, taskId, stageIdx);
        return map.getOrDefault(key, 0);
    }

    public record ValidationResult(boolean ok, String reason) {
    }
}