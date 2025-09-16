package club.nankai.mc.mamizou.task.api;

import net.minecraft.world.entity.player.Player;

/**
 * Base interface for task objectives (kept simple: the server advances
 * progress via an internal counting system in TaskManager).
 * <p>
 * Notes:
 * - This interface does not persist progress directly; progress is stored
 * in PlayerProgressStorage.objectiveProgress.
 * - Complex objectives (e.g. composite conditions) can be extended by
 * adding custom fields in the objective JSON and parsing them into
 * implementation classes in the registry.
 */
public interface TaskObjective {
    String type();

    /**
     * UI progress display (0..1). Default not available (returns 0).
     * Implementations that need it can read from PlayerProgressStorage.
     */
    default float getProgress(Player player) {
        return 0f;
    }

    /**
     * UI-friendly display text, defaults to type().
     */
    default String getDisplayText(Player player) {
        return type();
    }
}