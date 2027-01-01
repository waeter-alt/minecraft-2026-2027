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
        assertFalse(Explication.GUERRE.due(etat(Set.of(Parcours.REPOUSSE), Set.of(Parcours.DEFENSE)), null), "personne en route");
        final Parcours.Etat marche = etat(Set.of(Parcours.REPOUSSE, Parcours.ATTAQUE), Set.of(Parcours.DEFENSE));
        assertTrue(Explication.GUERRE.due(marche, null));
        assertFalse(Explication.GUERRE.abandonnee(marche, null, true), "l'acte de la guerre est le sien");
        for (final Parcours.Etat fini : List.of(PRISE, etat(Set.of(Parcours.ATTAQUE), Set.of(Parcours.VENGEANCE))))
        {
            assertFalse(Explication.GUERRE.due(fini, null));
            assertTrue(Explication.GUERRE.abandonnee(fini, null, false), "elle ne ressort plus");
        }
    }

    private static final Parcours.Etat PRISE = etat(Set.of(Parcours.REPOUSSE, Parcours.ATTAQUE, Parcours.CONQUETE), Set.of());

    /** What a war brings in: between his defence and his attack, at once whatever closed before, and the next task waits for it. */
    @Test
    void theSpoilsAreShownBeforeTheAttack()
    {
        final Explication butin = Explication.BUTIN;
        assertFalse(butin.due(etat(Set.of(), Set.of()), null), "la rivale n'a pas encore attaqué");
        final Parcours.Etat repousse = etat(Set.of(Parcours.REPOUSSE), Set.of(Parcours.DEFENSE));
        assertTrue(butin.due(repousse, null));
        assertFalse(Explication.GUERRE.due(repousse, null));
        final Parcours.Etat marche = etat(Set.of(Parcours.REPOUSSE, Parcours.ATTAQUE), Set.of(Parcours.DEFENSE));
        assertFalse(butin.due(marche, null), "il attaque déjà");
        assertFalse(butin.abandonnee(marche, null, true), "attaque manquée : elle peut encore servir");
        assertTrue(butin.abandonnee(PRISE, null, true));
        assertTrue(butin.lisible(marche, null, false) && butin.lisible(PRISE, null, false));
        Explication.fermee(Explication.DEPOT.id(), 1000);
        assertFalse(butin.retenue(Parcours.byId(Parcours.VENGEANCE), 1001));
        assertEquals(List.of("Pille la ville ennemie !"), butin.annonce(null, ""));
        assertEquals(List.of(List.of("Chaque bâtiment", "détruit en rapporte."), List.of("Détruis son dépôt", "pour les prendre."), List.of("Gagne la guerre", "pour en recevoir.")),
          Explication.gains(true, 300, 6));
        assertEquals(List.of("Gagne la guerre", "pour en recevoir."), Explication.gains(false, 300, 6).get(1), "pas de dépôt à détruire");
        assertEquals(List.of(List.of("Chaque bâtiment", "détruit en rapporte."), List.of("Tu les as", "déjà prises."), List.of("Gagne la guerre", "pour en recevoir.")),
          Explication.gains(false, 240, 0), "ses caisses déjà prises");
        assertEquals(List.of("Tu les as", "déjà prises."), Explication.gains(false, 0, 0).get(0), "ses couronnes déjà prises");
    }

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
          Set.of(Parcours.FILONS, Parcours.RECOLTE, Parcours.REPOUSSE, Parcours.ATTAQUE, Parcours.CONQUETE), Set.of(),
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
        // The three the war never takes away
        assertTrue(Explication.reste(vus::contains));
        COMMERCE.forEach(each -> assertTrue(vus.add(each.id()), each.id()));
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
            assertEquals(!each.page() ? 0 : each == Explication.BUTIN || each == Explication.CARAVANES || each == Explication.CUISINE ? 1 : 2, each.annonce(Crate.BLE, "Grisemont").size(), each.id());
        }
    }

    // --- The relay, the caravans, the kitchen ---

    private static final List<Explication> COMMERCE = List.of(Explication.RELAIS, Explication.CARAVANES, Explication.CUISINE);

    private static Parcours.Etat commerce(final int relais, final int cuisine, final Set<String> actions)
    {
        return new Parcours.Etat(Map.of("relais_commercial", List.of(relais), "kitchen", List.of(cuisine)), actions, Set.of(), Set.of(), Set.of(), false, false);
    }

    private static final Parcours.Etat TOUT = commerce(1, 1, Set.of(Parcours.CARAVANE));

    @Test
    void theCommerceIsDueAsSoonAsItStands()
    {
        COMMERCE.forEach(each -> assertFalse(each.due(Parcours.Etat.VIDE, null), each.id()));
        COMMERCE.forEach(each -> assertFalse(each.due(commerce(0, 0, Set.of()), null), each.id() + " : le chantier monte"));
        COMMERCE.forEach(each -> assertTrue(each.due(TOUT, null), each.id()));
        assertTrue(Explication.RELAIS.due(commerce(1, 0, Set.of()), null));
        assertFalse(Explication.CARAVANES.due(commerce(3, 3, Set.of(Parcours.ROUTE)), null), "aucune caravane partie");
        assertTrue(Explication.CUISINE.due(commerce(0, 2, Set.of()), null));
        assertFalse(Explication.RELAIS.lisible(commerce(0, 0, Set.of()), null, false), "relais démoli avant d'avoir rien lu");
        assertTrue(Explication.RELAIS.lisible(commerce(0, 0, Set.of()), null, true), "relais démoli, page lue");
    }

    /** No gap after another pause, no wait for the war act, never given up. */
    @Test
    void theCommerceNeitherWaitsNorIsLost()
    {
        Explication.fermee(Explication.DEPOT.id(), 1000);
        for (final Explication each : COMMERCE)
        {
            assertFalse(each.retenue(Parcours.byId(Parcours.CAISSES), 1001), each.id());
            assertFalse(each.retenue(Parcours.byId(Parcours.DEFENSE), 1001), each.id());
            assertFalse(each.retenue(Parcours.byId(Parcours.VENGEANCE), 1001), each.id());
            assertFalse(each.abandonnee(TOUT, null, true), each.id());
            assertFalse(each.abandonnee(PRISE, null, true), each.id());
        }
    }

    /** The moment as {@code ExplicationScreen.moment} reads it, for one of the three. */
    private static Visite.Moment moment(final Explication quoi, final Set<String> vus, final Parcours.Objectif suivi, final boolean ecran, final boolean assaut,
      final boolean combat)
    {
        return new Visite.Moment(true, vus.contains(quoi.id()), quoi.due(TOUT, null), true, ecran, false, false, assaut, combat, false, quoi.retenue(suivi, 1001));
    }

    private static boolean ouvre(final Visite visite, final Visite.Moment moment)
    {
        for (int i = 0; i < Visite.CALME; i++)
        {
            if (visite.tick(moment))
            {
                return true;
            }
        }
        return false;
    }

    @Test
    void theCommerceOpensOnceInTheWarActButNotInTheFight()
    {
        final Parcours.Objectif guerre = Parcours.byId(Parcours.VENGEANCE);
        Explication.fermee(Explication.GUERRE.id(), 1000);
        for (final Explication each : COMMERCE)
        {
            final Visite visite = new Visite(each.nombre());
            assertFalse(ouvre(visite, moment(each, Set.of(), guerre, false, true, false)), each.id() + " : assaut");
            assertFalse(ouvre(visite, moment(each, Set.of(), guerre, false, false, true)), each.id() + " : combat");
            assertFalse(ouvre(visite, moment(each, Set.of(), guerre, true, false, false)), each.id() + " : vue de construction");
            assertTrue(ouvre(visite, moment(each, Set.of(), guerre, false, false, false)), each.id() + " : au calme, pendant l'acte");
            // Back in the world: the server remembers it, or does not
            assertFalse(ouvre(new Visite(each.nombre()), moment(each, Set.of(each.id()), guerre, false, false, false)), each.id() + " : vue, reconnexion");
            assertTrue(ouvre(new Visite(each.nombre()), moment(each, Set.of(), guerre, false, false, false)), each.id() + " : pas vue, reconnexion");
        }
    }

    /** Over the relay's window for the sender only, while it is open, out of danger, in the five seconds. */
    @Test
    void theCaravansOpenOverTheSendersRelay()
    {
        final Explication quoi = Explication.CARAVANES;
        final Visite.Moment fenetre = moment(quoi, Set.of(), null, true, false, false);
        assertTrue(Explication.surLeRelais(fenetre, 10_000, 10_400, true));
        assertFalse(Explication.surLeRelais(fenetre, 0, 400, true), "un autre membre, dans son relais");
        assertFalse(Explication.surLeRelais(fenetre, 10_000, 10_400, false), "fenêtre fermée entre-temps");
        assertFalse(Explication.surLeRelais(fenetre, 10_000, 10_000 + Explication.ENVOI_MS, true), "trop tard");
        assertFalse(Explication.surLeRelais(moment(quoi, Set.of(), null, true, true, false), 10_000, 10_400, true), "assaut");
        assertFalse(Explication.surLeRelais(moment(quoi, Set.of(), null, true, false, true), 10_000, 10_400, true), "combat");
        assertFalse(Explication.surLeRelais(moment(quoi, Set.of(quoi.id()), null, true, false, false), 10_000, 10_400, true), "déjà vue");
        final Visite.Moment avant = new Visite.Moment(true, false, quoi.due(commerce(1, 0, Set.of()), null), true, true, false, false, false, false, false, false);
        assertFalse(Explication.surLeRelais(avant, 10_000, 10_400, true), "la caravane n'est pas encore partie");
        // The other member reads it at the next quiet moment
        assertTrue(ouvre(new Visite(1), moment(quoi, Set.of(), null, false, false, false)));
    }

    @Test
    void theCommerceSaysWhatDuncanApproved()
    {
        assertEquals(List.of("Ton relais envoie", "des caravanes !"), Explication.RELAIS.annonce(null, ""));
        final List<List<String>> relais = List.of(List.of("**Échange** tes caisses", "avec les villes alliées."),
          List.of("**Achète et vends** à l'Empire,", "même loin de la cité."), List.of("Commence par ouvrir", "la route impériale."));
        assertEquals(relais, Explication.RELAIS.blocs(false));
        assertEquals(relais.subList(0, 2), Explication.RELAIS.blocs(true), "route déjà ouverte");
        assertEquals(List.of("Ta caravane est en route !"), Explication.CARAVANES.annonce(null, ""));
        assertEquals(List.of(List.of("Si tu es en guerre contre un joueur,", "il peut la **piller**."), List.of("**Accompagne-la** pour la défendre."),
          List.of("**Pille** aussi les siennes !")), Explication.CARAVANES.blocs(false));
        assertEquals("Si tu es en guerre contre un joueur, il peut la piller.", String.join(" ", Explication.CARAVANES.blocs(true).get(0)).replace("**", ""));
        assertEquals(List.of("Ta cuisine prépare de vrais plats !"), Explication.CUISINE.annonce(null, ""));
        assertEquals(List.of(List.of("**Choisis** les plats à cuisiner", "avec les réserves de l'entrepôt."),
          List.of("Ils s'ajoutent **tout seuls**", "au menu du restaurant."), List.of("Des repas **variés** rendent", "tes habitants plus heureux.")),
          Explication.CUISINE.blocs(false));
        assertEquals(List.of("Compris", "Compris", "Choisir un plat"), COMMERCE.stream().map(Explication::bouton).toList());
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
