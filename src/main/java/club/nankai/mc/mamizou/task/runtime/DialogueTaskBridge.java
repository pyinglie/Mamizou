package club.nankai.mc.mamizou.task.runtime;

import club.nankai.mc.mamizou.api.internal.AIErrorType;
import club.nankai.mc.mamizou.core.events.GlobalEventBus;
import club.nankai.mc.mamizou.dialogue.events.DialogueResponseReady;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Bridge between the dialogue system and the task system:
 * - Listens for DialogueResponseReady events
 * - Treats a successful AI response (not canceled / no error / not hidden) as a valid dialogue interaction
 * - Calls TaskManager.onDialogueInteraction to advance dialogue-type task objectives
 * <p>
 * Notes:
 * - Responses with hidden=true are considered expired/old results and do not advance tasks
 * - If you want to count a player message submission as an interaction instead, listen to the
 * DialogueRequestSubmitted event instead
 */
final class DialogueTaskBridge {
    private static volatile boolean INIT = false;

    private DialogueTaskBridge() {
    }

    static void init() {
        if (INIT) return;
        synchronized (DialogueTaskBridge.class) {
            if (INIT) return;
            GlobalEventBus.register(DialogueResponseReady.class, DialogueTaskBridge::onDialogueResponse);
            INIT = true;
        }
    }

    private static void onDialogueResponse(DialogueResponseReady ev) {
        if (ev.canceled()) return;
        if (ev.hidden()) return;
        if (ev.errorType() != AIErrorType.NONE) return;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        ServerPlayer sp = server.getPlayerList().getPlayer(ev.player());
        if (sp == null) return;
        TaskManager.get().onDialogueInteraction(sp, ev.npcId());
    }
}