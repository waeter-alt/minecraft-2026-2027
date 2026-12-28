package fr.kodistan.interregne.client.war;

import fr.kodistan.interregne.client.tutorial.ZonesReservees;
import fr.kodistan.interregne.client.war.PlaceEtendard.Forme;
import fr.kodistan.interregne.client.war.PlaceEtendard.Place;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceEtendardTest
{
    /** Widths of « Ton étendard », « Étendard ennemi » and « 100 m » in the game's font, near enough. */
    private static final int TIEN = 68;
    private static final int ENNEMI = 84;
    private static final int METRES = 28;

    /** The hotbar, the action bar line, the boss bar, the tutorial's card, the counters and the G tab, as in the mockup. */
    private static List<int[]> zones(final int w, final int h, final int carte)
    {
        return List.of(new int[] {w / 2 - 91, h - 50, w / 2 + 91, h}, new int[] {w / 2 - 160, h - 82, w / 2 + 160, h - 54},
          new int[] {w / 2 - 91, 0, w / 2 + 91, 17}, new int[] {5, 27, carte, 83}, new int[] {w - 78, 4, w - 4, 37}, new int[] {w - 22, 113, w, 126});
    }

    /** guerre-1.png: the banner to the left, its name under the distance, against the edge. */
    @Test
    void aGaucheLeNomEstSousLaDistance()
    {
        final Place place = PlaceEtendard.choisir(14, 118, TIEN, 21, false, 427, 240, zones(427, 240, 213), null, true);
        assertEquals(Forme.SOUS, place.forme());
        assertEquals(14, place.x());
        assertEquals(118, place.y());
        assertEquals(3, place.nomX());
    }

    /** guerre-2.png: at the bottom, no room under the flag, the name goes beside it. */
    @Test
    void enBasLeNomEstACoteDuDrapeau()
    {
        final Place place = PlaceEtendard.choisir(104, 216, ENNEMI, METRES, false, 427, 240, zones(427, 240, 144), null, true);
        assertEquals(Forme.A_GAUCHE, place.forme());
        assertEquals(place.x() - 8 - ENNEMI, place.nomX());
        assertTrue(place.nomX() >= 0);
    }

    /** Never cut by the edge nor over a zone, wherever the banner is, in the smallest window too. */
    @Test
    void jamaisCoupeNiSurLaCarte()
    {
        for (final int[] ecran : new int[][] {{427, 240}, {320, 240}, {480, 270}, {640, 360}})
        {
            final int w = ecran[0];
            final int h = ecran[1];
            final List<int[]> zones = zones(w, h, Math.min(213, w * 2 / 3));
            for (final int nom : new int[] {0, TIEN, ENNEMI})
            {
                for (final boolean jauge : new boolean[] {false, true})
                {
                    for (int px = 14; px <= w - 14; px += 21)
                    {
                        for (int py = 14; py <= h - 24; py += 21)
                        {
                            final Place place = PlaceEtendard.choisir(px, py, nom, METRES, jauge, w, h, zones, null, true);
                            final String ou = w + "x" + h + " en " + px + "," + py + " nom " + nom + " : " + place;
                            final int[] boite = place.boite();
                            assertTrue(boite[0] >= 0 && boite[1] >= 0 && boite[2] <= w && boite[3] <= h, "hors de l'écran, " + ou);
                            assertTrue(ZonesReservees.libre(boite, zones), "sur une zone prise, " + ou);
                            assertEquals(nom > 0, place.forme() != Forme.SANS_NOM, ou);
                            if (nom > 0)
                            {
                                assertTrue(place.nomX() >= boite[0] && place.nomX() + nom <= boite[2], "nom hors de sa boîte, " + ou);
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void sansPlaceLeDrapeauResteSeul()
    {
        final Place place = PlaceEtendard.choisir(100, 100, TIEN, METRES, false, 427, 240, List.of(new int[] {0, 0, 427, 240}), null, true);
        assertEquals(Forme.SANS_NOM, place.forme());
        assertEquals(100, place.x());
    }

    /** Between two looks, the shape stays as long as it fits: the name does not jump from one side to the other. */
    @Test
    void laFormeTient()
    {
        final Place place = PlaceEtendard.choisir(214, 110, TIEN, METRES, false, 427, 240, List.of(), Forme.A_GAUCHE, false);
        assertEquals(Forme.A_GAUCHE, place.forme());
        assertEquals(Forme.SOUS, PlaceEtendard.choisir(214, 110, TIEN, METRES, false, 427, 240, List.of(), null, true).forme());
    }
}
