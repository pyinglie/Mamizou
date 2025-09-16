package club.nankai.mc.mamizou.dialogue.model;

public record DialogueRequestHandle(String npcId, java.util.UUID player, int requestId, long createdAtMs) {
}