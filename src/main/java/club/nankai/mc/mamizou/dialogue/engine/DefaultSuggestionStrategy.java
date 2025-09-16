package club.nankai.mc.mamizou.dialogue.engine;

import club.nankai.mc.mamizou.api.model.ChatMessage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Builds a context containing the last N user+assistant turns.
 * Hidden assistant messages are allowed to participate in semantic continuity.
 */
final class DefaultSuggestionStrategy implements SuggestionStrategy {
    @Override
    public List<ChatMessage> buildContext(ConversationHistory history,
                                          String systemPrompt,
                                          String lastUserMessage,
                                          int pairs) {
        List<ChatMessage> ctx = new ArrayList<>();
        // system
        boolean hasSystem = history.all().stream().anyMatch(e -> e.role == ChatMessage.Role.system);
        if (!hasSystem && systemPrompt != null && !systemPrompt.isBlank()) {
            ctx.add(new ChatMessage(ChatMessage.Role.system, systemPrompt));
        } else {
            for (var e : history.all()) {
                if (e.role == ChatMessage.Role.system && !e.hidden) {
                    ctx.add(e.toChatMessage());
                }
            }
        }
        // collect last N pairs (assistant may be hidden)
        List<ChatMessage> linear = new ArrayList<>();
        for (var e : history.all()) {
            linear.add(e.toChatMessage());
        }
        List<ChatMessage> reversed = new ArrayList<>(linear);
        Collections.reverse(reversed);
        int userCount = 0, assistantCount = 0;
        List<ChatMessage> recent = new ArrayList<>();
        for (ChatMessage m : reversed) {
            if (m.getRole() == ChatMessage.Role.assistant && assistantCount < pairs) {
                recent.add(m);
                assistantCount++;
            } else if (m.getRole() == ChatMessage.Role.user && userCount < pairs) {
                recent.add(m);
                userCount++;
            }
            if (userCount >= pairs && assistantCount >= pairs) break;
        }
        Collections.reverse(recent);
        ctx.addAll(recent);
        if (lastUserMessage != null && !lastUserMessage.isBlank()) {
            if (recent.isEmpty() || !lastUserMessage.equals(recent.get(recent.size() - 1).getContent())) {
                ctx.add(new ChatMessage(ChatMessage.Role.user, lastUserMessage));
            }
        }
        return ctx;
    }
}