package club.nankai.mc.mamizou.dialogue.api;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * DialogueEngine interface (includes conversation reset functionality).
 * <p>
 * submit        Send a player message (or an empty handshake message) and return a request handle.
 * cancel        Cancel an ongoing request (marks it so the eventual AI response will be ignored / treated as canceled).
 * requestSuggestions  Generate follow-up questions based on the current context.
 * reset         Reset the full session between a player and an NPC (in-memory cache + persisted history).
 */
public interface DialogueEngine {
    DialogueRequestHandle submit(String npcId, UUID player, String userMessage, int clientRequestId, String systemPrompt);

    boolean cancel(String npcId, UUID player, int clientRequestId);

    CompletableFuture<List<String>> requestSuggestions(String npcId, UUID player, String lastUserMessage, String systemPrompt, int relatedRequestId);

    void reset(String npcId, UUID player);
}