package club.nankai.mc.mamizou.dialogue.engine;

import club.nankai.mc.mamizou.api.model.ChatMessage;

import java.util.List;

/**
 * Build context messages for suggestions request (Phase C pluggable).
 */
interface SuggestionStrategy {
    List<ChatMessage> buildContext(ConversationHistory history,
                                   String systemPrompt,
                                   String lastUserMessage,
                                   int pairs);
}