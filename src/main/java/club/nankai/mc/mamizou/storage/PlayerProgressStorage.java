package club.nankai.mc.mamizou.storage;

import club.nankai.mc.mamizou.util.ConfigPaths;
import com.google.gson.reflect.TypeToken;
import net.minecraft.server.level.ServerPlayer;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Stores per-player task progress.
 * JSON structure kept intentionally simple / flexible.
 */
public final class PlayerProgressStorage {
    private static final Map<UUID, Data> CACHE = new HashMap<>();
    private static final Type DATA_TYPE = new TypeToken<Data>() {
    }.getType();
    private PlayerProgressStorage() {
    }

    public static Data get(ServerPlayer player) {
        return get(player.getUUID());
    }

    public static synchronized Data get(UUID id) {
        return CACHE.computeIfAbsent(id, PlayerProgressStorage::load);
    }

    public static synchronized void save(UUID id) {
        Data data = CACHE.get(id);
        if (data == null) return;
        Path path = ConfigPaths.playerProgress(id);
        try (Writer w = Files.newBufferedWriter(path)) {
            JsonUtils.GSON.toJson(data, w);
        } catch (Exception ignored) {
        }
    }

    public static synchronized void flushAll() {
        for (UUID id : CACHE.keySet()) save(id);
    }

    private static Data load(UUID id) {
        Path path = ConfigPaths.playerProgress(id);
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path)) {
                Data d = JsonUtils.GSON.fromJson(r, DATA_TYPE);
                if (d != null) return d;
            } catch (Exception ignored) {
            }
        }
        return new Data();
    }

    public static int getStageIndex(Data data, String taskId) {
        return data.activeStages.getOrDefault(taskId, 0);
    }

    public static void setStageIndex(Data data, String taskId, int idx) {
        data.activeStages.put(taskId, idx);
    }

    public static Map<String, Integer> getObjectiveProgress(Data data, String taskId, int stageIdx) {
        String key = stageKey(taskId, stageIdx);
        return data.objectiveProgress.computeIfAbsent(key, k -> new HashMap<>());
    }

    public static void clearObjectiveProgress(Data data, String taskId, int stageIdx) {
        data.objectiveProgress.remove(stageKey(taskId, stageIdx));
    }

    public static String stageKey(String taskId, int stageIdx) {
        return taskId + ":" + stageIdx;
    }

    public static synchronized void startTask(UUID playerId, String taskId) {
        Data d = get(playerId);
        // Only initialize if not already completed or active
        if (d.completedTasks.contains(taskId)) return;
        d.activeStages.putIfAbsent(taskId, 0);
        save(playerId);
    }

    public static final class Data {
        public Set<String> completedTasks = new HashSet<>();
        // taskId -> current stage index
        public Map<String, Integer> activeStages = new HashMap<>();
        // stageKey (taskId:stageIndex) -> objective progress key->value (number counts etc.)
        public Map<String, Map<String, Integer>> objectiveProgress = new HashMap<>();
    }
}
