package club.nankai.mc.mamizou.api;

import club.nankai.mc.mamizou.api.internal.AIErrorType;
import club.nankai.mc.mamizou.api.internal.AIExecutors;
import club.nankai.mc.mamizou.api.model.AIRequest;
import club.nankai.mc.mamizou.api.model.AIResponse;
import club.nankai.mc.mamizou.api.model.ChatMessage;
import club.nankai.mc.mamizou.storage.ApiConfigStorage.ApiConfig;
import club.nankai.mc.mamizou.util.Log;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Coze API client (uses /v3/chat, streaming).
 * <p>
 * Current strategy:
 * - Do not persist conversation_id (one-off conversations). If continuous context is needed later, cache
 * the conversation_id and attach ?conversation_id=xxx to the URL.
 * - Inline system messages at the front of the first user message (Coze does not support the system role).
 * Format: <<<SYSTEM_PROMPT>>> \n{merged prompt}\n<<<END_SYSTEM_PROMPT>>> \n original user input
 * - If there is no user message, create a user message that contains only the systemBlock; an answer will
 * still be returned.
 */
public class CozeApiClient implements AIApiClient {

    private static final int TIMEOUT_SECONDS = 45;
    private static final int SYSTEM_BLOCK_MAX = 4000; // Prevent extremely long system blocks
    private final HttpClient http;

    public CozeApiClient(HttpClient http) {
        this.http = http;
    }

    @Override
    public CompletableFuture<AIResponse> chatAsync(AIRequest request, ApiConfig config) {
        return CompletableFuture
                .supplyAsync(() -> executeStreamingChat(request, config), AIExecutors.EXECUTOR)
                .orTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .exceptionally(ex -> {
                    Log.error("coze.chat.timeout bot={} ex={}", safeBot(config), ex.toString());
                    return AIResponse.error(AIErrorType.TIMEOUT, "Coze request timeout");
                });
    }

    private AIResponse executeStreamingChat(AIRequest req, ApiConfig cfg) {
        if (cfg == null || cfg.api_key == null || cfg.api_key.isBlank()) {
            return AIResponse.error(AIErrorType.HTTP, "Missing Coze API key");
        }
        if (cfg.model == null || cfg.model.isBlank()) {
            return AIResponse.error(AIErrorType.HTTP, "Coze bot_id (use model field) is empty");
        }

        String base = (cfg.base_url == null || cfg.base_url.isBlank())
                ? "https://api.coze.cn"
                : trimTrailSlash(cfg.base_url);
        String endpoint = base + "/v3/chat";

        JsonObject body = new JsonObject();
        body.addProperty("bot_id", cfg.model.trim());
        body.addProperty("user_id", "mamizou_user"); // TODO: use player UUID in the future
        body.addProperty("stream", true);
        body.addProperty("auto_save_history", true);

        // -------------------- 1. Collect and concatenate system prompts --------------------
        StringBuilder sysJoin = new StringBuilder();
        List<ChatMessage> all = req.messages();
        if (all != null) {
            for (ChatMessage m : all) {
                if (m != null && m.getRole() == ChatMessage.Role.system) {
                    String c = m.getContent();
                    if (c != null && !c.isBlank()) {
                        if (!sysJoin.isEmpty()) sysJoin.append("\n");
                        sysJoin.append(c.trim());
                    }
                }
            }
        }
        String systemBlock = "";
        if (!sysJoin.isEmpty()) {
            systemBlock = sysJoin.toString();
            if (systemBlock.length() > SYSTEM_BLOCK_MAX) {
                systemBlock = systemBlock.substring(0, SYSTEM_BLOCK_MAX) + "...(truncated)";
            }
            systemBlock = "<<<SYSTEM_PROMPT>>>\n" + systemBlock + "\n<<<END_SYSTEM_PROMPT>>>\n";
        }

        // -------------------- 2. Build additional_messages --------------------
        JsonArray additional = new JsonArray();
        boolean firstUserInjected = false;
        if (all != null) {
            for (ChatMessage m : all) {
                if (m == null) continue;
                ChatMessage.Role r = m.getRole();
                if (r == ChatMessage.Role.system) {
                    // Already handled, skip.
                    continue;
                }
                JsonObject jm = new JsonObject();
                if (r == ChatMessage.Role.user) {
                    jm.addProperty("role", "user");
                    String content = m.getContent() == null ? "" : m.getContent();
                    if (!firstUserInjected) {
                        if (!systemBlock.isEmpty()) {
                            content = systemBlock + content;
                        }
                        firstUserInjected = true;
                    }
                    jm.addProperty("content_type", "text");
                    jm.addProperty("content", content);
                    jm.addProperty("type", "question");
                } else {
                    // assistant
                    jm.addProperty("role", "assistant");
                    jm.addProperty("content_type", "text");
                    jm.addProperty("content", m.getContent() == null ? "" : m.getContent());
                    jm.addProperty("type", "answer");
                }
                additional.add(jm);
            }
        }
        // If there was no user message at all, create a fallback user input that contains the systemBlock
        if (!firstUserInjected) {
            JsonObject fallback = new JsonObject();
            fallback.addProperty("role", "user");
            fallback.addProperty("content_type", "text");
            String baseContent = "Hello";
            fallback.addProperty("content", systemBlock.isEmpty() ? baseContent : systemBlock + baseContent);
            fallback.addProperty("type", "question");
            additional.add(fallback);
        }

        body.add("additional_messages", additional);

        HttpRequest httpReq = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .header("Authorization", "Bearer " + cfg.api_key.trim())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        HttpResponse<java.io.InputStream> resp;
        try {
            resp = http.send(httpReq, HttpResponse.BodyHandlers.ofInputStream());
        } catch (java.net.http.HttpTimeoutException te) {
            return AIResponse.error(AIErrorType.TIMEOUT, "Coze timeout");
        } catch (Exception e) {
            if (e instanceof java.io.IOException) {
                return AIResponse.error(AIErrorType.NETWORK, "Network error");
            }
            return AIResponse.error(AIErrorType.UNKNOWN, "Unexpected error");
        }

        int status = resp.statusCode();
        if (status < 200 || status >= 300) {
            return AIResponse.error(AIErrorType.HTTP, "HTTP " + status);
        }

        StringBuilder rawEvents = new StringBuilder();
        StringBuilder answerBuilder = new StringBuilder();
        List<String> suggestionCollector = new ArrayList<>();

        boolean gotFinalAnswer = false;
        String errorMsg = null;
        AIErrorType errorType = AIErrorType.NONE;

        try (BufferedReader br = new BufferedReader(new InputStreamReader(resp.body(), StandardCharsets.UTF_8))) {
            String line;
            String currentEvent = null;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                rawEvents.append(line).append("\n");
                if (line.startsWith("event:")) {
                    currentEvent = line.substring("event:".length()).trim();
                    continue;
                }
                if (line.startsWith("data:")) {
                    String data = line.substring("data:".length()).trim();
                    if ("[DONE]".equalsIgnoreCase(data)) {
                        break;
                    }
                    JsonObject obj = null;
                    try {
                        JsonElement el = JsonParser.parseString(data);
                        if (el.isJsonObject()) obj = el.getAsJsonObject();
                    } catch (Exception ignored) {
                    }

                    if ("error".equals(currentEvent)) {
                        errorType = AIErrorType.HTTP;
                        errorMsg = extractError(obj, data);
                        break;
                    }

                    if (currentEvent != null && currentEvent.startsWith("conversation.")) {
                        if (currentEvent.equals("conversation.message.delta")
                                || currentEvent.equals("conversation.message.completed")) {
                            if (obj != null) {
                                String role = getAsString(obj, "role");
                                String type = getAsString(obj, "type");
                                String contentType = getAsString(obj, "content_type");
                                String content = getAsString(obj, "content");
                                if ("assistant".equals(role)
                                        && "text".equals(contentType)
                                        && "answer".equals(type)
                                        && content != null && !content.isBlank()) {
                                    if (currentEvent.endsWith("delta")) {
                                        answerBuilder.append(content);
                                    } else if (currentEvent.endsWith("completed")) {
                                        gotFinalAnswer = true;
                                        if (answerBuilder.length() == 0) {
                                            answerBuilder.append(content);
                                        }
                                    }
                                } else if ("assistant".equals(role) && "follow_up".equals(type)) {
                                    if (content != null && !content.isBlank()) {
                                        suggestionCollector.add(content);
                                    }
                                }
                            }
                        } else if (currentEvent.equals("conversation.chat.failed")) {
                            if (obj != null) {
                                JsonObject lastError = obj.getAsJsonObject("last_error");
                                if (lastError != null) {
                                    errorMsg = getAsString(lastError, "msg");
                                    if (errorMsg == null || errorMsg.isBlank()) errorMsg = "Chat failed";
                                } else {
                                    errorMsg = "Chat failed";
                                }
                                errorType = AIErrorType.HTTP;
                                break;
                            }
                        } else if (currentEvent.equals("conversation.chat.completed")) {
                            if (!gotFinalAnswer) gotFinalAnswer = true;
                        } else if (currentEvent.equals("done")) {
                            break;
                        }
                    }
                }
            }
        } catch (Exception e) {
            if (errorType == AIErrorType.NONE) {
                return AIResponse.error(AIErrorType.UNKNOWN, "Stream read failure");
            }
        }

        if (errorType != AIErrorType.NONE) {
            return AIResponse.error(errorType, errorMsg == null ? "Coze error" : errorMsg);
        }

        String finalText = answerBuilder.toString().trim();
        return AIResponse.success(finalText, suggestionCollector, rawEvents.toString());
    }

    /* -------------------- Helpers -------------------- */

    private String trimTrailSlash(String s) {
        if (s == null) return "";
        int i = s.length();
        while (i > 0 && s.charAt(i - 1) == '/') i--;
        return i == s.length() ? s : s.substring(0, i);
    }

    private String safeBot(ApiConfig cfg) {
        return cfg == null ? "null" : (cfg.model == null ? "null" : cfg.model);
    }

    private String getAsString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) return null;
        JsonElement el = obj.get(key);
        if (el.isJsonNull()) return null;
        try {
            return el.getAsString();
        } catch (Exception e) {
            return null;
        }
    }

    private String extractError(JsonObject obj, String fallback) {
        if (obj == null) return fallback;
        StringBuilder sb = new StringBuilder();
        if (obj.has("code")) sb.append("code=").append(getAsString(obj, "code")).append(' ');
        if (obj.has("msg")) sb.append(getAsString(obj, "msg"));
        String s = sb.toString().trim();
        return s.isEmpty() ? fallback : s;
    }
}