package com.peter.slate.dungeons.instaclear;

import java.util.*;

/** A clear transition is only announced after the key-drop ordering grace period. */
final class InstaClearState {
    enum Status { UNKNOWN, UNCLEARED, CLEARED }
    private final Map<Integer, Status> previous = new HashMap<>();
    private final Set<Integer> keyRooms = new HashSet<>();
    private final Set<Integer> handled = new HashSet<>();
    private final Map<Set<Integer>, Long> pending = new LinkedHashMap<>();
    private long lastSent;
    private boolean sent;

    void sample(Map<Integer, Status> rooms, Set<Integer> current, long now) {
        boolean transitioned = current.stream().anyMatch(cell -> rooms.get(cell) == Status.CLEARED
            && previous.get(cell) == Status.UNCLEARED);
        rooms.forEach((cell, status) -> { if (status != Status.UNKNOWN) previous.put(cell, status); });
        if (current.isEmpty() || !transitioned) return;
        Set<Integer> room = Set.copyOf(current);
        boolean first = Collections.disjoint(room, handled);
        handled.addAll(room);
        if (first && Collections.disjoint(room, keyRooms)) pending.put(room, now + 1_000_000_000L);
    }
    void keyDropped(int cell) {
        if (cell < 0 || cell >= 36) return;
        keyRooms.add(cell);
        pending.keySet().removeIf(room -> room.contains(cell));
    }
    boolean poll(long now) {
        if (sent && now - lastSent < 1_000_000_000L) return false;
        var iterator = pending.entrySet().iterator();
        while (iterator.hasNext()) {
            var next = iterator.next();
            if (now - next.getValue() < 0) continue;
            iterator.remove(); lastSent = now; sent = true; return true;
        }
        return false;
    }
    void reset() { previous.clear(); keyRooms.clear(); handled.clear(); pending.clear(); sent = false; lastSent = 0; }
}
