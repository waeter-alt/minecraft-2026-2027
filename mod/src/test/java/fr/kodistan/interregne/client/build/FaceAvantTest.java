package fr.kodistan.interregne.client.build;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** « Entrée », à côté des chevrons : jamais sur un bouton ni sur la carte des touches. */
class FaceAvantTest
{
    private static final int L = 388;
    private static final int H = 252;
    private static final int W = 40;
    private static final int HAUT = 11;
    private static final int[] CARTE = {8, 8, 104, 75};
    private static final int[] ANNULER = {166, 220, 84, 24};
    private static final int[] VALIDER = {254, 220, 120, 24};
    private static final List<int[]> PANNEAUX = List.of(CARTE, ANNULER, VALIDER);

    private static int[] place(final double x, final double y)
    {
        return FaceAvant.place(List.of(new double[] {x, y}), W, HAUT, L, H, PANNEAUX);
    }

    @Test
    void placeLibreGardee()
    {
        assertArrayEquals(new int[] {180, 95}, place(200, 100.5));
    }

    /** Sous la carte, l'étiquette remontait jusqu'au bord de l'écran, par-dessus elle (contre-visite 2, 066). */
    @Test
    void sousLaCarteElleSortParLeCote()
    {
        final int[] ou = place(60, 40);
        assertNotNull(ou);
        assertTrue(ou[0] >= CARTE[0] + CARTE[2] || ou[1] >= CARTE[1] + CARTE[3]);
    }

    @Test
    void jamaisSurUnPanneauNiHorsDeLEcran()
    {
        for (int x = -60; x <= L + 60; x += 7)
        {
            for (int y = -60; y <= H + 60; y += 7)
            {
                final int[] ou = place(x, y);
                if (ou == null)
                {
                    // Permis seulement si les chevrons sont hors de l'écran et la place libre trop loin d'eux
                    assertTrue(x < 0 || y < 0 || x > L || y > H, x + ", " + y);
                    continue;
                }
                assertTrue(ou[0] >= 2 && ou[1] >= 2 && ou[0] + W <= L - 2 && ou[1] + HAUT <= H - 2, x + ", " + y);
                for (final int[] r : PANNEAUX)
                {
                    assertTrue(ou[0] >= r[0] + r[2] || ou[0] + W <= r[0] || ou[1] >= r[1] + r[3] || ou[1] + HAUT <= r[1], x + ", " + y);
                }
            }
        }
    }

    @Test
    void aucuneEtiquetteSansPlace()
    {
        assertNull(FaceAvant.place(List.of(new double[] {200, 100}), W, HAUT, L, H, List.of(new int[] {0, 0, L, H})));
        assertNull(place(L + 400, 100));
    }
}
