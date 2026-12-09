package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteShots;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.ShapeFix;
import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Draws the church to look at it: build/cite-shots/cathedrale/apercu-*.png (four isometric views, the front, the top,
 * and cut-away views through the nave, the tower and the portal hall). Not a check: the checks are in CiteStructuresTest.
 */
class EglisePreviewTest
{
    @Test
    void drawTheChurch()
    {
        final CitePlan plan = CitePlan.load();
        final CiteTerrain terrain = new CiteTerrain(plan);
        final CiteRegistry.Job job = CiteRegistry.get().allJobs(plan).stream().filter(j -> j.structure().id().equals(Eglise.CATHEDRALE) && j.element() != null)
          .findFirst().orElseThrow();
        final MemoryCanvas canvas = job.build(plan, terrain);
        ShapeFix.apply(canvas);
        final int[] b = canvas.bounds();
        assertNotNull(b);
        final File dir = CiteShots.folder("cathedrale");

        final int axisX = (int) Math.ceil(job.element().shape().bounds()[0] - 0.5) + 13;
        final int backZ = (int) Math.ceil(job.element().shape().bounds()[1] - 0.5);
        final int floor = job.element().y();

        // Everything above ground, from four sides
        final MemoryCanvas above = EgliseShots.cut(canvas, (x, y, z) -> y >= floor - 1);
        final int[] ba = above.bounds();
        for (int q = 0; q < 4; q++)
        {
            final MemoryCanvas turned = EgliseShots.turn(above, q);
            CiteShots.write(EgliseShots.iso(turned, turned.bounds(), 8), new File(dir, "apercu-iso-" + q + ".png"));
        }
        CiteShots.write(EgliseShots.side(above, ba, 0, 12), new File(dir, "apercu-sud.png"));
        CiteShots.write(EgliseShots.side(above, ba, 2, 12), new File(dir, "apercu-est.png"));
        CiteShots.write(EgliseShots.top(above, ba, 10), new File(dir, "apercu-dessus.png"));

        // Cut-aways: the long section (west half seen from the east), the nave, the tower and the portal hall
        final MemoryCanvas longitudinal = EgliseShots.cut(canvas, (x, y, z) -> x <= axisX && y >= floor - 10);
        CiteShots.write(EgliseShots.side(longitudinal, longitudinal.bounds(), 2, 14), new File(dir, "coupe-longitudinale.png"));
        final MemoryCanvas nave = EgliseShots.cut(canvas, (x, y, z) -> z <= backZ + 17 && y >= floor - 10);
        CiteShots.write(EgliseShots.side(nave, nave.bounds(), 0, 14), new File(dir, "coupe-nef.png"));
        final MemoryCanvas tower = EgliseShots.cut(canvas, (x, y, z) -> z <= backZ + 32 && y >= floor - 10);
        CiteShots.write(EgliseShots.side(tower, tower.bounds(), 0, 12), new File(dir, "coupe-tour.png"));
        final MemoryCanvas crypt = EgliseShots.cut(canvas, (x, y, z) -> y <= floor - 1 && y >= floor - 10);
        CiteShots.write(EgliseShots.top(crypt, crypt.bounds(), 16), new File(dir, "crypte-dessus.png"));
        final MemoryCanvas hall = EgliseShots.cut(canvas, (x, y, z) -> y <= floor + 1 && y >= floor - 10 && x <= axisX);
        CiteShots.write(EgliseShots.side(hall, hall.bounds(), 2, 16), new File(dir, "crypte-ouest.png"));
        final MemoryCanvas hallEast = EgliseShots.cut(canvas, (x, y, z) -> y <= floor + 1 && y >= floor - 10 && x >= axisX);
        CiteShots.write(EgliseShots.side(hallEast, hallEast.bounds(), 3, 16), new File(dir, "crypte-est.png"));
    }
}
