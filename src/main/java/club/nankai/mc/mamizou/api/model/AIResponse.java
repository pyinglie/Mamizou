package club.nankai.mc.mamizou.api.model;

import club.nankai.mc.mamizou.api.internal.AIErrorType;

import java.util.List;

/**
 * Unified AI response wrapper.
 * content: assistant main reply text (may be empty on error).
 * suggestions: optional follow-up question suggestions (empty list if not supplied).
 * rawJson: raw provider JSON (may be null) for debugging / future parsing.
 * errorType: NONE if success; otherwise categorized error (NETWORK/TIMEOUT/HTTP/PARSE/UNKNOWN).
 * errorMessage: user-facing short message (localized in future) when errorType != NONE.
 */
public final class AIResponse {
    public final String content;
    public final List<String> suggestions;
    public final String rawJson;
    public final AIErrorType errorType;
    public final String errorMessage;

    public AIResponse(String content,
                      List<String> suggestions,
                      String rawJson,
                      AIErrorType errorType,
                      String errorMessage) {
        this.content = content;
        this.suggestions = suggestions == null ? List.of() : List.copyOf(suggestions);
        this.rawJson = rawJson;
        this.errorType = errorType == null ? AIErrorType.NONE : errorType;
        this.errorMessage = errorMessage == null ? "" : errorMessage;
    }

    public static AIResponse success(String content, List<String> suggestions, String rawJson) {
        return new AIResponse(content, suggestions, rawJson, AIErrorType.NONE, "");
    }

    public static AIResponse error(AIErrorType type, String message) {
        return new AIResponse("", List.of(), null, type, message);
    }
}