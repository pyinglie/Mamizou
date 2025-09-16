package club.nankai.mc.mamizou.dialogue.events;

import club.nankai.mc.mamizou.api.internal.AIErrorType;
import club.nankai.mc.mamizou.core.events.MamizouEvent;

import java.util.UUID;

public record DialogueResponseReady(String npcId,
                                    UUID player,
                                    int requestId,
                                    boolean canceled,
                                    AIErrorType errorType,
                                    String reply,
                                    boolean hidden) implements MamizouEvent {
}