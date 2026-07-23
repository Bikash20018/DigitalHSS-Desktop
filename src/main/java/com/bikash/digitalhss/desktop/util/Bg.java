package com.bikash.digitalhss.desktop.util;

import javafx.application.Platform;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Runs blocking work (network) off the JavaFX Application Thread, then delivers
 * the result back on the FX thread. Keeps screen code free of threading noise.
 */
public final class Bg {
    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(
            Math.max(4, Runtime.getRuntime().availableProcessors()),
            r -> {
                Thread t = new Thread(r, "hss-bg-" + SEQ.incrementAndGet());
                t.setDaemon(true);
                return t;
            });

    private Bg() {}

    /** Run {@code work} in the background; on success call {@code onOk}, on error {@code onErr} (both on FX thread). */
    public static <T> void run(Supplier<T> work, Consumer<T> onOk, Consumer<Throwable> onErr) {
        POOL.submit(() -> {
            try {
                T result = work.get();
                Platform.runLater(() -> onOk.accept(result));
            } catch (Throwable t) {
                Platform.runLater(() -> onErr.accept(t));
            }
        });
    }

    public static void run(Runnable work, Runnable onOk, Consumer<Throwable> onErr) {
        run(() -> { work.run(); return null; }, v -> onOk.run(), onErr);
    }

    public static void shutdown() {
        POOL.shutdownNow();
    }
}
