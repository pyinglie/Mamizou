package club.nankai.mc.mamizou.task.runtime;

import club.nankai.mc.mamizou.task.api.TaskObjective;
import club.nankai.mc.mamizou.task.objective.CollectObjective;
import club.nankai.mc.mamizou.task.objective.DialogueObjective;
import club.nankai.mc.mamizou.task.objective.KillObjective;

import java.util.*;
import java.util.function.Function;

/**
 * Registry for task objective parsers:
 * - Supports parsing JSON(Map) -> TaskObjective instances
 * - Allows external modules to register custom types
 * <p>
 * Registration rules:
 * - key: objective.type string
 * - value: parser (Map<String,Object> -> TaskObjective)
 */
public final class TaskObjectiveRegistry {
    private static final Map<String, Function<Map<String, Object>, TaskObjective>> PARSERS = new HashMap<>();

    private TaskObjectiveRegistry() {
    }

    public static void register(String type, Function<Map<String, Object>, TaskObjective> parser) {
        PARSERS.put(type.toLowerCase(Locale.ROOT), parser);
    }

    public static TaskObjective parse(Map<String, Object> map) {
        if (map == null) return null;
        Object t = map.get("type");
        if (!(t instanceof String ts)) return null;
        Function<Map<String, Object>, TaskObjective> f = PARSERS.get(ts.toLowerCase(Locale.ROOT));
        if (f == null) return null;
        try {
            return f.apply(map);
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * Register the three built-in objective types.
     */
    public static void registerBuiltins() {
        if (!PARSERS.isEmpty()) return; // avoid duplicate registration
        // dialogue
        register("dialogue", map -> {
            String npc = null;
            Object npcO = map.get("npc");
            if (npcO instanceof String s) npc = s;
            Object npcIdO = map.get("npc_id");
            if (npc == null && npcIdO instanceof String s2) npc = s2;
            int times = 1;
            Object to = map.get("times");
            if (to instanceof Number n) times = n.intValue();
            return new DialogueObjective(npc, times);
        });

        // kill
        register("kill", map -> {
            String target = Objects.toString(map.get("target"), "minecraft:zombie");
            int count = 1;
            Object co = map.get("count");
            if (co instanceof Number n) count = n.intValue();
            return new KillObjective(target, count);
        });

        // collect
        register("collect", map -> {
            CollectObjective co = new CollectObjective();
            Object itemsObj = map.get("items");
            if (itemsObj instanceof List<?> list) {
                for (Object entry : list) {
                    if (entry instanceof Map<?, ?> rawEntry) {
                        @SuppressWarnings("unchecked") Map<String, Object> em = (Map<String, Object>) rawEntry;
                        String itemId = Objects.toString(em.get("item"), "minecraft:stone");
                        int count = 1;
                        Object cnt = em.get("count");
                        if (cnt instanceof Number n) count = n.intValue();
                        co.addRequirement(itemId, count);
                    }
                }
            } else {
                String itemId = Objects.toString(map.get("item"), "minecraft:stone");
                int count = 1;
                Object cnt = map.get("count");
                if (cnt instanceof Number n) count = n.intValue();
                co.addRequirement(itemId, count);
            }
            return co;
        });
    }
}