package club.nankai.mc.mamizou.dialogue.model;

import club.nankai.mc.mamizou.api.model.ChatMessage;

import java.util.List;

/**
 * Lightweight snapshot for future UI / API (not yet used on client).
 */
public record ConversationSnapshot(List<ChatMessage> visibleMessages, int latestRequestId) {
}