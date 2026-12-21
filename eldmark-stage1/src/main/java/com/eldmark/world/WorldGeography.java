package com.eldmark.world;

import com.eldmark.geo.Geography;

/** The geography of the loaded world, shared by the density function and the finishing feature. */
public final class WorldGeography {
    private static final int SIZE = 1 << 14;

    private record Entry(Geography geo, int x, int z, Geography.Column column) {}

    private static final ThreadLocal<Entry[]> CACHE = ThreadLocal.withInitial(() -> new Entry[SIZE]);
    private static volatile Geography current = new Geography(0);
    private static volatile long currentSeed = 0;

    public static synchronized void seed(long seed) {
        if (seed != currentSeed) {
            currentSeed = seed;
            current = new Geography(seed);
        }
    }

    public static Geography.Column column(int x, int z) {
        Geography geo = current;
        Entry[] cache = CACHE.get();
        int slot = ((x & 127) << 7) | (z & 127);
        Entry e = cache[slot];
        if (e == null || e.geo != geo || e.x != x || e.z != z) {
            e = new Entry(geo, x, z, geo.column(x, z));
            cache[slot] = e;
        }
        return e.column;
    }
}
