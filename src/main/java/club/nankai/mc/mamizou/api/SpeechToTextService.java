package club.nankai.mc.mamizou.api;

import club.nankai.mc.mamizou.storage.ApiConfigStorage;
import club.nankai.mc.mamizou.util.Log;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;

/**
 * Simplified speech-to-text service.
 * Current implementation: (placeholder) attempts OpenAI style API if provider == OPENAI,
 * otherwise returns a stub message. Real multipart form building is simplified – adapt as needed.
 */
public final class SpeechToTextService {
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private SpeechToTextService() {
    }

    public static CompletableFuture<String> transcribeAsync(byte[] pcm16le, int sampleRate, ApiConfigStorage.ApiConfig cfg) {
        if (pcm16le == null || pcm16le.length == 0) {
            return CompletableFuture.completedFuture("");
        }
        if (cfg == null || cfg.provider == ApiConfigStorage.Provider.COZE) {
            // Placeholder for Coze or other provider.
            return CompletableFuture.completedFuture("[voice transcription placeholder]");
        }
        // OPENAI attempt (very simplified: sends base64 in JSON - NOT official spec; adapt for real production)
        return CompletableFuture.supplyAsync(() -> {
            try {
                String base = (cfg.base_url == null || cfg.base_url.isBlank())
                        ? "https://api.openai.com"
                        : cfg.base_url;
                while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
                String endpoint = base + "/v1/audio/transcriptions"; // official expects multipart
                String b64 = Base64.getEncoder().encodeToString(pcm16le);
                String model = cfg.model != null && !cfg.model.isBlank() ? cfg.model : "whisper-1";
                String json = """
                        {
                          "model":"%s",
                          "audio_base64":"%s",
                          "sample_rate":%d,
                          "format":"pcm16le"
                        }
                        """.formatted(model, b64, sampleRate);
                HttpRequest req = HttpRequest.newBuilder(URI.create(endpoint))
                        .header("Authorization", "Bearer " + (cfg.api_key == null ? "" : cfg.api_key))
                        .header("Content-Type", "application/json")
                        .timeout(java.time.Duration.ofSeconds(45))
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build();
                HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() / 100 != 2) {
                    Log.warn("STT http_error code={} body={}", resp.statusCode(), resp.body());
                    return "[stt error:" + resp.statusCode() + "]";
                }
                // naive parse – look for "text"
                String body = resp.body();
                int idx = body.indexOf("\"text\"");
                if (idx >= 0) {
                    int colon = body.indexOf(':', idx);
                    int quote1 = body.indexOf('"', colon + 1);
                    int quote2 = body.indexOf('"', quote1 + 1);
                    if (quote1 > 0 && quote2 > quote1) {
                        return body.substring(quote1 + 1, quote2);
                    }
                }
                return "[stt unknown format]";
            } catch (Exception e) {
                Log.warn("SpeechToTextService exception {}", e.toString());
                return "[stt exception]";
            }
        });
    }
}