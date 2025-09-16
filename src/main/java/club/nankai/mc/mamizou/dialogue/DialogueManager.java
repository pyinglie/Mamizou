package club.nankai.mc.mamizou.dialogue;

import club.nankai.mc.mamizou.api.model.ChatMessage;
import club.nankai.mc.mamizou.dialogue.api.DialogueEngines;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Deprecated compatibility façade – Phase C
 * New code should use DialogueEngines.get().submit / cancel / requestSuggestions
 */
@Deprecated
public final class DialogueManager {
    private DialogueManager() {
    }

    public static List<ChatMessage> initConversation(String npcId, UUID playerUuid, String systemPrompt) {
        // Phase C no longer synchronizes initial history (for backward compatibility: return empty; real system+intro are added in submit)
        return List.of();
    }

    public static void registerNewRequest(String npcId, UUID player, int requestId) {
        // no-op: engine.submit registers requests
    }

    public static void cancelRequest(String npcId, UUID player, int requestId) {
        DialogueEngines.get().cancel(npcId, player, requestId);
    }

    public static CompletableFuture<Void> sendAndSaveAsync(String npcId,
                                                           UUID playerUuid,
                                                           List<ChatMessage> historyIgnored,
                                                           String playerMessage,
                                                           int requestId) {
        DialogueEngines.get().submit(npcId, playerUuid, playerMessage, requestId, null);
        return CompletableFuture.completedFuture(null);
    }

    public static CompletableFuture<List<String>> requestSuggestionsAsync(String npcId,
                                                                          UUID playerUuid,
                                                                          String systemPrompt,
                                                                          String lastUserMessage) {
        return DialogueEngines.get().requestSuggestions(npcId, playerUuid, lastUserMessage, systemPrompt, -1);
    }
}