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

    private Raw raw(int x, int z) {
        Entry[] c = cache.get();
        int slot = ((x & 255) << 7) ^ (z & 127) ^ ((z & 128) << 7);
        Entry e = c[slot & (SLOTS - 1)];
        if (e == null || e.x != x || e.z != z) {
            e = new Entry(x, z, compute(x, z));
            c[slot & (SLOTS - 1)] = e;
        }
        return e.raw;
    }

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
                } else if (edge < 26) {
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
            if (z <= lip && (tarn < 1 || stream < 0)) {
                water = TARN; h = TARN - 2 - (tarn < 1 ? 5 * (1 - tarn * tarn) : 0); bank = true;
            } else if (z <= lip && (tarn < 1.5 || stream < 6)) {
                h = TARN + 1 + n.fbm(x, z, 9, 2, 70); bank = true; water = DRY;
            } else if (z > lip && (pool < 0 || Math.abs(fx - 40) < 9 && z < -718 || out < 0)) {
                water = POOL; h = POOL - 2 - (pool < 0 ? Math.min(7, -pool * 0.4) : 0); bank = true;
            } else if (z > lip && (pool < 7 || out < 7)) {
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

    public Column column(int x, int z) {
        Raw c = raw(x, z);
        int g = ground(x, z);
        double gx = (raw(x + 3, z).h - raw(x - 3, z).h) / 6, gz = (raw(x, z + 3).h - raw(x, z - 3).h) / 6;
        float slope = (float) Math.hypot(gx, gz);
        // ledges: rock faces break into warped horizontal benches instead of one smooth wall
        float rough = 0;
        int beside = Math.max(Math.max(raw(x + 1, z).water, raw(x - 1, z).water), Math.max(raw(x, z + 1).water, raw(x, z - 1).water));
        if (!c.bank && c.water == DRY && beside == DRY) {
            rough = (float) (Noise.smooth(0.85, 2.0, slope) * 4.2 + Noise.smooth(150, 230, g) * 1.4);
            double steep = Noise.smooth(0.9, 1.7, slope);
            if (steep > 0) {
                double period = 9, warp = n.fbm(x, z, 60, 2, 67) * 7;
                double k = (g + warp) / period, f = k - Math.floor(k);
                double benched = (Math.floor(k) + Noise.smooth(0.3, 0.75, f)) * period - warp;
                g = (int) Math.round(Noise.lerp(g, benched, steep * 0.7));
            }
        }
        return new Column(g, c.water, region(x, z, g, c, slope), rough, slope, (float) c.wet);
    }

    /** Whether the block is rock or soil. Above ground only rough rock faces reach. */
    public boolean solid(Column c, int x, int y, int z) {
        return density(c, x, y, z) > 0;
    }

    public double density(Column c, int x, int y, int z) {
        double d = c.ground + 0.5 - y;
        if (c.rough > 0.05 && Math.abs(d) < 8)
            d += c.rough * (n.at3(x / 9.0, y / 5.5, z / 9.0, 71) + 0.5 * n.at3(x / 4.0, y / 3.0, z / 4.0, 72));
        return d;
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
