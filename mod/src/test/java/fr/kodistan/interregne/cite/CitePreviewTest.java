package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.cite.murailles.Rempart;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the city relief and ramparts without a world, and draws build/cite-preview.png (shaded relief seen from above) to look at.
 */
class CitePreviewTest
{
    private final CitePlan    plan    = CitePlan.load();
    private final CiteTerrain terrain = new CiteTerrain(plan);
    private final CiteWalls   walls   = new CiteWalls(plan, terrain);

    @Test
    void reliefFollowsThePlan()
    {
        assertEquals(78, terrain.ground(0, 0), "fountain square");
        assertEquals(100, terrain.ground(0, -220), "palace");
        assertTrue(terrain.ground(0, 140) <= 72, "south gate is low");
        assertTrue(terrain.water(-300, 150) != Integer.MIN_VALUE, "river west of the city");
        assertEquals(Integer.MIN_VALUE, terrain.water(0, 100), "no water inside the walls");
    }

    @Test
    void countrysideHasNoCliffsOrSawTeeth()
    {
        int steps = 0;
        int cells = 0;
        for (int z = CiteBounds.MIN_Z + 10; z < CiteBounds.MAX_Z - 10; z++)
        {
            for (int x = CiteBounds.MIN_X + 10; x < CiteBounds.MAX_X - 10; x++)
            {
                if (terrain.insideWalls(x, z) || terrain.river(x, z) < 46)
                {
                    continue;
                }
                final int g = terrain.ground(x, z);
                final int d = Math.max(Math.abs(g - terrain.ground(x + 1, z)), Math.abs(g - terrain.ground(x, z + 1)));
                assertTrue(d <= 3, "cliff of " + d + " at " + x + "," + z);
                cells++;
                if (d >= 2)
                {
                    steps++;
                }
            }
        }
        assertTrue(steps < cells * 0.06, "too many steep columns: " + steps + "/" + cells);
    }

    @Test
    void wallsHaveGates()
    {
        assertNotNull(walls.column((int) Math.round(wallX(-120, true)), -120), "east wall");
        assertNull(walls.column(0, 0), "no wall on the square");
        // axe_sud stops short of the wall: the south gate is the gatehouse box, where the curtain is not drawn (CiteWallsOpeningsTest)
        assertNotNull(walls.column(0, 148), "south gate is in the wall");
        assertTrue(Rempart.inGate(0, 148, 0), "south gate passage is the gatehouse");
        final CiteWalls.Column west = walls.column((int) Math.round(wallX(-55, false)), -55);
        assertNotNull(west);
        assertTrue(west.passage() > 0, "west road goes through the wall");
    }

    @Test
    void drawPreview() throws IOException
    {
        final int x0 = CiteBounds.MIN_X;
        final int z0 = CiteBounds.MIN_Z;
        final int w = CiteBounds.MAX_X - x0;
        final int h = CiteBounds.MAX_Z - z0;
        final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int z = 0; z < h; z++)
        {
            for (int x = 0; x < w; x++)
            {
                final int wx = x + x0;
                final int wz = z + z0;
                final int g = terrain.ground(wx, wz);
                int rgb;
                final CiteWalls.Column col = walls.near(wx, wz) ? walls.column(wx, wz) : null;
                if (col != null)
                {
                    final int c = col.passage() > 0 ? 200 : col.merlon() ? 40 : col.tower() ? 70 : 90;
                    rgb = c << 16 | c << 8 | c;
                }
                else if (terrain.water(wx, wz) != Integer.MIN_VALUE)
                {
                    rgb = 0x1A8FD0;
                }
                else
                {
                    rgb = switch (terrain.surface(wx, wz))
                    {
                        case FOREST -> 0x2E6B2A;
                        case ROCK -> 0x9A9A96;
                        case FIELD -> 0xC9A23A;
                        case RIVERBED -> 0xD8C88A;
                        case CITY -> 0x8FB06A;
                        case PLATFORM -> 0xA04050;
                        default -> 0x5FA040;
                    };
                    final int shade = (g - terrain.ground(wx + 1, wz + 1)) * 18;
                    final int step = Math.max(Math.max(g - terrain.ground(wx + 1, wz), g - terrain.ground(wx - 1, wz)),
                      Math.max(g - terrain.ground(wx, wz + 1), g - terrain.ground(wx, wz - 1)));
                    if (step >= 2)
                    {
                        rgb = 0x6E6A60;
                    }
                    rgb = shade(rgb, shade + (g - 75) * 3);
                }
                img.setRGB(x, z, rgb);
            }
        }
        // Tests run from another folder: write next to the compiled classes, in build/
        File build = new File(java.net.URLDecoder.decode(CitePreviewTest.class.getProtectionDomain().getCodeSource().getLocation().getPath(), java.nio.charset.StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        final File out = new File(build, "cite-preview.png");
        ImageIO.write(img, "png", out);
        assertTrue(out.length() > 0);
    }

    /** x where the line z crosses the outer wall, on the east or the west side of the hexagon. */
    private double wallX(final double z, final boolean east)
    {
        double best = east ? -Double.MAX_VALUE : Double.MAX_VALUE;
        final double[][] h = plan.hexagon;
        for (int i = 0; i < h.length; i++)
        {
            final double[] a = h[i];
            final double[] b = h[(i + 1) % h.length];
            if ((a[1] - z) * (b[1] - z) > 0 || a[1] == b[1])
            {
                continue;
            }
            final double x = a[0] + (b[0] - a[0]) * (z - a[1]) / (b[1] - a[1]);
            best = east ? Math.max(best, x) : Math.min(best, x);
        }
        return best;
    }

    private static int shade(final int rgb, final int delta)
    {
        final int r = Math.max(0, Math.min(255, (rgb >> 16 & 255) + delta));
        final int g = Math.max(0, Math.min(255, (rgb >> 8 & 255) + delta));
        final int b = Math.max(0, Math.min(255, (rgb & 255) + delta));
        return r << 16 | g << 8 | b;
    }
}
