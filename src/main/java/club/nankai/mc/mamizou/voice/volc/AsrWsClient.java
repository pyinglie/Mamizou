package club.nankai.mc.mamizou.voice.volc;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Volcengine openspeech v2 ASR WebSocket client (simplified and callback-based
 * from the official demo).
 * Keeps only:
 * - connecting and sending the parameter frame
 * - sending audio frames (GZIP compressed)
 * - parsing incremental and final server responses
 * <p>
 * Not implemented: complex reconnect/heartbeat/signature (token mode).
 */
public class AsrWsClient extends WebSocketClient {

    private static final Logger LOGGER = LoggerFactory.getLogger("VolcASR");
    private static final String URL = "wss://openspeech.bytedance.com/api/v2/asr";
    private final ObjectMapper mapper = new ObjectMapper()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private final Listener listener;
    private final Config cfg;
    private byte[] paramFrame;
    public AsrWsClient(Config cfg, Listener listener) throws Exception {
        super(new URI(URL));
        this.cfg = cfg;
        this.listener = listener;
    }

    public CompletableFuture<Void> connectAsync() {
        CompletableFuture<Void> fut = new CompletableFuture<>();
        try {
            paramFrame = buildParamFrame();
            setAuthHeader();
            this.connect();
            fut.complete(null);
        } catch (Exception e) {
            fut.completeExceptionally(e);
        }
        return fut;
    }

    public void sendAudio(byte[] pcm, boolean isLast) {
        try {
            byte[] frame = buildAudioFrame(pcm, isLast);
            send(frame);
        } catch (Exception e) {
            if (listener != null) listener.onError(e);
        }
    }

    @Override
    public void onOpen(ServerHandshake handsh) {
        try {
            send(paramFrame);
        } catch (Exception e) {
            if (listener != null) listener.onError(e);
        }
        if (listener != null) listener.onOpen(this);
    }

    @Override
    public void onMessage(String s) {
        // Protocol uses binary frames; ignore text messages here
    }

    @Override
    public void onMessage(ByteBuffer bytes) {
        try {
            Response r = parse(bytes);
            if (r == null) return;
            if (r.code != 1000) {
                if (listener != null)
                    listener.onError(new RuntimeException("ASR code=" + r.code + " msg=" + r.message));
                return;
            }
            if (r.result != null) {
                for (Response.Result rr : r.result) {
                    if (rr.utterances != null) {
                        for (Response.Utt u : rr.utterances) {
                            if (listener != null) listener.onPartial(u.text, u.definite);
                        }
                    } else if (rr.text != null) {
                        if (listener != null) listener.onPartial(rr.text, false);
                    }
                }
            }
            if (r.sequence < 0) {
                String finalText = (r.result != null && r.result.length > 0 && r.result[0].text != null)
                        ? r.result[0].text : "";
                if (listener != null) listener.onFinal(finalText);
            }
        } catch (Exception e) {
            if (listener != null) listener.onError(e);
        }
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        if (listener != null) listener.onClose();
    }

    @Override
    public void onError(Exception ex) {
        if (listener != null) listener.onError(ex);
    }

    private byte[] buildParamFrame() throws Exception {
        int headerLen = 4;
        byte[] header = new byte[headerLen];
        header[0] = (byte) ((0b0001 << 4) | (headerLen >> 2));
        header[1] = (byte) ((0b0001 << 4) | 0); // FULL_CLIENT_REQUEST
        header[2] = (byte) ((0b0001 << 4) | 0b0001); // JSON + GZIP
        header[3] = 0;

        ParamRoot root = new ParamRoot();
        root.app = new ParamRoot.App(cfg.appid, cfg.cluster, cfg.token);
        root.user = new ParamRoot.User("server");
        root.request = new ParamRoot.Request(UUID.randomUUID().toString(), cfg.workflow, 1, cfg.showUtterances,
                cfg.resultType, 1);
        root.audio = new ParamRoot.Audio(cfg.format, cfg.codec, cfg.sampleRate, cfg.bits, cfg.channels);

        byte[] json = mapper.writeValueAsBytes(root);
        byte[] gz = gzip(json);
        byte[] len = ByteBuffer.allocate(4).putInt(gz.length).array();
        return concat(header, len, gz);
    }

    private byte[] buildAudioFrame(byte[] audio, boolean isLast) throws Exception {
        int headerLen = 4;
        byte[] header = new byte[headerLen];
        header[0] = (byte) ((0b0001 << 4) | (headerLen >> 2));
        header[1] = (byte) ((0b0010 << 4) | (isLast ? 0b0010 : 0)); // AUDIO_ONLY_CLIENT_REQUEST + negative seq flag on last
        header[2] = (byte) ((0b0001 << 4) | 0b0001); // JSON+GZIP (compressed audio)
        header[3] = 0;
        byte[] gz = gzip(audio);
        byte[] len = ByteBuffer.allocate(4).putInt(gz.length).array();
        return concat(header, len, gz);
    }

    private Response parse(ByteBuffer bb) throws Exception {
        byte[] all = bb.array();
        int headerLen = (all[0] & 0x0F) << 2;
        int msgType = (all[1] & 0xF0) >> 4;
        int compress = (all[2] & 0x0F);
        int offset = headerLen;
        int payloadLen = 0;

        if (msgType == 0b1001) { // FULL_SERVER_RESPONSE
            payloadLen = ByteBuffer.wrap(all, offset, 4).getInt();
            offset += 4;
        } else if (msgType == 0b1011) { // ACK
            int seq = ByteBuffer.wrap(all, offset, 4).getInt();
            offset += 4;
            if (all.length - offset >= 4) {
                payloadLen = ByteBuffer.wrap(all, offset, 4).getInt();
                offset += 4;
            }
        } else if (msgType == 0b1111) { // ERROR
            int code = ByteBuffer.wrap(all, offset, 4).getInt();
            offset += 4;
            payloadLen = ByteBuffer.wrap(all, offset, 4).getInt();
            offset += 4;
        } else {
            LOGGER.debug("Unsupported msgType={}", msgType);
        }

        byte[] payload = new byte[all.length - offset];
        System.arraycopy(all, offset, payload, 0, payload.length);
        if (compress == 0b0001) payload = gunzip(payload);
        if (payload.length == 0) return null;
        return mapper.readValue(payload, Response.class);
    }

    private void setAuthHeader() {
        // Token mode
        addHeader("Authorization", "Bearer; " + cfg.token);
    }

    private byte[] gzip(byte[] d) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream(d.length);
        try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
            gz.write(d);
        }
        return out.toByteArray();
    }

    private byte[] gunzip(byte[] d) throws Exception {
        ByteArrayInputStream in = new ByteArrayInputStream(d);
        try (GZIPInputStream gz = new GZIPInputStream(in);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[1024];
            int len;
            while ((len = gz.read(buf)) > 0) out.write(buf, 0, len);
            return out.toByteArray();
        }
    }

    private byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] p : parts) total += p.length;
        byte[] out = new byte[total];
        int off = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, off, p.length);
            off += p.length;
        }
        return out;
    }

    public interface Listener {
        void onOpen(AsrWsClient c);

        void onPartial(String text, boolean stable);

        void onFinal(String full);

        void onError(Throwable t);

        void onClose();
    }

    public static class Config {
        public String appid;
        public String token;
        public String cluster;
        public String workflow;
        public boolean showUtterances;
        public String resultType;
        public String format = "wav";
        public String codec = "raw";
        public int sampleRate = 16000;
        public int bits = 16;
        public int channels = 1;
    }

    // ==== Param DTOs ====
    public static class ParamRoot {
        public App app;
        public User user;
        public Request request;
        public Audio audio;

        public static class App {
            public String appid;
            public String cluster;
            public String token;

            public App() {
            }

            public App(String a, String c, String t) {
                appid = a;
                cluster = c;
                token = t;
            }
        }

        public static class User {
            public String uid;

            public User() {
            }

            public User(String u) {
                uid = u;
            }
        }

        public static class Request {
            public String reqid;
            public String workflow;
            public int nbest;
            public boolean show_utterances;
            public String result_type;
            public int sequence;

            public Request() {
            }

            public Request(String r, String w, int nb, boolean s, String rt, int seq) {
                reqid = r;
                workflow = w;
                nbest = nb;
                show_utterances = s;
                result_type = rt;
                sequence = seq;
            }
        }

        public static class Audio {
            public String format;
            public String codec;
            public int rate;
            public int bits;
            public int channels;

            public Audio() {
            }

            public Audio(String f, String c, int r, int b, int ch) {
                format = f;
                codec = c;
                rate = r;
                bits = b;
                channels = ch;
            }
        }
    }

    // ==== Response DTOs ====
    public static class Response {
        public String reqid;
        public int code;
        public String message;
        public int sequence;
        public Result[] result;

        public static class Result {
            public String text;
            public Utt[] utterances;
        }

        public static class Utt {
            public String text;
            public int start_time;
            public int end_time;
            public boolean definite;
        }
    }
}

