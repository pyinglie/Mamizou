package club.nankai.mc.mamizou.util;

import net.minecraft.server.level.ServerPlayer;

/**
 * Simple permission utility.
 * Current policy: determine whether the player has server permission level >= 2
 * (consistent with /op authorization).
 * Possible future extensions:
 * - integrate third-party permission plugins
 * - tiered permissions (view / edit / delete)
 */
public final class PermissionUtil {
    private PermissionUtil() {
    }

    /**
     * Check whether the player is an OP (has elevated command permissions).
     *
     * @param player ServerPlayer
     * @return true if permission level >= 2
     */
    public static boolean isOp(ServerPlayer player) {
        return player != null && player.hasPermissions(2);
    }
}