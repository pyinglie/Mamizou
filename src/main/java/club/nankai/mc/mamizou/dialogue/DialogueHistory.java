package club.nankai.mc.mamizou.dialogue;

import club.nankai.mc.mamizou.api.model.ChatMessage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * In‑memory conversation wrapper (Phase 2).
 * <p>
 * Adds support for "hidden" assistant messages produced by OUTDATED responses that should
 * participate in future AI context but are NOT persisted nor shown to the client.
 * <p>
 * persist = whether this message should be written to disk.
 * hidden  = whether this message should be excluded from client display (and disk).
 * <p>
 * NOTE: For Phase 2 we DO NOT change the on-disk schema; only visible+persist=true messages
 * are serialized through ConversationStorage (legacy ChatMessage[]).
 */
public final class DialogueHistory {

    private final List<ChatMessageExt> timeline = new ArrayList<>();

    public static DialogueHistory fromPersisted(List<ChatMessage> persisted) {
        DialogueHistory h = new DialogueHistory();
        if (persisted != null) {
            for (ChatMessage m : persisted) {
                if (m == null) continue;
                h.timeline.add(new ChatMessageExt(m.getRole(), m.getContent(), false, true));
            }
        }
        return h;
    }

    public void addSystemIfAbsent(String systemPrompt) {
        if (systemPrompt == null || systemPrompt.isBlank()) return;
        boolean has = timeline.stream().anyMatch(m -> m.role == ChatMessage.Role.system);
        if (!has) {
            timeline.add(new ChatMessageExt(ChatMessage.Role.system, systemPrompt, false, true));
        }
    }

    public void addUser(String content) {
        if (content == null || content.isBlank()) return;
        timeline.add(new ChatMessageExt(ChatMessage.Role.user, content, false, true));
    }

    public void addAssistantVisible(String content) {
        if (content == null) content = "";
        timeline.add(new ChatMessageExt(ChatMessage.Role.assistant, content, false, true));
    }

    public void addAssistantHidden(String content) {
        if (content == null) content = "";
        timeline.add(new ChatMessageExt(ChatMessage.Role.assistant, content, true, false));
    }

    public List<ChatMessageExt> all() {
        return Collections.unmodifiableList(timeline);
    }

    /**
     * Messages for model context (includes hidden).
     */
    public List<ChatMessage> toModelMessages() {
        List<ChatMessage> list = new ArrayList<>(timeline.size());
        for (ChatMessageExt e : timeline) list.add(e.toBase());
        return list;
    }

    /**
     * Visible, persistent messages for saving / client replay.
     */
    public List<ChatMessage> toPersisted() {
        List<ChatMessage> list = new ArrayList<>();
        for (ChatMessageExt e : timeline) {
            if (!e.hidden && e.persist) list.add(e.toBase());
        }
        return list;
    }

    /**
     * Trim in place according to total messages and char limits.
     * Hidden messages ARE counted (they consume context budget).
     * System messages are preserved; we drop oldest (user,assistant) pairs.
     */
    public void trim(int maxMessages, int maxChars) {
        if (timeline.isEmpty()) return;

        // Message count trimming (excluding system count logic keeps all systems)
        int systemCount = (int) timeline.stream().filter(m -> m.role == ChatMessage.Role.system).count();
        int nonSystem = timeline.size() - systemCount;
        if (timeline.size() > maxMessages) {
            int allowedNonSystem = Math.max(0, maxMessages - systemCount);
            if (nonSystem > allowedNonSystem) {
                // Remove from oldest non-system messages
                int needRemove = nonSystem - allowedNonSystem;
                for (int i = 0; i < timeline.size() && needRemove > 0; ) {
                    ChatMessageExt e = timeline.get(i);
                    if (e.role == ChatMessage.Role.system) {
                        i++;
                        continue;
                    }
                    timeline.remove(i);
                    needRemove--;
                }
            }
        }

        // Character trimming
        int totalChars = totalChars();
        int guard = 0;
        while (totalChars > maxChars && guard++ < 10_000) {
            // Remove first non-system message (and if it's a user followed immediately by assistant, remove both)
            int idx = firstNonSystemIndex();
            if (idx < 0) break;
            ChatMessageExt first = timeline.get(idx);
            timeline.remove(idx);
            // Pair removal if user followed by assistant (keeps pairing)
            if (first.role == ChatMessage.Role.user &&
                    idx < timeline.size() &&
                    timeline.get(idx).role == ChatMessage.Role.assistant) {
                timeline.remove(idx);
            }
            totalChars = totalChars();
        }
    }

    private int firstNonSystemIndex() {
        for (int i = 0; i < timeline.size(); i++) {
            if (timeline.get(i).role != ChatMessage.Role.system) return i;
        }
        return -1;
    }

    private int totalChars() {
        int sum = 0;
        for (ChatMessageExt e : timeline) {
            if (e.content != null) sum += e.content.length();
        }
        return sum;
    }

    public static final class ChatMessageExt {
        public final ChatMessage.Role role;
        public final String content;
        public final boolean hidden;
        public final boolean persist;

        public ChatMessageExt(ChatMessage.Role role, String content, boolean hidden, boolean persist) {
            this.role = role;
            this.content = content;
            this.hidden = hidden;
            this.persist = persist;
        }

        public ChatMessage toBase() {
            return new ChatMessage(role, content);
        }
    }
}