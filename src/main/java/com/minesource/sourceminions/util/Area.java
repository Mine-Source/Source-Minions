package com.minesource.sourceminions.util;

import com.minesource.sourceminions.model.Minion;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.Arrays;

/**
 * Work area geometry. A minion at (x,y,z) works on the spots of its own layer
 * (same y) around it, centre excluded. Spots are indexed 0..n-1 so the set of
 * blocks a minion placed can be stored as a bit mask (max radius 3 = 48 spots).
 */
public final class Area {

    public static final int MAX_RADIUS = 3;
    private static final int[][][] OFFSETS = new int[MAX_RADIUS + 1][][];

    static {
        for (int r = 1; r <= MAX_RADIUS; r++) {
            int n = (2 * r + 1) * (2 * r + 1) - 1;
            int[][] arr = new int[n][2];
            int i = 0;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    arr[i][0] = dx;
                    arr[i][1] = dz;
                    i++;
                }
            }
            OFFSETS[r] = arr;
        }
    }

    private Area() {
    }

    public static int clampRadius(int r) {
        return Math.max(1, Math.min(MAX_RADIUS, r));
    }

    public static int spotCount(int radius) {
        return OFFSETS[clampRadius(radius)].length;
    }

    public static int dx(int radius, int idx) {
        return OFFSETS[clampRadius(radius)][idx][0];
    }

    public static int dz(int radius, int idx) {
        return OFFSETS[clampRadius(radius)][idx][1];
    }

    /** Block of spot idx on the minion layer plus a vertical offset. */
    public static Block spot(World w, Minion m, int idx, int dy) {
        return w.getBlockAt(m.x + dx(m.radius, idx), m.y + dy, m.z + dz(m.radius, idx));
    }

    public static Block spot(World w, Minion m, int idx) {
        return spot(w, m, idx, 0);
    }

    /** Distinct chunk keys (packed x/z) touched by the area, at most four. */
    public static long[] chunks(Minion m) {
        int r = m.radius;
        int minCx = (m.x - r) >> 4;
        int maxCx = (m.x + r) >> 4;
        int minCz = (m.z - r) >> 4;
        int maxCz = (m.z + r) >> 4;
        long[] out = new long[4];
        int n = 0;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                out[n++] = pack(cx, cz);
            }
        }
        return Arrays.copyOf(out, n);
    }

    public static long pack(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xffffffffL);
    }

    public static int unpackX(long key) {
        return (int) (key >> 32);
    }

    public static int unpackZ(long key) {
        return (int) key;
    }

    /** True when every chunk of the area is loaded. Never loads a chunk. */
    public static boolean allLoaded(World w, long[] chunkKeys) {
        for (long k : chunkKeys) {
            if (!w.isChunkLoaded(unpackX(k), unpackZ(k))) {
                return false;
            }
        }
        return true;
    }
}
