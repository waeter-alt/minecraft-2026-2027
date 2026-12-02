package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.cite.build.CiteShots;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.ShapeFix;
import fr.kodistan.interregne.cite.build.Site;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Floor plans of the centre buildings: for each, the first sample drawn on flat ground at Y80 and cut at a few heights above the
 * ground, seen from above (what is at or below the cut, nearest to it brightest). The vendors, counters and animals of the
 * "pnj" layer are dots: red for a vendor, yellow for a counter, blue for an animal. They go to build/cite-shots/&lt;structure&gt;/coupe-y&lt;n&gt;.png
 * and are what to look at to judge the interiors. The test also checks each building asks for its vendor and counters.
 */
class CentreCoupesTest
{
    private static final int Y = 80;

    private static final Map<String, int[]> LEVELS = Map.of(Banque.ID, new int[] {3, 8, 12}, HotelDesVentes.ID, new int[] {3, 8, 12}, Taverne.ID, new int[] {3, 7, 11, 15},
      Casino.ID, new int[] {3, 9, 13}, ParcelleHotelDeVille.ID, new int[] {2});

    private static final Map<String, CiteStructure> STRUCTURES = Map.of(Banque.ID, new Banque(), HotelDesVentes.ID, new HotelDesVentes(), Taverne.ID, new Taverne(),
      Casino.ID, new Casino(), ParcelleHotelDeVille.ID, new ParcelleHotelDeVille());

    @Test
    void floorPlans()
    {
        for (final var entry : STRUCTURES.entrySet())
        {
            final CiteStructure s = entry.getValue();
            final CiteStructure.Sample sample = s.samples().get(0);
            final MemoryCanvas canvas = new MemoryCanvas();
            s.build(Site.flat(canvas, sample.width(), sample.depth(), Y, sample.seed(), entry.getKey() + "/" + sample.name()));
            ShapeFix.apply(canvas);
            final int[] b = canvas.bounds();
            for (final int dy : LEVELS.get(entry.getKey()))
            {
                CiteShots.write(cut(canvas, b, Y + dy, 14), new java.io.File(CiteShots.folder(entry.getKey()), "coupe-y" + dy + ".png"));
            }
        }
    }

    @Test
    void vendorsAndCountersAreAsked()
    {
        assertTrue(markers(new Banque(), Marker.Kind.PNJ, "banquier") == 1, "banker");
        assertTrue(markers(new Banque(), Marker.Kind.COMPTOIR, "interregne:guichet_imperial") >= 3, "bank wickets");
        assertTrue(markers(new HotelDesVentes(), Marker.Kind.PNJ, "commissaire_priseur") == 1, "auctioneer");
        assertTrue(markers(new Taverne(), Marker.Kind.PNJ, "aubergiste") == 1, "innkeeper");
        assertTrue(markers(new Casino(), Marker.Kind.PNJ, "croupier") == 1, "croupier");
        assertTrue(markers(new Casino(), Marker.Kind.COMPTOIR, Casino.COMPTOIR) >= 2, "casino counters");
    }

    private static long markers(final CiteStructure s, final Marker.Kind kind, final String id)
    {
        final CiteStructure.Sample sample = s.samples().get(0);
        final MemoryCanvas canvas = new MemoryCanvas();
        s.build(Site.flat(canvas, sample.width(), sample.depth(), Y, sample.seed(), "essai"));
        return canvas.markers().stream().filter(m -> m.kind() == kind && m.id().equals(id)).count();
    }

    private static BufferedImage cut(final MemoryCanvas c, final int[] b, final int top, final int scale)
    {
        final int w = b[3] - b[0] + 1;
        final int d = b[5] - b[2] + 1;
        final BufferedImage img = new BufferedImage(w * scale, d * scale, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                int col = 0xE8E4D8;
                for (int y = top; y >= b[1]; y--)
                {
                    final int rgb = CiteShots.color(c.get(b[0] + x, y, b[2] + z));
                    if (rgb >= 0)
                    {
                        col = CiteShots.shade(rgb, Math.max(0.55, 1.0 - (top - y) * 0.07));
                        break;
                    }
                }
                CiteShots.fill(img, x * scale, z * scale, scale, scale, col);
                CiteShots.fill(img, x * scale, z * scale, scale, 1, CiteShots.shade(col, 0.9));
                CiteShots.fill(img, x * scale, z * scale, 1, scale, CiteShots.shade(col, 0.9));
            }
        }
        for (final Marker m : c.markers())
        {
            final int px = (m.x() - b[0]) * scale + 3;
            final int pz = (m.z() - b[2]) * scale + 3;
            if (px < 0 || pz < 0 || px + scale > img.getWidth() || pz + scale > img.getHeight())
            {
                continue;
            }
            final int col = switch (m.kind())
            {
                case PNJ -> 0xFF0000;
                case COMPTOIR -> 0xFFEE00;
                case ANIMAL -> 0x2060FF;
            };
            CiteShots.fill(img, px, pz, scale - 6, scale - 6, col);
        }
        return img;
    }
}
