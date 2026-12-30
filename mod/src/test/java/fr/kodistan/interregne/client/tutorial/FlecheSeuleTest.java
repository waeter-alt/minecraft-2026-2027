package fr.kodistan.interregne.client.tutorial;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The arrow of a frame without words, on the Relais' window at scale 3 (1280 × 720): it hides nothing beside its target. */
class FlecheSeuleTest
{
    private static final int W = 427;
    private static final int H = 240;

    @Test
    void auDessusDUnBoutonLargeElleSeDecalePlutotQueDeCouvrirLeCrayon()
    {
        final Anchors.Rect vendre = new Anchors.Rect(162, 34, 117, 18, 0);
        assertEquals(vendre, Bulle.coteLibre(vendre, List.of(), W, H, 3).rect());
        final BubblePlacement.Box crayon = new BubblePlacement.Box(210, 13, 12, 12);
        final Bulle.Libre libre = Bulle.coteLibre(vendre, List.of(crayon), W, H, 3);
        assertEquals(3, libre.side());
        assertTrue(!box(libre).intersects(crayon));
    }

    @Test
    void unCoteOccupeLaisseLaPlaceAuSuivantEtToutOccupeNeLaisseQueLeCadre()
    {
        final Anchors.Rect route = new Anchors.Rect(41, 65, 237, 20, 0);
        final BubblePlacement.Box gains = new BubblePlacement.Box(288, 48, 125, 36);
        final BubblePlacement.Box onglet = new BubblePlacement.Box(14, 68, 17, 17);
        assertEquals(2, Bulle.coteLibre(route, List.of(gains, onglet), W, H, 0).side());
        assertNull(Bulle.coteLibre(route, List.of(new BubblePlacement.Box(0, 0, W, H)), W, H, 0));
    }

    private static BubblePlacement.Box box(final Bulle.Libre libre)
    {
        final int[] b = Bulle.boiteFleche(libre.rect(), libre.side(), W, H);
        return new BubblePlacement.Box(b[0], b[1], b[2], b[3]);
    }
}
