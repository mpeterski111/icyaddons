package com.peter.slate.general.witherimpact;

import java.util.Locale;
import java.util.function.LongSupplier;

/** Input only arms detection. A confirmed shield cue starts the healing cooldown. */
final class WitherImpactState {
    private final LongSupplier clock;
    private long attemptedAt, confirmedAt;
    private boolean armed, seen;
    WitherImpactState(LongSupplier clock) { this.clock = clock; }
    void attempt() { attemptedAt = clock.getAsLong(); armed = true; }
    boolean confirm() {
        long now = clock.getAsLong();
        if (!armed || now - attemptedAt < 0 || now - attemptedAt > 1_000_000_000L) return false;
        armed = false;
        if (seen && now - confirmedAt < 150_000_000L) return false;
        confirmedAt = now; seen = true; return true;
    }
    void reject() { armed = false; }
    void clear() { armed = seen = false; }
    boolean seen() { return seen; }
    long remainingMillis() { return seen ? Math.max(0, (5_000_000_000L - (clock.getAsLong() - confirmedAt) + 999_999) / 1_000_000) : 0; }
    static String text(long remaining, boolean label, boolean milliseconds) {
        String value = remaining <= 0 ? "Ready" : milliseconds ? remaining + "ms"
            : String.format(Locale.ROOT, "%.1fs", Math.ceil(remaining / 100.0) / 10);
        return (label ? "Wither Impact: " : "") + value;
    }
}
