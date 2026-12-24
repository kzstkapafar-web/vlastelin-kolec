import com.eldmark.geo.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/** Finds water that drains nowhere. Usage: Rivers seed [map.png] */
public class Rivers {
    public static void main(String[] args) throws Exception {
        Geography g = new Geography(Long.parseLong(args[0]));
        int half = 3000, n = half * 2;
        short[] w = new short[n * n];
        IntStream.range(0, n).parallel().forEach(z -> { for (int x = 0; x < n; x++) w[z * n + x] = (short) g.water(x - half, z - half); });
        int[] comp = new int[n * n], q = new int[n * n];
        List<long[]> list = new ArrayList<>(); // size, minx, maxx, minz, maxz, sea, id
        for (int s = 0; s < n * n; s++) {
            if (w[s] == Geography.DRY || comp[s] != 0) continue;
            int id = list.size() + 1, head = 0, tail = 0;
            long[] c = {0, n, 0, n, 0, 0, id};
            q[tail++] = s; comp[s] = id;
            while (head < tail) {
                int k = q[head++], x = k % n, z = k / n;
                c[0]++; c[1] = Math.min(c[1], x); c[2] = Math.max(c[2], x); c[3] = Math.min(c[3], z); c[4] = Math.max(c[4], z);
                if (w[k] <= Geography.SEA && (x < 4 || z < 4 || x > n - 5 || z > n - 5)) c[5] = 1;
                if (w[k] <= Geography.SEA) c[5] += 1;
                int[] o = {x > 0 ? k - 1 : -1, x < n - 1 ? k + 1 : -1, z > 0 ? k - n : -1, z < n - 1 ? k + n : -1};
                for (int m : o) if (m >= 0 && comp[m] == 0 && w[m] != Geography.DRY) { comp[m] = id; q[tail++] = m; }
            }
            list.add(c);
        }
        list.sort((a, b) -> Long.compare(b[0], a[0]));
        System.out.println("water bodies " + list.size());
        for (int i = 0; i < Math.min(40, list.size()); i++) {
            long[] c = list.get(i);
            System.out.printf("size %7d  x %5d..%5d  z %5d..%5d  seaCells %d%n", c[0], c[1] - half, c[2] - half, c[3] - half, c[4] - half, c[5]);
        }
        // how far is each separate body from the next water?
        int[] dist = new int[n * n], from = new int[n * n];
        Map<Long, int[]> near = new HashMap<>();
        int head = 0, tail = 0;
        for (int k = 0; k < n * n; k++) if (comp[k] != 0) { from[k] = comp[k]; q[tail++] = k; }
        while (head < tail) {
            int k = q[head++], x = k % n, z = k / n;
            int[] o = {x > 0 ? k - 1 : -1, x < n - 1 ? k + 1 : -1, z > 0 ? k - n : -1, z < n - 1 ? k + n : -1};
            for (int m : o) {
                if (m < 0) continue;
                if (from[m] == 0) { if (dist[k] >= 8) continue; from[m] = from[k]; dist[m] = dist[k] + 1; q[tail++] = m; }
                else if (from[m] != from[k]) {
                    long key = (long) Math.min(from[m], from[k]) << 32 | Math.max(from[m], from[k]);
                    int gap = dist[m] + dist[k];
                    if (!near.containsKey(key) || near.get(key)[0] > gap) near.put(key, new int[]{gap, x - half, z - half});
                }
            }
        }
        System.out.println("pairs of separate waters closer than 16 blocks: " + near.size());
        near.values().stream().limit(12).forEach(v -> System.out.println("  gap " + v[0] + " at " + v[1] + " " + v[2]));

        Set<Integer> big = new HashSet<>();
        for (long[] c : list) if (c[0] > 1500 && c[5] <= 500) big.add((int) c[6]);
        near.forEach((key, v) -> {
            int a = (int) (key >>> 32), b = (int) (long) key;
            if (big.contains(a) || big.contains(b)) System.out.println("  big body gap " + v[0] + " at " + v[1] + " " + v[2]);
        });

        if (args.length > 1) {
            int scale = 4, m = n / scale;
            int[] colour = new int[list.size() + 1];
            for (long[] c : list) colour[(int) c[6]] = c[5] > 500 ? 0x2060ff : java.awt.Color.HSBtoRGB((c[6] * 0.137f) % 1f, 1, 1);
            BufferedImage img = new BufferedImage(m, m, BufferedImage.TYPE_INT_RGB);
            for (int z = 0; z < m; z++) for (int x = 0; x < m; x++) {
                int col = -1;
                for (int a = 0; a < scale && col < 0; a++) for (int b = 0; b < scale; b++) {
                    int id = comp[(z * scale + a) * n + x * scale + b];
                    if (id != 0) { col = colour[id]; break; }
                }
                if (col == -1) { int v = Math.max(20, Math.min(235, g.column(x * scale - half, z * scale - half).ground() - 30)); col = v << 16 | v << 8 | v; }
                img.setRGB(x, z, col);
            }
            ImageIO.write(img, "png", new File(args[1]));
        }
    }
}
