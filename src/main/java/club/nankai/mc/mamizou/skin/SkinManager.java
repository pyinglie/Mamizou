package club.nankai.mc.mamizou.skin;

import club.nankai.mc.mamizou.mojang.MojangApiClient;
import club.nankai.mc.mamizou.mojang.PlayerSkinInfo;
import club.nankai.mc.mamizou.storage.SkinCacheStorage;
import club.nankai.mc.mamizou.util.ConfigPaths;
import club.nankai.mc.mamizou.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Loads skins from local file, URL, or Mojang player name.
 * Saves to local cache and returns the cached file path.
 * <p>
 * (Refactored) Mojang name -> uuid/profile resolution moved to MojangApiClient.
 */
public final class SkinManager {
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private SkinManager() {
    }

    public static CompletableFuture<Path> loadSkinAsync(SkinData data) {
        Objects.requireNonNull(data);
        return CompletableFuture.supplyAsync(() -> {
            try {
                Path cached = SkinCacheStorage.getCachedPath(data);
                if (cached != null && Files.exists(cached)) {
                    return cached;
                }
                Path downloaded = switch (data.getSourceType()) {
                    case LOCAL_FILE -> resolveLocalFile(data.getValue());
                    case URL -> downloadToCache(data.getValue());
                    case PLAYER_NAME -> downloadFromMojang(data.getValue());
                };
                if (downloaded != null && Files.exists(downloaded)) {
                    SkinCacheStorage.put(data, downloaded);
                    return downloaded;
                }
            } catch (Exception e) {
                Log.error("SkinManager.loadSkinAsync failed: {}", e.toString());
            }
            return null;
        });
    }

    private static Path resolveLocalFile(String value) {
        Path p = Path.of(value);
        if (!p.isAbsolute()) {
            p = ConfigPaths.skins().resolve(value).normalize();
        }
        if (Files.exists(p)) return p;
        else return null;
    }

    private static Path downloadToCache(String url) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).GET().build();
        HttpResponse<byte[]> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (resp.statusCode() / 100 != 2) return null;
        byte[] bytes = resp.body();
        if (bytes == null || bytes.length == 0) return null;
        try (InputStream in = new java.io.ByteArrayInputStream(bytes)) {
            return SkinCacheStorage.writeToCache(in);
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    /**
     * Refactored: now uses MojangApiClient for player name resolution and profile parsing.
     */
    private static Path downloadFromMojang(String playerName) throws IOException, InterruptedException {
        PlayerSkinInfo info = MojangApiClient.getPlayerSkinInfo(playerName);
        if (info == null || info.getSkinUrl() == null) return null;
        return downloadToCache(info.getSkinUrl());
    }

    // (Removed) resolveUuid / resolveSkinTextureUrl now live in MojangApiClient
}