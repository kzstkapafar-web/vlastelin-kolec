package com.eldmark.geo;

/** Seeded value noise. No Minecraft imports. */
public final class Noise {
    private final long seed;

    public Noise(long seed) { this.seed = seed; }

    public double lattice(int x, int y, int z, int salt) {
        long h = seed + salt * 0x9E3779B97F4A7C15L + x * 0x632BE59BD9B4E019L + z * 0x85157AF5D2F35BC3L + y * 0x2545F4914F6CDD1DL;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return ((h ^ (h >>> 31)) >>> 11) * 0x1.0p-53;
    }

    private static double fade(double t) { return t * t * t * (t * (t * 6 - 15) + 10); }

    public static double lerp(double a, double b, double t) { return a + (b - a) * t; }

    public static double smooth(double e0, double e1, double x) {
        double t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    /** -1..1 */
    public double at(double x, double z, int salt) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double u = fade(x - ix), v = fade(z - iz);
        return lerp(lerp(lattice(ix, 0, iz, salt), lattice(ix + 1, 0, iz, salt), u),
                lerp(lattice(ix, 0, iz + 1, salt), lattice(ix + 1, 0, iz + 1, salt), u), v) * 2 - 1;
    }

    /** -1..1 */
    public double at3(double x, double y, double z, int salt) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        double u = fade(x - ix), v = fade(y - iy), w = fade(z - iz);
        double a = lerp(lerp(lattice(ix, iy, iz, salt), lattice(ix + 1, iy, iz, salt), u),
                lerp(lattice(ix, iy, iz + 1, salt), lattice(ix + 1, iy, iz + 1, salt), u), w);
        double b = lerp(lerp(lattice(ix, iy + 1, iz, salt), lattice(ix + 1, iy + 1, iz, salt), u),
                lerp(lattice(ix, iy + 1, iz + 1, salt), lattice(ix + 1, iy + 1, iz + 1, salt), u), w);
        return lerp(a, b, v) * 2 - 1;
    }

    public double fbm(double x, double z, double scale, int octaves, int salt) {
        double sum = 0, amp = 1, norm = 0, f = 1 / scale;
        for (int i = 0; i < octaves; i++) {
            sum += amp * at(x * f + i * 17.3, z * f - i * 9.1, salt + i * 31);
            norm += amp; amp *= 0.5; f *= 2.03;
        }
        return sum / norm;
    }

    /** 0..1, sharp crests */
    public double ridged(double x, double z, double scale, int octaves, int salt) {
        double sum = 0, amp = 1, norm = 0, f = 1 / scale, weight = 1;
        for (int i = 0; i < octaves; i++) {
            double r = 1 - Math.abs(at(x * f + i * 5.7, z * f + i * 3.3, salt + i * 17));
            r = r * r * weight;
            weight = Math.max(0, Math.min(1, r * 1.6));
            sum += amp * r;
            norm += amp; amp *= 0.55; f *= 2.1;
        }
        return sum / norm;
    }
}
