package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.tutorial.Parcours;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The three pauses that explain: when each is due, never two in a row, and what they say.
 */
class ExplicationTest
{
    @AfterEach
    void oublier()
    {
        Explication.fermee("", Long.MIN_VALUE / 2);
    }

    private static Parcours.Etat etat(final Set<String> actions, final Set<String> payes)
    {
        return new Parcours.Etat(Map.of(), actions, Set.of(), payes, Set.of(), false, false);
    }

    @Test
    void eachIsDueAfterItsOwnGesture()
    {
        assertFalse(Explication.MINE.due(Parcours.Etat.VIDE, Crate.BLE));
        assertTrue(Explication.MINE.due(etat(Set.of(Parcours.FILONS), Set.of()), null));
        assertFalse(Explication.CAISSES.due(etat(Set.of(Parcours.FILONS), Set.of()), Crate.BLE));
        assertTrue(Explication.CAISSES.due(etat(Set.of(Parcours.RECOLTE), Set.of()), Crate.BLE));
        assertFalse(Explication.CAISSES.due(etat(Set.of(Parcours.RECOLTE), Set.of()), null), "jamais une caisse inventée");
        // Nothing after the town hall's own level 2
        assertFalse(Explication.AMELIORER.due(etat(Set.of(), Set.of(Parcours.NIVEAU2)), Crate.BLE));
        assertTrue(Explication.AMELIORER.due(etat(Set.of(), Set.of(Parcours.AMELIORER)), Crate.BLE));
    }

    @Test
    void neverTwoInARow()
    {
        final List<String> toutes = List.of(Explication.MINE.id(), Explication.CAISSES.id(), Explication.AMELIORER.id(), Visite.ID);
        for (final String fermee : toutes)
        {
            Explication.fermee(fermee, 1000);
            for (final String autre : toutes)
            {
                // The one a blow cut comes back without waiting for itself
                assertEquals(!autre.equals(fermee), Explication.tropTot(autre, 1000 + Explication.ECART - 1), fermee + " puis " + autre);
                assertFalse(Explication.tropTot(autre, 1000 + Explication.ECART), fermee + " puis " + autre);
            }
        }
        // Back in the world: all of them wait
        Explication.fermee("", 1000);
        toutes.forEach(id -> assertTrue(Explication.tropTot(id, 2000), id));
    }

    @Test
    void theServerKeepsTheirIds()
    {
        for (final Explication each : Explication.values())
        {
            assertTrue(each.id().matches("[a-z0-9_.:-]{1,64}"), each.id());
            assertEquals(each.nombre(), each.textes(Crate.BLE).size(), each.id());
        }
    }

    @Test
    void theCrateIsTheTowns()
    {
        for (final Crate crate : Crate.values())
        {
            assertEquals("Ta ville produit des " + crate.pluralName() + " !", Explication.CAISSES.textes(crate).get(0).replace('\u00A0', ' '));
        }
    }

    /** Whatever the region, the light goes on without stepping back, slows down, and stops on the town's crate. */
    @Test
    void theLightStopsOnTheTownsCrate()
    {
        for (int cible = 0; cible < 5; cible++)
        {
            int avant = Explication.allumee(0, cible, 5);
            assertEquals(0, avant);
            long depuis = 0;
            long premiere = 0;
            long derniere = 0;
            for (long t = 1; t <= Explication.TOUR_MS; t++)
            {
                final int ici = Explication.allumee(t, cible, 5);
                if (ici != avant)
                {
                    assertEquals((avant + 1) % 5, ici, "à " + t + " ms");
                    premiere = premiere == 0 ? t - depuis : premiere;
                    derniere = t - depuis;
                    depuis = t;
                    avant = ici;
                }
            }
            assertTrue(derniere > 4 * premiere, "elle ralentit : " + premiere + " puis " + derniere);
            assertEquals(cible, Explication.allumee(Explication.TOUR_MS, cible, 5));
            assertEquals(cible, Explication.allumee(Explication.TOUR_MS * 10, cible, 5));
        }
    }

    @Test
    void levelsShownAroundTheTownHalls()
    {
        assertEquals(1, Explication.premierNiveau(1));
        assertEquals(1, Explication.premierNiveau(2));
        assertEquals(2, Explication.premierNiveau(3));
        assertEquals(3, Explication.premierNiveau(4));
        assertEquals(3, Explication.premierNiveau(5));
    }
}
