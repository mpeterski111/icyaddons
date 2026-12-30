package com.peter.slate.dungeons.instaclear;

import java.util.*;

/** Reads normal-room clear checkmarks from the dungeon's own map, without another map mod. */
final class DungeonClearMap {
    private int originX, originZ, size;
    void reset() { size = 0; }
    Set<Integer> roomCells(byte[] colors, int current, Map<Integer, InstaClearState.Status> rooms) {
        if (size == 0 || !rooms.containsKey(current)) return Set.of();
        Set<Integer> found = new HashSet<>();
        var queue = new ArrayDeque<Integer>(); queue.add(current);
        while (!queue.isEmpty()) {
            int cell = queue.removeFirst();
            if (!found.add(cell)) continue;
            int x = cell % 6, z = cell / 6;
            for (int[] direction : new int[][]{{-1,0}, {1,0}, {0,-1}, {0,1}}) {
                int nx = x + direction[0], nz = z + direction[1], next = nz * 6 + nx;
                if (nx < 0 || nx >= 6 || nz < 0 || nz >= 6 || !rooms.containsKey(next) || found.contains(next)) continue;
                boolean horizontal = direction[0] != 0;
                int px = originX + (horizontal ? Math.min(x, nx) * (size + 4) + size + 2 : x * (size + 4) + size / 2);
                int pz = originZ + (horizontal ? z * (size + 4) + size / 2 : Math.min(z, nz) * (size + 4) + size + 2);
                // A normal door can be brown too. A shared room has a full-width bridge, not a narrow doorway.
                boolean connected = true;
                for (int offset : new int[]{-size / 4, 0, size / 4})
                    connected &= color(colors, px + (horizontal ? 0 : offset), pz + (horizontal ? offset : 0)) == 63;
                if (connected) queue.add(next);
            }
        }
        return Set.copyOf(found);
    }
    Map<Integer, InstaClearState.Status> read(byte[] colors, int floor) {
        if (colors == null || colors.length != 128 * 128) return Map.of();
        if (size == 0 && !calibrate(colors, floor)) return Map.of();
        Map<Integer, InstaClearState.Status> result = new HashMap<>();
        for (int z = 0; z < 6; z++) for (int x = 0; x < 6; x++) {
            int brown = 0, white = 0, green = 0, unopened = 0;
            for (int dz = 0; dz < size; dz++) for (int dx = 0; dx < size; dx++) {
                int color = color(colors, originX + x * (size + 4) + dx, originZ + z * (size + 4) + dz);
                if (color == 63) brown++;
                else if (color == 34) white++;
                else if (color == 30) green++;
                else if (color == 85 || color == 119) unopened++;
            }
            if (brown >= 10) result.put(z * 6 + x, white >= 5 || green >= 5
                ? InstaClearState.Status.CLEARED : InstaClearState.Status.UNCLEARED);
            // Insta clears can skip the brown/discovered map state entirely.
            else if (unopened >= 10) result.put(z * 6 + x, InstaClearState.Status.UNCLEARED);
        }
        return result;
    }
    private boolean calibrate(byte[] colors, int floor) {
        if (floor < 1 || floor > 7) return false;
        for (int z = 0; z < 128; z++) for (int x = 0; x < 128; x++) {
            if (color(colors, x, z) != 30 || color(colors, x - 1, z) == 30 || color(colors, x, z - 1) == 30) continue;
            int run = 0;
            while (color(colors, x + run, z) == 30) run++;
            if ((run != 16 && run != 18) || color(colors, x, z + run - 1) != 30
                || color(colors, x + run - 1, z + run - 1) != 30) continue;
            size = run;
            originX = floor == 1 ? 22 : floor <= 3 ? 11 : x % (size + 4);
            originZ = floor <= 3 ? 11 : z % (size + 4);
            return true;
        }
        return false;
    }
    private static int color(byte[] colors, int x, int z) {
        return x < 0 || z < 0 || x >= 128 || z >= 128 ? -1 : Byte.toUnsignedInt(colors[x + z * 128]);
    }
}
