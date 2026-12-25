package fr.kodistan.interregne.client.tutorial;

import org.junit.jupiter.api.Test;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RouteGuideTest
{
    /** 200 cells east, from the player's gate to the rival's. */
    private static final int[] X = IntStream.range(0, 200).toArray();
    private static final int[] Z = new int[200];

    @Test
    void leLongDeLaRouteVersLaRivale()
    {
        assertEquals(50 + RouteGuide.DEVANT, RouteGuide.etape(X, Z, 50, 3, 240, 0));
        assertEquals(50 + RouteGuide.DEVANT, RouteGuide.etape(X, Z, 50, 40, 240, 0), "perdu dans la forêt, elle y ramène");
        assertEquals(150 - RouteGuide.DEVANT, RouteGuide.etape(X, Z, 150, 0, -40, 0), "tracée dans l'autre sens");
    }

    @Test
    void toutDroitQuandLaRouteNAideplus()
    {
        assertEquals(-1, RouteGuide.etape(X, Z, 190, 0, 240, 0), "au bout");
        assertEquals(-1, RouteGuide.etape(X, Z, 50, 100, 240, 0), "trop loin d'elle");
        assertEquals(-1, RouteGuide.etape(X, Z, 50, 0, 50, 900), "elle mène ailleurs");
        assertEquals(-1, RouteGuide.etape(new int[0], new int[0], 0, 0, 0, 0));
    }
}
