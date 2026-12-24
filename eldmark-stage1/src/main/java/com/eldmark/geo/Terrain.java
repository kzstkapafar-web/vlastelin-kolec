package com.eldmark.geo;

import java.util.Random;

/** The designed, uneroded height field: landmarks near the start, endless land and seas beyond. */
final class Terrain {
    final Noise n;

    Terrain(Noise n) { this.n = n; }

    /** Main drainage line from the northern peaks over the white crag, past the start, to the southern sea: x, z, floor height. */
    static final double[][] TROUGH = {
        {90, -1500, 196}, {10, -1200, 158}, {25, -950, 140}, {30, -800, 137}, {45, -700, 84},
        {70, -500, 79}, {20, -330, 76}, {75, -150, 72}, {70, 60, 69}, {95, 320, 67},
        {20, 600, 65}, {0, 900, 61}, {-40, 1300, 62}, {60, 1900, 61}, {0, 2500, 58}, {0, 3000, 40},
    };

    /** Endless terrain: continuous everywhere, mountains only well inland so coasts never end in walls. */
    double wild(double x, double z) {
        double wx = x + n.fbm(x, z, 420, 3, 1) * 140, wz = z + n.fbm(x, z, 420, 3, 2) * 140;
        double cont = n.fbm(wx, wz, 1900, 4, 3) + 0.12;
        double land = Noise.smooth(-0.22, 0.12, cont);
        double inland = Noise.smooth(0.02, 0.38, cont);
        double belt = Noise.smooth(-0.02, 0.42, n.fbm(wx, wz, 1100, 3, 4));
        double hills = n.fbm(wx, wz, 310, 4, 5) * 17 + n.fbm(wx, wz, 90, 3, 6) * 4;
        double mountains = belt * inland * (Math.pow(n.ridged(wx, wz, 520, 5, 7), 1.5) * 190);
        return Noise.lerp(34 + n.fbm(wx, wz, 300, 3, 8) * 9, 75 + hills + mountains, land);
    }

    /** Height before erosion inside the designed realm. */
    double design(double x, double z) {
        double wx = x + n.fbm(x, z, 260, 4, 11) * 110, wz = z + n.fbm(x, z, 260, 4, 12) * 110;
        double r = Math.max(Math.abs(wx), Math.abs(wz));
        double h = 78 + n.fbm(wx, wz, 420, 5, 13) * 20 + n.fbm(wx, wz, 120, 4, 14) * 7;
        // hill country with real relief, stronger away from the start vale
        double away = Noise.smooth(120, 700, Math.abs(wx - 40));
        h += Math.pow(n.ridged(wx, wz, 380, 4, 15), 2) * 46 * (0.25 + 0.75 * away);

        // northern mountains: a warped belt of massifs
        double nz = wz + n.fbm(x, z, 600, 3, 16) * 260;
        double north = Noise.smooth(-800, -1500, nz) * (1 - Noise.smooth(-2500, -3000, nz));
        if (north > 0) {
            double massif = 0.55 + 0.45 * Noise.smooth(-0.3, 0.35, n.fbm(wx, wz, 640, 3, 17));
            h += north * massif * (38 + Math.pow(n.ridged(wx, wz, 430, 5, 18), 1.35) * 185);
        }
        // western uplands, so the elder forest is folded and deep
        h += Noise.smooth(-300, -900, wx) * (1 - Noise.smooth(900, 1500, wz)) * (8 + n.ridged(wx, wz, 260, 4, 19) * 30);

        // hidden valley: a broken ring of mountains around a low bowl
        double hid = Math.hypot(wx + 1400, wz - 300);
        if (hid < 560) {
            double ring = Noise.smooth(130, 270, hid) * (1 - Noise.smooth(290, 560, hid));
            h = Noise.lerp(h, 128 + n.ridged(wx, wz, 190, 4, 20) * 92, ring);
            h = Noise.lerp(h, 86 + n.fbm(x, z, 70, 3, 21) * 4, 1 - Noise.smooth(140, 250, hid));
        }

        // the river trough
        double best = 1e9, floor = 0;
        double tx = x + n.fbm(x, z, 230, 3, 22) * 75, tz = z + n.fbm(x, z, 230, 3, 23) * 75;
        for (int i = 0; i + 1 < TROUGH.length; i++) {
            double[] a = TROUGH[i], b = TROUGH[i + 1];
            double bx = b[0] - a[0], bz = b[1] - a[1];
            double t = Math.max(0, Math.min(1, ((tx - a[0]) * bx + (tz - a[1]) * bz) / (bx * bx + bz * bz)));
            double d = Math.hypot(tx - a[0] - bx * t, tz - a[1] - bz * t);
            double f = a[2] + (b[2] - a[2]) * t;
            double v = f + Math.pow(Math.max(0, d - 12), 1.25) * 0.11;
            if (v < best) { best = v; floor = d; }
        }
        h = smin(h, best, 16);
        // the mirror lake lies across the southern vale
        double ml = Math.hypot((tx) / 210.0, (tz - 900) / 165.0);
        if (ml < 1.6) h = Math.min(h, Noise.lerp(48, h, Noise.smooth(0.25, 1.6, ml)));

        // the realm is a continent: beyond its edge the endless land takes over
        return Noise.lerp(h, wild(x, z), Noise.smooth(2200, 2950, r));
    }

    static double smin(double a, double b, double k) {
        double t = Math.max(0, Math.min(1, 0.5 + 0.5 * (b - a) / k));
        return Noise.lerp(b, a, t) - k * t * (1 - t);
    }

    /** Landmarks laid over the eroded land so that erosion does not wear them away. */
    double landmarks(double x, double z, double h) {
        // the lone snow peak: a horn with radiating ribs
        double px = x + 650 + n.fbm(x, z, 190, 4, 31) * 75, pz = z + 1250 + n.fbm(x, z, 190, 4, 32) * 75;
        double pd = Math.hypot(px, pz);
        if (pd < 640) {
            double t = 1 - pd / 640, ang = Math.atan2(pz, px);
            double ribs = n.ridged(ang * 160 + pd * 0.22, pd * 0.35, 95, 4, 33) - 0.55;
            double cone = 84 + Math.pow(t, 1.9) * 170 + Math.pow(t, 7) * 52 + ribs * 84 * Math.min(1, t * 2.4) * (1 - t * t * t);
            h = -smin(-h, -cone, 24);
        }
        // the white crag of the future city: buttressed cliffs in ledges, talus at the foot
        double qx = x - 20 + n.fbm(x, z, 120, 4, 34) * 55, qz = z + 955 + n.fbm(x, z, 120, 4, 35) * 55;
        double ang = Math.atan2(qz, qx);
        double rad = 232 * (1 + 0.12 * n.at(Math.cos(ang) * 4 + 9, Math.sin(ang) * 4, 36) + 0.07 * n.at(Math.cos(ang) * 13, Math.sin(ang) * 13 + 5, 37));
        double d = Math.hypot(qx, qz * 1.06) - rad;
        if (d < 120) {
            double top = 156 + n.fbm(x, z, 80, 3, 38) * 3.5;
            double gap = Math.abs(x - 30 + n.fbm(x, z, 90, 3, 39) * 20);
            top -= (1 - Noise.smooth(6, 60, gap)) * 6;
            double s = d + n.fbm(x, z, 26, 3, 40) * 9;
            // height fraction: rim, ledge, second face, talus
            double f = s < 0 ? 1 : s < 9 ? 1 - 0.46 * Noise.smooth(0, 9, s) : s < 27 ? 0.54 - 0.06 * ((s - 9) / 18)
                    : s < 36 ? 0.48 - 0.24 * Noise.smooth(27, 36, s) : 0.24 * Math.pow(Math.max(0, 1 - (s - 36) / 60), 1.6);
            double foot = Math.min(h, 100);
            h = Math.max(h, foot + (top - foot) * f);
            if (s < -6) h = Noise.lerp(h, top, Noise.smooth(-6, -35, s));
        }
        // the rock that will carry the world tree
        double gd = Math.hypot(x - 800 + n.fbm(x, z, 80, 3, 41) * 36, z + 700 + n.fbm(x, z, 80, 3, 42) * 36);
        if (gd < 330) {
            h = Noise.lerp(h, 88 + n.fbm(x, z, 110, 3, 43) * 7, 1 - Noise.smooth(180, 330, gd));
            // spurs and gullies, so it reads as a crag and not a cone
            double m = 1 - Noise.smooth(30, 135, gd * (1 + (n.ridged(x, z, 46, 3, 47) - 0.5) * 0.8 * Noise.smooth(20, 55, gd)));
            h += m * m * (66 + n.ridged(x, z, 55, 4, 44) * 14 - 7);
        }
        // the blossom hill beside the start
        double bd = Math.hypot(x + 96 + n.fbm(x, z, 60, 3, 45) * 22, z + 30 + n.fbm(x, z, 60, 3, 46) * 22);
        if (bd < 110) h += Math.pow(1 - bd / 110, 1.6) * 17;
        return h;
    }
}
