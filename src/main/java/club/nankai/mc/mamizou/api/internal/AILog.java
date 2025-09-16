package club.nankai.mc.mamizou.api.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AILog {
    private static final Logger LOG = LoggerFactory.getLogger("Mamizou");

    private AILog() {
    }

    private static String truncate(String s) {
        if (s == null) return "null";
        int max = 2000;
        return s.length() > max ? s.substring(0, max) + "...(truncated)" : s;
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

    public static void errorWithPayload(String msg, String payload) {
        LOG.error(msg + " payload=" + truncate(payload));
    }

    public static void warnWithPayload(String msg, String payload) {
        LOG.warn(msg + " payload=" + truncate(payload));
    }
}