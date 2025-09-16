package club.nankai.mc.mamizou.dialogue.engine;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks latest active request id & cancellation flags.
 * Fix: remove incorrect generic call syntax ConcurrentHashMap.newKeySet<>() -> ConcurrentHashMap.newKeySet()
 */
final class RequestRegistry {
    private static final int MAX_CANCEL = 4000;
    private final Map<String, Integer> latest = new ConcurrentHashMap<>();
    // FIX: remove <> after method name
    private final Set<String> canceled = ConcurrentHashMap.newKeySet();

    private String convKey(String npc, UUID p) {
        return npc + "|" + p;
    }

    private String cancelKey(String npc, UUID p, int id) {
        return npc + "|" + p + "|" + id;
    }

    void register(String npc, UUID p, int requestId) {
        latest.put(convKey(npc, p), requestId);
    }

    boolean isLatest(String npc, UUID p, int requestId) {
        Integer l = latest.get(convKey(npc, p));
        return l != null && l == requestId;
    }

    int latestOr(String npc, UUID p, int def) {
        return latest.getOrDefault(convKey(npc, p), def);
    }

    void cancel(String npc, UUID p, int requestId) {
        if (canceled.size() > MAX_CANCEL) {
            int remove = MAX_CANCEL / 2;
            var it = canceled.iterator();
            while (remove-- > 0 && it.hasNext()) {
                it.next();
                it.remove();
            }
        }
        canceled.add(cancelKey(npc, p, requestId));
    }

    boolean isCanceled(String npc, UUID p, int requestId) {
        return canceled.contains(cancelKey(npc, p, requestId));
    }

    void clearCancel(String npc, UUID p, int requestId) {
        canceled.remove(cancelKey(npc, p, requestId));
    }
}