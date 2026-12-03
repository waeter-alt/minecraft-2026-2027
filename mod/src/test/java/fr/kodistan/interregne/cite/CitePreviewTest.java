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
        for (int z = -430; z < 460; z++)
        {
            for (int x = -510; x < 550; x++)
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
        assertNotNull(walls.column(245, -120), "east wall");
        assertNull(walls.column(0, 0), "no wall on the square");
        // axe_sud stops short of the wall: the south gate is the gatehouse box, where the curtain is not drawn (CiteWallsOpeningsTest)
        assertNotNull(walls.column(0, 148), "south gate is in the wall");
        assertTrue(Rempart.inGate(0, 148, 0), "south gate passage is the gatehouse");
        final CiteWalls.Column west = walls.column(-245, -55);
        assertNotNull(west);
        assertTrue(west.passage() > 0, "west road goes through the wall");
    }

    @Test
    void drawPreview() throws IOException
    {
        final int x0 = -520;
        final int z0 = -440;
        final int w = 1080;
        final int h = 910;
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
        File build = new File(CitePreviewTest.class.getProtectionDomain().getCodeSource().getLocation().getPath());
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        final File out = new File(build, "cite-preview.png");
        ImageIO.write(img, "png", out);
        assertTrue(out.length() > 0);
    }

    private static int shade(final int rgb, final int delta)
    {
        final int r = Math.max(0, Math.min(255, (rgb >> 16 & 255) + delta));
        final int g = Math.max(0, Math.min(255, (rgb >> 8 & 255) + delta));
        final int b = Math.max(0, Math.min(255, (rgb & 255) + delta));
        return r << 16 | g << 8 | b;
    }
}
