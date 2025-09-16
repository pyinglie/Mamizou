package club.nankai.mc.mamizou.task.objective;

import club.nankai.mc.mamizou.task.api.TaskObjective;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

/**
 * Objective for killing a specified entity type a certain number of times.
 */
public class KillObjective implements TaskObjective {
    public final String targetEntityId;
    public final int count;

    public KillObjective(String targetEntityId, int count) {
        this.targetEntityId = targetEntityId;
        this.count = count;
    }

    @Override
    public String type() {
        return "kill";
    }

    public boolean matches(EntityType<?> type) {
        ResourceLocation rl = EntityType.getKey(type);
        return rl != null && rl.toString().equals(targetEntityId);
    }
}