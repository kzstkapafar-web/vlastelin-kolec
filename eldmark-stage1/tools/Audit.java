import com.eldmark.geo.*;
import java.util.*;

/** Looks for floating blocks, unsupported plants, loose water and terrain spikes. Usage: Audit seed */
public class Audit {
    public static void main(String[] args) {
        Geography g = new Geography(Long.parseLong(args[0]));
        String[] names = {"start", "crag", "peak", "goldtree", "hidden", "south", "west", "realm-edge", "far"};
        int[][] centres = {{0, 0}, {20, -850}, {-650, -1250}, {800, -700}, {-1400, 300}, {0, 1100}, {-800, -300}, {2750, 200}, {5200, -4100}};
        Map<String, Long> total = new TreeMap<>();
        for (int r = 0; r < centres.length; r++) {
            Voxels v = new Voxels(g, centres[r][0] - 256, centres[r][1] - 256, 512);
            Map<String, Long> found = audit(v);
            System.out.println(names[r] + " " + found);
            found.forEach((k, n) -> total.merge(k, n, Long::sum));
        }
        System.out.println("TOTAL " + total);
    }

    static boolean body(Mat m) { return m.body(); }

    static Map<String, Long> audit(Voxels v) {
        int n = v.size, H = Voxels.H;
        Map<String, Long> out = new TreeMap<>();
        // 1. everything solid must be face-connected to the ground
        BitSet seen = new BitSet(v.vox.length);
        int[] queue = new int[v.vox.length];
        int head = 0, tail = 0;
        for (int i = 0; i < n * n; i++) if (body(Voxels.M[v.vox[i * H]])) { seen.set(i * H); queue[tail++] = i * H; }
        int[] step = {1, -1, H, -H, n * H, -n * H};
        while (head < tail) {
            int c = queue[head++], y = c % H, x = c / H % n, z = c / H / n;
            boolean[] ok = {y < H - 1, y > 0, x < n - 1, x > 0, z < n - 1, z > 0};
            for (int d = 0; d < 6; d++) {
                int o = c + step[d];
                if (ok[d] && !seen.get(o) && body(Voxels.M[v.vox[o]])) { seen.set(o); queue[tail++] = o; }
            }
        }
        for (int z = 24; z < n - 24; z++) for (int x = 24; x < n - 24; x++) {
            for (int y = 1; y < H - 1; y++) {
                int k = (z * n + x) * H + y;
                Mat m = Voxels.M[v.vox[k]], below = Voxels.M[v.vox[k - 1]];
                if (m == Mat.AIR) continue;
                if (body(m) && !seen.get(k) && !m.leaves() && System.getenv("SHOW") != null) System.out.println("  floating " + m + " at " + (v.ox + x) + " " + (y + Voxels.LOW) + " " + (v.oz + z) + " ground " + v.g.column(v.ox + x, v.oz + z).ground() + " below " + below);
                if (body(m) && !seen.get(k)) add(out, "floating " + (m.leaves() ? "leaves" : m.wood() ? "wood" : "rock"));
                if (m == Mat.SPRUCE_LOG && !v.get(v.ox + x, y + Voxels.LOW + 1, v.oz + z).wood()) {
                    int wx = v.ox + x, wy = y + Voxels.LOW, wz = v.oz + z;
                    if (!v.get(wx, wy + 1, wz).body() || !v.get(wx + 1, wy, wz).body() || !v.get(wx - 1, wy, wz).body()
                            || !v.get(wx, wy, wz + 1).body() || !v.get(wx, wy, wz - 1).body()) { add(out, "bare spruce top"); if (System.getenv("SHOW") != null) System.out.println("  bare at " + wx + " " + wy + " " + wz + " ground " + v.g.column(wx, wz).ground() + " : up " + v.get(wx, wy + 1, wz) + " e " + v.get(wx + 1, wy, wz) + " w " + v.get(wx - 1, wy, wz) + " s " + v.get(wx, wy, wz + 1) + " n " + v.get(wx, wy, wz - 1)); }
                }
                if (m.plant() && !(v.upper[k] == 1 ? below == m : v.supported(m, v.ox + x, y + Voxels.LOW, v.oz + z))) add(out, "no support: " + m.name().toLowerCase());
                if ((m == Mat.BOULDER || m == Mat.MOSSY_BOULDER) && (!below.full() || !v.get(v.ox + x + 1, y + Voxels.LOW - 1, v.oz + z).full()
                        || !v.get(v.ox + x - 1, y + Voxels.LOW - 1, v.oz + z).full() || !v.get(v.ox + x, y + Voxels.LOW - 1, v.oz + z + 1).full()
                        || !v.get(v.ox + x, y + Voxels.LOW - 1, v.oz + z - 1).full())) add(out, "boulder overhanging air");
                if (m == Mat.SNOW_LAYER && !body(below)) add(out, "floating snow layer");
                if ((m == Mat.SAND || m == Mat.GRAVEL) && (below == Mat.AIR || below == Mat.WATER)) add(out, "gravity block with nothing under");
                if (m == Mat.WATER) {
                    if (below == Mat.AIR || v.vox[k + H] == 0 || v.vox[k - H] == 0 || v.vox[k + n * H] == 0 || v.vox[k - n * H] == 0) add(out, "loose water");
                }
            }
            var c = v.g.column(v.ox + x, v.oz + z);
            if (c.water() != Geography.DRY) continue;
            int e = v.g.column(v.ox + x + 1, v.oz + z).ground(), w = v.g.column(v.ox + x - 1, v.oz + z).ground();
            int s = v.g.column(v.ox + x, v.oz + z + 1).ground(), no = v.g.column(v.ox + x, v.oz + z - 1).ground();
            int hi = Math.max(Math.max(e, w), Math.max(s, no)), lo = Math.min(Math.min(e, w), Math.min(s, no));
            if (System.getenv("SHOW") != null && (c.ground() >= hi + 3 || c.ground() >= Math.max(e, w) + 6 || c.ground() >= Math.max(s, no) + 6)) System.out.println("  wall at " + (v.ox + x) + " " + c.ground() + " " + (v.oz + z) + " ewsn " + e + " " + w + " " + s + " " + no + " beside water " + v.g.column(v.ox+x+1,v.oz+z).water()+" "+v.g.column(v.ox+x-1,v.oz+z).water()+" "+v.g.column(v.ox+x,v.oz+z+1).water()+" "+v.g.column(v.ox+x,v.oz+z-1).water() + " rough " + c.rough());
            if (c.ground() >= hi + 3) add(out, "1-block spike");
            if (c.ground() <= lo - 3) add(out, "1-block pit");
            if (c.ground() >= Math.max(e, w) + 6 || c.ground() >= Math.max(s, no) + 6) add(out, "paper-thin wall");
        }
        return out;
    }

    static void add(Map<String, Long> m, String k) { m.merge(k, 1L, Long::sum); }
}
