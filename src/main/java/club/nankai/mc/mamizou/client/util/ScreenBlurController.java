package club.nankai.mc.mamizou.client.util;

import net.minecraft.client.Minecraft;

/**
 * Helper to temporarily disable screen background blur.
 * Usage:
 * Call ScreenBlurController.pushDisable() in Screen.init();
 * Call ScreenBlurController.popRestore() in Screen.onClose();
 * Nested-safe: only the outermost caller will restore the user's original setting when the last pop occurs.
 */
public final class ScreenBlurController {
    private static int depth = 0;
    private static Double original = (double) -1f;

    private ScreenBlurController() {
    }

    /**
     * Call when opening a screen that requires disabling background blur
     */
    public static void pushDisable() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) return;
        if (depth == 0) {
            original = mc.options.screenEffectScale().get();
            // Only write when needed to avoid unnecessary refresh
            if (original != 0f) {
                mc.options.screenEffectScale().set(0.0);
            }
        }
        depth++;
    }

    /**
     * Call when closing that screen to restore the blur setting
     */
    public static void popRestore() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) return;
        if (depth > 0) {
            depth--;
            if (depth == 0 && original >= 0f) {
                // Restore
                mc.options.screenEffectScale().set(original);
                original = (double) -1f;
            }
        }
    }

    /**
     * Optional: force immediate restore from outside (e.g. client is about to shut down)
     */
    public static void forceRestore() {
        depth = 1;
        popRestore();
    }
}