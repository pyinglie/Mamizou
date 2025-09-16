package club.nankai.mc.mamizou.storage;

import club.nankai.mc.mamizou.util.ConfigPaths;
import club.nankai.mc.mamizou.util.Log;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Raw storage DTOs (as edited by TaskEditorScreen) + load/save logic.
 * Multi-objective (Step 5):
 * - StageDef.objective  -> deprecated single map (still read)
 * - StageDef.objectives -> added List<Map<String,Object>>
 * - Compatibility: when loading, if objectives is empty but legacy objective
 * has content, convert it into a single-element list
 * - When saving: if objectives.size()==1 keep writing legacy objective to
 * preserve backward compatibility; if >1 write an empty legacy objective {}
 */
public final class TaskStorage {

    private static Map<String, TaskDef> CACHE;
    private static boolean DIRTY;

    private TaskStorage() {
    }

    public static synchronized Map<String, TaskDef> loadAll() {
        if (CACHE != null && !DIRTY) return CACHE;
        Path path = ConfigPaths.tasks();
        LinkedHashMap<String, TaskDef> map = new LinkedHashMap<>();
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path)) {
                TaskDef[] arr = JsonUtils.GSON.fromJson(r, TaskDef[].class);
                if (arr != null) {
                    for (TaskDef def : arr) {
                        if (def != null && def.id != null && !def.id.isBlank()) {
                            // Compatibility conversion: stage objectives
                            if (def.stages != null) {
                                for (StageDef s : def.stages) {
                                    if (s == null) continue;
                                    if ((s.objectives == null || s.objectives.isEmpty())
                                            && s.objective != null
                                            && !s.objective.isEmpty()) {
                                        s.objectives = new ArrayList<>();
                                        s.objectives.add(s.objective);
                                    }
                                    if (s.objectives == null) s.objectives = new ArrayList<>();
                                }
                            }
                            map.put(def.id, def);
                        }
                    }
                }
            } catch (Exception e) {
                Log.warn("TaskStorage.loadAll failed ex={}", e.toString());
            }
        } else {
            saveAll(map.values()); // create empty file
        }
        CACHE = map;
        DIRTY = false;
        return CACHE;
    }

    public static synchronized void invalidate() {
        DIRTY = true;
    }

    public static synchronized void saveAll(Collection<TaskDef> defs) {
        // Preprocessing: write back compatibility legacy objective field
        if (defs != null) {
            for (TaskDef d : defs) {
                if (d == null || d.stages == null) continue;
                for (StageDef s : d.stages) {
                    if (s == null) continue;
                    if (s.objectives == null) s.objectives = new ArrayList<>();
                    if (s.objectives.size() == 1) {
                        // Preserve backward compatibility
                        s.objective = new LinkedHashMap<>(s.objectives.getFirst());
                    } else {
                        // When multiple, clear legacy
                        s.objective = new LinkedHashMap<>();
                    }
                }
            }
        }

        Path path = ConfigPaths.tasks();
        try (Writer w = Files.newBufferedWriter(path)) {
            JsonUtils.GSON.toJson(defs, w);
        } catch (Exception e) {
            Log.warn("TaskStorage.saveAll failed ex={}", e.toString());
        }
        LinkedHashMap<String, TaskDef> map = new LinkedHashMap<>();
        if (defs != null) {
            for (TaskDef d : defs) {
                if (d != null && d.id != null && !d.id.isBlank()) {
                    map.put(d.id, d);
                }
            }
        }
        CACHE = map;
        DIRTY = false;
    }

    public static synchronized void putAndSave(TaskDef def) {
        Map<String, TaskDef> all = loadAll();
        all.put(def.id, def);
        saveAll(all.values());
    }

    public static synchronized void removeAndSave(String id) {
        Map<String, TaskDef> all = loadAll();
        all.remove(id);
        saveAll(all.values());
    }

    public static synchronized TaskDef get(String id) {
        return loadAll().get(id);
    }

    public static final class StageDef {
        public String npc;
        public String display;
        public String response;
        @Deprecated
        public Map<String, Object> objective = new LinkedHashMap<>();              // legacy single objective
        public List<Map<String, Object>> objectives = new ArrayList<>();           // new multi-objective
        public Map<String, Object> reward = new LinkedHashMap<>();
        public boolean requires_multiple_interactions = false;
    }

    public static final class TaskDef {
        public String id;
        public String display;
        public List<String> prerequisites = new ArrayList<>();
        public boolean isMultiNPC = false;
        public Map<String, Object> rewards = new LinkedHashMap<>();
        public List<StageDef> stages = new ArrayList<>();
    }
}