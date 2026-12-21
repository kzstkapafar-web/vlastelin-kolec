import com.eldmark.geo.Geography;

/** Counts water columns next to dry ground lower than the water (spills). Falls between water levels are allowed. */
public class LeakCheck {
    public static void main(String[] args) {
        for (long seed : new long[]{1, 42, -987654321L}) {
            Geography g = new Geography(seed);
            int wet = 0, leaks = 0, falls = 0;
            String sample = "";
            for (int z = -1100; z <= 2350; z++) for (int x = -1600; x <= 350; x++) {
                var c = g.column(x, z);
                if (c.water() == Geography.DRY) continue;
                wet++;
                int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (int[] o : d) {
                    var n = g.column(x + o[0], z + o[1]);
                    if (n.water() == Geography.DRY && n.ground() < c.water()) { leaks++; sample = x + "," + z + " water " + c.water() + " next ground " + n.ground(); }
                    if (n.water() != Geography.DRY && n.water() < c.water()) falls++;
                }
            }
            System.out.println("seed " + seed + ": water " + wet + " leaks " + leaks + " fallEdges " + falls + " " + sample);
        }
    }
}
