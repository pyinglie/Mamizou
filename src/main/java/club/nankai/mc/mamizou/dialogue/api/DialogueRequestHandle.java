package club.nankai.mc.mamizou.dialogue.api;

import java.util.UUID;

public record DialogueRequestHandle(String npcId, UUID player, int requestId, long createdAtMs) {
}