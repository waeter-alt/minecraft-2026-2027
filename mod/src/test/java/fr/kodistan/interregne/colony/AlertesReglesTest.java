package fr.kodistan.interregne.colony;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AlertesReglesTest
{
    private final AlertesRegles regles = new AlertesRegles();

    private List<AlertesRegles.Annonce> passer(final long now, final AlerteGenre genre, final String... cles)
    {
        return regles.passer(now, Map.of(genre, Set.of(cles)), false);
    }

    private static List<AlertesRegles.Annonce> une(final AlerteGenre genre, final int nombre)
    {
        return List.of(new AlertesRegles.Annonce(genre, nombre));
    }

    @Test
    void unProblemeUneAnnonce()
    {
        assertEquals(List.of(), passer(40, AlerteGenre.MALADE, "1"));
        assertEquals(une(AlerteGenre.MALADE, 1), passer(80, AlerteGenre.MALADE, "1"));
        for (long t = 120; t < 10_000; t += 40)
        {
            assertEquals(List.of(), passer(t, AlerteGenre.MALADE, "1"));
        }
    }

    @Test
    void ceQuiArriveEnsembleSeDitEnsemble()
    {
        passer(40, AlerteGenre.FAIM, "1");
        assertEquals(une(AlerteGenre.FAIM, 2), passer(80, AlerteGenre.FAIM, "1", "2"));
        assertEquals(List.of(), passer(120, AlerteGenre.FAIM, "1", "2", "3"));
        assertEquals(une(AlerteGenre.FAIM, 1), passer(160, AlerteGenre.FAIM, "1", "2", "3"), "only the new one");
    }

    @Test
    void laFaimQuiOscilleNeSeRepetePas()
    {
        passer(40, AlerteGenre.FAIM, "1");
        passer(80, AlerteGenre.FAIM, "1");
        passer(120, AlerteGenre.FAIM);
        passer(1240, AlerteGenre.FAIM, "1");
        assertEquals(List.of(), passer(1280, AlerteGenre.FAIM, "1"), "back within a minute: the same hunger");
        passer(2480, AlerteGenre.FAIM);
        passer(2520, AlerteGenre.FAIM);
        passer(2560, AlerteGenre.FAIM, "1");
        assertEquals(une(AlerteGenre.FAIM, 1), passer(2600, AlerteGenre.FAIM, "1"), "a minute without it: a new one");
    }

    @Test
    void rienPendantUnAssautPuisUneFois()
    {
        for (long t = 40; t <= 400; t += 40)
        {
            assertEquals(List.of(), regles.passer(t, Map.of(AlerteGenre.MALADE, Set.of("1", "2")), true));
        }
        // One was cured meanwhile
        assertEquals(une(AlerteGenre.MALADE, 1), passer(440, AlerteGenre.MALADE, "2"));
        assertEquals(List.of(), passer(480, AlerteGenre.MALADE, "2"));
    }

    @Test
    void unOutilRegleAussitotNeSeDitPas()
    {
        for (long t = 40; t <= 120; t += 40)
        {
            assertEquals(List.of(), passer(t, AlerteGenre.OUTIL, "hutte/a"));
        }
        passer(160, AlerteGenre.OUTIL);
        assertEquals(List.of(), passer(200, AlerteGenre.OUTIL, "hutte/a"), "the wait starts over");
        assertEquals(List.of(), passer(280, AlerteGenre.OUTIL, "hutte/a"));
        assertEquals(une(AlerteGenre.OUTIL, 1), passer(320, AlerteGenre.OUTIL, "hutte/a"));
    }

    @Test
    void deuxOutilsDuMemeOuvrierFontUnOuvrier()
    {
        passer(40, AlerteGenre.OUTIL, "hutte/a", "hutte/b", "autre/c");
        assertEquals(une(AlerteGenre.OUTIL, 2), passer(160, AlerteGenre.OUTIL, "hutte/a", "hutte/b", "autre/c"));
    }
}
