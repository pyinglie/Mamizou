package club.nankai.mc.mamizou.task.objective;

import club.nankai.mc.mamizou.task.api.TaskObjective;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Objective for collecting items.
 * requirements: itemId -> required quantity
 */
public class CollectObjective implements TaskObjective {
    public final Map<String, Integer> requirements = new LinkedHashMap<>();

    public void addRequirement(String itemId, int count) {
        requirements.put(itemId, count);
    }

    @Override
    public String type() {
        return "collect";
    }
}