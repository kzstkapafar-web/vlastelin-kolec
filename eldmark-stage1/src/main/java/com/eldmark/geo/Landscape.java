package com.eldmark.geo;

import com.eldmark.geo.Geography.Column;
import com.eldmark.geo.Geography.Region;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Dresses one chunk: rock strata, soil gradients, water, plants and trees. Writes at most 15 blocks outside it. */
public final class Landscape {
    public interface Sink {
        /** soft: only fill air. */
        void set(int x, int y, int z, Mat m, boolean soft);
    }

    private final Geography g;
    private final Noise n;
    /** World tree primitives: x1,y1,z1,r1,x2,y2,z2,r2 for limbs; x,y,z,rx,ry for crowns. */
    private final List<double[]> limbs = new ArrayList<>(), crowns = new ArrayList<>();
    private volatile boolean worldTreeBuilt;

    public Landscape(Geography g) {
        this.g = g;
        this.n = g.noise();
    }

    private double rnd(int x, int y, int z, int salt) { return n.lattice(x, y, z, salt); }

    public void chunk(int startX, int startZ, Sink out) {
        Column[][] c = new Column[20][20];
        for (int i = 0; i < 20; i++) for (int j = 0; j < 20; j++) c[i][j] = g.column(startX + i - 2, startZ + j - 2);
        for (int i = 2; i < 18; i++) for (int j = 2; j < 18; j++) column(startX + i - 2, startZ + j - 2, c, i, j, out);
        trees(startX, startZ, out);
        worldTree(startX, startZ, out);
    }

    // ---------------------------------------------------------------- ground
    private void column(int x, int z, Column[][] near, int i, int j, Sink out) {
        Column c = near[i][j];
        int low = Math.min(Math.min(near[i - 1][j].ground(), near[i + 1][j].ground()), Math.min(near[i][j - 1].ground(), near[i][j + 1].ground()));
        int low2 = Math.min(Math.min(near[i - 2][j].ground(), near[i + 2][j].ground()), Math.min(near[i][j - 2].ground(), near[i][j + 2].ground()));
        int depth = Math.min(44, Math.max(5, c.ground() - Math.min(low, low2) + 4));
        boolean stepEdge = low < c.ground();
        int top = c.ground();
        Mat surface = null;
        for (int y = top; y >= top - depth; y--) {
            int under = top - y;
            Mat m;
            if (under == 0) {
                m = surface(x, y, z, c, stepEdge);
                surface = m;
            } else if (under <= 3 && c.slope() < 0.75f && c.water() == Geography.DRY) m = Mat.DIRT;
            else m = rock(x, y, z, c);
            out.set(x, y, z, m, false);
        }
        if (c.water() != Geography.DRY) {
            for (int y = c.ground() + 1; y <= c.water(); y++) out.set(x, y, z, Mat.WATER, true);
        }
        // falls: a curtain where the neighbouring water stands higher
        int higher = Math.max(Math.max(near[i - 1][j].water(), near[i + 1][j].water()), Math.max(near[i][j - 1].water(), near[i][j + 1].water()));
        int from = c.water() != Geography.DRY ? c.water() : c.ground();
        if (c.water() != Geography.DRY && higher > from) for (int y = from + 1; y <= higher; y++) out.set(x, y, z, Mat.WATER_FALL, true);
        if (c.water() == Geography.DRY) {
            cover(x, top, z, c, surface, out);
            ivy(x, z, near, i, j, out);
        } else {
            lily(x, z, near, i, j, out);
        }
    }

    /** Curtains of ivy down some of the bare drops: always against a block of this column. */
    private void ivy(int x, int z, Column[][] near, int i, int j, Sink out) {
        Column c = near[i][j];
        if (c.ground() > 165 || n.fbm(x, z, 33, 2, 191) < 0.12) return;
        boolean green = c.wet() > 0.6 || c.region() == Region.ELDER_FOREST || c.region() == Region.HIDDEN_VALLEY || c.region() == Region.BLOSSOM_SLOPES;
        if (!green && n.fbm(x, z, 90, 2, 192) < 0.2) return;
        int[][] sides = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        Mat[] facing = {Mat.IVY_NORTH, Mat.IVY_SOUTH, Mat.IVY_WEST, Mat.IVY_EAST};
        for (int k = 0; k < 4; k++) {
            Column o = near[i + sides[k][0]][j + sides[k][1]];
            int floor = Math.max(o.ground(), o.water());
            if (c.ground() - floor < 3 || rnd(x, k, z, 193) > 0.55) continue;
            int length = 2 + (int) (rnd(x, k, z, 194) * (c.ground() - floor));
            for (int y = c.ground() - 1; y > Math.max(floor, c.ground() - 1 - length); y--)
                out.set(x + sides[k][0], y, z + sides[k][1], facing[k], true);
        }
    }

    /** Lily pads rest in shallow, level water near the bank. */
    private void lily(int x, int z, Column[][] near, int i, int j, Sink out) {
        Column c = near[i][j];
        if (c.water() - c.ground() > 5 || c.water() > 150 || c.region() == Region.OCEAN || c.region() == Region.SHORE) return;
        boolean bank = false;
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            Column o = near[i + a][j + b];
            if (o.water() == Geography.DRY) bank |= o.ground() >= c.water();
            else if (o.water() != c.water()) return;
        }
        if (bank && n.fbm(x, z, 19, 2, 195) > 0.18 && rnd(x, 6, z, 196) < 0.3) out.set(x, c.water() + 1, z, Mat.WATER_LILY, true);
    }

    private Mat rock(int x, int y, int z, Column c) {
        double warp = n.fbm(x, z, 70, 3, 101) * 9 + n.at(x / 13.0, z / 13.0, 102) * 2;
        double d = rnd(x, y, z, 103);
        int band = Math.floorMod((int) Math.floor(y + warp + d * 1.6), 29);
        double patch = n.at3(x / 7.0, y / 6.0, z / 7.0, 104);
        boolean damp = c.wet() > 0.7 || n.at3(x / 16.0, y / 10.0, z / 16.0, 105) > 0.38;
        boolean crags = c.region() == Region.STONE_CRAGS || c.region() == Region.WHITE_PLATEAU;
        if (damp && patch > 0.12 && d < 0.75) return d < 0.25 ? Mat.MOSS : crags ? Mat.MOSSY_CRAG_STONE : Mat.MOSSY_COBBLE;
        if (c.region() == Region.WHITE_PLATEAU) {
            if (patch > 0.35) return Mat.STONE;
            return band < 7 ? Mat.WHITE_STONE : band < 12 ? Mat.CRAG_STONE : band < 14 ? Mat.ANDESITE : band < 22 ? (d < 0.5 ? Mat.WHITE_STONE : Mat.CALCITE) : band < 25 ? Mat.CRAG_STONE : Mat.DIORITE;
        }
        if (crags) return patch > 0.4 ? Mat.LICHEN_STONE : patch < -0.45 ? Mat.STONE : band < 4 ? Mat.ANDESITE : band < 23 ? Mat.CRAG_STONE : band < 25 ? Mat.TUFF : Mat.STONE;
        if (patch > 0.42) return Mat.ANDESITE;
        if (patch > 0.33) return Mat.LICHEN_STONE;
        if (patch < -0.45) return Mat.COBBLE;
        return band < 3 ? Mat.ANDESITE : band < 11 ? Mat.STONE : band < 13 ? Mat.TUFF : band < 21 ? Mat.STONE : band < 23 ? Mat.COBBLE : band < 25 ? Mat.TUFF : Mat.STONE;
    }

    private Mat surface(int x, int y, int z, Column c, boolean stepEdge) {
        double d = rnd(x, 0, z, 111), d2 = rnd(x, 1, z, 112);
        double a = n.fbm(x, z, 23, 3, 113), b = n.fbm(x, z, 61, 3, 114);
        if (c.water() != Geography.DRY) {
            if (c.water() - y > 9) return b > 0 ? Mat.GRAVEL : d < 0.5 ? Mat.CLAY : Mat.DIRT;
            double k = a + (d - 0.5) * 0.35;
            return c.region() == Region.SHORE || c.region() == Region.OCEAN ? (k > 0.3 ? Mat.GRAVEL : Mat.SAND)
                    : k > 0.18 ? Mat.GRAVEL : k < -0.22 ? Mat.SAND : d2 < 0.55 ? Mat.RIVER_PEBBLES : d2 < 0.7 ? Mat.DIRT : Mat.STONE;
        }
        double snowLine = 196 + n.fbm(x, z, 140, 3, 83) * 17;
        double rocky = Noise.smooth(0.65, 1.55, c.slope()) + a * 0.45 + (d - 0.5) * 0.28;
        if (y > snowLine - 10 + (d - 0.5) * 12 + a * 8 && c.slope() < 1.2 + b * 0.8 + (d - 0.5) * 0.5) {
            if (y > snowLine + (d2 - 0.5) * 14) return Mat.SNOW;
        }
        if (rocky > 0.72) return rock(x, y, z, c);
        if (rocky > 0.38) {
            // scree and broken turf between meadow and cliff
            if (d2 < 0.22) return Mat.COARSE_DIRT;
            if (d2 < 0.40) return y > 150 ? Mat.STONE : Mat.MOSS;
            if (d2 < 0.52) return Mat.GRAVEL;
            if (d2 < 0.66) return rock(x, y, z, c);
            return Mat.GRASS;
        }
        if (c.region() == Region.SHORE) return y < Geography.SEA + 2 + d * 2 ? Mat.SAND : Mat.GRASS;
        if (c.wet() > 0.86 && y < 140 && a > 0.05 + (d - 0.5) * 0.3) return d2 < 0.3 ? Mat.GRAVEL : d2 < 0.45 ? Mat.MUD : d2 < 0.75 ? Mat.MOSS : Mat.SAND;
        double k = a * 0.8 + b * 0.5 + (d - 0.5) * 0.22;
        switch (c.region()) {
            case ELDER_FOREST, PINE_HIGHLANDS -> {
                if (k > 0.24) return Mat.PODZOL;
                if (k > 0.17) return Mat.ROOTED_DIRT;
                if (k < -0.22) return Mat.MOSS;
            }
            case ANCIENT_MOOR -> {
                if (k > 0.2) return Mat.COARSE_DIRT;
                if (k > 0.13) return Mat.PODZOL;
                // peat shows through only in ragged spots, never as one black sheet
                if (k < -0.3) return d > 0.62 ? Mat.MUD : d < 0.3 ? Mat.COARSE_DIRT : d2 < 0.5 ? Mat.MOSS : Mat.PODZOL;
            }
            default -> {
                if (k > 0.36) return Mat.COARSE_DIRT;
                if (k < -0.27 - (c.wet() < 0.6 ? 0.1 : 0)) return Mat.MOSS;
            }
        }
        // moss on the lips of the terraces hides the bare soil stripes
        return stepEdge && d2 < 0.55 ? Mat.MOSS : Mat.GRASS;
    }

    // ---------------------------------------------------------------- small plants
    private void cover(int x, int y, int z, Column c, Mat ground, Sink out) {
        double d = rnd(x, 2, z, 121), d2 = rnd(x, 3, z, 122);
        double snowLine = 196 + n.fbm(x, z, 140, 3, 83) * 17;
        if (ground != Mat.SNOW && y > snowLine - 16 && d < (y - snowLine + 16) / 16.0) { out.set(x, y + 1, z, Mat.SNOW_LAYER, true); return; }
        boolean soil = ground.soil();
        // boulders gather at the foot of slopes and along water
        double cluster = n.at(x / 37.0, z / 37.0, 123);
        boolean stony = cluster > 0.45 || c.wet() > 0.85;
        if (rnd(x, 4, z, 124) < (stony ? 0.005 : 0.0004) && c.slope() < 0.9) boulder(x, y, z, out);
        // single boulders wider than a block: only where no neighbour drops away under the overhang
        if (ground.full() && rnd(x, 7, z, 127) < (stony ? 0.012 : 0.0015) && level(x, y, z))
            out.set(x, y + 1, z, ground == Mat.MOSS || c.wet() > 0.7 ? Mat.MOSSY_BOULDER : Mat.BOULDER, true);
        if (c.wet() > 0.72 && waterside(x, y, z)) {
            if (soil && d < 0.22 && n.fbm(x, z, 17, 2, 197) > 0.0) { out.set(x, y + 1, z, Mat.REEDS, true); return; }
            if (soil && d < 0.6) { out.set(x, y + 1, z, Mat.RIVER_GRASS, true); return; }
            if (!soil && d < 0.22 && ground.full()) { out.set(x, y + 1, z, Mat.SMALL_STONES, true); return; }
        }
        if ((ground == Mat.GRAVEL || ground == Mat.COARSE_DIRT || c.slope() > 0.6f && ground.full()) && d < 0.07) { out.set(x, y + 1, z, Mat.SMALL_STONES, true); return; }
        if (!soil || y > 190) return;
        double flowers = n.fbm(x, z, 29, 2, 125);
        Region r = c.region();
        boolean forest = r == Region.ELDER_FOREST || r == Region.PINE_HIGHLANDS;
        double bushes = n.fbm(x, z, 21, 2, 198);
        if (bushes > 0.45 && d2 < 0.07 && !forest && r != Region.GOLDEN_VALE) { out.set(x, y + 1, z, Mat.FLOWERING_BUSH, true); return; }
        boolean blossom = r == Region.BLOSSOM_SLOPES || Math.hypot(x + 24, z + 18) < 17;
        if (blossom && d2 < 0.2) { out.set(x, y + 1, z, d < 0.55 ? Mat.FALLEN_PETALS : Mat.PETALS, true); return; }
        if (Math.hypot(x - 800, z + 700) < 62 && d2 < 0.3) { out.set(x, y + 1, z, d < 0.6 ? Mat.GOLDEN_LITTER : d < 0.9 ? Mat.GOLDEN_GRASS : Mat.SUNBELL, true); return; }
        if (flowers > 0.36 && d2 < 0.42 && r != Region.ANCIENT_MOOR && !forest) {
            double kind = n.at(x / 90.0, z / 90.0, 126) + (d - 0.5) * 0.25;
            boolean elven = r == Region.HIDDEN_VALLEY || r == Region.BLOSSOM_SLOPES || d2 < 0.17;
            Mat f = kind > 0.3 ? (elven ? Mat.MOONBELL : Mat.ALLIUM) : kind > 0.12 ? Mat.CORNFLOWER : kind > -0.05 ? (elven ? Mat.STARFLOWER : Mat.OXEYE)
                    : kind > -0.25 ? (elven ? Mat.SUNBELL : Mat.DANDELION) : kind > -0.45 ? Mat.AZURE : elven ? Mat.REDCROWN : Mat.POPPY;
            out.set(x, y + 1, z, d < 0.05 ? Mat.LILAC : f, true);
            return;
        }
        double lush = 0.34 + n.fbm(x, z, 47, 2, 127) * 0.45;
        if (d < lush) {
            Mat m;
            if (forest && d2 > 0.95) m = Mat.GLOWCAP;
            else if (forest && d2 > 0.89) m = Mat.GIANT_FERN;
            else if (r == Region.GOLDEN_VALE && d2 < 0.7) m = Mat.GOLDEN_GRASS;
            else if (forest) m = d2 < 0.35 ? Mat.FERN : d2 < 0.45 ? Mat.LARGE_FERN : d2 < 0.5 ? Mat.BUSH : d2 < 0.53 ? Mat.BERRY : d2 < 0.66 ? Mat.MOSS_CARPET : Mat.SHORT_GRASS;
            else if (r == Region.ANCIENT_MOOR) m = d2 < 0.12 ? Mat.DEAD_BUSH : d2 < 0.2 ? Mat.BUSH : Mat.SHORT_GRASS;
            else m = d2 < 0.08 ? Mat.TALL_GRASS : d2 < 0.12 ? Mat.BUSH : d2 < 0.135 ? Mat.AZALEA : d2 < 0.19 ? Mat.FERN : Mat.SHORT_GRASS;
            if (ground == Mat.COARSE_DIRT && m != Mat.SHORT_GRASS && m != Mat.DEAD_BUSH && m != Mat.GOLDEN_GRASS) m = Mat.SHORT_GRASS;
            out.set(x, y + 1, z, m, true);
        }
    }

    private boolean level(int x, int y, int z) {
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            Column o = g.column(x + a, z + b);
            if (o.ground() < y || o.water() != Geography.DRY) return false;
        }
        return true;
    }

    private boolean waterside(int x, int y, int z) {
        int[][] sides = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}};
        for (int[] s : sides) {
            int w = g.column(x + s[0], z + s[1]).water();
            if (w != Geography.DRY && y - w >= -1 && y - w <= 1) return true;
        }
        return false;
    }

    private void boulder(int x, int y, int z, Sink out) {
        double r = 1.1 + rnd(x, 5, z, 131) * 1.9;
        int k = (int) Math.ceil(r);
        for (int a = -k; a <= k; a++) for (int e = -k; e <= k; e++) {
            double q = r * r - a * a - e * e - n.at((x + a) / 2.0, (z + e) / 2.0, 132) * 2.2;
            if (q <= 0) continue;
            Column c = g.column(x + a, z + e);
            if (c.water() != Geography.DRY || Math.abs(c.ground() - y) > 2) continue;
            int top = y + (int) Math.round(Math.sqrt(q / 1.7));
            for (int h = c.ground() + 1; h <= top; h++) {
                double m = rnd(x + a, h, z + e, 133);
                out.set(x + a, h, z + e, m < 0.3 ? Mat.MOSSY_COBBLE : m < 0.45 ? Mat.LICHEN_STONE : m < 0.65 ? Mat.MOSS : m < 0.8 ? Mat.ANDESITE : Mat.STONE, true);
            }
        }
    }

    // ---------------------------------------------------------------- trees
    private enum Kind { SPRUCE, PINE, OAK, GREAT_OAK, BIRCH, CHERRY, SHRUB }

    private void trees(int startX, int startZ, Sink out) {
        int cell = 5;
        for (int gx = Math.floorDiv(startX, cell) - 1; gx * cell < startX + 16; gx++) {
            for (int gz = Math.floorDiv(startZ, cell) - 1; gz * cell < startZ + 16; gz++) {
                int x = gx * cell + (int) (rnd(gx, 0, gz, 141) * cell), z = gz * cell + (int) (rnd(gx, 1, gz, 142) * cell);
                if (x < startX || x >= startX + 16 || z < startZ || z >= startZ + 16) continue;
                tree(x, z, rnd(gx, 2, gz, 143), rnd(gx, 3, gz, 144), rnd(gx, 4, gz, 145), out);
            }
        }
        // the old blossom tree beside the start
        if (startX <= -24 && -24 < startX + 16 && startZ <= -18 && -18 < startZ + 16) {
            Column c = g.column(-24, -18);
            if (c.water() == Geography.DRY) {
                Stamp stamp = new Stamp();
                giantCherry(-24, c.ground(), -18, stamp);
                stamp.finish(c.ground(), out);
            }
        }
    }

    private void tree(int x, int z, double chance, double pick, double size, Sink out) {
        Column c = g.column(x, z);
        if (c.water() != Geography.DRY || c.rough() > 0.4f || c.slope() > 1.0f || c.ground() > 184 || c.ground() < Geography.SEA + 2) return;
        if (Math.hypot(x, z) < 22 || Math.hypot(x + 24, z + 18) < 17 || Math.hypot(x - 800, z + 700) < 70) return;
        double grove = n.fbm(x, z, 105, 3, 146), glade = n.fbm(x, z, 40, 2, 147);
        double density;
        Kind kind;
        switch (c.region()) {
            case ELDER_FOREST -> { density = glade > 0.3 ? 0.08 : 0.78; kind = pick < 0.16 ? Kind.GREAT_OAK : pick < 0.6 ? Kind.OAK : pick < 0.72 ? Kind.BIRCH : pick < 0.9 ? Kind.SPRUCE : Kind.SHRUB; }
            case PINE_HIGHLANDS -> { density = grove > -0.12 ? 0.74 : 0.12; kind = pick < 0.68 ? Kind.SPRUCE : pick < 0.9 ? Kind.PINE : Kind.SHRUB; }
            case STONE_CRAGS -> { density = 0.14; kind = pick < 0.6 ? Kind.SPRUCE : Kind.SHRUB; }
            case BLOSSOM_SLOPES -> { density = 0.2; kind = pick < 0.6 ? Kind.CHERRY : pick < 0.8 ? Kind.OAK : Kind.SHRUB; }
            case HIDDEN_VALLEY -> { density = grove > 0 ? 0.6 : 0.08; kind = pick < 0.4 ? Kind.CHERRY : pick < 0.75 ? Kind.OAK : Kind.BIRCH; }
            case GOLDEN_VALE -> { density = grove > 0.18 ? 0.3 : 0.03; kind = pick < 0.55 ? Kind.BIRCH : Kind.OAK; }
            case ANCIENT_MOOR -> { density = grove > 0.25 ? 0.25 : 0.02; kind = pick < 0.5 ? Kind.SHRUB : Kind.PINE; }
            case WHITE_PLATEAU -> { density = grove > 0.22 ? 0.2 : 0.01; kind = pick < 0.6 ? Kind.SPRUCE : Kind.SHRUB; }
            case SNOW_PEAKS, OCEAN, MIRROR_LAKE -> { return; }
            default -> {
                // meadows and vales: groves with open land between them, shrubs straggling from their edges
                density = grove > 0.14 ? 0.62 : grove > 0.04 ? 0.22 : c.wet() > 0.8 ? 0.16 : 0.012;
                boolean conifer = c.ground() > 98 || n.fbm(x, z, 260, 2, 148) > 0.16;
                kind = conifer ? (pick < 0.75 ? Kind.SPRUCE : pick < 0.85 ? Kind.OAK : Kind.SHRUB)
                        : (pick < 0.55 ? Kind.OAK : pick < 0.75 ? Kind.BIRCH : pick < 0.8 ? Kind.GREAT_OAK : Kind.SHRUB);
            }
        }
        // the long view from the start to the white crag stays open
        if (z < 40 && z > -700 && Math.abs(x - 40 * -z / 700.0) < 30 + -z * 0.14) density *= 0.12;
        if (chance > density) return;
        Stamp stamp = new Stamp();
        // trees shrink toward the tree line
        double vigour = 1 - Noise.smooth(140, 188, c.ground()) * 0.55;
        int y = c.ground();
        switch (kind) {
            case SPRUCE -> spruce(x, y, z, (int) ((8 + size * 13) * vigour), stamp);
            case PINE -> pine(x, y, z, (int) ((11 + size * 9) * vigour), stamp);
            case OAK -> broadleaf(x, y, z, 5 + (int) (size * 5), 2.6 + size * 1.6, Mat.OAK_LOG, size > 0.82 ? Mat.AZALEA_LEAVES : Mat.OAK_LEAVES, stamp);
            case BIRCH -> broadleaf(x, y, z, 7 + (int) (size * 5), 2.0 + size, Mat.BIRCH_LOG, Mat.BIRCH_LEAVES, stamp);
            case CHERRY -> broadleaf(x, y, z, 5 + (int) (size * 3), 3.0 + size * 1.5, Mat.BLOSSOM_LOG, Mat.BLOSSOM_LEAVES, stamp);
            case GREAT_OAK -> greatOak(x, y, z, 12 + (int) (size * 8), stamp);
            case SHRUB -> {
                stamp.set(x, y + 1, z, Mat.OAK_LOG, false);
                blob(x, y + 1, z, 1.3 + size * 1.4, 1.1 + size * 0.7, size < 0.5 ? Mat.OAK_LEAVES : Mat.AZALEA_LEAVES, stamp);
            }
        }
        stamp.finish(y, out);
    }

    private void blob(double cx, double cy, double cz, double r, double ry, Mat m, Sink out) {
        int k = (int) Math.ceil(r + 1), h = (int) Math.ceil(ry + 1);
        for (int a = -k; a <= k; a++) for (int b = -h; b <= h; b++) for (int e = -k; e <= k; e++) {
            int x = (int) Math.round(cx) + a, y = (int) Math.round(cy) + b, z = (int) Math.round(cz) + e;
            double q = (a * a + e * e) / (r * r) + b * b / (ry * ry) + n.at3(x / 2.3, y / 2.3, z / 2.3, 151) * 0.55;
            if (q < 1) out.set(x, y, z, m, true);
        }
    }

    /** A limb whose blocks always touch by a face, never only by a corner. */
    private void limb(double x1, double y1, double z1, double x2, double y2, double z2, Mat m, Sink out) {
        int steps = (int) Math.ceil(Math.max(Math.abs(x2 - x1), Math.max(Math.abs(y2 - y1), Math.abs(z2 - z1)))) + 1;
        int x = (int) Math.round(x1), y = (int) Math.round(y1), z = (int) Math.round(z1);
        out.set(x, y, z, m, false);
        for (int i = 1; i <= steps; i++) {
            double t = i / (double) steps;
            int nx = (int) Math.round(x1 + (x2 - x1) * t), ny = (int) Math.round(y1 + (y2 - y1) * t), nz = (int) Math.round(z1 + (z2 - z1) * t);
            while (x != nx) { x += Integer.signum(nx - x); out.set(x, y, z, m, false); }
            while (z != nz) { z += Integer.signum(nz - z); out.set(x, y, z, m, false); }
            while (y != ny) { y += Integer.signum(ny - y); out.set(x, y, z, m, false); }
        }
    }

    private void spruce(int x, int y, int z, int h, Sink out) {
        for (int k = 1; k <= h; k++) out.set(x, y + k, z, Mat.SPRUCE_LOG, false);
        int bare = 1 + h / 7;
        for (int k = bare; k <= h + 1; k++) {
            double t = (k - bare) / (double) (h + 1 - bare);
            double r = (1 - t) * (1.6 + h * 0.13) + 0.45;
            if ((h - k) % 2 != 0) r *= 0.62;
            int q = (int) Math.ceil(r);
            for (int a = -q; a <= q; a++) for (int b = -q; b <= q; b++)
                // the four needles-blocks hugging the trunk are never left out: no bare wood below the tip
                if ((a * a + b * b == 1 && k <= h || a * a + b * b <= r * r + rnd(x + a, y + k, z + b, 152) * 1.1 - 0.35)
                        && (a != 0 || b != 0 || k > h))
                    out.set(x + a, y + k, z + b, Mat.SPRUCE_LEAVES, true);
        }
        out.set(x, y + h + 1, z, Mat.SPRUCE_LEAVES, true);
        out.set(x, y + h + 2, z, Mat.SPRUCE_LEAVES, true);
    }

    private void pine(int x, int y, int z, int h, Sink out) {
        for (int k = 1; k <= h; k++) out.set(x, y + k, z, Mat.SPRUCE_LOG, false);
        for (int layer = 0; layer < 3; layer++)
            blob(x + (rnd(x, layer, z, 153) - 0.5) * 2, y + h - layer * 3, z + (rnd(x, layer, z, 154) - 0.5) * 2,
                    1.8 + layer * 0.8, 1.2, Mat.SPRUCE_LEAVES, out);
        // a close crown over the tip, whichever way the layers have drifted
        for (int k = h - 1; k <= h; k++) for (int[] s : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            out.set(x + s[0], y + k, z + s[1], Mat.SPRUCE_LEAVES, true);
        out.set(x, y + h + 1, z, Mat.SPRUCE_LEAVES, true);
        out.set(x, y + h + 2, z, Mat.SPRUCE_LEAVES, true);
    }

    private void broadleaf(int x, int y, int z, int h, double r, Mat log, Mat leaves, Sink out) {
        for (int k = 1; k <= h; k++) out.set(x, y + k, z, log, false);
        blob(x, y + h + 0.5, z, r, r * 0.82, leaves, out);
        int branches = 2 + (int) (rnd(x, y, z, 155) * 3);
        for (int i = 0; i < branches; i++) {
            double ang = rnd(x, i, z, 156) * Math.PI * 2, len = 1.6 + rnd(x, i, z, 157) * r * 0.8;
            double start = y + h * (0.52 + rnd(x, i, z, 158) * 0.3);
            double ex = x + Math.cos(ang) * len, ez = z + Math.sin(ang) * len, ey = start + len * 0.7;
            limb(x, start, z, ex, ey, ez, log, out);
            blob(ex, ey + 0.6, ez, r * 0.68, r * 0.55, leaves, out);
        }
    }

    private void greatOak(int x, int y, int z, int h, Sink out) {
        for (int k = -2; k <= h; k++) for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) out.set(x + a, y + k, z + b, Mat.OAK_LOG, false);
        for (int i = 0; i < 5; i++) {
            double ang = i * 1.2566 + rnd(x, i, z, 159);
            limb(x + 0.5, y + 3, z + 0.5, x + 0.5 + Math.cos(ang) * 3.2, y - 1, z + 0.5 + Math.sin(ang) * 3.2, Mat.OAK_WOOD, out);
            double len = 4 + rnd(x, i, z, 160) * 3, start = y + h * (0.55 + rnd(x, i, z, 161) * 0.3);
            double ex = x + Math.cos(ang + 0.5) * len, ez = z + Math.sin(ang + 0.5) * len, ey = start + 3 + rnd(x, i, z, 162) * 3;
            limb(x, start, z, ex, ey, ez, Mat.OAK_WOOD, out);
            blob(ex, ey + 1, ez, 3.8, 2.5, Mat.OAK_LEAVES, out);
        }
        blob(x + 0.5, y + h + 1, z + 0.5, 5.2, 3.6, Mat.OAK_LEAVES, out);
    }

    private void giantCherry(int x, int y, int z, Sink out) {
        for (int k = -2; k <= 11; k++) {
            double r = k < 2 ? 2.6 - k * 0.4 : 1.6;
            for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++)
                if (a * a + b * b <= r * r) out.set(x + a, y + k, z + b, Mat.BLOSSOM_LOG, false);
        }
        for (int i = 0; i < 7; i++) {
            double ang = i * 0.898 + rnd(x, i, z, 163), len = 6 + rnd(x, i, z, 164) * 4;
            double ex = x + Math.cos(ang) * len, ez = z + Math.sin(ang) * len, ey = y + 13 + rnd(x, i, z, 165) * 6;
            limb(x, y + 7 + i % 3 * 2, z, ex, ey, ez, Mat.BLOSSOM_WOOD, out);
            blob(ex, ey + 1, ez, 4.6, 2.9, Mat.BLOSSOM_LEAVES, out);
        }
        blob(x, y + 20, z, 6, 4, Mat.BLOSSOM_LEAVES, out);
    }

    // ---------------------------------------------------------------- the world tree
    private synchronized void buildWorldTree() {
        if (worldTreeBuilt) return;
        int x = 800, z = -700, y = g.column(x, z).ground() - 2;
        limbs.add(new double[]{x, y - 4, z, 10, x, y + 14, z, 6.5});
        limbs.add(new double[]{x, y + 14, z, 6.5, x + 2, y + 44, z - 1, 4.5});
        for (int i = 0; i < 9; i++) {
            double a = i * 0.698 + rnd(x, i, z, 171);
            limbs.add(new double[]{x, y + 8, z, 3.4, x + Math.cos(a) * 24, y - 16, z + Math.sin(a) * 24, 1});
            double len = 26 + rnd(x, i, z, 172) * 20, h = y + 52 + rnd(x, i, z, 173) * 28;
            double ex = x + Math.cos(a + 0.35) * len, ez = z + Math.sin(a + 0.35) * len;
            limbs.add(new double[]{x + 1, y + 26 + i % 4 * 5, z, 2.8, ex, h, ez, 1.1});
            crowns.add(new double[]{ex, h + 3, ez, 15 + rnd(x, i, z, 174) * 7, 9});
        }
        crowns.add(new double[]{x + 2, y + 80, z, 28, 16});
        limbs.add(new double[]{x + 2, y + 44, z - 1, 4.5, x + 2, y + 74, z, 2});
        worldTreeBuilt = true;
    }

    private Map<Long, List<long[]>> worldBlocks;

    private static long chunkKey(int x, int z) { return (long) (x >> 4) << 32 | (z >> 4) & 0xffffffffL; }

    private synchronized Map<Long, List<long[]>> worldTreeBlocks() {
        if (worldBlocks != null) return worldBlocks;
        buildWorldTree();
        Stamp stamp = new Stamp();
        for (double[] l : limbs) {
            double bx = l[4] - l[0], by = l[5] - l[1], bz = l[6] - l[2], r = Math.max(l[3], l[7]);
            limb(l[0], l[1], l[2], l[4], l[5], l[6], Mat.GOLDWOOD_WOOD, stamp);
            for (int x = (int) (Math.min(l[0], l[4]) - r - 1); x <= Math.max(l[0], l[4]) + r + 1; x++)
                for (int z = (int) (Math.min(l[2], l[6]) - r - 1); z <= Math.max(l[2], l[6]) + r + 1; z++)
                    for (int y = (int) (Math.min(l[1], l[5]) - r); y <= Math.max(l[1], l[5]) + r; y++) {
                        double t = Math.max(0, Math.min(1, ((x - l[0]) * bx + (y - l[1]) * by + (z - l[2]) * bz) / (bx * bx + by * by + bz * bz)));
                        double dx = x - l[0] - bx * t, dy = y - l[1] - by * t, dz = z - l[2] - bz * t;
                        double rad = Noise.lerp(l[3], l[7], t) * (1 + 0.18 * n.at3(x / 2.5, y / 9.0, z / 2.5, 175));
                        if (dx * dx + dy * dy + dz * dz <= rad * rad) stamp.set(x, y, z, Mat.GOLDWOOD_WOOD, false);
                    }
        }
        for (double[] c : crowns) {
            int rx = (int) (c[3] * 1.2) + 1;
            for (int x = (int) c[0] - rx; x <= c[0] + rx; x++) for (int z = (int) c[2] - rx; z <= c[2] + rx; z++) {
                double a = x - c[0], b = z - c[2], flat = (a * a + b * b) / (c[3] * c[3]);
                if (flat > 1.4) continue;
                for (int y = (int) (c[1] - c[4] - 2); y <= c[1] + c[4] + 2; y++) {
                    double dy = y - c[1];
                    double q = flat + dy * dy / (c[4] * c[4]) + n.at3(x / 4.0, y / 3.0, z / 4.0, 176) * 0.55;
                    if (q < 1 && (q > 0.35 || rnd(x, y, z, 177) < 0.25)) stamp.set(x, y, z, Mat.GOLDEN_LEAVES, true);
                }
            }
        }
        Map<Long, List<long[]>> byChunk = new HashMap<>();
        stamp.finish(g.column(800, -700).ground(), (x, y, z, m, soft) ->
                byChunk.computeIfAbsent(chunkKey(x, z), k -> new ArrayList<>()).add(new long[]{x, y, z, m.ordinal()}));
        worldBlocks = byChunk;
        return byChunk;
    }

    private void worldTree(int startX, int startZ, Sink out) {
        if (startX > 900 || startX + 16 < 700 || startZ > -600 || startZ + 16 < -800) return;
        for (long[] b : worldTreeBlocks().getOrDefault(chunkKey(startX, startZ), List.of())) {
            Mat m = Mat.values()[(int) b[3]];
            out.set((int) b[0], (int) b[1], (int) b[2], m, m.leaves() || m.plant());
        }
    }

    // ---------------------------------------------------------------- whole-tree assembly
    /** Collects one tree, grounds its trunk and roots, and drops whatever does not hang on to it. */
    private final class Stamp implements Sink {
        private final Map<Cell, Mat> cells = new LinkedHashMap<>();

        @Override
        public void set(int x, int y, int z, Mat m, boolean soft) {
            Cell c = new Cell(x, y, z);
            if (!soft) cells.put(c, m);
            else cells.putIfAbsent(c, m);
        }

        void finish(int base, Sink out) {
            // trunk and roots reach the ground of their own column
            Map<Cell, Mat> lowest = new HashMap<>();
            Map<Long, Integer> bottom = new HashMap<>();
            cells.forEach((c, m) -> {
                if (m.leaves() || c.y > base + 3) return;
                long key = (long) c.x << 32 | c.z & 0xffffffffL;
                if (c.y < bottom.getOrDefault(key, Integer.MAX_VALUE)) {
                    bottom.put(key, c.y);
                    lowest.put(new Cell(c.x, 0, c.z), m);
                }
            });
            lowest.forEach((c, m) -> {
                int ground = g.column(c.x, c.z).ground(), y = bottom.get((long) c.x << 32 | c.z & 0xffffffffL);
                for (int k = ground + 1; k < y; k++) cells.put(new Cell(c.x, k, c.z), m);
            });
            // flood from the wood that stands on or in the ground
            ArrayDeque<Cell> queue = new ArrayDeque<>();
            java.util.HashSet<Cell> held = new java.util.HashSet<>();
            cells.forEach((c, m) -> {
                if (!m.leaves() && c.y <= g.column(c.x, c.z).ground() + 1 && held.add(c)) queue.add(c);
            });
            int[][] sides = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
            while (!queue.isEmpty()) {
                Cell c = queue.poll();
                for (int[] d : sides) {
                    Cell o = new Cell(c.x + d[0], c.y + d[1], c.z + d[2]);
                    // leaves buried in a slope must not carry other leaves
                    Mat m = cells.get(o);
                    if (m == null || m.leaves() && o.y <= g.column(o.x, o.z).ground()) continue;
                    if (held.add(o)) queue.add(o);
                }
            }
            cells.forEach((c, m) -> {
                if (held.contains(c)) out.set(c.x, c.y, c.z, m, m.leaves());
            });
            // strands hang straight from the underside of a crown, with open air below them
            cells.forEach((c, m) -> {
                if (!m.leaves() || !held.contains(c)) return;
                Cell under = new Cell(c.x, c.y - 1, c.z);
                if (cells.containsKey(under) || cells.containsKey(new Cell(c.x, c.y - 2, c.z))) return;
                Column column = g.column(c.x, c.z);
                if (under.y <= Math.max(column.ground(), column.water()) + 2) return;
                double roll = rnd(c.x, c.y, c.z, 199);
                Mat fall = m == Mat.BLOSSOM_LEAVES && roll < 0.14 ? Mat.BLOSSOM_FALL
                        : m == Mat.GOLDEN_LEAVES && roll < 0.1 ? Mat.GOLDEN_FALL
                        : m == Mat.OAK_LEAVES && column.region() == Region.ELDER_FOREST && roll < 0.09 ? Mat.MOSS_DRAPE : null;
                if (fall != null) out.set(under.x, under.y, under.z, fall, true);
            });
        }
    }

    private record Cell(int x, int y, int z) {}
}
