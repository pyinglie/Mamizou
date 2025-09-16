package club.nankai.mc.mamizou.dialogue.config;

import club.nankai.mc.mamizou.storage.JsonUtils;
import club.nankai.mc.mamizou.util.ConfigPaths;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Independent dialogue configuration (Phase C):
 * - suggestion_pairs: number of user/assistant pairs to look back when generating suggested questions (default 3)
 * - keep_hidden_outdated: whether to keep outdated successful responses as hidden (default true)
 * - hidden_ttl_seconds: how long hidden-only-in-memory entries are kept, in seconds (default 600)
 * - max_messages / max_chars: override ApiConfig global limits (optional; if not set, ApiConfig values are used)
 * <p>
 * Note: this file is independent from api_config.json and is placed at config/mamizou/dialogue_config.json
 */
public final class DialogueConfigStorage {
    private static DialogueConfig CACHE;

    private DialogueConfigStorage() {
    }

    public static synchronized DialogueConfig load() {
        if (CACHE != null) return CACHE;
        Path path = ConfigPaths.root().resolve("dialogue_config.json");
        DialogueConfig cfg = new DialogueConfig();
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path)) {
                DialogueConfig tmp = JsonUtils.GSON.fromJson(r, DialogueConfig.class);
                if (tmp != null) cfg = tmp;
            } catch (Exception ignored) {
            }
        } else {
            save(cfg);
        }
        CACHE = cfg;
        return cfg;
    }

    public static synchronized void save(DialogueConfig cfg) {
        Path path = ConfigPaths.root().resolve("dialogue_config.json");
        try (Writer w = Files.newBufferedWriter(path)) {
            JsonUtils.GSON.toJson(cfg, w);
        } catch (Exception ignored) {
        }
        CACHE = cfg;
    }

    public static synchronized void invalidate() {
        CACHE = null;
    }

    public static final class DialogueConfig {
        public Integer max_messages;         // optional
        public Integer max_chars;            // optional
        public Integer suggestion_pairs = 3;
        public Boolean keep_hidden_outdated = true;
        public Integer hidden_ttl_seconds = 600;

        public int effectivePairs() {
            return suggestion_pairs == null || suggestion_pairs <= 0 ? 3 : suggestion_pairs;
        }

        public boolean keepHidden() {
            return keep_hidden_outdated == null ? true : keep_hidden_outdated;
        }

        public int hiddenTtlSec() {
            return hidden_ttl_seconds == null || hidden_ttl_seconds <= 0 ? 600 : hidden_ttl_seconds;
        }
    }
}