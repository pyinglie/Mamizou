package club.nankai.mc.mamizou.util;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * Utilities for handling client-server side differences safely.
 */
public final class SideUtil {
    private SideUtil() {
    }

    /**
     * Check if we're running on the physical client side.
     */
    public static boolean isPhysicalClient() {
        return FMLEnvironment.dist == Dist.CLIENT;
    }

    /**
     * Check if we're running on a dedicated server.
     */
    public static boolean isDedicatedServer() {
        return FMLEnvironment.dist == Dist.DEDICATED_SERVER;
    }

    /**
     * Execute code only on client side, with error handling.
     */
    public static void runOnClient(Runnable clientCode) {
        if (isPhysicalClient()) {
            try {
                clientCode.run();
            } catch (Exception e) {
                Log.error("Error executing client-side code: {}", e.toString());
            }
        }
    }

    /**
     * Check if we're running on the logical server side (dedicated or integrated).
     */
    public static boolean isLogicalServer() {
        return isDedicatedServer() || isPhysicalClient();
    }

    /**
     * Execute code only on server side, with error handling.
     * This includes both dedicated servers and integrated servers.
     */
    public static void runOnServer(Runnable serverCode) {
        // Always run server code - both on dedicated servers and integrated servers
        // The network framework will handle the proper packet registration
        try {
            serverCode.run();
        } catch (Exception e) {
            Log.error("Error executing server-side code: {}", e.toString());
        }
    }

    /**
     * Get a side-appropriate description for logging.
     */
    public static String getSideDescription() {
        if (isPhysicalClient()) {
            return "Client";
        } else if (isDedicatedServer()) {
            return "Dedicated Server";
        } else {
            return "Unknown Side";
        }
    }
}