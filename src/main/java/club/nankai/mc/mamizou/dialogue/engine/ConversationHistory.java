package club.nankai.mc.mamizou.dialogue.engine;

import club.nankai.mc.mamizou.api.model.ChatMessage;
import club.nankai.mc.mamizou.dialogue.model.ExtMessage;
import club.nankai.mc.mamizou.storage.ConversationStorage;

import java.util.*;

/**
 * Holds full in-memory conversation (includes hidden). Persistable subset written to disk.
 */
final class ConversationHistory {
    private final List<ExtMessage> all = new ArrayList<>();

    static ConversationHistory load(String npc, UUID player) {
        var list = ConversationStorage.load(npc, player);
        ConversationHistory h = new ConversationHistory();
        for (ChatMessage m : list) {
            h.all.add(new ExtMessage(m.getRole(), m.getContent(), false, true));
        }
        return h;
    }

    void ensureSystem(String systemPrompt) {
        if (systemPrompt == null || systemPrompt.isBlank()) return;
        boolean has = all.stream().anyMatch(e -> e.role == ChatMessage.Role.system);
        if (!has) {
            all.add(0, new ExtMessage(ChatMessage.Role.system, systemPrompt, false, true));
        }
    }

    void addUser(String text) {
        if (text != null && !text.isBlank()) {
            all.add(new ExtMessage(ChatMessage.Role.user, text, false, true));
        }
    }

    void addAssistant(String text, boolean hidden, boolean persist) {
        all.add(new ExtMessage(ChatMessage.Role.assistant, text == null ? "" : text, hidden, persist));
    }

    List<ChatMessage> forModel() {
        List<ChatMessage> list = new ArrayList<>(all.size());
        for (ExtMessage e : all) list.add(e.toChatMessage());
        return list;
    }

    void trim(int maxMessages, int maxChars) {
        if (maxMessages > 0) {
            long persistCount = all.stream().filter(e -> e.persist).count();
            if (persistCount > maxMessages) {
                // Keep tail persist entries that are non-system, and always keep system messages
                List<ExtMessage> system = new ArrayList<>();
                List<ExtMessage> persistNonSys = new ArrayList<>();
                for (ExtMessage e : all) {
                    if (e.role == ChatMessage.Role.system && e.persist) system.add(e);
                    else if (e.persist) persistNonSys.add(e);
                }
                int remain = Math.max(0, maxMessages - system.size());
                if (remain < persistNonSys.size()) {
                    Set<ExtMessage> keepTail = new HashSet<>(persistNonSys.subList(persistNonSys.size() - remain, persistNonSys.size()));
                    for (ExtMessage e : persistNonSys) {
                        if (!keepTail.contains(e))
                            e.persist = false; // Do not persist to disk but keep as in-memory context
                    }
                }
            }
        }
        if (maxChars > 0) {
            int total = charCount();
            int guard = 0;
            while (total > maxChars && guard++ < 10000) {
                int idx = firstTrimCandidate();
                if (idx < 0) break;
                all.remove(idx);
                total = charCount();
            }
        }
    }

    private int charCount() {
        int sum = 0;
        for (ExtMessage e : all) if (e.content != null) sum += e.content.length();
        return sum;
    }

    private int firstTrimCandidate() {
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).role != ChatMessage.Role.system) return i;
        }
        return -1;
    }

    void pruneHiddenOlderThan(long ttlMillis) {
        long now = System.currentTimeMillis();
        all.removeIf(e -> e.hidden && (now - e.timestampMs) > ttlMillis);
    }

    void save(String npc, UUID player) {
        List<ChatMessage> persist = new ArrayList<>();
        for (ExtMessage e : all) if (e.persist) persist.add(e.toChatMessage());
        ConversationStorage.save(npc, player, persist);
    }

    List<ExtMessage> all() {
        return all;
    }

    List<ChatMessage> visible() {
        List<ChatMessage> l = new ArrayList<>();
        for (ExtMessage e : all) if (!e.hidden) l.add(e.toChatMessage());
        return l;
    }
}