package fr.kodistan.interregne.war;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContournementTest
{
    /** The rival of the tutorial: its town hall and walls, and the barracks right behind. */
    private static final int[] HOTEL = {-175, 2926, -143, 2958};
    private static final int[] CASERNE = {-175, 2960, -157, 2983};

    @Test
    void uneTroupeDevantLHotelAtteintLaCaserneDerriere()
    {
        final List<int[]> ville = List.of(HOTEL, CASERNE);
        for (final int depart : new int[] {-148, -155, -164, -137})
        {
            int x = depart;
            int z = 2925;
            int pas = 0;
            int[] coin;
            while ((coin = Contournement.etape(ville, x, z, -168, 2971)) != null)
            {
                x = coin[0];
                z = coin[1];
                assertTrue(++pas <= 3, "la troupe tourne en rond depuis " + depart);
            }
            assertTrue(z > 2958 || x < -175 || x > -143, "arrêtée devant l'hôtel depuis " + depart);
        }
    }

    @Test
    void lePlusCourtCote()
    {
        assertArrayEquals(new int[] {-178, 2923}, Contournement.etape(List.of(HOTEL), -168, 2915, -168, 2971));
    }

    @Test
    void rienSurLeChemin()
    {
        assertNull(Contournement.etape(List.of(HOTEL), -100, 2900, -100, 2990));
        assertNull(Contournement.etape(List.of(), 0, 0, 50, 50));
    }

    /** The target inside its own box, or a troop inside one: no detour. */
    @Test
    void laCibleNEstPasUnObstacle()
    {
        assertNull(Contournement.etape(List.of(CASERNE), -168, 2940, -168, 2971));
        assertNotNull(Contournement.etape(List.of(HOTEL, CASERNE), -160, 2900, -168, 2971));
    }
}
