package club.nankai.mc.mamizou.task.model;

import club.nankai.mc.mamizou.task.api.TaskObjective;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Single stage data.
 * requiresMultipleInteractions: if true and contains a DialogueObjective,
 * at least two interactions are required.
 * response: prompt text shown to the player when this stage starts (after the
 * player enters this stage).
 */
public class TaskStage {
    public int index;
    public String description = "";
    public String npcId;                      // NPC bound to the stage (may be null to allow any NPC to trigger dialogue objectives)
    public String response = "";              // New: stage prompt/response text
    public List<TaskObjective> objectives = new ArrayList<>();
    public Map<String, Object> reward = new LinkedHashMap<>();
    public boolean requiresMultipleInteractions = false;
}