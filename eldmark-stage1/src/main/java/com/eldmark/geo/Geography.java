package com.eldmark.geo;

/** Pure geography of Eldmark (no Minecraft imports). North is -Z, spawn is (0,0). */
public final class Geography {
    public static final int SEA = 63;
    public static final int DRY = -1000;

    /** Order matters: the ordinal is the biome id used by the world preset. */
    public enum Region {
        QUIET_HILLS, BLOSSOM_SLOPES, MEADOWS, ELDER_FOREST, PINE_HIGHLANDS, WHITE_PLATEAU,
        GOLDEN_VALE, STONE_CRAGS, SNOW_PEAKS, RIVER_VALE, MIRROR_LAKE, ANCIENT_MOOR,
        HIDDEN_VALLEY, SHORE, OCEAN
    }

    public record Column(int ground, int water, Region region) {}

    /** River reaches: x1,z1,x2,z2, water level, half width. A lower level after a higher one is a waterfall. */
    private static final double[][] REACHES = {
        // tarn outlet on the white plateau, ending at the lip of the great fall
        {20, -850, 40, -724, 146, 7},
        // plunge pool and the descent towards the bridge
        {40, -724, 45, -690, 88, 16},
        {45, -690, -20, -520, 82, 8},
        {-20, -520, 10, -360, 76, 8},
        {10, -360, 70, -200, 72, 9},
        {70, -200, 66, -130, 69, 9},
        {66, -130, 62, -70, 66, 10},
        {62, -70, 80, 120, 64, 11},
        {80, 120, 30, 420, 63, 12},
        {30, 420, 0, 720, 63, 14},
        {0, 1150, -60, 1600, 63, 15},
        {-60, 1600, 100, 2300, 63, 18},
        // western tributary from the elder forest
        {-700, -250, -420, -120, 70, 5},
        {-420, -120, -240, 120, 66, 5},
        {-240, 120, 30, 420, 63, 6},
    };

    /** Lakes: cx, cz, rx, rz, level, depth. */
    private static final double[][] LAKES = {
        {0, 920, 270, 210, 63, 18},
        {15, -880, 55, 45, 146, 7},
        {-1400, 300, 110, 90, 82, 10},
    };

    private final long seed;

    public Geography(long seed) { this.seed = seed; }

    // ---------------------------------------------------------------- noise
    private double lattice(int x, int z, int salt) {
        long h = seed + salt * 0x9E3779B97F4A7C15L + x * 0x632BE59BD9B4E019L + z * 0x85157AF5D2F35BC3L;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return ((h ^ (h >>> 31)) >>> 11) * 0x1.0p-53 * 2 - 1;
    }

    private double noise(double x, double z, int salt) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz;
        double u = fx * fx * fx * (fx * (fx * 6 - 15) + 10), v = fz * fz * fz * (fz * (fz * 6 - 15) + 10);
        double a = lerp(lattice(ix, iz, salt), lattice(ix + 1, iz, salt), u);
        double b = lerp(lattice(ix, iz + 1, salt), lattice(ix + 1, iz + 1, salt), u);
        return lerp(a, b, v);
    }

    private double fbm(double x, double z, double scale, int octaves, int salt) {
        double sum = 0, amp = 1, norm = 0, f = 1 / scale;
        for (int i = 0; i < octaves; i++) {
            sum += amp * noise(x * f, z * f, salt + i * 31);
            norm += amp; amp *= 0.5; f *= 2.03;
        }
        return sum / norm;
    }

    private double ridged(double x, double z, double scale, int salt) {
        double sum = 0, amp = 1, norm = 0, f = 1 / scale;
        for (int i = 0; i < 4; i++) {
            double r = 1 - Math.abs(noise(x * f, z * f, salt + i * 17));
            sum += amp * r * r;
            norm += amp; amp *= 0.5; f *= 2.1;
        }
        return sum / norm;
    }

    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }

    private static double smooth(double edge0, double edge1, double x) {
        double t = Math.max(0, Math.min(1, (x - edge0) / (edge1 - edge0)));
        return t * t * (3 - 2 * t);
    }

    // ---------------------------------------------------------------- columns
    public Column column(int x, int z) {
        // warped coordinates keep every landmark from looking like a circle
        double wx = x + fbm(x, z, 210, 3, 1) * 70, wz = z + fbm(x, z, 210, 3, 2) * 70;
        double dist = Math.hypot(x, z);
        double detail = fbm(x, z, 55, 3, 3);

        // --- base land: rolling hills inside the realm, continents and seas far away
        double hills = smooth(-0.05, 0.45, fbm(wx, wz, 620, 3, 18));
        double h = 76 + fbm(wx, wz, 380, 4, 4) * 20 + detail * 3
                + hills * (ridged(wx, wz, 230, 19) - 0.35) * 55;
        double far = smooth(2200, 3400, dist);
        if (far > 0) {
            double cont = fbm(wx, wz, 1700, 4, 5);
            double wild = cont > -0.08
                    ? 68 + smooth(-0.08, 0.3, cont) * 30 + fbm(wx, wz, 300, 4, 6) * 18
                      + smooth(0.05, 0.4, fbm(wx, wz, 900, 3, 7)) * ridged(wx, wz, 320, 8) * 130
                    : 60 - smooth(0.08, 0.4, -cont) * 30 + detail * 3;
            h = lerp(h, wild, far);
        }
        Region region = Region.MEADOWS;

        // --- western elder forest and eastern ancient moor, with ragged natural borders
        double ex = wx + fbm(x, z, 430, 4, 20) * 330, ez = wz + fbm(x, z, 430, 4, 21) * 330;
        double forest = smooth(-260, -620, ex) * smooth(-1000, -760, ez) * (1 - smooth(600, 900, ez));
        if (forest > 0) h += forest * (7 + fbm(wx, wz, 160, 3, 22) * 17);
        if (forest > 0.3) region = Region.ELDER_FOREST;
        double moor = smooth(350, 640, ex) * smooth(-420, -180, ez) * (1 - smooth(800, 1100, ez));
        if (moor > 0) {
            double tor = smooth(0.35, 0.65, noise(wx / 120, wz / 120, 23));
            h = lerp(h, 74 + fbm(wx, wz, 190, 3, 24) * 9 + tor * 18, moor);
        }
        if (moor > 0.4) region = Region.ANCIENT_MOOR;

        // --- quiet hills around spawn, blossom hill to the west of the start
        double home = Math.hypot(wx, wz);
        if (home < 260) { region = Region.QUIET_HILLS; h = lerp(74 + fbm(x, z, 90, 3, 9) * 9, h, smooth(120, 260, home)); }
        double blossom = Math.hypot(wx + 105, wz + 10);
        if (blossom < 150) {
            h += (1 - smooth(20, 150, blossom)) * 24;
            if (blossom < 110) region = Region.BLOSSOM_SLOPES;
        }

        // --- pine foothills and the great northern range with two passes
        double nz = wz + fbm(x, z, 520, 3, 28) * 230;
        double north = smooth(-950, -1350, nz) * (1 - smooth(-2100, -2600, nz));
        if (nz < -780 && north < 0.35) region = Region.PINE_HIGHLANDS;
        if (nz < -780) h += smooth(-780, -1200, nz) * 18 * (1 - far);
        if (north > 0) {
            double pass = Math.min(smooth(60, 260, Math.abs(wx - 420)), smooth(60, 240, Math.abs(wx + 1750)));
            double mx = wx + fbm(x, z, 340, 3, 25) * 170, mz = wz + fbm(x, z, 340, 3, 26) * 170;
            double massif = smooth(-0.35, 0.35, fbm(mx, mz, 520, 3, 27));
            double range = 92 + massif * 55 + Math.pow(ridged(mx, mz, 300, 10), 1.6) * (55 + massif * 85);
            h = lerp(h, range, north * (0.25 + 0.75 * pass) * (1 - 0.6 * smooth(1900, 2800, Math.abs(wx))));
            if (north >= 0.35) region = h > 185 ? Region.SNOW_PEAKS : h > 130 ? Region.STONE_CRAGS : Region.PINE_HIGHLANDS;
        }

        // --- the lone snow peak seen from spawn
        double peak = Math.hypot(wx + 650, wz + 1250);
        if (peak < 600) {
            double cone = 80 + Math.pow(1 - peak / 600, 1.45) * 215 + (ridged(wx, wz, 130, 11) - 0.55) * 45 * (1 - peak / 600);
            if (cone > h) {
                h = cone;
                region = h > 180 ? Region.SNOW_PEAKS : h > 125 ? Region.STONE_CRAGS : Region.PINE_HIGHLANDS;
            }
        }

        // --- white plateau of the future city: sheer cliffs, flat top
        double pdx = (x + fbm(x, z, 70, 3, 12) * 28 - 20) / 250.0, pdz = (z + fbm(x, z, 70, 3, 13) * 28 + 950) / 230.0;
        double plate = Math.hypot(pdx, pdz);
        if (plate < 1.25) {
            double top = 148 + detail * 1.5;
            h = lerp(top, h, smooth(1.0, 1.07, plate) * 0.8 + smooth(1.07, 1.25, plate) * 0.2);
            if (plate < 1.04) region = Region.WHITE_PLATEAU;
        }

        // --- golden vale: a ring of soft land around a great rock mound for the world tree
        double gold = Math.hypot(wx - 800, wz + 700);
        if (gold < 330) {
            h = lerp(82 + detail * 4, h, smooth(220, 330, gold));
            double mound = 1 - smooth(55, 125, gold);
            h = lerp(h, 162 + detail * 6, mound * mound * (3 - 2 * mound));
            region = Region.GOLDEN_VALE;
        }

        // --- hidden valley: a flat green bowl sealed by a ring of mountains
        double hid = Math.hypot(wx + 1400, wz - 300);
        if (hid < 420) {
            double ring = smooth(150, 250, hid) * (1 - smooth(270, 420, hid));
            h = lerp(h, 150 + ridged(wx, wz, 150, 14) * 55, ring);
            if (hid < 250) h = lerp(86 + detail * 3, h, smooth(150, 250, hid));
            if (hid < 190) region = Region.HIDDEN_VALLEY;
            else if (ring > 0.4) region = Region.STONE_CRAGS;
        }

        int water = DRY;

        // --- lakes
        double lakeRim = DRY;
        for (double[] l : LAKES) {
            double q = Math.hypot((wx - l[0]) / l[2], (wz - l[1]) / l[3]);
            if (q < 1) {
                h = Math.min(h, l[4] - 1 - l[5] * (1 - q * q));
                water = (int) l[4];
                region = Region.MIRROR_LAKE;
            } else if (q < 1.6) {
                double shore = l[4] + 1 + (q - 1) * 6;
                h = lerp(shore, h, smooth(1.12, 1.6, q));
                lakeRim = Math.max(lakeRim, l[4]);
            }
        }

        // --- rivers: channel, containing bank, then a valley that widens into the land
        double rx = x + fbm(x, z, 60, 2, 15) * 9, rz = z + fbm(x, z, 60, 2, 16) * 9;
        int channel = DRY;
        double channelDepth = 0, bank = DRY, valley = 1e9, valleyFloor = 0;
        for (double[] r : REACHES) {
            double ax = r[0], az = r[1], bx = r[2] - ax, bz = r[3] - az;
            double t = Math.max(0, Math.min(1, ((rx - ax) * bx + (rz - az) * bz) / (bx * bx + bz * bz)));
            double d = Math.hypot(rx - ax - bx * t, rz - az - bz * t);
            int level = (int) r[4];
            double w = r[5];
            if (d < w) {
                if (channel == DRY || level < channel) {
                    channel = level;
                    channelDepth = 1.5 + 3.5 * (1 - (d / w) * (d / w));
                }
            } else {
                if (d < w + 5) bank = Math.max(bank, level);
                if (d - w < valley) { valley = d - w; valleyFloor = level + 1; }
            }
        }
        if (channel != DRY) {
            h = channel - channelDepth;
            water = channel;
            if (region != Region.MIRROR_LAKE && region != Region.WHITE_PLATEAU) region = Region.RIVER_VALE;
        } else if (water == DRY) {
            if (valley < 70) {
                double slope = valleyFloor + Math.max(0, valley - 5) * 0.28 + detail * 2 * smooth(2, 12, valley);
                // high plateaus keep a narrow gorge, soft land gets a broad vale
                double k = smooth(8, valleyFloor > 100 ? 26 : 70, valley);
                h = lerp(Math.min(h, slope), h, k);
                h = Math.max(h, lerp(valleyFloor, h, smooth(0, 9, valley)));
            }
            if (bank != DRY) h = Math.max(h, bank + 1);
            if (lakeRim != DRY) h = Math.max(h, lakeRim + 1);
        }

        // --- the sea
        if (water == DRY && h < SEA) { water = SEA; region = h < SEA - 6 ? Region.OCEAN : Region.SHORE; }
        else if (water == DRY && far > 0.5 && h < SEA + 4) region = Region.SHORE;
        else if (far >= 1 && water == DRY) {
            region = h > 185 ? Region.SNOW_PEAKS : h > 130 ? Region.STONE_CRAGS : h > 105 ? Region.PINE_HIGHLANDS
                    : fbm(x, z, 800, 3, 17) > 0.05 ? Region.ELDER_FOREST : Region.MEADOWS;
        }

        int ground = (int) Math.round(Math.max(-40, Math.min(300, h)));
        return new Column(ground, water > ground ? water : DRY, region);
    }
}
