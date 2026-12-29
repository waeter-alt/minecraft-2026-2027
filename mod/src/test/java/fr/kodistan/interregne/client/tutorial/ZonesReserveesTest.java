package fr.kodistan.interregne.client.tutorial;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZonesReserveesTest
{
    @Test
    void lesCoeursEtLeTitreDeLAssaut()
    {
        final List<int[]> zones = ZonesReservees.fixes(480, 270, 27, 184);
        assertFalse(ZonesReservees.libre(new int[] {220, 225, 270, 236}, zones), "« Messager » sur les cœurs et la faim");
        assertFalse(ZonesReservees.libre(new int[] {200, 4, 230, 34}, zones), "le repère sur le titre");
        assertTrue(ZonesReservees.libre(new int[] {220, 120, 270, 130}, zones));
        assertEquals(1, ZonesReservees.fixes(480, 270, 0, 0).size(), "sans assaut, le haut est libre");
    }

    @Test
    void unTitreLargeEstReserveEnEntier()
    {
        assertArrayEquals(new int[] {89, 0, 391, 27}, ZonesReservees.fixes(480, 270, 27, 300).get(1));
    }

    @Test
    void toutEstPrisLeRepereResteOuIlEst()
    {
        assertArrayEquals(new int[] {50, 60}, ZonesReservees.place(50, 60, new int[] {5, 5, 5, 5}, 480, 270, List.of(new int[] {0, 0, 480, 270})));
    }

    /** The arrow under the card, only its tip out (G9). */
    @Test
    void laFlecheSousLaCarte()
    {
        final int[] carte = {5, 5, 240, 92};
        assertTrue(PlaceFleche.couverte(217, 98, 34, carte, false), "seule la pointe dépasse");
        assertTrue(PlaceFleche.couverte(100, 50, 34, carte, false));
        assertFalse(PlaceFleche.couverte(217, 122, 34, carte, false), "presque entière dessous");
        assertTrue(PlaceFleche.couverte(217, 112, 34, carte, false), "le haut caché");
        assertTrue(PlaceFleche.couverte(217, 122, 34, carte, true), "elle l'était : pas de clignotement");
        assertFalse(PlaceFleche.couverte(217, 130, 34, carte, true));
        assertFalse(PlaceFleche.couverte(271, 90, 34, carte, false), "à côté");
        assertTrue(PlaceFleche.couverte(carte[2] + 7, 90, 34, carte, false), "un côté coupé par le bord");
    }

    @Test
    void zeroBlocNeSEcritPas()
    {
        assertEquals("Pont-levis", ArrowAim.nomEtBlocs("Pont-levis", 0));
        assertEquals("Porte · 1 bloc", ArrowAim.nomEtBlocs("Porte", 1));
    }
}
