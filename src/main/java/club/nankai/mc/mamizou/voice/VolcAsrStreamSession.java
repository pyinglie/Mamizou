package club.nankai.mc.mamizou.voice;

import club.nankai.mc.mamizou.network.packet.VoiceStreamPartialPacket;
import club.nankai.mc.mamizou.storage.ApiConfigStorage;
import club.nankai.mc.mamizou.util.Log;
import club.nankai.mc.mamizou.voice.volc.AsrWsClient;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A streaming ASR session that connects to Volcengine's WebSocket and pushes
 * incremental recognition results back to the client.
 */
public class VolcAsrStreamSession {

    private final UUID playerId;
    private final ServerPlayer player;
    private final String npcId;
    private final String sessionId;
    private final ApiConfigStorage.ApiConfig cfg;
    private final ExecutorService exec;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private AsrWsClient ws;

    public VolcAsrStreamSession(ServerPlayer player, String npcId, String sessionId, ApiConfigStorage.ApiConfig cfg) {
        this.playerId = player.getUUID();
        this.player = player;
        this.npcId = npcId;
        this.sessionId = sessionId;
        this.cfg = cfg;
        this.exec = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "VolcASR-" + sessionId);
            t.setDaemon(true);
            return t;
        });
    }

    public void start(int sampleRate) {
        exec.submit(() -> {
            try {
                AsrWsClient.Config c = new AsrWsClient.Config();
                c.appid = cfg.volc_app_id;
                c.token = cfg.volc_token;
                c.cluster = cfg.volc_cluster;
                c.workflow = cfg.volc_asr_workflow;
                c.showUtterances = cfg.volc_show_utterances;
                c.resultType = cfg.volc_result_type;
                c.sampleRate = sampleRate;

                ws = new AsrWsClient(c, new AsrWsClient.Listener() {
                    @Override
                    public void onOpen(AsrWsClient c) {
                    }

                    @Override
                    public void onPartial(String text, boolean stable) {
                        if (closed.get() || text == null || text.isBlank()) return;
                        sendPartial(text, false);
                    }

                    @Override
                    public void onFinal(String full) {
                        if (!closed.get()) {
                            sendPartial(full == null ? "" : full, true);
                            close();
                        }
                    }

                    @Override
                    public void onError(Throwable t) {
                        Log.warn("ASR error sid={} ex={}", sessionId, t.toString());
                        sendPartial("[ASR error]", true);
                        close();
                    }

                    @Override
                    public void onClose() {
                        // Already handled in onFinal / onError
                    }
                });
                ws.connectAsync();
            } catch (Exception e) {
                Log.warn("VolcAsrStreamSession start fail sid={} ex={}", sessionId, e.toString());
                sendPartial("[ASR connection failed]", true);
                close();
            }
        });
    }

    public void feed(byte[] pcm, boolean last) {
        if (closed.get()) return;
        exec.submit(() -> {
            if (ws != null && ws.isOpen()) {
                ws.sendAudio(pcm, last);
            }
            if (last) {
                // Wait for server final; do not close immediately
            }
        });
    }

    private void sendPartial(String text, boolean isFinal) {
        PacketDistributor.sendToPlayer(player,
                new VoiceStreamPartialPacket(npcId, sessionId, text, isFinal));
    }

    public void close() {
        if (!closed.compareAndSet(false, true)) return;
        exec.submit(() -> {
            try {
                if (ws != null) ws.close();
            } catch (Exception ignored) {
            }
        });
        exec.shutdownNow();
        VoiceStreamSessionManager.remove(playerId, sessionId);
    }
}