package club.nankai.mc.mamizou.dialogue.events;

import club.nankai.mc.mamizou.core.events.MamizouEvent;

import java.util.UUID;

public record DialogueRequestSubmitted(String npcId, UUID player, int requestId, String userMessage)
        implements MamizouEvent {
}