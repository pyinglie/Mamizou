package club.nankai.mc.mamizou.api;

import club.nankai.mc.mamizou.api.internal.AIErrorType;
import club.nankai.mc.mamizou.api.internal.AIExecutors;
import club.nankai.mc.mamizou.api.internal.AIResponseModels;
import club.nankai.mc.mamizou.api.model.AIRequest;
import club.nankai.mc.mamizou.api.model.AIResponse;
import club.nankai.mc.mamizou.api.model.ChatMessage;
import club.nankai.mc.mamizou.storage.ApiConfigStorage.ApiConfig;
import club.nankai.mc.mamizou.storage.JsonUtils;
import club.nankai.mc.mamizou.util.Log;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Minimal client for OpenAI / OpenAI-compatible providers (e.g., OneAPI).
 * <p>
 * Important changes:
 * - Removed default placeholder "(no response)". If the API returns no content, the response.content will be an empty string.
 * This prevents the frontend from showing a fixed "(no response)" initial message.
 */
public class OpenAIApiClient implements AIApiClient {
    private static final int TIMEOUT_SECONDS = 30;
    private final HttpClient http;

    public OpenAIApiClient(HttpClient http) {
        this.http = http;
    }

    @Override
    public CompletableFuture<AIResponse> chatAsync(AIRequest request, ApiConfig config) {
        return CompletableFuture
                .supplyAsync(() -> executeWithRetry(request, config), AIExecutors.EXECUTOR)
                .orTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .exceptionally(ex -> {
                    Log.error("ai.chat.timeout model={} ex={}", safeModel(config), ex.toString());
                    return AIResponse.error(AIErrorType.TIMEOUT, "AI request timeout");
                });
    }

    private AIResponse executeWithRetry(AIRequest req, ApiConfig cfg) {
        int attempts = 0;
        while (true) {
            attempts++;
            Instant start = Instant.now();
            try {
                AIResponse r = doSingleCall(req, cfg);
                if (r.errorType == AIErrorType.NONE) {
                    Log.debug("ai.chat.success model={} attempt={} ms={}",
                            safeModel(cfg), attempts, (System.currentTimeMillis() - start.toEpochMilli()));
                    return r;
                }
                return r;
            } catch (Retryable e) {
                Log.warn("ai.chat.retryable type={} attempt={} msg={}", e.type, attempts, e.getMessage());
                if (attempts >= 2) {
                    return AIResponse.error(e.type, e.getMessage());
                }
            } catch (NonRetryable e) {
                Log.warn("ai.chat.nonretryable type={} attempt={} msg={}", e.type, attempts, e.getMessage());
                return AIResponse.error(e.type, e.getMessage());
            } catch (Exception e) {
                Log.error("ai.chat.unexpected attempt={} ex={}", attempts, e.toString());
                return AIResponse.error(AIErrorType.UNKNOWN, "AI unexpected error");
            }
        }
    }

    private AIResponse doSingleCall(AIRequest req, ApiConfig cfg) throws Retryable, NonRetryable {
        String base = (cfg == null || cfg.base_url == null || cfg.base_url.isBlank())
                ? "https://api.openai.com"
                : cfg.base_url.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);

        String finalEndpoint;
        if (endsWithKnownEndpoint(base)) {
            finalEndpoint = base;
        } else {
            String path = (cfg == null ? "" : cfg.provider_path);
            if (path == null || path.isBlank()) {
                path = "/v1/chat/completions";
            }
            if (!path.startsWith("/")) path = "/" + path;
            finalEndpoint = base + path;
        }

        JsonObject body = new JsonObject();
        body.addProperty("model", cfg != null && cfg.model != null && !cfg.model.isBlank() ? cfg.model : "gpt-3.5-turbo");
        JsonArray arr = new JsonArray();
        for (ChatMessage m : req.messages()) {
            JsonObject jm = new JsonObject();
            jm.addProperty("role", m.getRole().name());
            jm.addProperty("content", m.getContent());
            arr.add(jm);
        }
        body.add("messages", arr);
        if (req.mode() == AIRequest.Mode.SUGGESTIONS) {
            body.addProperty("max_tokens", req.maxTokens() != null ? req.maxTokens() : 128);
        }

        HttpRequest httpReq = HttpRequest.newBuilder(URI.create(finalEndpoint))
                .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .header("Authorization", "Bearer " + (cfg == null ? "" : cfg.api_key))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        try {
            HttpResponse<String> resp = http.send(httpReq, HttpResponse.BodyHandlers.ofString());
            int code = resp.statusCode();
            if (code < 200 || code >= 300) {
                String codeMsg = "HTTP " + code;
                boolean retry = code >= 500;
                if (retry) throw new Retryable(AIErrorType.HTTP, codeMsg);
                throw new NonRetryable(AIErrorType.HTTP, codeMsg);
            }
            String json = resp.body();
            if (json == null || json.isBlank()) {
                throw new Retryable(AIErrorType.HTTP, "Empty body");
            }
            try {
                var parsed = JsonUtils.GSON.fromJson(json, AIResponseModels.ChatResponse.class);
                String content = ""; // do not use a placeholder
                if (parsed != null && parsed.choices != null && !parsed.choices.isEmpty()) {
                    var msg = parsed.choices.getFirst().message;
                    if (msg != null && msg.content != null && !msg.content.isBlank()) {
                        content = msg.content;
                    }
                }
                return AIResponse.success(content, List.of(), json);
            } catch (JsonSyntaxException jse) {
                throw new NonRetryable(AIErrorType.PARSE, "Parse error");
            }
        } catch (NonRetryable | Retryable e) {
            throw e;
        } catch (java.net.http.HttpTimeoutException te) {
            throw new Retryable(AIErrorType.TIMEOUT, "Request timeout");
        } catch (Exception ex) {
            if (ex instanceof java.io.IOException) {
                throw new Retryable(AIErrorType.NETWORK, "Network error");
            }
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
                throw new Retryable(AIErrorType.NETWORK, "Interrupted");
            }
            throw new NonRetryable(AIErrorType.UNKNOWN, "Unexpected error");
        }
    }

    private boolean endsWithKnownEndpoint(String base) {
        return base.endsWith("/chat/completions")
                || base.endsWith("/v1/chat/completions")
                || base.endsWith("/responses")
                || base.endsWith("/v1/responses");
    }

    private String safeModel(ApiConfig cfg) {
        return cfg == null ? "null" : cfg.model;
    }

    private static class Retryable extends Exception {
        final AIErrorType type;

        Retryable(AIErrorType type, String msg) {
            super(msg);
            this.type = type;
        }
    }

    private static class NonRetryable extends Exception {
        final AIErrorType type;

        NonRetryable(AIErrorType type, String msg) {
            super(msg);
            this.type = type;
        }
    }
}