package com.eldmark.geo;

import java.util.Arrays;
import java.util.Random;
import java.util.stream.IntStream;

/** Eroded height grid, drainage, rivers and lakes of the central 6 x 6 km. Built once per seed, deterministic. */
final class Realm {
    static final int CELL = 4, N = 1536, HALF = N * CELL / 2;
    static final float NONE = -1000;

    final float[] height = new float[N * N];
    final float[] lake = new float[N * N];
    final float[] wet = new float[N * N];
    /** River nodes: smoothed position, water level and half width; -1 = no river in the cell. */
    final float[] rx = new float[N * N], rz = new float[N * N], level = new float[N * N], width = new float[N * N];
    final int[] next = new int[N * N];
    final int[][] near = new int[N * N][];

    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1}, DZ = {0, 0, 1, -1, 1, -1, 1, -1};
    private static final float[] DIST = {1, 1, 1, 1, 1.4142f, 1.4142f, 1.4142f, 1.4142f};

    Realm(Terrain t, long seed) {
        int m = N / 2;
        float[] coarse = new float[m * m];
        IntStream.range(0, m).parallel().forEach(j -> {
            for (int i = 0; i < m; i++) coarse[j * m + i] = (float) t.design(-HALF + (i + 0.5) * CELL * 2, -HALF + (j + 0.5) * CELL * 2);
        });
        streamPower(coarse, m, 14);

        IntStream.range(0, N).parallel().forEach(j -> {
            for (int i = 0; i < N; i++) {
                double x = -HALF + (i + 0.5) * CELL, z = -HALF + (j + 0.5) * CELL;
                double h = cubic(coarse, m, (i + 0.5) / 2 - 0.5, (j + 0.5) / 2 - 0.5);
                h += t.n.fbm(x, z, 34, 3, 51) * 2.2;
                height[j * N + i] = (float) h;
            }
        });
        droplets(seed, 650_000);
        thermal(height, N, 4.6f, 6);
        IntStream.range(0, N).parallel().forEach(j -> {
            for (int i = 0; i < N; i++) {
                double x = -HALF + (i + 0.5) * CELL, z = -HALF + (j + 0.5) * CELL;
                height[j * N + i] = (float) t.landmarks(x, z, height[j * N + i]);
            }
        });
        water(t);
    }

    static double cubic(float[] g, int n, double fx, double fz) {
        int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
        double u = fx - ix, v = fz - iz, sum = 0;
        double[] wu = weights(u), wv = weights(v);
        for (int b = 0; b < 4; b++) {
            int z = Math.max(0, Math.min(n - 1, iz + b - 1));
            double row = 0;
            for (int a = 0; a < 4; a++) row += wu[a] * g[z * n + Math.max(0, Math.min(n - 1, ix + a - 1))];
            sum += wv[b] * row;
        }
        return sum;
    }

    /** Catmull-Rom: passes through the samples, so valleys stay as deep as eroded. */
    private static double[] weights(double t) {
        double t2 = t * t, t3 = t2 * t;
        return new double[]{(-t3 + 2 * t2 - t) / 2, (3 * t3 - 5 * t2 + 2) / 2, (-3 * t3 + 4 * t2 + t) / 2, (t3 - t2) / 2};
    }

    // ------------------------------------------------------------ drainage
    private static final class Heap {
        final float[] key; final int[] val; int size;
        Heap(int cap) { key = new float[cap]; val = new int[cap]; }
        void push(float k, int v) {
            int i = size++;
            while (i > 0) {
                int p = (i - 1) >> 1;
                if (key[p] <= k) break;
                key[i] = key[p]; val[i] = val[p]; i = p;
            }
            key[i] = k; val[i] = v;
        }
        int pop() {
            int out = val[0];
            float k = key[--size]; int v = val[size], i = 0;
            while (true) {
                int c = 2 * i + 1;
                if (c >= size) break;
                if (c + 1 < size && key[c + 1] < key[c]) c++;
                if (key[c] >= k) break;
                key[i] = key[c]; val[i] = val[c]; i = c;
            }
            key[i] = k; val[i] = v;
            return out;
        }
    }

    /** Priority flood from the edges and the sea. Fills filled[], to[] (receiver) and order[] (downstream first). */
    private static void flood(float[] h, int n, float[] filled, int[] to, int[] order) {
        Heap heap = new Heap(n * n);
        boolean[] seen = new boolean[n * n];
        for (int c = 0; c < n * n; c++) {
            int i = c % n, j = c / n;
            if (i == 0 || j == 0 || i == n - 1 || j == n - 1 || h[c] < Geography.SEA - 1) {
                seen[c] = true; to[c] = -1; filled[c] = h[c]; heap.push(h[c], c);
            }
        }
        int count = 0;
        while (heap.size > 0) {
            int c = heap.pop();
            order[count++] = c;
            int i = c % n, j = c / n;
            for (int d = 0; d < 8; d++) {
                int a = i + DX[d], b = j + DZ[d];
                if (a < 0 || b < 0 || a >= n || b >= n) continue;
                int o = b * n + a;
                if (seen[o]) continue;
                seen[o] = true;
                to[o] = c;
                filled[o] = Math.max(h[o], filled[c] + 0.004f * DIST[d]);
                heap.push(filled[o], o);
            }
        }
    }

    /** Stream power law: carves branching valleys along the drainage and leaves ridges between them. */
    private static void streamPower(float[] h, int n, int iterations) {
        float[] filled = new float[n * n], area = new float[n * n];
        int[] to = new int[n * n], order = new int[n * n];
        for (int it = 0; it < iterations; it++) {
            if (it % 2 == 0) {
                flood(h, n, filled, to, order);
                Arrays.fill(area, 1);
                for (int k = n * n - 1; k >= 0; k--) if (to[order[k]] >= 0) area[to[order[k]]] += area[order[k]];
            }
            for (int k = 0; k < n * n; k++) {
                int c = order[k], r = to[c];
                if (r < 0) continue;
                float f = (float) (0.016 * Math.sqrt(Math.min(area[c], 9000)));
                float cut = (h[c] + f * h[r]) / (1 + f);
                if (cut < h[c]) h[c] = Math.max(cut, Math.min(h[c], Geography.SEA + 2));
            }
            thermal(h, n, 11f, 1);
        }
    }

    /** Material slides where the step between cells exceeds the talus limit. */
    private static void thermal(float[] h, int n, float talus, int passes) {
        for (int p = 0; p < passes; p++) {
            for (int j = 1; j < n - 1; j++) for (int i = 1; i < n - 1; i++) {
                int c = j * n + i;
                for (int d = 0; d < 4; d++) {
                    int o = (j + DZ[d]) * n + i + DX[d];
                    float ex = h[c] - h[o] - talus;
                    if (ex > 0) { h[c] -= ex * 0.22f; h[o] += ex * 0.22f; }
                }
            }
        }
    }

    private void droplets(long seed, int count) {
        Random r = new Random(seed * 31 + 7);
        for (int k = 0; k < count; k++) {
            double x = 2 + r.nextDouble() * (N - 5), z = 2 + r.nextDouble() * (N - 5), dx = 0, dz = 0, speed = 1, water = 1, load = 0;
            for (int life = 0; life < 34; life++) {
                int ix = (int) x, iz = (int) z, c = iz * N + ix;
                double u = x - ix, v = z - iz;
                double a = height[c], b = height[c + 1], cc = height[c + N], d = height[c + N + 1];
                double gx = (b - a) * (1 - v) + (d - cc) * v, gz = (cc - a) * (1 - u) + (d - b) * u;
                double old = (a * (1 - u) + b * u) * (1 - v) + (cc * (1 - u) + d * u) * v;
                if (old < Geography.SEA) break;
                dx = dx * 0.12 - gx * 0.88; dz = dz * 0.12 - gz * 0.88;
                double len = Math.hypot(dx, dz);
                if (len < 1e-6) break;
                dx /= len; dz /= len; x += dx; z += dz;
                if (x < 1 || z < 1 || x >= N - 2 || z >= N - 2) break;
                int jx = (int) x, jz = (int) z, e = jz * N + jx;
                double s = x - jx, t = z - jz;
                double now = (height[e] * (1 - s) + height[e + 1] * s) * (1 - t) + (height[e + N] * (1 - s) + height[e + N + 1] * s) * t;
                double delta = now - old;
                double capacity = Math.max(-delta, 0.05) * speed * water * 3.2;
                double amount;
                if (delta > 0 || load > capacity) {
                    amount = delta > 0 ? Math.min(delta, load) : (load - capacity) * 0.3;
                    load -= amount;
                } else {
                    amount = -Math.min((capacity - load) * 0.28, -delta);
                    load -= amount;
                }
                add(c, u, v, amount);
                speed = Math.sqrt(Math.max(0, speed * speed - delta * 0.6));
                water *= 0.97;
            }
        }
    }

    private void add(int c, double u, double v, double amount) {
        height[c] += (float) (amount * (1 - u) * (1 - v));
        height[c + 1] += (float) (amount * u * (1 - v));
        height[c + N] += (float) (amount * (1 - u) * v);
        height[c + N + 1] += (float) (amount * u * v);
    }

    // ------------------------------------------------------------ rivers and lakes
    private void water(Terrain t) {
        float[] filled = new float[N * N], area = new float[N * N];
        int[] order = new int[N * N];
        flood(height, N, filled, next, order);
        Arrays.fill(area, 1);
        for (int k = N * N - 1; k >= 0; k--) if (next[order[k]] >= 0) area[next[order[k]]] += area[order[k]];

        // lakes only where a depression is broad and deep enough to read as a lake
        Arrays.fill(lake, NONE);
        boolean[] seen = new boolean[N * N];
        int[] stack = new int[N * N], cells = new int[N * N];
        for (int s = 0; s < N * N; s++) {
            if (seen[s] || filled[s] - height[s] < 0.6f) continue;
            int top = 0, size = 0; float deepest = 0;
            stack[top++] = s; seen[s] = true;
            while (top > 0) {
                int c = stack[--top]; cells[size++] = c;
                deepest = Math.max(deepest, filled[c] - height[c]);
                for (int d = 0; d < 4; d++) {
                    int o = c + DX[d] + DZ[d] * N;
                    if (o < 0 || o >= N * N || seen[o] || filled[o] - height[o] < 0.6f) continue;
                    seen[o] = true; stack[top++] = o;
                }
            }
            double sx = 0, sz = 0;
            for (int k = 0; k < size; k++) { sx += cells[k] % N; sz += cells[k] / N; }
            double cx = -HALF + sx / size * CELL, cz = -HALF + sz / size * CELL;
            boolean named = Math.hypot(cx, cz - 900) < 330 || Math.hypot(cx + 1400, cz - 300) < 260;
            // broad hollows silt up into flat valley floors; only modest basins and the named lakes hold water
            if (size > 90 && deepest > 3 && (named || size < 850)) {
                // the hidden valley keeps a small tarn, not a basin filled to the brim
                float cap = Math.hypot(cx + 1400, cz - 300) < 260 ? 84 : 10_000;
                for (int k = 0; k < size; k++)
                    if (height[cells[k]] < cap) lake[cells[k]] = (float) Math.floor(Math.min(cap, filled[cells[k]] - 0.5f));
            } else {
                for (int k = 0; k < size; k++) height[cells[k]] = Math.max(height[cells[k]], filled[cells[k]] - 0.2f);
            }
        }

        boolean[] river = new boolean[N * N];
        for (int c = 0; c < N * N; c++) {
            int i = c % N, j = c / N;
            double x = -HALF + (i + 0.5) * CELL, z = -HALF + (j + 0.5) * CELL;
            boolean inside = Math.max(Math.abs(x), Math.abs(z)) < 2700;
            river[c] = inside && area[c] > 2400 && height[c] > Geography.SEA - 3;
            rx[c] = (float) x; rz[c] = (float) z;
            width[c] = river[c] ? (float) Math.min(11, 1.6 + Math.sqrt(area[c]) * 0.026) : -1;
            // never above its own ground: rivers cut into the land instead of riding on embankments
            double natural = lake[c] > NONE ? lake[c] : Math.min(filled[c] - 2.2, height[c] - 1.2);
            level[c] = (float) (Math.max(Geography.SEA - 1, natural));
        }
        // water never climbs going downstream
        for (int k = N * N - 1; k >= 0; k--) {
            int c = order[k], o = next[c];
            if (river[c] && o >= 0 && river[o]) level[o] = Math.min(level[o], level[c]);
        }
        // relax the eight-direction zigzag into curves
        int[] main = new int[N * N];
        Arrays.fill(main, -1);
        for (int c = 0; c < N * N; c++) {
            int o = next[c];
            if (river[c] && o >= 0 && (main[o] < 0 || area[c] > area[main[o]])) main[o] = c;
        }
        float[] nx = rx.clone(), nz = rz.clone();
        for (int pass = 0; pass < 10; pass++) {
            for (int c = 0; c < N * N; c++) {
                if (!river[c] || next[c] < 0 || main[c] < 0) continue;
                nx[c] = 0.25f * rx[main[c]] + 0.5f * rx[c] + 0.25f * rx[next[c]];
                nz[c] = 0.25f * rz[main[c]] + 0.5f * rz[c] + 0.25f * rz[next[c]];
            }
            System.arraycopy(nx, 0, rx, 0, N * N);
            System.arraycopy(nz, 0, rz, 0, N * N);
        }
        // index segments by the cells they can influence
        int[] counts = new int[N * N];
        int reach = 7;
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) for (int c = 0; c < N * N; c++) { if (counts[c] > 0) near[c] = new int[counts[c]]; counts[c] = 0; }
            for (int c = 0; c < N * N; c++) {
                if (!river[c] || next[c] < 0) continue;
                int ci = c % N, cj = c / N;
                for (int b = Math.max(0, cj - reach); b <= Math.min(N - 1, cj + reach); b++)
                    for (int a = Math.max(0, ci - reach); a <= Math.min(N - 1, ci + reach); a++) {
                        int o = b * N + a;
                        if (pass == 1) near[o][counts[o]] = c;
                        counts[o]++;
                    }
            }
        }
        // moisture: spreads out from all water
        for (int c = 0; c < N * N; c++) wet[c] = river[c] || lake[c] > NONE || height[c] < Geography.SEA ? 1 : Math.min(0.55f, area[c] / 900f);
        for (int pass = 0; pass < 2; pass++) {
            for (int c = N + 1; c < N * N - N - 1; c++) wet[c] = Math.max(wet[c], Math.max(wet[c - 1], wet[c - N]) * 0.9f);
            for (int c = N * N - N - 2; c > N; c--) wet[c] = Math.max(wet[c], Math.max(wet[c + 1], wet[c + N]) * 0.9f);
        }
    }
}
