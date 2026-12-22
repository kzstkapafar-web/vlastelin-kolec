package com.eldmark.world;

import com.eldmark.geo.Geography;
import com.eldmark.geo.Landscape;

/** The geography of the loaded world, shared by the density function and the finishing feature. */
public final class WorldGeography {
    private static final int SIZE = 1 << 14;

    public record World(Geography geo, Landscape land) {}

    private record Entry(Geography geo, int x, int z, Geography.Column column) {}

    private static final ThreadLocal<Entry[]> CACHE = ThreadLocal.withInitial(() -> new Entry[SIZE]);
    private static volatile World current = create(0);
    private static volatile long currentSeed = 0;

    private static World create(long seed) {
        Geography geo = new Geography(seed);
        return new World(geo, new Landscape(geo));
    }

    public static synchronized void seed(long seed) {
        if (seed != currentSeed) {
            currentSeed = seed;
            current = create(seed);
        }
    }

    public static World world() {
        return current;
    }

    public static Geography.Column column(int x, int z) {
        Geography geo = current.geo();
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
