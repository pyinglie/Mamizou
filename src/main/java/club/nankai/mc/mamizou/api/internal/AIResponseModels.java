package club.nankai.mc.mamizou.api.internal;

import java.util.List;

/**
 * Minimal DTOs for parsing AI chat responses (OpenAI / Coze style).
 */
public final class AIResponseModels {

    private AIResponseModels() {
    }

    public static class ChatResponse {
        public List<Choice> choices;
    }

    public static class Choice {
        public Message message;
    }

    public static class Message {
        public String role;
        public String content;
    }
}