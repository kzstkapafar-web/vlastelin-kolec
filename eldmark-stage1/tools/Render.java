import com.eldmark.geo.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/** Perspective render of exactly the blocks the game will place (no caves or ores), with their real shapes and textures.
 *  Shapes come from tools/models.py.
 *  Usage: Render shapes.txt seed camX camY camZ lookX lookY lookZ out.png
 *         Render shapes.txt scene file.txt camX camY camZ lookX lookY lookZ out.png */
public class Render {
    static final class Tex {
        final int w, h;
        final int[] argb;

        Tex(BufferedImage i) {
            w = i.getWidth();
            h = i.getHeight() > 2 * i.getWidth() ? i.getWidth() : i.getHeight();
            argb = i.getRGB(0, 0, w, h, null, 0, w);
        }
    }

    static final class Quad {
        Tex tex;
        boolean shade, tint;
        final double[] o = new double[3], u = new double[3], v = new double[3], uv = new double[4], n = new double[3];
        double uu, vv;
    }

    /** One drawable state: its looks, and whether it reaches out of its cube or hides what is behind it. */
    static final class State {
        final List<Quad[]> looks = new ArrayList<>();
        boolean spills, solid;
        String key;
    }

    static final Map<String, State> STATES = new HashMap<>();
    static final List<State> PALETTE = new ArrayList<>();
    static int SIZE = Integer.getInteger("size", 768), H = 340, W3, LOW = -20;
    static short[] cells;
    static boolean[] near;
    static int ox, oz;
    static int[] region;

    static final int[] GRASS = {0x7fa83c, 0x8fb04a, 0x97ad45, 0x4f7f35, 0x5f8450, 0x8aa65a, 0xc2a83a, 0x7d8a5c, 0x80b497, 0x72a83e, 0x72a848, 0x9a9058, 0x59b84c, 0x8fb056, 0x8eb971};
    static final int[] FOLIAGE = {0x5f8f2e, 0x6f9a38, 0x73942f, 0x356b2a, 0x3d6648, 0x6d8c48, 0xd0a52c, 0x5f7048, 0x60a17b, 0x528c30, 0x528c38, 0x7d7440, 0x3da23c, 0x6f9240, 0x71a74d};

    static void load(String file) throws Exception {
        Map<Integer, Tex> textures = new HashMap<>();
        State state = null;
        List<Quad> look = null;
        int left = 0;
        for (String line : Files.readAllLines(Path.of(file))) {
            String[] a = line.split(" ");
            switch (a[0]) {
                case "TEX" -> textures.put(Integer.parseInt(a[1]), new Tex(ImageIO.read(new File(a[2]))));
                case "KEY" -> {
                    state = new State();
                    state.key = a[1];
                    STATES.put(a[1], state);
                    PALETTE.add(state);
                }
                case "LOOK" -> {
                    left = Integer.parseInt(a[1]);
                    look = new ArrayList<>();
                }
                case "Q" -> {
                    Quad q = new Quad();
                    q.tex = textures.get(Integer.parseInt(a[1]));
                    q.shade = a[2].equals("1");
                    q.tint = a[3].equals("1");
                    for (int i = 0; i < 3; i++) {
                        q.o[i] = Double.parseDouble(a[4 + i]);
                        q.u[i] = Double.parseDouble(a[7 + i]);
                        q.v[i] = Double.parseDouble(a[10 + i]);
                    }
                    for (int i = 0; i < 4; i++) q.uv[i] = Double.parseDouble(a[13 + i]);
                    q.n[0] = q.u[1] * q.v[2] - q.u[2] * q.v[1];
                    q.n[1] = q.u[2] * q.v[0] - q.u[0] * q.v[2];
                    q.n[2] = q.u[0] * q.v[1] - q.u[1] * q.v[0];
                    double l = Math.sqrt(q.n[0] * q.n[0] + q.n[1] * q.n[1] + q.n[2] * q.n[2]);
                    for (int i = 0; i < 3; i++) q.n[i] /= l;
                    q.uu = q.u[0] * q.u[0] + q.u[1] * q.u[1] + q.u[2] * q.u[2];
                    q.vv = q.v[0] * q.v[0] + q.v[1] * q.v[1] + q.v[2] * q.v[2];
                    for (int i = 0; i < 3; i++) {
                        double lo = q.o[i] + Math.min(0, q.u[i]) + Math.min(0, q.v[i]), hi = q.o[i] + Math.max(0, q.u[i]) + Math.max(0, q.v[i]);
                        if (lo < -0.01 || hi > 1.01) state.spills = true;
                    }
                    look.add(q);
                    left--;
                }
                default -> throw new IllegalStateException(line);
            }
            if (look != null && left == 0) {
                state.looks.add(look.toArray(Quad[]::new));
                look = null;
            }
        }
        for (State s : PALETTE) s.solid = s.key.endsWith("LEAVES") || !s.key.startsWith("@") && !s.key.endsWith("^") && Mat.valueOf(s.key).full();
    }

    static int index(int x, int y, int z) {
        int a = x - ox, b = z - oz, c = y - LOW;
        return a < 0 || b < 0 || a >= SIZE || b >= SIZE || c < 0 || c >= H ? -1 : (b * SIZE + a) * H + c;
    }

    static final short WATER = -1;

    static void put(int x, int y, int z, short id) {
        int k = index(x, y, z);
        if (k >= 0) cells[k] = id;
    }

    static short id(String key) {
        State s = STATES.get(key);
        if (s == null) throw new IllegalArgumentException("no shape for " + key);
        return (short) (PALETTE.indexOf(s) + 1);
    }

    static void spill() {
        near = new boolean[cells.length];
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] <= 0 || !PALETTE.get(cells[i] - 1).spills) continue;
            int y = i % H, x = i / H % SIZE, z = i / H / SIZE;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int c = -1; c <= 1; c++) {
                int k = index(ox + x + a, y + LOW + b, oz + z + c);
                if (k >= 0) near[k] = true;
            }
        }
    }

    public static void main(String[] args) throws Exception {
        load(args[0]);
        boolean scene = args[1].equals("scene");
        int at = scene ? 3 : 2;
        double cx = Double.parseDouble(args[at]), cy = Double.parseDouble(args[at + 1]), cz = Double.parseDouble(args[at + 2]);
        double lx = Double.parseDouble(args[at + 3]), ly = Double.parseDouble(args[at + 4]), lz = Double.parseDouble(args[at + 5]);
        String out = args[at + 6];
        double dirx = lx - cx, dirz = lz - cz, len = Math.hypot(dirx, dirz);
        if (scene) SIZE = 96;
        ox = ((int) (cx + dirx / len * SIZE * 0.4) - SIZE / 2) & ~15;
        oz = ((int) (cz + dirz / len * SIZE * 0.4) - SIZE / 2) & ~15;
        cells = new short[SIZE * SIZE * H];
        region = new int[SIZE * SIZE];
        if (scene) {
            ox = -48;
            oz = -48;
            Arrays.fill(region, 9);
            for (String line : Files.readAllLines(Path.of(args[2]))) {
                String[] a = line.trim().split(" ");
                if (a.length < 4) continue;
                put(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]), a[3].equals("water") ? WATER : id(a[3]));
            }
        } else {
            Voxels built = new Voxels(new Geography(Long.parseLong(args[1])), ox, oz, SIZE);
            region = built.region;
            short[] ids = new short[Voxels.M.length], tops = new short[Voxels.M.length];
            for (Mat m : Voxels.M) {
                if (m == Mat.AIR) continue;
                if (m == Mat.WATER || m == Mat.WATER_FALL) ids[m.ordinal()] = WATER;
                else ids[m.ordinal()] = id(m.name());
                if (STATES.containsKey(m.name() + "^")) tops[m.ordinal()] = id(m.name() + "^");
            }
            for (int i = 0; i < cells.length; i++) {
                int m = built.vox[i];
                cells[i] = built.upper[i] == 1 ? tops[m] : ids[m];
            }
        }
        spill();

        int W = Integer.getInteger("width", 1280), HH = W * 9 / 16;
        BufferedImage img = new BufferedImage(W, HH, BufferedImage.TYPE_INT_RGB);
        double[] f = norm(lx - cx, ly - cy, lz - cz), r = norm(-f[2], 0, f[0]);
        double[] u = {r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]};
        double[] sun = norm(0.55, 0.6, 0.35);
        double tan = Math.tan(Math.toRadians(Double.parseDouble(System.getProperty("fov", "36"))));
        double far = SIZE * 1.15, fogAt = scene ? 1e9 : SIZE * 1.3;
        IntStream.range(0, HH).parallel().forEach(py -> {
            Hit hit = new Hit(), shadow = new Hit();
            for (int px = 0; px < W; px++) {
                // two by two samples: thin plants would otherwise break into noise
                double ar = 0, ag = 0, ab = 0;
                for (int s = 0; s < 4; s++) {
                    double sx = (2 * (px + 0.25 + 0.5 * (s & 1)) / W - 1) * tan * W / HH, sy = (1 - 2 * (py + 0.25 + 0.5 * (s >> 1)) / HH) * tan;
                    double[] d = norm(f[0] + r[0] * sx + u[0] * sy, f[1] + r[1] * sx + u[1] * sy, f[2] + r[2] * sx + u[2] * sy);
                    double sky = Math.max(0, Math.min(1, d[1] * 2.2));
                    double sr = mix(232, 126, sky), sg = mix(214, 166, sky), sb = mix(200, 222, sky);
                    double cr = sr, cg = sg, cb = sb;
                    if (march(cx, cy, cz, d, far, false, hit)) {
                        double[] p = {cx + d[0] * hit.t, cy + d[1] * hit.t, cz + d[2] * hit.t};
                        double facing = hit.n[0] * d[0] + hit.n[1] * d[1] + hit.n[2] * d[2] > 0 ? -1 : 1;
                        double ny = hit.n[1] * facing;
                        double shade = !hit.shade ? 0.95 : ny > 0.5 ? 1.0 : ny < -0.5 ? 0.55 : Math.abs(hit.n[2]) > Math.abs(hit.n[0]) ? 0.82 : 0.68;
                        boolean lit = !march(p[0] + sun[0] * 0.02 + hit.n[0] * facing * 0.01, p[1] + sun[1] * 0.02 + ny * 0.01,
                                p[2] + sun[2] * 0.02 + hit.n[2] * facing * 0.01, sun, 120, true, shadow);
                        double light = shade * (lit ? 1.14 : 0.7);
                        double fog = 1 - Math.exp(-Math.pow(hit.t / fogAt, 2));
                        cr = (hit.rgb >> 16 & 255) * light * (lit ? 1.04 : 0.94);
                        cg = (hit.rgb >> 8 & 255) * light;
                        cb = (hit.rgb & 255) * light * (lit ? 0.95 : 1.1);
                        if (hit.water > 0) {
                            double deep = Math.min(0.86, 0.5 + (hit.t - hit.water) * 0.08);
                            cr = mix(cr, 52, deep);
                            cg = mix(cg, 104, deep);
                            cb = mix(cb, 156, deep);
                        }
                        cr = mix(cr, sr, fog);
                        cg = mix(cg, sg, fog);
                        cb = mix(cb, sb, fog);
                    }
                    ar += ch(cr);
                    ag += ch(cg);
                    ab += ch(cb);
                }
                img.setRGB(px, py, (int) (ar / 4) << 16 | (int) (ag / 4) << 8 | (int) (ab / 4));
            }
        });
        ImageIO.write(img, "png", new File(out));
    }

    static final class Hit {
        double t, water;
        int rgb;
        boolean shade;
        double[] n;
    }

    static boolean march(double x, double y, double z, double[] d, double max, boolean shadow, Hit hit) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        int sx = d[0] > 0 ? 1 : -1, sy = d[1] > 0 ? 1 : -1, sz = d[2] > 0 ? 1 : -1;
        double tx = Math.abs((ix + (sx > 0 ? 1 : 0) - x) / d[0]), ty = Math.abs((iy + (sy > 0 ? 1 : 0) - y) / d[1]), tz = Math.abs((iz + (sz > 0 ? 1 : 0) - z) / d[2]);
        double dx = Math.abs(1 / d[0]), dy = Math.abs(1 / d[1]), dz = Math.abs(1 / d[2]), t = 0;
        hit.water = 0;
        while (t < max) {
            int k = index(ix, iy, iz);
            if (k >= 0) {
                if (cells[k] == WATER && hit.water == 0 && !shadow) hit.water = Math.max(t, 1e-3);
                if (cells[k] > 0 || near[k]) {
                    hit.t = Math.min(tx, Math.min(ty, tz)) + 1e-4;
                    boolean found = false;
                    if (cells[k] > 0) found = test(ix, iy, iz, cells[k], x, y, z, d, t - 1e-4, shadow, hit);
                    if (near[k]) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int c = -1; c <= 1; c++) {
                        if (a == 0 && b == 0 && c == 0) continue;
                        int o = index(ix + a, iy + b, iz + c);
                        if (o >= 0 && cells[o] > 0 && PALETTE.get(cells[o] - 1).spills)
                            found |= test(ix + a, iy + b, iz + c, cells[o], x, y, z, d, t - 1e-4, shadow, hit);
                    }
                    if (found) return true;
                }
            } else if (iy > 320 && sy > 0) return false;
            if (tx < ty && tx < tz) { t = tx; tx += dx; ix += sx; }
            else if (ty < tz) { t = ty; ty += dy; iy += sy; }
            else { t = tz; tz += dz; iz += sz; }
        }
        return false;
    }

    /** Looks for a quad of the block at (bx, by, bz) nearer than hit.t and past from. */
    static boolean test(int bx, int by, int bz, short id, double x, double y, double z, double[] d, double from, boolean shadow, Hit hit) {
        State s = PALETTE.get(id - 1);
        if (shadow && !s.solid) return false;
        int pick = s.looks.size() == 1 ? 0 : (((bx * 3129871) ^ (bz * 116129781) ^ by) >>> 5 & 0x7fffff) % s.looks.size();
        boolean found = false;
        for (Quad q : s.looks.get(pick)) {
            double den = d[0] * q.n[0] + d[1] * q.n[1] + d[2] * q.n[2];
            if (Math.abs(den) < 1e-9) continue;
            double t = ((bx + q.o[0] - x) * q.n[0] + (by + q.o[1] - y) * q.n[1] + (bz + q.o[2] - z) * q.n[2]) / den;
            if (t < from || t >= hit.t || t < 0) continue;
            double px = x + d[0] * t - bx - q.o[0], py = y + d[1] * t - by - q.o[1], pz = z + d[2] * t - bz - q.o[2];
            double a = (px * q.u[0] + py * q.u[1] + pz * q.u[2]) / q.uu, b = (px * q.v[0] + py * q.v[1] + pz * q.v[2]) / q.vv;
            if (a < 0 || a > 1 || b < 0 || b > 1) continue;
            int tu = (int) ((q.uv[0] + a * (q.uv[2] - q.uv[0])) / 16 * q.tex.w), tv = (int) ((q.uv[1] + b * (q.uv[3] - q.uv[1])) / 16 * q.tex.h);
            int c = q.tex.argb[Math.max(0, Math.min(q.tex.h - 1, tv)) * q.tex.w + Math.max(0, Math.min(q.tex.w - 1, tu))];
            if (c >>> 24 < 100) continue;
            if (q.tint) c = tint(c, s.key, bx, bz);
            hit.t = t;
            hit.rgb = c;
            hit.shade = q.shade;
            hit.n = q.n;
            found = true;
        }
        return found;
    }

    static int tint(int c, String key, int x, int z) {
        int reg = region[Math.max(0, Math.min(SIZE - 1, z - oz)) * SIZE + Math.max(0, Math.min(SIZE - 1, x - ox))];
        int k = key.startsWith("SPRUCE") ? 0x55855a : key.startsWith("BIRCH") ? 0x80a755 : key.contains("LEAVES") ? FOLIAGE[reg]
                : key.startsWith("PETALS") ? 0x8ab060 : GRASS[reg];
        return ((c >> 16 & 255) * (k >> 16 & 255) / 255) << 16 | ((c >> 8 & 255) * (k >> 8 & 255) / 255) << 8 | ((c & 255) * (k & 255) / 255);
    }

    static double[] norm(double a, double b, double c) { double l = Math.sqrt(a * a + b * b + c * c); return new double[]{a / l, b / l, c / l}; }
    static double mix(double a, double b, double t) { return a + (b - a) * t; }
    static int ch(double v) { return (int) Math.max(0, Math.min(255, v)); }
}
