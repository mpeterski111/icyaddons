package com.peter.slate.dungeons.instaclear;

import java.util.*;

/** Java adaptation of dtMap's room states, rush-door marking and BloodRushInstaClear predicate.
 * Copyright (c) 2026, rice.who. BSD-3-Clause; see third-party/dtMap.txt.
 */
final class BloodRushMap {
    enum State { GREEN, CLEARED, FAILED, DISCOVERED, UNOPENED, UNDISCOVERED }
    static final class Room {
        final Set<Integer> cells = new TreeSet<>();
        State state = State.UNDISCOVERED;
        boolean rush, fairy, notified;
        Room(int cell) { cells.add(cell); }
    }
    private final Room[] rooms = new Room[36];
    private int size, ox, oz, columns, rows;
    BloodRushMap() { reset(); }
    void reset() { size = 0; for (int i = 0; i < rooms.length; i++) rooms[i] = new Room(i); }
    static boolean qualifies(boolean started, boolean rush, boolean fairy, State oldState, State newState) {
        return started && rush && !fairy && (oldState == State.UNOPENED || oldState == State.UNDISCOVERED)
            && (newState == State.CLEARED || newState == State.GREEN);
    }
    static State state(int color, State old, boolean blood, boolean puzzle, boolean entrance) {
        return switch (color) {
            case 0 -> State.UNDISCOVERED;
            case 34 -> State.CLEARED;
            case 30 -> entrance ? State.DISCOVERED : State.GREEN;
            case 85, 119 -> State.UNOPENED;
            case 18 -> blood ? State.DISCOVERED : puzzle ? State.FAILED : old;
            default -> State.DISCOVERED;
        };
    }
    int update(byte[] colors, int floor, boolean started) {
        if (colors == null || colors.length != 16384 || size == 0 && !calibrate(colors, floor)) return 0;
        int step = size + 4;
        // dtMap joins full-width tile seams before reading room states.
        for (int z = 0; z < rows; z++) for (int x = 0; x < columns; x++) {
            if (x + 1 < columns && pixel(colors, ox + x * step + size + 1, oz + z * step + 1) != 0)
                merge(z * 6 + x, z * 6 + x + 1);
            if (z + 1 < rows && pixel(colors, ox + x * step + 1, oz + z * step + size + 1) != 0)
                merge(z * 6 + x, (z + 1) * 6 + x);
        }
        // Door marking precedes notification dispatch, just as in DungeonMap.rescanMapItem.
        for (int z = 0; z < rows; z++) for (int x = 0; x < columns; x++) {
            if (x + 1 < columns && pixel(colors, ox + x * step + size, oz + z * step + 1) == 0)
                door(z * 6 + x, z * 6 + x + 1, pixel(colors, ox + x * step + size, oz + z * step + size / 2));
            if (z + 1 < rows && pixel(colors, ox + x * step + 1, oz + z * step + size) == 0)
                door(z * 6 + x, (z + 1) * 6 + x, pixel(colors, ox + x * step + size / 2, oz + z * step + size));
        }
        int alerts = 0;
        var seen = Collections.newSetFromMap(new IdentityHashMap<Room, Boolean>());
        for (int z = 0; z < rows; z++) for (int x = 0; x < columns; x++) {
            Room room = rooms[z * 6 + x];
            if (!seen.add(room)) continue;
            int center = 0, type = 0;
            for (int cell : room.cells) {
                int px = ox + cell % 6 * step, pz = oz + cell / 6 * step;
                int corner = pixel(colors, px, pz);
                if (corner != 0 && corner != 85 && corner != 119) type = corner;
                int candidate = pixel(colors, px + size / 2, pz + size / 2);
                if (center == 0) center = candidate;
            }
            room.fairy |= type == 82;
            State next = state(center, room.state, type == 18, type == 66, type == 30);
            if (!room.notified && qualifies(started, room.rush, room.fairy, room.state, next)) {
                alerts++; room.notified = true;
            }
            room.state = next;
        }
        return alerts;
    }
    private void merge(int a, int b) {
        Room left = rooms[a], right = rooms[b]; if (left == right) return;
        left.state = left.state.ordinal() < right.state.ordinal() ? left.state : right.state;
        left.rush |= right.rush; left.fairy |= right.fairy; left.notified |= right.notified;
        for (int cell : right.cells) { left.cells.add(cell); rooms[cell] = left; }
    }
    private void door(int a, int b, int color) {
        if (color == 119 || color == 82 || color == 18) { rooms[a].rush = true; rooms[b].rush = true; }
    }
    private boolean calibrate(byte[] colors, int floor) {
        if (floor < 0 || floor > 7) return false;
        for (int z = 0; z < 128; z++) for (int x = 0; x < 128; x++) {
            if (pixel(colors, x, z) != 30 || pixel(colors, x - 1, z) == 30) continue;
            int n = 0; while (pixel(colors, x + n, z) == 30) n++;
            if (n != 16 && n != 18) continue;
            size = n;
            ox = floor <= 1 ? 22 : floor <= 3 ? 11 : x % (n + 4);
            oz = floor == 0 ? 22 : floor <= 3 ? 11 : z % (n + 4);
            columns = floor <= 1 ? 4 : floor <= 3 ? 5 : ox == 5 ? 6 : 5;
            rows = floor == 0 ? 4 : floor <= 3 ? 5 : oz == 5 ? 6 : 5;
            return true;
        }
        return false;
    }
    private static int pixel(byte[] colors, int x, int z) { return x < 0 || z < 0 || x >= 128 || z >= 128 ? 0 : Byte.toUnsignedInt(colors[x + z * 128]); }
}
