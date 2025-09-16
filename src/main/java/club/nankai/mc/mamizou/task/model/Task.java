package club.nankai.mc.mamizou.task.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runtime task definition (converted from TaskStorage.TaskDef).
 * Notes:
 * - stages order represents the stage flow.
 * - rewards are the final completion rewards (stage-level rewards are in TaskStage.reward).
 */
public class Task {
    public String id;
    public String title;              // display name
    public String description;        // (optional) reserved / unused
    public List<String> prerequisites = new ArrayList<>();
    public List<TaskStage> stages = new ArrayList<>();
    public Map<String, Object> rewards = new LinkedHashMap<>();
    public boolean isMultiNPC = false;
}