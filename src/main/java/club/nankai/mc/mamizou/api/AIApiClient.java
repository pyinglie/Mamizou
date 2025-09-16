package club.nankai.mc.mamizou.api;

import club.nankai.mc.mamizou.api.model.AIRequest;
import club.nankai.mc.mamizou.api.model.AIResponse;
import club.nankai.mc.mamizou.storage.ApiConfigStorage.ApiConfig;

import java.util.concurrent.CompletableFuture;

/**
 * Unified AI API client interface (refactored).
 * Implementations should:
 * - honor timeouts & retry semantics
 * - NEVER throw (surface errors via AIResponse.errorType != NONE)
 */
public interface AIApiClient {
    CompletableFuture<AIResponse> chatAsync(AIRequest request, ApiConfig config);
}