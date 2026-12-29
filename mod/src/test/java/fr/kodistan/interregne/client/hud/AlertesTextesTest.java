package fr.kodistan.interregne.client.hud;

import fr.kodistan.interregne.colony.AlerteGenre;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AlertesTextesTest
{
    /** Word for word the validated mock-up. */
    @Test
    void laMaquette()
    {
        assertEquals("Un habitant est malade !", AlertesTextes.titre(AlerteGenre.MALADE, 1));
        assertEquals("Deux habitants ont faim !", AlertesTextes.titre(AlerteGenre.FAIM, 2));
        assertEquals("Un ouvrier attend un outil !", AlertesTextes.titre(AlerteGenre.OUTIL, 1));
        assertEquals("Appuie sur", AlertesTextes.AVANT_TOUCHE);
        assertEquals("pour le soigner.", AlertesTextes.apresTouche(AlerteGenre.MALADE, 1));
        assertEquals("pour les nourrir.", AlertesTextes.apresTouche(AlerteGenre.FAIM, 2));
        assertEquals("pour le livrer.", AlertesTextes.apresTouche(AlerteGenre.OUTIL, 1));
    }

    @Test
    void lesAutresNombres()
    {
        assertEquals("Dix habitants sont malades !", AlertesTextes.titre(AlerteGenre.MALADE, 10));
        assertEquals("11 habitants sont malades !", AlertesTextes.titre(AlerteGenre.MALADE, 11));
        assertEquals("Un habitant a faim !", AlertesTextes.titre(AlerteGenre.FAIM, 1));
        assertEquals("Trois ouvriers attendent un outil !", AlertesTextes.titre(AlerteGenre.OUTIL, 3));
        assertEquals("pour les livrer.", AlertesTextes.apresTouche(AlerteGenre.OUTIL, 3));
    }

    @Test
    void laPastille()
    {
        assertEquals("1", AlertesTextes.pastille(1));
        assertEquals("9", AlertesTextes.pastille(9));
        assertEquals("9+", AlertesTextes.pastille(12));
    }
}
