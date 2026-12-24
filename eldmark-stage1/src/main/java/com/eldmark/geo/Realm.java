package com.eldmark.geo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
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

    // ------------------------------------------------------------ every river ends in water
    /**
     * The raw drainage stops at the edge of the realm and leaves lakes without outlets. This pass gives every
     * lake an outflow and leads every river on to the sea or into another river; where only a mountain lies
     * ahead, the river ends in a broad lake of its own.
     */
    private final class Drainage {
        private static final int LIMIT = 2860;
        private final boolean[] river;
        private final float[] area, ground = new float[N * N];
        private final int[] group = new int[N * N];
        private final boolean[] ocean = new boolean[N * N];

        Drainage(Terrain t, boolean[] river, float[] area) {
            this.river = river;
            this.area = area;
            // the ground as the world will have it, blended into the far land at the rim
            IntStream.range(0, N).parallel().forEach(j -> {
                for (int i = 0; i < N; i++) {
                    int c = j * N + i;
                    double x = at(i), z = at(j), edge = Math.max(Math.abs(x), Math.abs(z));
                    ground[c] = edge > 2650 ? (float) Noise.lerp(height[c], t.wild(x, z), Noise.smooth(2650, 2950, edge)) : height[c];
                }
            });
        }

        private double at(int i) { return -HALF + (i + 0.5) * CELL; }

        /** Only a really large body below sea level counts as the sea; smaller hollows are lakes that need an outlet. */
        private boolean sea(int c) { return ocean[c]; }

        private boolean low(int c) { return ground[c] <= Geography.SEA - 2; }

        /** Finds the sea and returns the other hollows that hold standing water. */
        private List<int[]> hollows() {
            List<int[]> small = new ArrayList<>();
            boolean[] seen = new boolean[N * N];
            int[] cells = new int[N * N];
            for (int s = 0; s < N * N; s++) {
                if (seen[s] || !low(s)) continue;
                int head = 0, size = 0;
                cells[size++] = s;
                seen[s] = true;
                while (head < size) {
                    int c = cells[head++], i = c % N, j = c / N;
                    for (int d = 0; d < 4; d++) {
                        int a = i + DX[d], b = j + DZ[d];
                        if (a < 0 || b < 0 || a >= N || b >= N || seen[b * N + a] || !low(b * N + a)) continue;
                        seen[b * N + a] = true;
                        cells[size++] = b * N + a;
                    }
                }
                if (size >= 12_000) for (int k = 0; k < size; k++) ocean[cells[k]] = true;
                else if (size > 20) small.add(Arrays.copyOf(cells, size));
            }
            return small;
        }

        private boolean allowed(int c) { return Math.max(Math.abs(at(c % N)), Math.abs(at(c / N))) < LIMIT; }

        private void open(int c, float width) {
            if (!river[c]) {
                river[c] = true;
                double natural = lake[c] > NONE ? lake[c] : ground[c] - 1.2;
                level[c] = (float) Math.max(Geography.SEA, natural);
                Realm.this.width[c] = width;
            }
        }

        /** Follows the drainage from a spring or a lake until it meets a river or the sea. */
        private void trace(int c, float width) {
            open(c, width);
            for (int o = next[c], steps = 0; o >= 0 && allowed(o) && steps < 2000; c = o, o = next[o], steps++) {
                if (river[o] || sea(o)) return;
                open(o, width);
            }
        }

        void connect() {
            List<int[]> hollows = hollows();
            lakeOutlets();
            // the stream below the great fall of the white crag
            int fall = (int) ((-608 + HALF) / (double) CELL) * N + (int) ((48 + HALF) / (double) CELL);
            open(fall, 6);
            level[fall] = Math.min(level[fall], 76);
            trace(fall, 6);

            // which river cells already belong to a network that reaches the sea
            boolean[] joined = new boolean[N * N];
            List<Integer> loose = new ArrayList<>();
            Arrays.fill(group, -1);
            int[] path = new int[N * N];
            for (int s = 0; s < N * N; s++) {
                if (!river[s] || group[s] >= 0) continue;
                int c = s, length = 0;
                while (group[c] < 0) {
                    path[length++] = c;
                    group[c] = -2;
                    int o = next[c];
                    if (o < 0 || !river[o] || group[o] == -2) break;
                    c = o;
                }
                int root = group[c] >= 0 ? group[c] : c;
                for (int k = 0; k < length; k++) group[path[k]] = root;
                if (root == c && group[c] == c) {
                    int o = next[c];
                    if (sea(c) || o >= 0 && sea(o)) joined[c] = true;
                    else loose.add(c);
                }
            }
            loose.sort((a, b) -> Float.compare(area[b], area[a]));

            for (int root : loose) lead(root, joined);
            // standing water below sea level that no river has reached yet gets its own way out
            for (int[] hollow : hollows) {
                int out = -1;
                boolean wetted = false;
                for (int c : hollow) {
                    wetted |= river[c];
                    if (allowed(c) && (out < 0 || ground[c] > ground[out])) out = c;
                }
                if (wetted || out < 0) continue;
                open(out, 4);
                group[out] = out;
                lead(out, joined);
            }
            mouths();
            descend();
        }

        private void lakeOutlets() {
            boolean[] seen = new boolean[N * N];
            int[] stack = new int[N * N], body = new int[N * N];
            for (int s = 0; s < N * N; s++) {
                if (seen[s] || lake[s] == NONE) continue;
                int top = 0, out = s, size = 0, count = 0;
                stack[top++] = s;
                seen[s] = true;
                while (top > 0) {
                    int c = stack[--top];
                    body[count++] = c;
                    size++;
                    if (area[c] > area[out]) out = c;
                    for (int d = 0; d < 4; d++) {
                        int o = c + DX[d] + DZ[d] * N;
                        if (o < 0 || o >= N * N || seen[o] || lake[o] == NONE) continue;
                        seen[o] = true;
                        stack[top++] = o;
                    }
                }
                // every cell of a lake lies under its surface, so no sill cuts the lake in two
                for (int c = 0; c < count; c++) {
                    int cell = body[c];
                    height[cell] = Math.min(height[cell], lake[cell] - 1.5f);
                }
                if (size > 20 && allowed(out)) trace(out, (float) Math.min(5, 2.2 + Math.sqrt(area[out]) * 0.026));
            }
        }

        private int root(int c) {
            while (group[c] != c) c = group[c] = group[group[c]];
            return c;
        }

        private final float[] cost = new float[N * N];
        private final int[] came = new int[N * N];

        /**
         * The easiest water course from a loose end to the sea or to a river that already arrives somewhere.
         * It never turns back into its own river. Returns the cells after the start, or null if there is none.
         */
        private List<Integer> route(int root, boolean[] joined) {
            Arrays.fill(cost, Float.MAX_VALUE);
            PriorityQueue<long[]> queue = new PriorityQueue<>((a, b) -> a[0] != b[0] ? Long.compare(a[0], b[0]) : Long.compare(a[1], b[1]));
            cost[root] = 0;
            queue.add(new long[]{0, root});
            while (!queue.isEmpty()) {
                long[] head = queue.poll();
                int c = (int) head[1];
                if (head[0] > (long) (cost[c] * 64)) continue;
                if (c != root && (sea(c) || river[c])) {
                    List<Integer> course = new ArrayList<>();
                    for (int o = c; o != root; o = came[o]) course.add(o);
                    Collections.reverse(course);
                    return course;
                }
                for (int d = 0; d < 8; d++) {
                    int a = c % N + DX[d], b = c / N + DZ[d];
                    if (a < 0 || b < 0 || a >= N || b >= N) continue;
                    int o = b * N + a;
                    if (!allowed(o) || river[o] && root(o) == root) continue;
                    // water wants low ground, and hates to climb
                    float step = DIST[d] * (1 + 0.12f * Math.max(0, ground[o] - Geography.SEA)) + 6 * Math.max(0, ground[o] - ground[c]);
                    if (cost[c] + step < cost[o]) {
                        cost[o] = cost[c] + step;
                        came[o] = c;
                        queue.add(new long[]{(long) (cost[o] * 64), o});
                    }
                }
            }
            return null;
        }

        private void lead(int root, boolean[] joined) {
            if (root(root) != root) return;
            List<Integer> course = route(root, joined);
            float cut = 0;
            if (course != null) for (int o : course) if (!river[o]) cut = Math.max(cut, ground[o] - level[root]);
            if (course == null || cut > 38) {
                pool(root);
                joined[root] = true;
                return;
            }
            int c = root, end = course.get(course.size() - 1);
            for (int o : course) {
                next[c] = o;
                if (o != end) {
                    open(o, Realm.this.width[c]);
                    level[o] = Math.min(level[o], level[c]);
                    group[o] = root;
                } else if (river[o]) {
                    Realm.this.width[o] = Math.max(Realm.this.width[o], Realm.this.width[c]);
                } else {
                    Realm.this.width[o] = -1;
                }
                c = o;
            }
            if (river[end]) group[root] = root(end);
            else joined[root] = true;
        }

        /** A terminal lake, sunk below everything around it. */
        private void pool(int root) {
            int ci = root % N, cj = root / N, radius = 15;
            float rim = level[root] + 1;
            for (int k = 0; k < 64; k++) {
                double a = k * Math.PI / 32;
                rim = Math.min(rim, ground[(cj + (int) Math.round(Math.sin(a) * (radius + 1))) * N + ci + (int) Math.round(Math.cos(a) * (radius + 1))]);
            }
            float surface = (float) Math.floor(Math.max(Geography.SEA, rim - 1));
            for (int b = -radius; b <= radius; b++) for (int a = -radius; a <= radius; a++) {
                double wobble = 0.8 + 0.2 * Math.sin(Math.atan2(b, a) * 3 + root % 7) + 0.1 * Math.sin(Math.atan2(b, a) * 7 + root % 11);
                double q = Math.hypot(a, b) / (radius * wobble);
                if (q >= 1) continue;
                int c = (cj + b) * N + ci + a;
                height[c] = ground[c] = (float) Math.min(height[c], surface - 1 - 6 * (1 - q * q));
                lake[c] = surface;
            }
            level[root] = Math.min(level[root], surface);
            next[root] = -1;
        }

        /** Carries each river well out into the sea so that no bar of land cuts it off. */
        private void mouths() {
            int[] into = new int[N * N];
            Arrays.fill(into, -1);
            for (int c = 0; c < N * N; c++) if (river[c] && next[c] >= 0) into[next[c]] = c;
            List<Integer> ends = new ArrayList<>();
            for (int c = 0; c < N * N; c++) {
                if (!river[c]) continue;
                int o = next[c];
                if (o < 0 ? sea(c) || low(c) : !river[o] && (sea(o) || low(o))) ends.add(c);
            }
            for (int end : ends) {
                int c = end, back = into[c] >= 0 ? into[c] : c;
                int dx = Integer.signum(c % N - back % N), dz = Integer.signum(c / N - back / N);
                float width = Realm.this.width[c];
                for (int step = 0; step < 8; step++) {
                    // downhill, and rather straight on than sideways
                    int best = -1;
                    float score = Float.MAX_VALUE;
                    for (int d = 0; d < 8; d++) {
                        int a = c % N + DX[d], b = c / N + DZ[d];
                        if (a < 0 || b < 0 || a >= N || b >= N || river[b * N + a] || !allowed(b * N + a)) continue;
                        float v = ground[b * N + a] - 0.8f * (DX[d] * dx + DZ[d] * dz) / DIST[d];
                        if (v < score) { score = v; best = b * N + a; }
                    }
                    if (best < 0 || ground[best] > Geography.SEA + 1.5f) break;
                    next[c] = best;
                    open(best, width);
                    level[best] = Geography.SEA;
                    next[best] = -1;
                    dx = Integer.signum(best % N - c % N);
                    dz = Integer.signum(best / N - c / N);
                    c = best;
                }
            }
        }

        /** Water never climbs going downstream. */
        private void descend() {
            int[] waiting = new int[N * N], ready = new int[N * N];
            for (int c = 0; c < N * N; c++) if (river[c] && next[c] >= 0 && river[next[c]]) waiting[next[c]]++;
            int head = 0, tail = 0;
            for (int c = 0; c < N * N; c++) if (river[c] && waiting[c] == 0) ready[tail++] = c;
            while (head < tail) {
                int c = ready[head++], o = next[c];
                if (o < 0 || !river[o]) continue;
                level[o] = Math.max(Geography.SEA, Math.min(level[o], level[c]));
                // nor does a river narrow on its way down
                Realm.this.width[o] = Math.max(Realm.this.width[o], Realm.this.width[c]);
                if (--waiting[o] == 0) ready[tail++] = o;
            }
            // a tributary cuts down to meet its river instead of pouring off an embankment
            while (tail > 0) {
                int c = ready[--tail], o = next[c];
                if (o < 0 || !river[o] || lake[c] > NONE) continue;
                float meet = level[o] + 1.5f;
                if (level[c] > meet && ground[c] - meet < 22) level[c] = meet;
            }
        }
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
                // one lake, one surface: the fill heights creep by tiny steps, so take the lowest
                float spill = Float.MAX_VALUE;
                for (int k = 0; k < size; k++) spill = Math.min(spill, filled[cells[k]]);
                float surface = (float) Math.floor(Math.min(cap, spill - 0.5f));
                for (int k = 0; k < size; k++)
                    if (height[cells[k]] < cap) lake[cells[k]] = surface;
            } else {
                for (int k = 0; k < size; k++) height[cells[k]] = Math.max(height[cells[k]], filled[cells[k]] - 0.2f);
            }
        }

        boolean[] river = new boolean[N * N];
        for (int c = 0; c < N * N; c++) {
            int i = c % N, j = c / N;
            double x = -HALF + (i + 0.5) * CELL, z = -HALF + (j + 0.5) * CELL;
            boolean inside = Math.max(Math.abs(x), Math.abs(z)) < 2640;
            river[c] = inside && area[c] > 2400 && height[c] > Geography.SEA - 3;
            rx[c] = (float) x; rz[c] = (float) z;
            width[c] = river[c] ? (float) Math.min(11, 1.6 + Math.sqrt(area[c]) * 0.026) : -1;
            // never above its own ground: rivers cut into the land instead of riding on embankments
            double natural = lake[c] > NONE ? lake[c] : Math.min(filled[c] - 2.2, height[c] - 1.2);
            level[c] = (float) (Math.max(Geography.SEA, natural));
        }
        new Drainage(t, river, area).connect();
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
