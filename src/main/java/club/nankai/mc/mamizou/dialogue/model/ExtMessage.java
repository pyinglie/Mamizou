package club.nankai.mc.mamizou.dialogue.model;

import club.nankai.mc.mamizou.api.model.ChatMessage;

/**
 * In-memory extended message, hidden & persist flags.
 * hidden=true: not sent to client, only participates in subsequent context
 * persist=false: not written to disk
 */
public final class ExtMessage {
    public ChatMessage.Role role;
    public String content;
    public boolean hidden;
    public boolean persist;
    public long timestampMs;

    public ExtMessage(ChatMessage.Role role, String content, boolean hidden, boolean persist) {
        this.role = role;
        this.content = content;
        this.hidden = hidden;
        this.persist = persist;
        this.timestampMs = System.currentTimeMillis();
    }

    public ChatMessage toChatMessage() {
        return new ChatMessage(role, content);
    }
}