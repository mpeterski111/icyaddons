package com.peter.slate.core.backend;

import java.util.HashMap;
import java.util.Map;

/** Associates a ground preview with its eventual pickup, including partial stacks. */
final class GroundPickupLedger {
    record Drop(Object tracker, String item, int amount, long time) { }
    private final Map<Integer, Drop> drops = new HashMap<>();

    int observe(int entity, Object tracker, String item, int amount, long now) {
        if (tracker == null || item == null || item.isBlank() || amount <= 0) return 0;
        Drop previous = drops.get(entity);
        int covered = previous != null && previous.tracker() == tracker && previous.item().equals(item) ? previous.amount() : 0;
        if (amount <= covered || drops.size() >= 512 && previous == null) return 0;
        drops.put(entity, new Drop(tracker, item, amount, now));
        return amount - covered;
    }

    Drop consume(int entity, int amount) {
        Drop drop = drops.get(entity);
        if (drop == null || amount <= 0) return null;
        int covered = Math.min(amount, drop.amount());
        if (covered == drop.amount()) drops.remove(entity);
        else drops.put(entity, new Drop(drop.tracker(), drop.item(), drop.amount() - covered, drop.time()));
        return new Drop(drop.tracker(), drop.item(), covered, drop.time());
    }
    Drop get(int entity) { return drops.get(entity); }
    void expire(long now) { drops.values().removeIf(drop -> now - drop.time() >= 10_000_000_000L); }
    void clear() { drops.clear(); }
}
