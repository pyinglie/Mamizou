package club.nankai.mc.mamizou.client.voice;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Voice recording implementation based on Java Sound (TargetDataLine).
 * Replaces the OpenAL version to avoid alcCapture* compile errors.
 * <p>
 * Format: PCM 16 kHz, 16-bit, mono, little-endian, signed.
 * Provides:
 * - start()/stop()
 * - tick(): silence/duration detection
 * - drainFrame(int samples) / drainAll()
 * - buildAllPcm(): merge all recorded audio (one-shot mode)
 * - getLastRms(): RMS of the last batch
 * <p>
 * Threading model:
 * - start() launches a dedicated capture thread that continuously reads fixed-size chunks (READ_CHUNK_BYTES)
 * from the TargetDataLine and writes them into streamBuffer and chunkList.
 * - drainFrame / drainAll synchronize with the capture thread to ensure mutual exclusion.
 * <p>
 * Silence policy:
 * - Each update with RMS > SILENCE_RMS_THRESHOLD refreshes lastSoundMs
 * - If SILENCE_MS passes without sufficient volume, the recorder auto-stops and listener.onSilenceTimeout() is called
 * <p>
 * Notes:
 * - If the OS or Java Sound does not support microphone access, the recorder will fall back and notify the user.
 * - On Windows/macOS, the OS may prompt for microphone permission the first time it is used.
 */
public class VoiceRecorder {

    // -------------------- Constants --------------------
    private static final int SAMPLE_RATE = 16_000;
    private static final int CHANNELS = 1;
    private static final int BYTES_PER_SAMPLE = 2;
    private static final AudioFormat FORMAT = new AudioFormat(
            AudioFormat.Encoding.PCM_SIGNED,
            SAMPLE_RATE,
            16,
            CHANNELS,
            CHANNELS * BYTES_PER_SAMPLE,
            SAMPLE_RATE,
            false // little-endian
    );
    private static final int READ_CHUNK_MS = 40;                 // read 40 ms per chunk
    private static final int READ_CHUNK_BYTES = SAMPLE_RATE / (1000 / READ_CHUNK_MS) * BYTES_PER_SAMPLE;
    private static final int MAX_MS = 60_000;                    // max 60 s
    private static final int SILENCE_MS = 5_000;                 // auto-stop after 5 s of silence
    private static final double SILENCE_RMS_THRESHOLD = 500.0;   // adjustable per device sensitivity
    // -------------------- State --------------------
    private final Listener listener;
    // Accumulated chunks (one-shot mode)
    private final List<byte[]> chunkList = new ArrayList<>();
    // Streaming buffer (for drainFrame / drainAll)
    private final ByteArrayOutputStream streamBuffer = new ByteArrayOutputStream(128 * 1024);
    private TargetDataLine line;
    private Thread captureThread;
    private volatile boolean running = false;
    private long startMs;
    private long lastSoundMs;
    private volatile double lastRms;

    public VoiceRecorder(Listener listener) {
        this.listener = listener;
    }

    // -------------------- Public API --------------------
    public boolean isRecording() {
        return running;
    }

    public int sampleRate() {
        return SAMPLE_RATE;
    }

    public double getLastRms() {
        return lastRms;
    }

    /**
     * Start recording.
     */
    public void start() {
        if (running) return;
        try {
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
            if (!AudioSystem.isLineSupported(info)) {
                fail("[Voice] 系统不支持所需音频格式");
                return;
            }
            line = (TargetDataLine) AudioSystem.getLine(info);
            // Buffer size: at least 200 ms
            int bufBytes = SAMPLE_RATE * BYTES_PER_SAMPLE / 5;
            line.open(FORMAT, bufBytes);
            line.start();

            running = true;
            startMs = System.currentTimeMillis();
            lastSoundMs = startMs;
            lastRms = 0;
            synchronized (this) {
                chunkList.clear();
                streamBuffer.reset();
            }

            captureThread = new Thread(this::captureLoop, "Mamizou-VoiceCapture");
            captureThread.setDaemon(true);
            captureThread.start();
        } catch (Exception e) {
            fail("[Voice] 打开麦克风失败: " + e.getMessage());
        }
    }

    /**
     * Called each tick to check duration and silence.
     */
    public void tick() {
        if (!running) return;
        long now = System.currentTimeMillis();
        if (now - startMs >= MAX_MS) {
            stopInternal();
            if (listener != null) listener.onMaxDuration();
            return;
        }
        if (now - lastSoundMs >= SILENCE_MS) {
            stopInternal();
            if (listener != null) listener.onSilenceTimeout();
        }
    }

    /**
     * Stop recording manually.
     */
    public void stop() {
        if (!running) return;
        stopInternal();
    }

    /**
     * Drain a frame (16-bit samples). Returns null if insufficient data.
     */
    public synchronized byte[] drainFrame(int targetSamples) {
        int targetBytes = targetSamples * BYTES_PER_SAMPLE;
        if (streamBuffer.size() < targetBytes) return null;
        byte[] all = streamBuffer.toByteArray();
        byte[] frame = new byte[targetBytes];
        System.arraycopy(all, 0, frame, 0, targetBytes);
        byte[] rest = new byte[all.length - targetBytes];
        System.arraycopy(all, targetBytes, rest, 0, rest.length);
        streamBuffer.reset();
        try {
            streamBuffer.write(rest);
        } catch (Exception ignored) {
        }
        return frame;
    }

    /**
     * Drain and clear all remaining data.
     */
    public synchronized byte[] drainAll() {
        byte[] all = streamBuffer.toByteArray();
        streamBuffer.reset();
        return all;
    }

    /**
     * Merge all captured raw PCM (one-shot mode).
     */
    public synchronized byte[] buildAllPcm() {
        int total = 0;
        for (byte[] c : chunkList) total += c.length;
        byte[] out = new byte[total];
        int off = 0;
        for (byte[] c : chunkList) {
            System.arraycopy(c, 0, out, off, c.length);
            off += c.length;
        }
        return out;
    }

    // -------------------- Internal implementation --------------------
    private void captureLoop() {
        byte[] buf = new byte[READ_CHUNK_BYTES];
        while (running) {
            int read;
            try {
                read = line.read(buf, 0, buf.length);
            } catch (Exception e) {
                break;
            }
            if (read <= 0) continue;

            // Copy current chunk to avoid later overwrite by reuse
            byte[] copy = new byte[read];
            System.arraycopy(buf, 0, copy, 0, read);

            // Write to accumulated list and streaming buffer
            synchronized (this) {
                chunkList.add(copy);
                try {
                    streamBuffer.write(copy);
                } catch (Exception ignored) {
                }
            }

            // Update RMS and silence tracking
            updateRms(copy, read);
            if (lastRms > SILENCE_RMS_THRESHOLD) {
                lastSoundMs = System.currentTimeMillis();
            }
        }
    }

    private void updateRms(byte[] data, int len) {
        // 16-bit little-endian
        long sumSq = 0;
        int samples = len / 2;
        for (int i = 0; i < samples; i++) {
            int idx = i * 2;
            int val = (short) ((data[idx + 1] << 8) | (data[idx] & 0xFF));
            sumSq += (long) val * val;
        }
        if (samples > 0) {
            lastRms = Math.sqrt(sumSq / (double) samples);
        }
    }

    private void stopInternal() {
        running = false;
        try {
            if (line != null) {
                line.stop();
                line.close();
            }
        } catch (Exception ignored) {
        }
        line = null;
        if (captureThread != null) {
            try {
                captureThread.join(200);
            } catch (InterruptedException ignored) {
            }
            captureThread = null;
        }
    }

    private void fail(String msg) {
        running = false;
        line = null;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                mc.execute(() -> mc.player.displayClientMessage(Component.literal(msg), true));
            }
        } catch (Exception ignored) {
        }
    }

    public interface Listener {
        void onMaxDuration();

        void onSilenceTimeout();
    }
}
