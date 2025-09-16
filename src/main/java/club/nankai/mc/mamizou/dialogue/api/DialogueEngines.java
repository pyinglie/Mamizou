package club.nankai.mc.mamizou.dialogue.api;

import club.nankai.mc.mamizou.dialogue.engine.DialogueEngineImpl;

/**
 * Access point for engine singleton
 */
public final class DialogueEngines {
    private static volatile DialogueEngine INSTANCE;

    private DialogueEngines() {
    }

    public static DialogueEngine get() {
        if (INSTANCE == null) {
            synchronized (DialogueEngines.class) {
                if (INSTANCE == null) {
                    INSTANCE = new DialogueEngineImpl();
                }
            }
        }
        return INSTANCE;
    }
}