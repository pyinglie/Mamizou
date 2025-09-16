package club.nankai.mc.mamizou.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Global logging utility with a unified output format.
 * Usage: Log.info("msg {} {}", arg1, arg2);
 */
public final class Log {
    // main module logger
    private static final Logger LOG = LoggerFactory.getLogger("Mamizou");

    private Log() {
    }

    public static void debug(String msg, Object... args) {
        LOG.debug(msg, args);
    }

    public static void info(String msg, Object... args) {
        LOG.info(msg, args);
    }

    public static void warn(String msg, Object... args) {
        LOG.warn(msg, args);
    }

    public static void error(String msg, Object... args) {
        LOG.error(msg, args);
    }

    /**
     * Used to truncate long AI payloads (optional)
     */
    public static void errorPayload(String msg, String payload) {
        LOG.error(msg + " payload={}", truncate(payload));
    }

    public static void warnPayload(String msg, String payload) {
        LOG.warn(msg + " payload={}", truncate(payload));
    }

    private static String truncate(String s) {
        if (s == null) return "null";
        int max = 2000;
        return s.length() > max ? s.substring(0, max) + "...(truncated)" : s;
    }
}