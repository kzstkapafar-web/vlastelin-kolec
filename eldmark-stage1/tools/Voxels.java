import com.eldmark.geo.*;
import java.util.stream.IntStream;

/** Builds a square of the world block by block, with the same placement rules as FinishFeature. */
final class Voxels {
    static final int H = 340, LOW = -20;
    static final Mat[] M = Mat.values();
    final int size, ox, oz;
    final byte[] vox, upper;
    final Geography g;
    final int[] region;

    Voxels(Geography g, int ox, int oz, int size) {
        this.g = g; this.ox = ox & ~15; this.oz = oz & ~15; this.size = size;
        vox = new byte[size * size * H];
        upper = new byte[size * size * H];
        region = new int[size * size];
        Landscape land = new Landscape(g);
        IntStream.range(0, size * size).parallel().forEach(i -> {
            var c = g.column(this.ox + i % size, this.oz + i / size);
            region[i] = c.region().ordinal();
            for (int y = LOW; y <= Math.min(H + LOW - 1, c.ground() + 10); y++)
                if (g.solid(c, this.ox + i % size, y, this.oz + i / size)) vox[i * H + y - LOW] = (byte) Mat.STONE.ordinal();
        });
        Landscape.Sink sink = this::place;
        int chunks = size / 16;
        // chunks three apart never write to the same block at once
        for (int pass = 0; pass < 9; pass++) {
            int p = pass;
            IntStream.range(0, chunks * chunks).parallel().forEach(i -> {
                int a = i % chunks, b = i / chunks;
                if (a % 3 + 3 * (b % 3) == p) land.chunk(this.ox + a * 16, this.oz + b * 16, sink);
            });
        }
    }

    int index(int x, int y, int z) {
        int a = x - ox, b = z - oz, c = y - LOW;
        return a < 0 || b < 0 || a >= size || b >= size || c < 0 || c >= H ? -1 : (b * size + a) * H + c;
    }

    Mat get(int x, int y, int z) {
        int k = index(x, y, z);
        return k < 0 ? Mat.AIR : M[vox[k]];
    }

    private void place(int x, int y, int z, Mat m, boolean soft) {
        int k = index(x, y, z);
        if (k < 0) return;
        boolean air = vox[k] == 0;
        // boulders and leaves push plants aside, anything else soft only fills air
        if (soft && !air && !(m.body() && (M[vox[k]].plant() || M[vox[k]] == Mat.SNOW_LAYER))) return;
        if (!air) {
            // replacing one half of a tall plant removes the other, as the game adapter does
            if (M[vox[k]].tall()) {
                int other = k + (upper[k] == 1 ? -1 : 1);
                if (M[vox[other]].tall()) { vox[other] = 0; upper[other] = 0; }
            }
        }
        if (!soft && air && m.ground()) return;
        if (m.tall()) {
            if (vox[k + 1] != 0 || !M[vox[k - 1]].soil()) return;
            vox[k] = vox[k + 1] = (byte) m.ordinal();
            upper[k + 1] = 1;
            return;
        }
        if (m.plant() && !supported(m, x, y, z)) return;
        vox[k] = (byte) m.ordinal();
        upper[k] = 0;
        // a root or trunk that takes the soil removes what grew on it
        if (!m.plant() && !m.soil() && M[vox[k + 1]].support() == Mat.Support.SOIL) {
            if (M[vox[k + 1]].tall()) vox[k + 2] = 0;
            vox[k + 1] = 0;
        }
    }

    /** The game's canSurvive, as strictly as the painter means it. */
    boolean supported(Mat m, int x, int y, int z) {
        return switch (m.support()) {
            case NONE -> true;
            case SOIL -> get(x, y - 1, z).soil();
            case SOLID -> get(x, y - 1, z).full();
            case CEILING -> get(x, y + 1, z).full();
            case WATER -> get(x, y - 1, z) == Mat.WATER;
            case WALL -> get(x + m.wallX(), y, z + m.wallZ()).full();
        };
    }
}
