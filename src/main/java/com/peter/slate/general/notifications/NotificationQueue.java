package com.peter.slate.general.notifications;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.LongSupplier;

/** Latest toggle per module, bounded and timed with a monotonic clock. */
public final class NotificationQueue {
    static final long DURATION = 2_000_000_000L;
    private static final int LIMIT = 3;

    public record Entry(String module, boolean enabled, long shownAt) { }

    private final LinkedHashMap<String, Entry> entries = new LinkedHashMap<>();
    private final LongSupplier clock;

    public NotificationQueue(LongSupplier clock) {
        this.clock = clock;
    }

    public void toggle(String module, boolean enabled) {
        if (module == null || module.isBlank()) return;
        prune();
        String key = module.strip().toLowerCase(Locale.ROOT);
        entries.remove(key);
        entries.put(key, new Entry(module.strip(), enabled, clock.getAsLong()));
        while (entries.size() > LIMIT) entries.pollFirstEntry();
    }

    public List<Entry> visible() {
        prune();
        return List.copyOf(entries.values());
    }

    public void clear() {
        entries.clear();
    }

    static float remaining(Entry entry, long now) {
        return Math.clamp(1F - (float)(now - entry.shownAt()) / DURATION, 0F, 1F);
    }

    static float opacity(Entry entry, long now) {
        long elapsed = Math.max(0, now - entry.shownAt());
        return Math.min(Math.clamp(elapsed / 150_000_000F, 0F, 1F),
            Math.clamp((DURATION - elapsed) / 220_000_000F, 0F, 1F));
    }

    private void prune() {
        long now = clock.getAsLong();
        entries.values().removeIf(entry -> now - entry.shownAt() >= DURATION);
    }
}
