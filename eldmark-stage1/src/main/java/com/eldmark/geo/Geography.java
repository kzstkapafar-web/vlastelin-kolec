package com.eldmark.geo;

/** Pure geography of Eldmark (no Minecraft imports). North is -Z, the start is (0,0). */
public final class Geography {
    public static final int SEA = 63;
    public static final int DRY = -1000;

    /** Order matters: the ordinal is the biome id used by the world preset. */
    public enum Region {
        QUIET_HILLS, BLOSSOM_SLOPES, MEADOWS, ELDER_FOREST, PINE_HIGHLANDS, WHITE_PLATEAU,
        GOLDEN_VALE, STONE_CRAGS, SNOW_PEAKS, RIVER_VALE, MIRROR_LAKE, ANCIENT_MOOR,
        HIDDEN_VALLEY, SHORE, OCEAN
    }

    /**
     * ground: nominal top solid Y; water: water surface or DRY; rough: 3D rock relief amplitude;
     * slope: height change per block; wet: 0..1.
     */
    public record Column(int ground, int water, Region region, float rough, float slope, float wet) {}

    private record Raw(double h, int water, double wet, boolean bank) {}

    private final Noise n;
    private final Terrain terrain;
    private final long seed;
    private volatile Realm realm;

    public Geography(long seed) {
        this.seed = seed;
        this.n = new Noise(seed);
        this.terrain = new Terrain(n);
    }

    public Noise noise() { return n; }

    private synchronized Realm realm() {
        if (realm == null) realm = new Realm(terrain, seed);
        return realm;
    }

    // ---------------------------------------------------------------- raw height and water
    private static final int SLOTS = 1 << 15;
    private record Entry(int x, int z, Raw raw) {}
    private final ThreadLocal<Entry[]> cache = ThreadLocal.withInitial(() -> new Entry[SLOTS]);

    private final ThreadLocal<Entry[]> stitched = ThreadLocal.withInitial(() -> new Entry[SLOTS]);

    /** The sampled column, with waters that only touch corner to corner joined so that they really flow. */
    private Raw raw(int x, int z) {
        Entry[] c = stitched.get();
        int slot = (((x & 255) << 7) ^ (z & 127) ^ ((z & 128) << 7)) & (SLOTS - 1);
        Entry e = c[slot];
        if (e == null || e.x != x || e.z != z) {
            e = new Entry(x, z, stitch(x, z));
            c[slot] = e;
        }
        return e.raw;
    }

    private Raw stitch(int x, int z) {
        Raw r = sample(x, z);
        if (r.water != DRY) return r;
        // a single dry column between two stretches of the same water is a plug: open it
        for (int d = 0; d < 2; d++) {
            int a = sample(x - 1 + d, z - d).water, b = sample(x + 1 - d, z + d).water;
            if (a != DRY && b != DRY && Math.abs(a - b) <= 2) return new Raw(Math.min(r.h, Math.min(a, b) - 1), Math.min(a, b), r.wet, true);
        }
        for (int dx = -1; dx <= 1; dx += 2) for (int dz = -1; dz <= 1; dz += 2) {
            int a = sample(x + dx, z).water, b = sample(x, z + dz).water;
            if (a == DRY || b == DRY || Math.abs(a - b) > 2 || sample(x + dx, z + dz).water != DRY) continue;
            int level = Math.min(a, b);
            return new Raw(Math.min(r.h, level - 1), level, r.wet, true);
        }
        return r;
    }

    private Raw sample(int x, int z) {
        Entry[] c = cache.get();
        int slot = ((x & 255) << 7) ^ (z & 127) ^ ((z & 128) << 7);
        Entry e = c[slot & (SLOTS - 1)];
        if (e == null || e.x != x || e.z != z) {
            e = new Entry(x, z, compute(x, z));
            c[slot & (SLOTS - 1)] = e;
        }
        return e.raw;
    }

    /** Water surface of a column, or DRY; cheaper than column() for maps and checks. */
    public int water(int x, int z) { return raw(x, z).water; }

    private double base(double x, double z) {
        Realm r = realm != null ? realm : realm();
        double edge = Math.max(Math.abs(x), Math.abs(z));
        if (edge >= 2950) return terrain.wild(x, z);
        double h = Realm.cubic(r.height, Realm.N, (x + Realm.HALF) / Realm.CELL - 0.5, (z + Realm.HALF) / Realm.CELL - 0.5);
        return edge > 2650 ? Noise.lerp(h, terrain.wild(x, z), Noise.smooth(2650, 2950, edge)) : h;
    }

    private Raw compute(int x, int z) {
        Realm r = realm != null ? realm : realm();
        double h = base(x, z) + n.fbm(x, z, 13, 2, 61) * 0.9;
        int water = DRY;
        double wet = 0.25 + n.fbm(x, z, 240, 3, 62) * 0.3;
        boolean bank = false;
        if (Math.max(Math.abs(x), Math.abs(z)) < 2900) {
            // meander: bend the lookup, not the drainage
            double qx = x + n.fbm(x, z, 46, 2, 63) * 7, qz = z + n.fbm(x, z, 46, 2, 64) * 7;
            int ci = (int) ((x + Realm.HALF) / (double) Realm.CELL), cj = (int) ((z + Realm.HALF) / (double) Realm.CELL);
            int cell = cj * Realm.N + ci;
            wet = Math.max(wet, r.wet[cell] * 0.9);

            // lakes, sampled with a wobble so shores are not blocky
            double lx = (qx + Realm.HALF) / Realm.CELL - 0.5, lz = (qz + Realm.HALF) / Realm.CELL - 0.5;
            int li = (int) Math.floor(lx), lj = (int) Math.floor(lz);
            float lakeLevel = Realm.NONE;
            for (int b = 0; b < 2; b++) for (int a = 0; a < 2; a++) lakeLevel = Math.max(lakeLevel, r.lake[(lj + b) * Realm.N + li + a]);

            // ground that already lies under a lake or the sea gets no river banks: they would dam it
            boolean drowned = h < SEA - 0.4 || lakeLevel > Realm.NONE && h < lakeLevel - 0.2;

            double[] found = null;
            int[] list = r.near[cell];
            if (list != null) {
                for (int c : list) {
                    int o = r.next[c];
                    double ax = r.rx[c], az = r.rz[c], bx = r.rx[o] - ax, bz = r.rz[o] - az;
                    double len = bx * bx + bz * bz;
                    double t = len < 1e-6 ? 0 : Math.max(0, Math.min(1, ((qx - ax) * bx + (qz - az) * bz) / len));
                    double d = Math.hypot(qx - ax - bx * t, qz - az - bz * t);
                    double wb = r.width[o] > 0 ? r.width[o] : r.width[c];
                    double w = Noise.lerp(r.width[c], wb, t) * (1 + 0.28 * n.at(x * 0.045, z * 0.045, 65));
                    double edge = d - w;
                    if (found == null || edge < found[0]) {
                        double la = r.level[c], lb = r.level[o];
                        // a big drop stays a sheer fall, a small one becomes a run of rapids
                        double lv = la - lb > 9 ? (t < 0.5 ? la : lb) : Noise.lerp(la, lb, t);
                        found = new double[]{edge, lv, w, d};
                    }
                }
            }
            if (found != null) {
                double edge = found[0], w = found[2];
                int lv = (int) Math.floor(found[1]);
                if (edge < 0) {
                    double k = found[3] / w;
                    h = Math.min(h, lv - 1 - (1 + w * 0.34) * (1 - k * k));
                    water = lv;
                    bank = true;
                } else if (edge < 26 && !drowned) {
                    // a shelving bank that rises into the valley side
                    double shore = lv + 0.4 + edge * 0.34 + n.fbm(x, z, 17, 2, 66) * 1.6 * Math.min(1, edge / 5);
                    double k = Noise.smooth(3, 26, edge);
                    if (h > shore) h = Noise.lerp(shore, h, k * k);
                    else if (edge < 5) h = Math.max(h, lv + 0.6);
                    if (edge < 7) bank = true;
                }
            }
            if (lakeLevel > Realm.NONE && h < lakeLevel - 0.2) {
                water = Math.max(water, (int) lakeLevel);
                bank = true;
            }
        }
        // the great fall of the white crag: tarn, lip, sheer drop into a plunge pool, outflow to the valley
        if (Math.abs(x - 35) < 110 && z > -930 && z < -590) {
            double fx = x + n.at(z / 23.0, x / 61.0, 67) * 4, lip = -752 + n.at(x / 9.0, 0.5, 68) * 3;
            double tarn = Math.hypot((fx - 30) / 36.0, (z + 868) / 27.0);
            double stream = segment(fx, z, 30, -860, 40, lip) - 5;
            double pool = Math.hypot(fx - 40, (z + 718) * 0.9) - 25 - n.at(x / 11.0, z / 11.0, 69) * 4;
            double out = segment(fx, z, 40, -712, 48, -610) - 7;
            // a tooth of rock on the lip parts the fall into a broad and a narrow strand
            boolean tooth = z <= lip && z > lip - 9 && Math.abs(fx - 37.5 - n.at(z / 4.0, 0.5, 73)) < 0.8 + (z - lip + 9) * 0.07;
            if (tooth) {
                h = TARN + 1 + Math.max(0, n.at(x / 3.0, z / 3.0, 74) * 2 + 1); water = DRY; bank = true;
            } else if (z <= lip && (tarn < 1 || stream < 0)) {
                water = TARN; h = TARN - 2 - (tarn < 1 ? 5 * (1 - tarn * tarn) : 0); bank = true;
            } else if (z <= lip && (tarn < 1.5 || stream < 6)) {
                // the tarn's rim stays dry, except where a brook comes in: that runs straight into the tarn
                if (water != DRY && z < -868) { water = TARN; h = TARN - 2; }
                else { h = TARN + 1 + n.fbm(x, z, 9, 2, 70); water = DRY; }
                bank = true;
            } else if (z > lip && (pool < 0 || Math.abs(fx - 40) < 9 && z < -718 || out < 0)) {
                water = POOL; h = POOL - 2 - (pool < 0 ? Math.min(7, -pool * 0.4) : 0); bank = true;
                // fallen blocks of the cliff break the surface of the plunge pool, off the line of the outflow
                if (z < -726 && z > lip + 9 && Math.abs(fx - 40) > 6 && n.at(x / 3.0, z / 3.0, 75) > 0.42) { water = DRY; h = POOL + 1 + Math.max(0, n.at(x / 2.0, z / 2.0, 76)) * 2; }
            } else if (z > lip && water == DRY && (pool < 7 || out < 7)) {
                h = Math.min(h, POOL + 1 + Math.max(0, Math.min(pool, out)) * 0.8); h = Math.max(h, POOL + 1); bank = true; water = DRY;
            }
        }
        if (water == DRY && h < SEA - 0.4) { water = SEA; bank = true; }
        else if (h < SEA + 2.5) bank = true;
        int ground = (int) Math.round(Math.max(-40, Math.min(300, h)));
        if (water != DRY && ground >= water) ground = water - 1;
        return new Raw(h, water, Math.max(0, Math.min(1, wet)), bank);
    }

    private static final int TARN = 148, POOL = 76;

    private static double segment(double x, double z, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az;
        double t = Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz)));
        return Math.hypot(x - ax - dx * t, z - az - dz * t);
    }

    private int ground(int x, int z) {
        Raw c = raw(x, z);
        int g = (int) Math.round(Math.max(-40, Math.min(300, c.h)));
        if (c.water != DRY) return Math.min(g, c.water - 1);
        // water is always held: no dry neighbour may sit below it
        g = Math.max(g, Math.max(Math.max(raw(x + 1, z).water, raw(x - 1, z).water), Math.max(raw(x, z + 1).water, raw(x, z - 1).water)));
        return g;
    }

    private record Shape(int x, int z, int g, float slope, float rough, Raw raw) {}
    private final ThreadLocal<Shape[]> shapes = ThreadLocal.withInitial(() -> new Shape[SLOTS]);

    /** Ground with rock ledges and jagged faces, before spikes are removed. */
    private Shape shape(int x, int z) {
        Shape[] cached = shapes.get();
        int slot = (((x & 255) << 7) ^ (z & 127) ^ ((z & 128) << 7)) & (SLOTS - 1);
        Shape e = cached[slot];
        if (e != null && e.x == x && e.z == z) return e;
        Raw c = raw(x, z);
        int g = ground(x, z);
        double gx = (raw(x + 3, z).h - raw(x - 3, z).h) / 6, gz = (raw(x, z + 3).h - raw(x, z - 3).h) / 6;
        float slope = (float) Math.hypot(gx, gz);
        float rough = 0;
        if (!c.bank && c.water == DRY && beside(x, z) == DRY) {
            rough = (float) (Noise.smooth(0.85, 2.0, slope) * 4.2 + Noise.smooth(150, 230, g) * 1.4);
            double steep = Noise.smooth(0.9, 1.7, slope), h = g;
            if (steep > 0) {
                // ledges: rock faces break into warped benches instead of one smooth wall
                double period = 9, warp = n.fbm(x, z, 60, 2, 67) * 7;
                double k = (h + warp) / period, f = k - Math.floor(k);
                h = Noise.lerp(h, (Math.floor(k) + Noise.smooth(0.3, 0.75, f)) * period - warp, steep * 0.7);
            }
            // buttresses and gullies: every column still stands on the ground, so nothing hangs
            h += (n.ridged(x, z, 9, 2, 68) - 0.5) * rough * 0.9;
            g = (int) Math.round(h);
        }
        e = new Shape(x, z, g, slope, rough, c);
        cached[slot] = e;
        return e;
    }

    private int beside(int x, int z) {
        return Math.max(Math.max(raw(x + 1, z).water, raw(x - 1, z).water), Math.max(raw(x, z + 1).water, raw(x, z - 1).water));
    }

    /** Raised water gets a bank a few blocks thick instead of a thin rim. */
    private int levee(int x, int z) {
        int best = DRY;
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            int far = Math.abs(dx) + Math.abs(dz);
            if (far < 2 || far > 3) continue;
            best = Math.max(best, raw(x + dx, z + dz).water - (far - 1) * 2);
        }
        return best;
    }

    private record Level(int x, int z, int g) {}
    private final ThreadLocal<Level[]> levels = ThreadLocal.withInitial(() -> new Level[SLOTS]);

    /** Ground with lone spikes, pits and one-block blades taken off; banks still hold their water. */
    private int trimmed(int x, int z) {
        Level[] cached = levels.get();
        int slot = (((x & 255) << 7) ^ (z & 127) ^ ((z & 128) << 7)) & (SLOTS - 1);
        Level e = cached[slot];
        if (e != null && e.x == x && e.z == z) return e.g;
        Shape s = shape(x, z);
        int g = s.g;
        if (s.raw.water == DRY) g = held(x, z, trim(g, shape(x + 1, z).g, shape(x - 1, z).g, shape(x, z + 1).g, shape(x, z - 1).g));
        cached[slot] = new Level(x, z, g);
        return g;
    }

    private static int trim(int g, int e, int w, int s, int n) {
        int hi = Math.max(Math.max(e, w), Math.max(s, n)), lo = Math.min(Math.min(e, w), Math.min(s, n));
        g = Math.max(lo - 1, Math.min(hi + 1, g));
        // no blades: a column may not tower over both of two opposite neighbours
        return Math.min(g, Math.min(Math.max(e, w), Math.max(s, n)) + 4);
    }

    private int held(int x, int z, int g) { return Math.max(g, Math.max(beside(x, z), levee(x, z))); }

    public Column column(int x, int z) {
        Shape s = shape(x, z);
        Raw c = s.raw;
        int g = trimmed(x, z);
        if (c.water == DRY) g = held(x, z, trim(g, trimmed(x + 1, z), trimmed(x - 1, z), trimmed(x, z + 1), trimmed(x, z - 1)));
        return new Column(g, c.water, region(x, z, g, c, s.slope), s.rough, s.slope, (float) c.wet);
    }

    /** The terrain is a heightfield: solid up to the ground of its column. */
    public boolean solid(Column c, int x, int y, int z) {
        return y <= c.ground;
    }

    public double density(Column c, int x, int y, int z) {
        return c.ground + 0.5 - y;
    }

    private Region region(int x, int z, int g, Raw c, double slope) {
        double wx = x + n.fbm(x, z, 300, 4, 81) * 170, wz = z + n.fbm(x, z, 300, 4, 82) * 170;
        if (c.water != DRY) {
            if (g < SEA - 9) return Region.OCEAN;
            if (Math.hypot(wx, wz - 900) < 420) return Region.MIRROR_LAKE;
            return c.water <= SEA ? Region.SHORE : Region.RIVER_VALE;
        }
        if (g < SEA + 3) return Region.SHORE;
        double snow = 196 + n.fbm(x, z, 140, 3, 83) * 17;
        if (g > snow) return Region.SNOW_PEAKS;
        if (Math.hypot(x - 20, z + 955) < 262 && g > 126) return Region.WHITE_PLATEAU;
        if (Math.hypot(wx - 800, wz + 700) < 340) return Region.GOLDEN_VALE;
        if (Math.hypot(wx + 1400, wz - 300) < 215 && g < 108) return Region.HIDDEN_VALLEY;
        if (g > 150 && slope > 0.9 || g > 178) return Region.STONE_CRAGS;
        if (Math.hypot(wx + 100, wz + 20) < 125) return Region.BLOSSOM_SLOPES;
        if (Math.hypot(wx, wz) < 270) return Region.QUIET_HILLS;
        if (g > 118 || wz < -720) return Region.PINE_HIGHLANDS;
        if (wx < -300 && wz < 900) return Region.ELDER_FOREST;
        if (wx > 470 && wz > -300 && wz < 1000) return Region.ANCIENT_MOOR;
        if (c.wet > 0.82) return Region.RIVER_VALE;
        double far = Math.max(Math.abs(x), Math.abs(z));
        if (far > 2200 && n.fbm(x, z, 700, 3, 84) > 0.05) return g > 95 ? Region.PINE_HIGHLANDS : Region.ELDER_FOREST;
        return Region.MEADOWS;
    }
}
