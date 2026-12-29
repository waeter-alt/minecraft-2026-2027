package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.walls.WallTrace;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteTutoTest
{
    private static final BlockPos HOTEL = new BlockPos(0, 64, 0);
    private static final List<WallTrace.Point> MUR =
      List.of(new WallTrace.Point(-60, -60), new WallTrace.Point(60, -60), new WallTrace.Point(60, 60), new WallTrace.Point(-60, 60));
    private static final List<WallTrace.Point> PORTES = List.of(new WallTrace.Point(60, 0));

    @Test
    void rentreDansLEnceinteOuDevantUnePorte()
    {
        assertTrue(RouteTuto.rentre(MUR, PORTES, HOTEL, 55, 55), "dans l'enceinte");
        assertTrue(RouteTuto.rentre(MUR, PORTES, HOTEL, 68, 3), "devant la porte");
        assertFalse(RouteTuto.rentre(MUR, PORTES, HOTEL, 68, 40), "contre la muraille, loin de la porte");
        assertFalse(RouteTuto.rentre(MUR, PORTES, HOTEL, 170, 0), "sur ses terres");
    }

    @Test
    void sansMurailleRentrePresDeLHotelDeVille()
    {
        assertTrue(RouteTuto.rentre(List.of(), List.of(), HOTEL, 30, 20));
        assertFalse(RouteTuto.rentre(List.of(), List.of(), HOTEL, 60, 20));
    }
}
