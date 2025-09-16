package club.nankai.mc.mamizou.voice;

import club.nankai.mc.mamizou.network.packet.VoiceStreamChunkPacket;
import club.nankai.mc.mamizou.network.packet.VoiceStreamStartPacket;
import club.nankai.mc.mamizou.storage.ApiConfigStorage;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages all players' streaming voice sessions.
 */
public final class VoiceStreamSessionManager {
    private static final Map<String, VolcAsrStreamSession> SESSIONS = new ConcurrentHashMap<>();

    private VoiceStreamSessionManager() {
    }

    private static String key(UUID player, String sessionId) {
        return player + "|" + sessionId;
    }

    public static void startSession(ServerPlayer sp, VoiceStreamStartPacket pkt, ApiConfigStorage.ApiConfig cfg) {
        // Clean up existing sessions for the player (limit to 1)
        SESSIONS.keySet().removeIf(k -> k.startsWith(sp.getUUID().toString() + "|"));
        VolcAsrStreamSession session = new VolcAsrStreamSession(sp, pkt.npcId(), pkt.sessionId(), cfg);
        SESSIONS.put(key(sp.getUUID(), pkt.sessionId()), session);
        session.start(pkt.sampleRate());
    }

    public static void feedChunk(ServerPlayer sp, VoiceStreamChunkPacket pkt) {
        VolcAsrStreamSession session = SESSIONS.get(key(sp.getUUID(), pkt.sessionId()));
        if (session == null) return;
        session.feed(pkt.audio(), pkt.last());
        if (pkt.last()) {
            // Wait for final callback
        }
    }

    public static void remove(UUID player, String sessionId) {
        SESSIONS.remove(key(player, sessionId));
    }

    public static void stopAllFor(UUID player) {
        SESSIONS.entrySet().removeIf(e -> {
            if (e.getKey().startsWith(player.toString() + "|")) {
                e.getValue().close();
                return true;
            }
            return false;
        });
    }
}