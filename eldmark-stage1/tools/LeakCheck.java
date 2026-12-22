import com.eldmark.geo.Geography;

/** Counts dry columns lower than water beside them (spills). Differences between water levels are falls. */
public class LeakCheck {
    public static void main(String[] args) {
        for (long seed : new long[]{1, 42}) {
            Geography g = new Geography(seed);
            int wet = 0, leaks = 0, falls = 0, dikes = 0;
            for (int z = -1600; z <= 1600; z++) for (int x = -1600; x <= 1600; x++) {
                var c = g.column(x, z);
                if (c.water() == Geography.DRY) continue;
                wet++;
                // water standing high above dry land a few steps away reads as an aqueduct
                for (int[] o : new int[][]{{14, 0}, {-14, 0}, {0, 14}, {0, -14}}) {
                    var far = g.column(x + o[0], z + o[1]);
                    if (far.water() == Geography.DRY && c.water() - far.ground() > 9) { dikes++; break; }
                }
                for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    var n = g.column(x + o[0], z + o[1]);
                    if (n.water() == Geography.DRY && n.ground() < c.water()) leaks++;
                    if (n.water() != Geography.DRY && n.water() < c.water() - 1) falls++;
                }
            }
            System.out.println("seed " + seed + ": water " + wet + " leaks " + leaks + " fallEdges " + falls + " raisedWater " + dikes);
        }
    }
}
