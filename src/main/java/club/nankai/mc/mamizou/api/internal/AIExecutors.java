package club.nankai.mc.mamizou.api.internal;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * Shared bounded thread pool for AI HTTP calls to avoid ForkJoinPool usage.
 */
public final class AIExecutors {
    public static final ExecutorService EXECUTOR;

    static {
        int size = Math.max(2, Math.min(6, Runtime.getRuntime().availableProcessors() / 2));
        EXECUTOR = Executors.newFixedThreadPool(size, new ThreadFactory() {
            private int idx = 0;

            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "Mamizou-AI-" + (idx++));
                t.setDaemon(true);
                return t;
            }
        });
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            EXECUTOR.shutdown();
            try {
                EXECUTOR.awaitTermination(3, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
        }));
    }

    private AIExecutors() {
    }
}