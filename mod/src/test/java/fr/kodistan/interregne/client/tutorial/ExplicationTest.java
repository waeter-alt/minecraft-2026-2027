package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.tutorial.Parcours;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pauses that explain: when each is due, which wait for one another, which the war overtakes, and what they say.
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
        assertFalse(Explication.DEPOT.due(depot(), Crate.BLE), "pas encore posé");
        assertFalse(Explication.DEPOT.due(depot(0), Crate.BLE), "le chantier monte");
        assertTrue(Explication.DEPOT.due(depot(1), Crate.BLE), "dès qu'il est construit, avant toute récolte");
        assertFalse(Explication.DEPOT.due(depot(1), null), "jamais une caisse inventée");
        // Nothing after the town hall's own level 2
        assertFalse(Explication.AMELIORER.due(etat(Set.of(), Set.of(Parcours.NIVEAU2)), Crate.BLE));
        assertTrue(Explication.AMELIORER.due(etat(Set.of(), Set.of(Parcours.AMELIORER)), Crate.BLE));
    }

    private static Parcours.Etat depot(final Integer... niveaux)
    {
        return new Parcours.Etat(Map.of("depot_regional", List.of(niveaux)), Set.of(), Set.of(), Set.of(), Set.of(), false, false);
    }

    /** From the troops' departure to the town hall taken, in the player's own attack only. */
    @Test
    void theWarIsDueBetweenTheDepartureAndTheVictory()
    {
        assertFalse(Explication.GUERRE.due(etat(Set.of(), Set.of()), null), "sa ville attaquée : il défend");
        assertFalse(Explication.GUERRE.due(etat(Set.of(Parcours.REPOUSSE, Parcours.GUERRE), Set.of(Parcours.DEFENSE)), null), "déclarée, personne en route");
        final Parcours.Etat marche = etat(Set.of(Parcours.REPOUSSE, Parcours.GUERRE, Parcours.ASSAUT), Set.of(Parcours.DEFENSE));
        assertTrue(Explication.GUERRE.due(marche, null));
        assertFalse(Explication.GUERRE.abandonnee(marche, null, true), "l'acte de la guerre est le sien");
        for (final Parcours.Etat fini : List.of(PRISE, etat(Set.of(Parcours.ASSAUT), Set.of(Parcours.VENGEANCE))))
        {
            assertFalse(Explication.GUERRE.due(fini, null));
            assertTrue(Explication.GUERRE.abandonnee(fini, null, false), "elle ne ressort plus");
        }
    }

    private static final Parcours.Etat PRISE = etat(Set.of(Parcours.REPOUSSE, Parcours.GUERRE, Parcours.ASSAUT, Parcours.CONQUETE), Set.of());

    @Test
    void theWarOvertakesTheOthers()
    {
        final Parcours.Etat tout = new Parcours.Etat(Map.of("depot_regional", List.of(1)), Set.of(Parcours.FILONS, Parcours.RECOLTE), Set.of(),
          Set.of(Parcours.AMELIORER, Parcours.CAISSES), Set.of(), false, false);
        for (final Explication each : List.of(Explication.MINE, Explication.DEPOT, Explication.AMELIORER))
        {
            assertFalse(each.abandonnee(tout, Crate.BLE, false), each.id() + " attend, sans guerre");
            assertTrue(each.abandonnee(tout, Crate.BLE, true), each.id());
            assertFalse(each.abandonnee(Parcours.Etat.VIDE, Crate.BLE, true), each.id() + " : rien à abandonner avant l'heure");
        }
    }

    /** The war won, all given up: nothing left to come, so nothing left to watch for. */
    @Test
    void nothingIsLeftAfterTheWar()
    {
        final Parcours.Etat apres = new Parcours.Etat(Map.of("depot_regional", List.of(1)),
          Set.of(Parcours.FILONS, Parcours.RECOLTE, Parcours.REPOUSSE, Parcours.GUERRE, Parcours.ASSAUT, Parcours.CONQUETE), Set.of(),
          Set.of(Parcours.AMELIORER, Parcours.CAISSES, Parcours.VENGEANCE), Set.of(), false, false);
        final Set<String> vus = new HashSet<>();
        assertTrue(Explication.reste(vus::contains));
        for (final Explication each : Explication.values())
        {
            if (each.abandonnee(apres, Crate.BLE, true))
            {
                vus.add(each.id());
            }
        }
        assertFalse(Explication.reste(vus::contains));
        for (final Explication each : Explication.values())
        {
            assertTrue(each.lisible(apres, Crate.BLE, true), each.id());
        }
    }

    /** On the « Tutoriel » page: from its moment on, never opened included, and still there once it is over. */
    @Test
    void readableOnceItsMomentHasCome()
    {
        for (final Explication each : Explication.values())
        {
            assertFalse(each.lisible(Parcours.Etat.VIDE, Crate.BLE, false), each.id());
        }
        assertTrue(Explication.GUERRE.lisible(PRISE, null, false), "après la prise, jamais ouverte");
        assertTrue(Explication.GUERRE.lisible(etat(Set.of(Parcours.REPOUSSE), Set.of()), null, true), "vue, puis l'assaut manqué est à refaire");
        assertTrue(Explication.DEPOT.lisible(depot(1), Crate.BLE, false));
        assertTrue(Explication.DEPOT.lisible(etat(Set.of(), Set.of(Parcours.CAISSES)), Crate.BLE, false), "dépôt tombé depuis");
        assertFalse(Explication.DEPOT.lisible(depot(1), null, true), "sans région, rien à montrer");
    }

    /** What holds each one back: the war's page opens in the middle of its act, the depot's as soon as it is built. */
    @Test
    void theDepotAndTheWarDoNotWait()
    {
        final Parcours.Objectif paix = Parcours.byId(Parcours.CAISSES);
        final Parcours.Objectif guerre = Parcours.byId(Parcours.VENGEANCE);
        Explication.fermee(Visite.ID, 1000);
        assertFalse(Explication.DEPOT.retenue(paix, 1001));
        assertTrue(Explication.MINE.retenue(paix, 1001));
        assertTrue(Explication.AMELIORER.retenue(paix, 1001));
        assertFalse(Explication.MINE.retenue(paix, 1000 + Explication.ECART));
        assertFalse(Explication.GUERRE.retenue(guerre, 1001));
        for (final Explication each : List.of(Explication.MINE, Explication.DEPOT, Explication.AMELIORER))
        {
            assertTrue(each.retenue(guerre, 1000 + Explication.ECART), each.id());
        }
    }

    @Test
    void theGapBetweenTwo()
    {
        final List<String> toutes = List.of(Explication.MINE.id(), Explication.DEPOT.id(), Explication.AMELIORER.id(), Visite.ID);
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
            assertEquals(each.page() ? 0 : each.nombre(), each.textes().size(), each.id());
            assertEquals(each.page() ? 2 : 0, each.annonce(Crate.BLE, "Grisemont").size(), each.id());
        }
    }

    @Test
    void theCrateIsTheTowns()
    {
        for (final Crate crate : Crate.values())
        {
            assertEquals(List.of("Ton dépôt produit", "des " + crate.pluralName() + " !"), Explication.DEPOT.annonce(crate, ""));
        }
    }

    @Test
    void theWarNamesTheTownToTake()
    {
        assertEquals(List.of("Prends l'hôtel de ville", "de Grisemont !"), Explication.GUERRE.annonce(null, "Grisemont"));
        assertEquals("ennemi !", Explication.GUERRE.annonce(null, "").get(1));
        assertEquals("d'Aubrac", Explication.de("Aubrac"));
        assertEquals("d'Épinal", Explication.de("Épinal"));
        assertEquals("d'Yvoire", Explication.de("Yvoire"));
        assertEquals("de Hautmont", Explication.de("Hautmont"));
        assertEquals("de Corbière", Explication.de("Corbière"));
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
