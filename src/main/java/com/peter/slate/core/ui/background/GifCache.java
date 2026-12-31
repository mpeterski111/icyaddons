package com.peter.slate.core.ui.background;

import java.nio.file.Path;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;

/** One bounded decoded animation, shared across menu opens. No file work on cache hits. */
final class GifCache {
    @FunctionalInterface interface Decoder { GifAnimation read(Path path) throws Exception; }
    private final Executor executor;
    private final Decoder decoder;
    private Path path;
    private FutureTask<GifAnimation> loading;

    GifCache(Executor executor, Decoder decoder) {
        this.executor = executor;
        this.decoder = decoder;
    }

    synchronized Future<GifAnimation> request(Path file) {
        Path normalized = file.toAbsolutePath().normalize();
        if (!normalized.equals(path) || loading == null) {
            clear();
            path = normalized;
            loading = new FutureTask<>(() -> decoder.read(normalized));
            executor.execute(loading);
        }
        return loading;
    }

    synchronized void clear() {
        if (loading != null) loading.cancel(true);
        loading = null;
        path = null;
    }
}
