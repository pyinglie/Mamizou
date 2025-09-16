package club.nankai.mc.mamizou.storage;

import club.nankai.mc.mamizou.util.ConfigPaths;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * AI API configuration storage (server: persisted; client: cache only)
 * <p>
 * Changes:
 * - Only read/write files when canWrite() == true (server instance present).
 * - Remote clients calling load() do not read local disk; they return the last
 * server-synchronized SNAPSHOT or default values.
 * - Provide updateFromServer(ApiConfig) for the client-side network handler to
 * write to its cache.
 */
public final class ApiConfigStorage {
    private static ApiConfig SERVER_CACHE;   // server-side authoritative cache
    private static ApiConfig CLIENT_CACHE;   // client-side snapshot last received from server (remote)
    private static boolean LOADED = false;

    private ApiConfigStorage() {
    }

    private static boolean canWrite() {
        // Returns true when a server instance exists (dedicated or integrated server)
        return ServerLifecycleHooks.getCurrentServer() != null;
    }

    /**
     * Server or single-player: load or return cached config;
     * Remote client: return CLIENT_CACHE or a default object (no disk I/O).
     */
    public static synchronized ApiConfig load() {
        if (!canWrite()) {
            if (CLIENT_CACHE != null) return CLIENT_CACHE;
            return new ApiConfig(); // default
        }
        if (LOADED && SERVER_CACHE != null) return SERVER_CACHE;

        Path path = ConfigPaths.apiConfig();
        ApiConfig cfg = new ApiConfig();
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path)) {
                JsonElement el = JsonParser.parseReader(r);
                if (el != null && el.isJsonObject()) {
                    JsonObject obj = el.getAsJsonObject();

                    if (obj.has("provider")) {
                        try {
                            cfg.provider = Provider.valueOf(obj.get("provider").getAsString());
                        } catch (Exception ignored) {
                        }
                    }
                    if (obj.has("base_url")) cfg.base_url = obj.get("base_url").getAsString();
                    else if (obj.has("endpoint")) cfg.base_url = obj.get("endpoint").getAsString();

                    if (obj.has("provider_path")) cfg.provider_path = obj.get("provider_path").getAsString();
                    if (obj.has("api_key")) cfg.api_key = obj.get("api_key").getAsString();
                    else if (obj.has("apiKey")) cfg.api_key = obj.get("apiKey").getAsString();
                    if (obj.has("model")) cfg.model = obj.get("model").getAsString();

                    if (obj.has("max_messages")) {
                        try {
                            cfg.max_messages = obj.get("max_messages").getAsInt();
                        } catch (Exception ignored) {
                        }
                    }
                    if (obj.has("max_chars")) {
                        try {
                            cfg.max_chars = obj.get("max_chars").getAsInt();
                        } catch (Exception ignored) {
                        }
                    }

                    if (obj.has("volc_app_id")) cfg.volc_app_id = obj.get("volc_app_id").getAsString();
                    if (obj.has("volc_token")) cfg.volc_token = obj.get("volc_token").getAsString();
                    if (obj.has("volc_cluster")) cfg.volc_cluster = obj.get("volc_cluster").getAsString();
                    if (obj.has("volc_asr_workflow"))
                        cfg.volc_asr_workflow = obj.get("volc_asr_workflow").getAsString();
                    if (obj.has("volc_result_type")) cfg.volc_result_type = obj.get("volc_result_type").getAsString();
                    if (obj.has("volc_show_utterances")) {
                        try {
                            cfg.volc_show_utterances = obj.get("volc_show_utterances").getAsBoolean();
                        } catch (Exception ignored) {
                        }
                    }
                    if (obj.has("volc_recv_timeout_sec")) {
                        try {
                            cfg.volc_recv_timeout_sec = obj.get("volc_recv_timeout_sec").getAsInt();
                        } catch (Exception ignored) {
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        } else {
            save(cfg); // generate initial file
        }
        SERVER_CACHE = cfg;
        LOADED = true;
        return SERVER_CACHE;
    }

    public static synchronized void save(ApiConfig config) {
        if (!canWrite()) return; // remote clients are not allowed to write
        Path path = ConfigPaths.apiConfig();
        try (Writer w = Files.newBufferedWriter(path)) {
            JsonUtils.GSON.toJson(config, w);
        } catch (Exception ignored) {
        }
        SERVER_CACHE = config.copy();
        LOADED = true;
    }

    /* Called by client when it receives a server snapshot */
    public static synchronized void updateFromServer(ApiConfig snapshot) {
        CLIENT_CACHE = snapshot.copy();
    }

    /* Used by server to create a snapshot (currently a full copy) */
    public static synchronized ApiConfig copyForSnapshot() {
        ApiConfig src = canWrite() ? load() : CLIENT_CACHE;
        if (src == null) src = new ApiConfig();
        return src.copy();
    }

    public enum Provider {OPENAI, COZE, VOLCENGINE}

    public static final class ApiConfig {
        public Provider provider = Provider.OPENAI;
        public String base_url = "";
        public String provider_path = "";
        public String api_key = "";
        public String model = "gpt-4o-mini";

        public Integer max_messages = null;
        public Integer max_chars = null;

        // VolcEngine (Streaming ASR)
        public String volc_app_id = "";
        public String volc_token = "";
        public String volc_cluster = "";
        public String volc_asr_workflow = "audio_in,resample,partition,vad,fe,decode";
        public String volc_result_type = "full";
        public boolean volc_show_utterances = true;
        public Integer volc_recv_timeout_sec = 5;

        public int effectiveMaxMessages() {
            return (max_messages == null || max_messages <= 0) ? 40 : max_messages;
        }

        public int effectiveMaxChars() {
            return (max_chars == null || max_chars <= 0) ? 16000 : max_chars;
        }

        public ApiConfig copy() {
            ApiConfig c = new ApiConfig();
            c.provider = provider;
            c.base_url = base_url;
            c.provider_path = provider_path;
            c.api_key = api_key;
            c.model = model;
            c.max_messages = max_messages;
            c.max_chars = max_chars;
            c.volc_app_id = volc_app_id;
            c.volc_token = volc_token;
            c.volc_cluster = volc_cluster;
            c.volc_asr_workflow = volc_asr_workflow;
            c.volc_result_type = volc_result_type;
            c.volc_show_utterances = volc_show_utterances;
            c.volc_recv_timeout_sec = volc_recv_timeout_sec;
            return c;
        }
    }
}