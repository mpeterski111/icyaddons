package com.peter.slate.dungeons.instaclear;

import java.util.*;
import static com.peter.slate.dungeons.instaclear.InstaClearState.Status.*;

public final class InstaClearChecks {
    public static void main(String[] args) {
        checkTransitions();
        checkKeys();
        checkMap();
        check(InstaClearAlert.MESSAGE.equals("[icyaddons] room insta cleared"), "exact requested party message");
        check(InstaClearAlert.keyName("§8Wither Key") && !InstaClearAlert.keyName("Blood Key")
            && !InstaClearAlert.keyName("Party > player: Wither Key"), "only the actual wither-key name qualifies");
        System.out.println("Insta clear map calibration, transitions, delayed key veto, multi-tile rooms, deduplication and reset checks passed.");
    }
    private static void checkTransitions() {
        var state = new InstaClearState();
        state.sample(Map.of(0, CLEARED), Set.of(0), 0);
        check(!state.poll(2_000_000_000L), "entering an already cleared room never sends");
        state.reset();
        state.sample(Map.of(0, UNCLEARED, 1, UNCLEARED), Set.of(0), 0);
        state.sample(Map.of(0, CLEARED, 1, UNCLEARED), Set.of(0), 100);
        check(!state.poll(1_000_000_099L), "allow key metadata to catch up with a clear map update");
        check(state.poll(1_000_000_100L), "a clear without a key sends after the grace period");
        state.sample(Map.of(0, CLEARED, 1, CLEARED), Set.of(0), 2_000_000_000L);
        state.sample(Map.of(0, CLEARED, 1, CLEARED), Set.of(1), 3_000_000_000L);
        check(!state.poll(5_000_000_000L), "revisits and another room clearing elsewhere never send");
        state.sample(Map.of(0, UNCLEARED), Set.of(0), 6_000_000_000L);
        state.sample(Map.of(0, CLEARED), Set.of(0), 7_000_000_000L);
        check(!state.poll(9_000_000_000L), "transient map repaint cannot repeat the same room alert");
        state.sample(Map.of(0, CLEARED, 1, UNCLEARED), Set.of(0, 1), 10_000_000_000L);
        state.sample(Map.of(0, CLEARED, 1, CLEARED), Set.of(0, 1), 11_000_000_000L);
        check(!state.poll(13_000_000_000L), "a room's late-loading extra tile cannot announce the room twice");
        state.reset();
        state.sample(Map.of(0, UNCLEARED), Set.of(0), 0);
        state.sample(Map.of(0, CLEARED), Set.of(0), 1);
        check(state.poll(1_000_000_001L), "new runs can announce the same coordinates again");
    }
    private static void checkKeys() {
        var state = new InstaClearState();
        state.keyDropped(1);
        state.sample(Map.of(0, UNCLEARED, 1, UNCLEARED), Set.of(0, 1), 0);
        state.sample(Map.of(0, CLEARED, 1, UNCLEARED), Set.of(0, 1), 10);
        check(!state.poll(2_000_000_000L), "a key in any tile of a multi-tile room prevents insta clear");
        state.reset();
        state.sample(Map.of(0, UNCLEARED), Set.of(0), 0);
        state.sample(Map.of(0, CLEARED), Set.of(0), 10);
        state.keyDropped(0);
        check(!state.poll(2_000_000_000L), "key metadata after the checkmark cancels the pending message");
        state.reset();
        state.keyDropped(1);
        state.sample(Map.of(0, UNCLEARED), Set.of(0), 0);
        state.sample(Map.of(0, CLEARED), Set.of(0), 10);
        check(state.poll(1_000_000_010L), "a different room's key must not suppress your room");
        state.reset();
        state.sample(Map.of(0, UNCLEARED, 1, UNCLEARED), Set.of(0), 0);
        state.sample(Map.of(0, CLEARED, 1, UNCLEARED), Set.of(0), 10);
        state.sample(Map.of(0, CLEARED, 1, CLEARED), Set.of(1), 20);
        check(state.poll(1_000_000_020L) && !state.poll(1_000_000_021L)
            && state.poll(2_000_000_020L), "fast successive clears queue without party-chat spam");
        state.reset();
        check(!state.poll(10_000_000_000L), "disconnect and disabling discard pending announcements");
    }
    private static void checkMap() {
        for (int floor = 1; floor <= 7; floor++) {
            int size = floor <= 3 ? 18 : 16, step = size + 4;
            int x = floor == 1 ? 22 : floor <= 3 ? 11 : 5, z = floor <= 3 ? 11 : 5;
            byte[] colors = new byte[128 * 128];
            square(colors, x + step * 2, z + step * 2, size, 30);
            square(colors, x, z, size, 63);
            var map = new DungeonClearMap();
            check(map.read(colors, floor).get(0) == UNCLEARED, "normal room is initially uncleared on floor " + floor);
            square(colors, x + step, z, size, 63);
            for (int dz = size / 2 - 1; dz <= size / 2 + 1; dz++) for (int dx = 0; dx < 4; dx++)
                colors[x + size + dx + (z + dz) * 128] = 63;
            check(map.roomCells(colors, 0, map.read(colors, floor)).equals(Set.of(0)), "brown normal doorway never merges separate rooms");
            for (int dz = 0; dz < size; dz++) for (int dx = 0; dx < 4; dx++) colors[x + size + dx + (z + dz) * 128] = 63;
            check(map.roomCells(colors, 0, map.read(colors, floor)).equals(Set.of(0, 1)), "full-width shared room bridge includes both tiles");
            for (int i = 0; i < 5; i++) colors[x + size / 2 + (z + size / 2 + i) * 128] = 34;
            check(map.read(colors, floor).get(0) == CLEARED, "white clear checkmark on floor " + floor);
            for (int i = 0; i < 5; i++) colors[x + size / 2 + (z + size / 2 + i) * 128] = 30;
            check(map.read(colors, floor).get(0) == CLEARED, "green completed checkmark on floor " + floor);
            var state = new InstaClearState();
            square(colors, x, z, size, 85);
            state.sample(map.read(colors, floor), Set.of(), 0);
            square(colors, x, z, size, 63);
            for (int i = 0; i < 5; i++) colors[x + size / 2 + (z + size / 2 + i) * 128] = 34;
            state.sample(map.read(colors, floor), Set.of(0), 1);
            check(state.poll(1_000_000_001L), "instant unopened-to-cleared transition is detected on floor " + floor);
            square(colors, x, z, size, 66);
            check(!map.read(colors, floor).containsKey(0), "non-normal room never generates insta clear");
            map.reset();
            check(map.read(new byte[128 * 128], floor).isEmpty(), "uncalibrated maps do not invent rooms");
        }
    }
    private static void square(byte[] map, int x, int z, int size, int color) {
        for (int dz = 0; dz < size; dz++) for (int dx = 0; dx < size; dx++) map[x + dx + (z + dz) * 128] = (byte)color;
    }
    private static void check(boolean value, String description) { if (!value) throw new AssertionError(description); }
}
