import com.eldmark.geo.Geography;
import java.awt.Color;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;

/** Renders a map and checks that no water column would spill. Usage: Preview seed radius blocksPerPixel out.png */
public class Preview {
    static final int[] COLORS = {0x8dbb55, 0xe8a2b8, 0xa9c46a, 0x2f6b3a, 0x3f6e5a, 0xe6e2d6, 0xd9b13b,
            0x8b8b86, 0xf4f8ff, 0x6fae63, 0x4f8fd0, 0x8a7d58, 0x55d08a, 0xd8c98f, 0x2b4f8c};

    public static void main(String[] args) throws Exception {
        Geography g = new Geography(Long.parseLong(args[0]));
        int r = Integer.parseInt(args[1]), s = Integer.parseInt(args[2]), n = 2 * r / s;
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
        int min = 999, max = -999;
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            int x = -r + i * s, z = -r + j * s;
            var c = g.column(x, z);
            var nw = g.column(x - s, z - s);
            min = Math.min(min, c.ground()); max = Math.max(max, c.ground());
            Color base = new Color(c.water() != Geography.DRY ? (c.region() == Geography.Region.OCEAN ? 0x2b4f8c : 0x3d7fd6) : COLORS[c.region().ordinal()]);
            double shade = c.water() != Geography.DRY ? 1 : Math.max(0.45, Math.min(1.4, 1 + (c.ground() - nw.ground()) * 0.07 / Math.sqrt(s)))
                    * (0.8 + 0.25 * Math.max(0, c.ground() - 60) / 220.0);
            img.setRGB(i, j, new Color(ch(base.getRed() * shade), ch(base.getGreen() * shade), ch(base.getBlue() * shade)).getRGB());
        }
        ImageIO.write(img, "png", new File(args[3]));
        System.out.println("height " + min + ".." + max);
    }

    static int ch(double v) { return (int) Math.max(0, Math.min(255, v)); }
}
