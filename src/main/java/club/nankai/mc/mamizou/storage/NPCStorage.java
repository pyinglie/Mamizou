package club.nankai.mc.mamizou.storage;

import club.nankai.mc.mamizou.skin.SkinData;
import club.nankai.mc.mamizou.util.ConfigPaths;
import club.nankai.mc.mamizou.util.Log;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * NPC definition storage (server: persisted; client: in-memory only).
 * Additions:
 * - applyServerUpdate: called on client when receiving server broadcast NPC changes (does not write local file)
 * - build: convenience constructor (used for network packet conversion)
 * - clientRemove: client removes cache entry immediately when receiving delete broadcast
 */
public final class NPCStorage {
    private static Map<String, NPCDef> CACHE;        // id -> def
    private static boolean DIRTY = false;

    private NPCStorage() {
    }

    public static synchronized Map<String, NPCDef> loadAll() {
        if (CACHE != null && !DIRTY) return CACHE;
        Path path = ConfigPaths.npcs();
        Map<String, NPCDef> map = new HashMap<>();
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path)) {
                NPCDef[] arr = JsonUtils.GSON.fromJson(r, NPCDef[].class);
                if (arr != null) for (NPCDef d : arr) if (d != null && d.id != null) map.put(d.id, d);
            } catch (Exception e) {
                Log.error("NPCStorage.loadAll failed: {}", e.toString());
            }
        }
        CACHE = map;
        DIRTY = false;
        return CACHE;
    }

    public static synchronized NPCDef get(String id) {
        if (id == null) return null;
        loadAll();
        return CACHE.get(id);
    }

    public static synchronized void putAndSave(NPCDef def) {
        if (def == null || def.id == null) return;
        Map<String, NPCDef> map = loadAll();
        map.put(def.id, def);
        saveAll(map.values());
    }

    public static synchronized void removeAndSave(String id) {
        if (id == null) return;
        var map = loadAll();
        map.remove(id);
        saveAll(map.values());
    }

    public static synchronized void saveAll(Collection<NPCDef> all) {
        Path path = ConfigPaths.npcs();
        try (Writer w = Files.newBufferedWriter(path)) {
            JsonUtils.GSON.toJson(all, w);
        } catch (Exception e) {
            Log.error("NPCStorage.saveAll failed: {}", e.toString());
        }
        CACHE = new HashMap<>();
        if (all != null) for (NPCDef d : all) if (d != null && d.id != null) CACHE.put(d.id, d);
        DIRTY = false;
    }

    public static synchronized void invalidate() {
        DIRTY = true;
    }

    // -------- Client side only --------
    public static synchronized void applyServerUpdate(NPCDef def) {
        if (def == null || def.id == null) return;
        loadAll(); // ensure cache
        CACHE.put(def.id, def);
    }

    public static synchronized void clientRemove(String id) {
        if (id == null) return;
        loadAll();
        CACHE.remove(id);
    }

    public static NPCDef build(String id,
                               String name,
                               SkinData.SourceType srcType,
                               String skinValue,
                               SkinData.ModelType modelType,
                               String prompt,
                               List<String> tasks) {
        NPCDef d = new NPCDef();
        d.id = id;
        d.name = name;
        d.skin = new SkinData(srcType, skinValue, modelType);
        d.systemPrompt = prompt;
        d.associatedTasks.clear();
        if (tasks != null) d.associatedTasks.addAll(tasks);
        return d;
    }

    public static final class NPCDef {
        public String id;
        public String name = "NPC";
        public SkinData skin = new SkinData(SkinData.SourceType.PLAYER_NAME, "Steve", SkinData.ModelType.STEVE);
        public String systemPrompt = "You are a helpful NPC in Minecraft. Keep responses short.";
        public List<String> associatedTasks = new ArrayList<>();
    }
}