package club.nankai.mc.mamizou.task.objective;

import club.nankai.mc.mamizou.task.api.TaskObjective;

/**
 * Objective counting dialogue interactions.
 * npcId: if null, any NPC (usually specified in current logic)
 * times: number of required interactions (TaskManager ensures >=1)
 */
public class DialogueObjective implements TaskObjective {
    public String npcId;
    public int times = 1;

    public DialogueObjective() {
    }

    public DialogueObjective(String npcId, int times) {
        this.npcId = npcId;
        this.times = times;
    }

    @Override
    public String type() {
        return "dialogue";
    }
}