package club.nankai.mc.mamizou.api.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Unified AI request wrapper.
 * mode: allows future specialization (NORMAL vs SUGGESTIONS).
 * maxTokens: optional hint (provider may ignore).
 */
public final class AIRequest {

    private final List<ChatMessage> messages;
    private final Mode mode;
    private final Integer maxTokens;
    private AIRequest(Builder b) {
        this.messages = List.copyOf(b.messages);
        this.mode = b.mode;
        this.maxTokens = b.maxTokens;
    }

    public static Builder builder() {
        return new Builder();
    }

    public List<ChatMessage> messages() {
        return messages;
    }

    public Mode mode() {
        return mode;
    }

    public Integer maxTokens() {
        return maxTokens;
    }

    public enum Mode {
        NORMAL,
        SUGGESTIONS
    }

    public static final class Builder {
        private final List<ChatMessage> messages = new ArrayList<>();
        private Mode mode = Mode.NORMAL;
        private Integer maxTokens;

        public Builder addMessage(ChatMessage msg) {
            if (msg != null) messages.add(msg);
            return this;
        }

        public Builder addMessages(List<ChatMessage> list) {
            if (list != null) for (ChatMessage m : list) addMessage(m);
            return this;
        }

        public Builder mode(Mode mode) {
            this.mode = Objects.requireNonNullElse(mode, Mode.NORMAL);
            return this;
        }

        public Builder maxTokens(Integer maxTokens) {
            this.maxTokens = maxTokens;
            return this;
        }

        public AIRequest build() {
            return new AIRequest(this);
        }
    }
}