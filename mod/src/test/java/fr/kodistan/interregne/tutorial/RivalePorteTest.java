package fr.kodistan.interregne.tutorial;

import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.walls.WallLayout;
import fr.kodistan.interregne.walls.WallLevels;
import fr.kodistan.interregne.walls.WallTrace;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rival's square wall always gets a gate, whatever side the player's town lies on (a diagonal one hit a corner). */
class RivalePorteTest
{
    private static final int R = 46;

    @Test
    void uneVilleEnDiagonaleALaQuandMemeUnePorte()
    {
        final WallLayout layout = carre();
        for (int angle = 0; angle < 360; angle += 5)
        {
            final double a = Math.toRadians(angle);
            final double[] f = {Math.cos(a), Math.sin(a)};
            final WallTrace.Point porte = Rivale.porte(layout, 0, 0, R, f);
            assertNotNull(porte, "pas de porte vers " + angle + "°");
            assertTrue(porte.x() * f[0] + porte.z() * f[1] > 0, "porte de dos pour " + angle + "° : " + porte);
        }
    }

    private static WallLayout carre()
    {
        final List<WallTrace.Point> points = List.of(new WallTrace.Point(-R, -R), new WallTrace.Point(R, -R), new WallTrace.Point(R, R), new WallTrace.Point(-R, R));
        return WallLayout.of(points, true, List.of(), WallLevels.of(1), (x, z) -> new Terrain.Probe(64, false, false, true), (x, z) -> true);
    }
}
