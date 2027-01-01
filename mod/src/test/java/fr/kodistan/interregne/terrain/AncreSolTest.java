package fr.kodistan.interregne.terrain;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AncreSolTest
{
    @Test
    void lesPlansSansRepereOntLeurVraieHauteurATousLesNiveaux()
    {
        final Map<String, Integer> lues = AncreSol.lire();
        for (int n = 1; n <= 5; n++)
        {
            assertEquals(2, lues.get(AncreSol.cle("Medieval Spruce", Path.of("x", "medievalspruce", "fundamentals"), "townhall" + n)));
            assertEquals(3, lues.get(AncreSol.cle("Medieval Spruce", Path.of("fundamentals"), "hospital" + n + ".blueprint")));
        }
        // Rangée du bas laissée au terrain : sans correction, le marché flottait un bloc au-dessus de l'herbe
        assertEquals(0, lues.get(AncreSol.cle("Fortress", Path.of("decorations", "misc"), "market.blueprint")));
        assertNull(lues.get(AncreSol.cle("Medieval Spruce", Path.of("fundamentals"), "altlumberjack1")), "un plan juste n'est pas corrigé");
    }
}
