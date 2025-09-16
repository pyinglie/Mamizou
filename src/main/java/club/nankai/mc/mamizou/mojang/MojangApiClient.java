package club.nankai.mc.mamizou.mojang;

import club.nankai.mc.mamizou.util.Log;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight Mojang API client with simple in-memory caching.
 * Responsibilities:
 * - Resolve player name -> UUID
 * - Fetch profile -> extract skin/cape URLs
 * - Cache results with a TTL
 * <p>
 * Failure returns null (caller should gracefully fallback).
 */
public final class MojangApiClient {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final long CACHE_TTL_MS = 10 * 60 * 1000L; // 10 minutes
    private static final Map<String, CacheEntry> CACHE = new ConcurrentHashMap<>();

    private MojangApiClient() {
    }

    public static PlayerSkinInfo getPlayerSkinInfo(String playerName) {
        if (playerName == null || playerName.isBlank()) return null;
        String key = playerName.toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        CacheEntry ce = CACHE.get(key);
        if (ce != null && ce.expiresAt > now) {
            return ce.info;
        }
        try {
            String uuid = resolveUuid(playerName);
            if (uuid == null) return null;
            PlayerSkinInfo info = fetchProfile(uuid);
            if (info != null) {
                CACHE.put(key, new CacheEntry(info, now + CACHE_TTL_MS));
            }
            return info;
        } catch (Exception e) {
            Log.warn("MojangApiClient.getPlayerSkinInfo failed name={} ex={}", playerName, e.toString());
            return null;
        }
    }

    private static String resolveUuid(String playerName) throws Exception {
        String url = "https://api.mojang.com/users/profiles/minecraft/" + playerName;
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() / 100 != 2 || resp.body() == null || resp.body().isEmpty()) {
            return null; // 404 or empty -> player not found
        }
        try {
            JsonObject obj = JsonParser.parseString(resp.body()).getAsJsonObject();
            if (obj.has("id")) {
                return obj.get("id").getAsString();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static PlayerSkinInfo fetchProfile(String uuid) throws Exception {
        String url = "https://sessionserver.mojang.com/session/minecraft/profile/" + uuid + "?unsigned=false";
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() / 100 != 2 || resp.body() == null || resp.body().isEmpty()) {
            return null;
        }
        try {
            JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
            var props = root.getAsJsonArray("properties");
            if (props == null) return null;
            for (var el : props) {
                JsonObject p = el.getAsJsonObject();
                if (p.has("name") && "textures".equals(p.get("name").getAsString()) && p.has("value")) {
                    String b64 = p.get("value").getAsString();
                    String decoded = new String(Base64.getDecoder().decode(b64));
                    JsonObject texRoot = JsonParser.parseString(decoded).getAsJsonObject();
                    JsonObject textures = texRoot.getAsJsonObject("textures");
                    if (textures == null) continue;
                    String skinUrl = null;
                    String capeUrl = null;
                    if (textures.has("SKIN")) {
                        JsonObject skin = textures.getAsJsonObject("SKIN");
                        if (skin.has("url")) skinUrl = skin.get("url").getAsString();
                        // metadata 'slim' can be read here (if present); currently ignored
                    }
                    if (textures.has("CAPE")) {
                        JsonObject cape = textures.getAsJsonObject("CAPE");
                        if (cape.has("url")) capeUrl = cape.get("url").getAsString();
                    }
                    if (skinUrl != null) {
                        return new PlayerSkinInfo(skinUrl, capeUrl, false);
                    }
                }
            }
        } catch (Exception e) {
            Log.warn("MojangApiClient.parseProfile uuid={} ex={}", uuid, e.toString());
        }
        return null;
    }

    // Optional: purge expired cache entries. Current simple strategy is lazy cleanup.
    public static void purgeExpired() {
        long now = Instant.now().toEpochMilli();
        CACHE.entrySet().removeIf(e -> e.getValue().expiresAt <= now);
    }

    private record CacheEntry(PlayerSkinInfo info, long expiresAt) {
    }
}