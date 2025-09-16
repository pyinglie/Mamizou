package club.nankai.mc.mamizou.storage;

import club.nankai.mc.mamizou.skin.SkinData;
import club.nankai.mc.mamizou.util.ConfigPaths;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class SkinCacheStorage {
    private static Map<String, String> cache; // key -> file path

    private SkinCacheStorage() {
    }

    private static void ensureLoaded() {
        if (cache != null) return;
        cache = new HashMap<>();
        Path path = ConfigPaths.skinCache();
        try {
            if (Files.exists(path)) {
                @SuppressWarnings("unchecked") Map<String, String> m = JsonUtils.GSON.fromJson(Files.newBufferedReader(path), Map.class);
                if (m != null) cache.putAll(m);
            }
        } catch (Exception ignored) {
        }
    }

    private static void save() {
        Path path = ConfigPaths.skinCache();
        try {
            Files.createDirectories(path.getParent());
            JsonUtils.GSON.toJson(cache, Files.newBufferedWriter(path));
        } catch (Exception ignored) {
        }
    }

    public static Path getCachedPath(SkinData data) {
        ensureLoaded();
        String v = cache.get(keyOf(data));
        return v == null ? null : Path.of(v);
    }

    public static void put(SkinData data, Path file) {
        ensureLoaded();
        cache.put(keyOf(data), file.toAbsolutePath().toString());
        save();
    }

    public static Path writeToCache(InputStream input) throws Exception {
        Path dir = ConfigPaths.skins();
        Files.createDirectories(dir);
        Path tmp = Files.createTempFile(dir, "skin_", ".png");
        try (OutputStream out = Files.newOutputStream(tmp)) {
            input.transferTo(out);
        }
        return tmp;
    }

    private static String keyOf(SkinData data) {
        return data.getSourceType() + "|" + data.getModelType() + "|" + data.getValue();
    }
}

