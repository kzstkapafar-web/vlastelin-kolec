import com.eldmark.geo.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/** Perspective render of exactly the blocks the game will place (no caves or ores).
 *  Usage: Render seed camX camY camZ lookX lookY lookZ out.png */
public class Render {
    static int SIZE = Integer.getInteger("size", 768), H = 340;
    static byte[] vox;
    static int ox, oz;
    static final Mat[] M = Mat.values();
    static int[] grassTint;

    static final int[] GRASS = {0x7fa83c, 0x8fb04a, 0x97ad45, 0x4f7f35, 0x5f8450, 0x8aa65a, 0xc2a83a, 0x7d8a5c, 0x80b497, 0x72a83e, 0x72a848, 0x9a9058, 0x59b84c, 0x8fb056, 0x8eb971};
    static final int[] FOLIAGE = {0x5f8f2e, 0x6f9a38, 0x73942f, 0x356b2a, 0x3d6648, 0x6d8c48, 0xd0a52c, 0x5f7048, 0x60a17b, 0x528c30, 0x528c38, 0x7d7440, 0x3da23c, 0x6f9240, 0x71a74d};
    static int[] region;

    static byte get(int x, int y, int z) {
        int a = x - ox, b = z - oz, c = y + 20;
        if (a < 0 || b < 0 || a >= SIZE || b >= SIZE || c < 0 || c >= H) return 0;
        return vox[(b * SIZE + a) * H + c];
    }

    public static void main(String[] args) throws Exception {
        Geography g = new Geography(Long.parseLong(args[0]));
        Landscape land = new Landscape(g);
        double cx = Double.parseDouble(args[1]), cy = Double.parseDouble(args[2]), cz = Double.parseDouble(args[3]);
        double lx = Double.parseDouble(args[4]), ly = Double.parseDouble(args[5]), lz = Double.parseDouble(args[6]);
        double dirx = lx - cx, dirz = lz - cz, len = Math.hypot(dirx, dirz);
        ox = ((int) (cx + dirx / len * SIZE * 0.4) - SIZE / 2) & ~15;
        oz = ((int) (cz + dirz / len * SIZE * 0.4) - SIZE / 2) & ~15;
        vox = new byte[SIZE * SIZE * H];
        region = new int[SIZE * SIZE];
        long t0 = System.currentTimeMillis();
        g.column(0, 0);
        System.out.println("realm built in " + (System.currentTimeMillis() - t0) + " ms");
        t0 = System.currentTimeMillis();
        IntStream.range(0, SIZE * SIZE).parallel().forEach(i -> {
            int x = ox + i % SIZE, z = oz + i / SIZE;
            var c = g.column(x, z);
            region[i] = c.region().ordinal();
            for (int y = -20; y <= Math.min(H - 21, c.ground() + 9); y++)
                if (g.solid(c, x, y, z)) vox[i * H + y + 20] = (byte) Mat.STONE.ordinal();
        });
        Landscape.Sink sink = (x, y, z, m, soft) -> {
            int a = x - ox, b = z - oz, c = y + 20;
            if (a < 0 || b < 0 || a >= SIZE || b >= SIZE || c < 0 || c >= H) return;
            int k = (b * SIZE + a) * H + c;
            if (!soft || vox[k] == 0) vox[k] = (byte) m.ordinal();
        };
        int chunks = SIZE / 16;
        // two passes of a checkerboard keep neighbouring chunks from writing at once
        for (int pass = 0; pass < 9; pass++) {
            int p = pass;
            IntStream.range(0, chunks * chunks).parallel().forEach(i -> {
                int a = i % chunks, b = i / chunks;
                if (a % 3 + 3 * (b % 3) == p) land.chunk(ox + a * 16, oz + b * 16, sink);
            });
        }
        System.out.println("chunks: " + (System.currentTimeMillis() - t0) * 1.0 / (chunks * chunks) + " ms each");

        int W = 1280, HH = 720;
        BufferedImage img = new BufferedImage(W, HH, BufferedImage.TYPE_INT_RGB);
        double[] f = norm(lx - cx, ly - cy, lz - cz), r = norm(-f[2], 0, f[0]);
        double[] u = {r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]};
        double[] sun = norm(0.55, 0.6, 0.35);
        double tan = Math.tan(Math.toRadians(36));
        IntStream.range(0, HH).parallel().forEach(py -> {
            for (int px = 0; px < W; px++) {
                double sx = (2 * (px + 0.5) / W - 1) * tan * W / HH, sy = (1 - 2 * (py + 0.5) / HH) * tan;
                double[] d = norm(f[0] + r[0] * sx + u[0] * sy, f[1] + r[1] * sx + u[1] * sy, f[2] + r[2] * sx + u[2] * sy);
                double[] hit = march(cx, cy, cz, d, SIZE * 1.15, false);
                double sky = Math.max(0, Math.min(1, d[1] * 2.2));
                double sr = mix(214, 130, sky), sg = mix(214, 168, sky), sb = mix(212, 224, sky);
                double cr = sr, cg = sg, cb = sb;
                if (hit != null) {
                    int m = (int) hit[1], face = (int) hit[2];
                    Mat mat = M[m];
                    int x = (int) hit[3], y = (int) hit[4], z = (int) hit[5];
                    int reg = region[(z - oz) * SIZE + (x - ox)];
                    int col = face == 1 ? mat.top : mat.side;
                    if (mat == Mat.GRASS && face == 1 || mat == Mat.SHORT_GRASS || mat == Mat.TALL_GRASS) col = GRASS[reg];
                    if (mat == Mat.OAK_LEAVES) col = mul(FOLIAGE[reg], 0.86);
                    double shade = face == 1 ? 1.0 : face == 0 ? 0.62 : 0.8;
                    double jitter = 0.91 + ((x * 734287 ^ y * 912271 ^ z * 438289) >>> 3 & 15) / 90.0;
                    double[] p = {cx + d[0] * hit[0], cy + d[1] * hit[0], cz + d[2] * hit[0]};
                    boolean lit = march(p[0] + sun[0] * 0.05 - d[0] * 0.02, p[1] + sun[1] * 0.05 - d[1] * 0.02, p[2] + sun[2] * 0.05 - d[2] * 0.02, sun, 160, true) == null;
                    double light = shade * jitter * (lit ? 1.12 : 0.66);
                    double fog = 1 - Math.exp(-Math.pow(hit[0] / (SIZE * 1.3), 2));
                    cr = mix((col >> 16 & 255) * light, sr, fog);
                    cg = mix((col >> 8 & 255) * light, sg, fog);
                    cb = mix((col & 255) * light * (lit ? 0.97 : 1.1), sb, fog);
                }
                img.setRGB(px, py, ch(cr) << 16 | ch(cg) << 8 | ch(cb));
            }
        });
        ImageIO.write(img, "png", new File(args[7]));
    }

    static double[] march(double x, double y, double z, double[] d, double max, boolean shadow) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        int sx = d[0] > 0 ? 1 : -1, sy = d[1] > 0 ? 1 : -1, sz = d[2] > 0 ? 1 : -1;
        double tx = Math.abs((ix + (sx > 0 ? 1 : 0) - x) / d[0]), ty = Math.abs((iy + (sy > 0 ? 1 : 0) - y) / d[1]), tz = Math.abs((iz + (sz > 0 ? 1 : 0) - z) / d[2]);
        double dx = Math.abs(1 / d[0]), dy = Math.abs(1 / d[1]), dz = Math.abs(1 / d[2]), t = 0;
        int face = 1;
        while (t < max) {
            if (tx < ty && tx < tz) { t = tx; tx += dx; ix += sx; face = 2; }
            else if (ty < tz) { t = ty; ty += dy; iy += sy; face = sy < 0 ? 1 : 0; }
            else { t = tz; tz += dz; iz += sz; face = 3; }
            byte m = get(ix, iy, iz);
            if (m == 0) { if (iy > 320 && sy > 0) return null; continue; }
            Mat mat = M[m];
            if (mat.plant() && (shadow || ((ix * 31 + iz * 17 + (int) (t * 7)) & 3) != 0)) continue;
            if (shadow && (mat == Mat.WATER || mat == Mat.SNOW_LAYER)) continue;
            return new double[]{t, m, face == 3 ? 0.5 : face, ix, iy, iz};
        }
        return null;
    }

    static double[] norm(double a, double b, double c) { double l = Math.sqrt(a * a + b * b + c * c); return new double[]{a / l, b / l, c / l}; }
    static double mix(double a, double b, double t) { return a + (b - a) * t; }
    static int ch(double v) { return (int) Math.max(0, Math.min(255, v)); }
    static int mul(int c, double k) { return ch((c >> 16 & 255) * k) << 16 | ch((c >> 8 & 255) * k) << 8 | ch((c & 255) * k); }
}
