package com.peter.slate.core.backend;

import java.util.*;
import java.util.function.LongSupplier;

/** Display-only receipts. Authoritative tracker data is never changed or suppressed. */
final class PickupLedger {
    private record Receipt(long time, int amount) { }
    private final LongSupplier clock;
    private final Map<Object, Map<String, Deque<Receipt>>> pending = new IdentityHashMap<>();
    private final Map<Object, Map<String, Deque<Receipt>>> confirmed = new IdentityHashMap<>();
    private static final long PENDING_LIFETIME = 30_000_000_000L;
    private static final long CONFIRMED_LIFETIME = 2_000_000_000L;

    PickupLedger(LongSupplier clock) { this.clock = clock; }

    synchronized boolean pickup(Object tracker, String item, int amount) {
        if (tracker == null || item == null || item.isBlank() || amount <= 0) return false;
        int remaining = consume(confirmed, tracker, item, amount, CONFIRMED_LIFETIME);
        if (remaining == 0) return false;
        var receipts = queue(pending, tracker, item);
        // A pathological packet stream must not create an unbounded display queue.
        if (receipts.size() >= 256) receipts.removeFirst();
        receipts.addLast(new Receipt(clock.getAsLong(), remaining));
        return true;
    }

    synchronized void confirm(Object tracker, String item, int amount, boolean command) {
        if (tracker == null || item == null) return;
        if (command) {
            remove(pending, tracker, item);
            remove(confirmed, tracker, item);
        } else if (amount > 0) {
            int remaining = consume(pending, tracker, item, amount, PENDING_LIFETIME);
            if (remaining > 0) {
                var receipts = queue(confirmed, tracker, item);
                if (receipts.size() >= 256) receipts.removeFirst();
                receipts.addLast(new Receipt(clock.getAsLong(), remaining));
            }
        }
    }

    synchronized Map<String, Integer> snapshot(Object tracker) {
        var items = pending.get(tracker);
        if (items == null) return Map.of();
        Map<String, Integer> result = new HashMap<>();
        long now = clock.getAsLong();
        items.forEach((name, receipts) -> {
            long amount = receipts.stream().filter(r -> now - r.time() < PENDING_LIFETIME)
                .mapToLong(Receipt::amount).sum();
            if (amount > 0) result.put(name, (int) Math.min(Integer.MAX_VALUE, amount));
        });
        return Map.copyOf(result);
    }

    synchronized Set<Object> expire() {
        Set<Object> dirty = Collections.newSetFromMap(new IdentityHashMap<>());
        prune(pending, PENDING_LIFETIME, dirty);
        prune(confirmed, CONFIRMED_LIFETIME, null);
        return dirty;
    }

    synchronized Set<Object> clear() {
        Set<Object> dirty = Collections.newSetFromMap(new IdentityHashMap<>());
        dirty.addAll(pending.keySet()); pending.clear(); confirmed.clear();
        return dirty;
    }

    synchronized void clear(Object tracker) { pending.remove(tracker); confirmed.remove(tracker); }

    synchronized void retract(Object tracker, String item, int amount) {
        if (tracker != null && item != null && amount > 0) consume(pending, tracker, item, amount, PENDING_LIFETIME);
    }

    private void prune(Map<Object, Map<String, Deque<Receipt>>> source, long lifetime, Set<Object> dirty) {
        long now = clock.getAsLong();
        source.entrySet().removeIf(tracker -> {
            tracker.getValue().values().removeIf(receipts -> {
                boolean removed = receipts.removeIf(r -> now - r.time() >= lifetime);
                if (removed && dirty != null) dirty.add(tracker.getKey());
                return receipts.isEmpty();
            });
            return tracker.getValue().isEmpty();
        });
    }

    private int consume(Map<Object, Map<String, Deque<Receipt>>> source, Object tracker, String item, int amount, long lifetime) {
        var items = source.get(tracker);
        if (items == null) return amount;
        var receipts = items.get(item);
        if (receipts == null) return amount;
        long now = clock.getAsLong();
        while (amount > 0 && !receipts.isEmpty()) {
            var receipt = receipts.removeFirst();
            if (now - receipt.time() >= lifetime) continue;
            int consumed = Math.min(amount, receipt.amount()); amount -= consumed;
            if (consumed < receipt.amount()) receipts.addFirst(new Receipt(receipt.time(), receipt.amount() - consumed));
        }
        if (receipts.isEmpty()) remove(source, tracker, item);
        return amount;
    }

    private static Deque<Receipt> queue(Map<Object, Map<String, Deque<Receipt>>> source, Object tracker, String item) {
        return source.computeIfAbsent(tracker, ignored -> new HashMap<>()).computeIfAbsent(item, ignored -> new ArrayDeque<>());
    }
    private static void remove(Map<Object, Map<String, Deque<Receipt>>> source, Object tracker, String item) {
        var items = source.get(tracker);
        if (items != null) { items.remove(item); if (items.isEmpty()) source.remove(tracker); }
    }
}
