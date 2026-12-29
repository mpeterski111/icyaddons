package com.peter.slate.core.backend;

import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Opens while the owned boss is visible, before the delayed quest-complete chat. */
final class SlayerDropWindow {
    record Window(Object tracker, List<Vec3> positions, List<Vec3> others, long opened, long until) {
        boolean accepts(Vec3 position, int entityAge, long now) {
            if (now >= until || entityAge > (now - opened) / 50_000_000L + 6) return false;
            double own = positions.stream().mapToDouble(position::distanceToSqr).min().orElse(Double.POSITIVE_INFINITY);
            double other = others.stream().mapToDouble(position::distanceToSqr).min().orElse(Double.POSITIVE_INFINITY);
            return own <= 64 && own + 0.25 < other;
        }
    }
    private Window window;
    void watch(Object tracker, List<Vec3> positions, List<Vec3> others, long now) {
        if (tracker == null || positions.isEmpty()) return;
        long opened = window == null || window.tracker() != tracker || now >= window.until() ? now : window.opened();
        window = new Window(tracker, List.copyOf(positions), List.copyOf(others), opened, now + 3_000_000_000L);
    }
    void completed(long now) {
        if (window != null && now < window.until())
            window = new Window(window.tracker(), window.positions(), window.others(), window.opened(), now + 5_000_000_000L);
    }
    Window current(long now) {
        if (window != null && now >= window.until()) window = null;
        return window;
    }
    void clear() { window = null; }
}
