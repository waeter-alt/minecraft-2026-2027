package fr.kodistan.interregne.tutorial;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pure rules of the objectives (conception tuto-refonte, sections 2 and 8): free order, open objectives, the objective
 * followed, early ones, windows per player, waiver when a building is gone, speed.
 */
class ParcoursTest
{
    /** A town being built in a test, and one player's side. */
    private static final class Ville
    {
        final Map<String, List<Integer>> batiments = new HashMap<>();
        final Set<String> actions = new HashSet<>();
        final Set<String> ouverts = new HashSet<>();
        final Set<String> payes = new HashSet<>();

        Ville batir(final String type, final int level)
        {
            batiments.computeIfAbsent(type, k -> new ArrayList<>()).add(level);
            return this;
        }

        /** What is left of act 2 once the warehouse is done, level 2 aside. */
        Ville acte2()
        {
            for (int i = 0; i < Parcours.HABITATIONS; i++)
            {
                batir("residence", 1);
            }
            return agir(Parcours.INVITATION).agir(Parcours.TERRASSEMENT).agir(Parcours.CHEMIN).batir("banque_regionale", 1).batir("mine_couronnes", 1)
              .agir(Parcours.FILONS).batir("chickenherder", 1).batir("cook", 1);
        }

        Ville ameliorer(final String type, final int level)
        {
            batiments.put(type, new ArrayList<>(List.of(level)));
            return this;
        }

        Ville ouvrir(final String type)
        {
            ouverts.add(type);
            return this;
        }

        Ville agir(final String action)
        {
            actions.add(action);
            return this;
        }

        /** The road to the Empire and the three trades of the Relais. */
        Ville commercer()
        {
            return agir(Parcours.ROUTE).agir(Parcours.ACHAT_CAISSE).agir(Parcours.VENTE_CAISSE).agir(Parcours.VENTE_OBJET);
        }

        Parcours.Etat etat()
        {
            return new Parcours.Etat(batiments, actions, ouverts, payes, Set.of(), false, false);
        }

        /** Pays what is due, as the server does. */
        List<String> payer()
        {
            final List<String> paid = new ArrayList<>();
            for (final Parcours.Objectif objectif : Parcours.aPayer(etat()))
            {
                payes.add(objectif.id());
                paid.add(objectif.id());
            }
            return paid;
        }

        Ville fondee()
        {
            batir("townhall", 1).payer();
            ouvrir("townhall").payer();
            batir("warehouse", 1).ouvrir("warehouse").payer();
            return this;
        }
    }

    private static Parcours.Objectif o(final String id)
    {
        final Parcours.Objectif objectif = Parcours.byId(id);
        assertNotNull(objectif, id);
        return objectif;
    }

    private static List<String> ids(final List<Parcours.Objectif> objectifs)
    {
        return objectifs.stream().map(Parcours.Objectif::id).toList();
    }

    @Test
    void table()
    {
        assertEquals(List.of("fonder", "diriger", "stock", "binome", "loger", "terraformation", "chemins", "or", "nourrir", "niveau2", "carte", "ameliorer", "doleances", "garnison", "murailles", "caisses",
          "decoration", "defense", "vengeance", "fin",
          "relais", "route_imperiale", "achat_caisse", "vente_caisse", "vente_objet", "cuisine", "ferme", "bucheron", "tour_de_garde", "taverne"), ids(Parcours.objectifs()));
        for (final Parcours.Objectif objectif : Parcours.objectifs())
        {
            assertFalse(objectif.taches().isEmpty(), objectif.id());
            assertTrue(objectif.taches().size() <= 3, objectif.id());
            objectif.apres().forEach(id -> assertNotNull(Parcours.byId(id), objectif.id() + " après " + id));
            assertFalse(objectif.titre().toLowerCase().contains("colonie"), objectif.id());
            assertFalse(objectif.raison().toLowerCase().contains("colonie"), objectif.id());
        }
        assertEquals(Set.of("townhall", "warehouse", "carte"), Parcours.fenetres());
        assertEquals(Set.of("binome", "filons", "chemin", "terrassement", "soin", "recrutement", "muraille", "route", "recolte", "decoration", "repousse", "guerre", "assaut",
          "conquete", "fin", "achat_caisse", "vente_caisse", "vente_objet", "plat"), Parcours.actionsConnues());
        assertEquals(List.of("ameliorer", "doleances", "garnison", "murailles", "caisses", "decoration"), o("defense").apres());
        assertEquals(List.of("defense"), o("vengeance").apres());
        assertEquals(List.of("vengeance"), o("fin").apres());
        assertEquals(Parcours.Acte.GUERRE, o("defense").acte());
        assertEquals(Parcours.Acte.GUERRE, o("vengeance").acte());
    }

    @Test
    void newPlayerFollowsFonder()
    {
        final Parcours.Etat etat = Parcours.Etat.VIDE;
        assertEquals(List.of("fonder"), ids(Parcours.ouverts(etat)));
        assertEquals("fonder", Parcours.suivi(etat, null).id());
        assertEquals("townhall", Parcours.tache(Parcours.suivi(etat, null), etat).cle());
        assertEquals(Set.of("townhall"), Parcours.demandes(etat));
    }

    @Test
    void dirigerAndStockOpenTogether()
    {
        final Ville ville = new Ville().batir("townhall", 1);
        assertEquals(List.of("fonder"), ville.payer());
        assertEquals(List.of("diriger", "stock"), ids(Parcours.ouverts(ville.etat())));
        // Following the table first, then whichever the player moves
        assertEquals("diriger", Parcours.suivi(ville.etat(), null).id());
        assertEquals("stock", Parcours.suivi(ville.etat(), Parcours.STOCK).id());
    }

    @Test
    void dirigerIsPaidByTheFirstOpening()
    {
        final Ville ville = new Ville().batir("townhall", 1);
        ville.payer();
        assertFalse(ville.payer().contains("diriger"));
        ville.ouvrir("townhall");
        assertEquals(List.of("diriger"), ville.payer());
    }

    @Test
    void stockIsPaidWhenBuiltAndDoneWhenOpened()
    {
        final Ville ville = new Ville().batir("townhall", 1);
        ville.payer();
        ville.batir("warehouse", 1);
        assertEquals(List.of("stock"), ville.payer());
        assertFalse(Parcours.fait(o("stock"), ville.etat()));
        assertEquals("warehouse", Parcours.tache(o("stock"), ville.etat()).cle());
        assertEquals(Parcours.Tache.Type.OUVRIR, Parcours.tache(o("stock"), ville.etat()).type());
        ville.ouvrir("warehouse");
        assertTrue(Parcours.fait(o("stock"), ville.etat()));
    }

    @Test
    void theFourInAnyOrderThenNiveau2()
    {
        final Ville ville = new Ville().fondee();
        assertEquals(List.of("binome", "loger", "or", "nourrir", "niveau2", "ferme", "bucheron"), ids(Parcours.ouverts(ville.etat())));
        // The card proposes « binome » first, then « loger », « niveau2 » after the three
        assertEquals("binome", Parcours.suivi(ville.etat(), null).id());
        ville.agir(Parcours.INVITATION).payer();
        assertEquals("loger", Parcours.suivi(ville.etat(), null).id());
        // The town has what level 2 costs, but the path and the gold are still to do: the card stays on them (decision 9.6)
        assertEquals("loger", Parcours.suivi(ville.etat(), null, true).id());
        assertEquals("nourrir", Parcours.suivi(ville.etat(), Parcours.NOURRIR, true).id());
        // « caisses » done early still counts, without being open
        ville.batir("depot_regional", 1).agir(Parcours.RECOLTE);
        assertEquals(List.of("caisses"), ville.payer());
        assertFalse(Parcours.ouvert(o("caisses"), ville.etat()));
        ville.batir("chickenherder", 1).batir("cook", 1);
        assertEquals(List.of("nourrir"), ville.payer());
        ville.batir("banque_regionale", 1).batir("mine_couronnes", 1).agir(Parcours.FILONS);
        assertEquals(List.of("or"), ville.payer());
        for (int i = 0; i < Parcours.HABITATIONS; i++)
        {
            // Sites count: placed, not finished
            ville.batir("residence", 0);
        }
        assertEquals(List.of("loger"), ville.payer());
        assertEquals("terraformation", Parcours.suivi(ville.etat(), null).id());
        assertEquals("terraformation", Parcours.suivi(ville.etat(), null, true).id());
        ville.agir(Parcours.TERRASSEMENT).payer();
        // The path, right after, is not hidden by level 2 either
        assertEquals("chemins", Parcours.suivi(ville.etat(), null).id());
        assertEquals("chemins", Parcours.suivi(ville.etat(), null, true).id());
        ville.agir(Parcours.CHEMIN).payer();
        // Binôme, terraforming, path and gold done: level 2 leads
        assertEquals("niveau2", Parcours.suivi(ville.etat(), null, true).id());
        assertEquals("niveau2", Parcours.suivi(ville.etat(), null).id());
        ville.ameliorer("townhall", 2);
        assertEquals(List.of("niveau2"), ville.payer());
        assertEquals("carte", Parcours.suivi(ville.etat(), null).id());
        assertEquals(List.of("carte"), ville.ouvrir("carte").payer());
        assertEquals("ameliorer", Parcours.suivi(ville.etat(), null).id());
        ville.batir("residence", 2);
        assertEquals(List.of("ameliorer"), ville.payer());
        assertEquals("doleances", Parcours.suivi(ville.etat(), null).id());
    }

    /** « Améliore une habitation »: any building but the town hall does, and one upgraded before the step is followed counts. */
    @Test
    void anyBuildingUpgradedMeetsAmeliorer()
    {
        final Parcours.Tache tache = o("ameliorer").taches().get(0);
        assertTrue(Parcours.ameliorer(tache));
        assertFalse(Parcours.ameliorer(o("niveau2").taches().get(0)));
        final Ville ville = new Ville().fondee().acte2().ameliorer("townhall", 2).ouvrir("carte");
        ville.payer();
        assertFalse(Parcours.fait(o("ameliorer"), ville.etat()), "l'hôtel de ville ne compte pas");
        assertEquals("ameliorer", Parcours.suivi(ville.etat(), null).id());
        assertEquals("residence", Parcours.tache(o("ameliorer"), ville.etat()).cle());
        assertTrue(Parcours.isAccelerated(ville.etat(), "residence", 2));
        // The hen house instead of a habitation
        ville.batir("chickenherder", 2);
        assertEquals(List.of("ameliorer"), ville.payer());
        assertEquals("doleances", Parcours.suivi(ville.etat(), null).id());
        assertFalse(Parcours.isAccelerated(ville.etat(), "residence", 2), "une seule habitation accélérée");

        // Upgraded while act 2 still has something left on the card
        final Ville tot = new Ville().fondee().ameliorer("townhall", 2);
        tot.payer();
        assertEquals("loger", Parcours.suivi(tot.etat(), null).id());
        tot.batir("mine_couronnes", 2);
        assertEquals(List.of("ameliorer"), tot.payer());
        assertFalse(Parcours.ouvert(o("ameliorer"), tot.etat()));
    }

    /** The rival waits for the upgrade too; spent too many times what was topped up, it is let go instead of a dead end. */
    @Test
    void defenseWaitsForAmeliorerWhichIsNeverADeadEnd()
    {
        final Ville ville = new Ville().fondee().acte2().ameliorer("townhall", 2).ouvrir("carte").agir(Parcours.SOIN).batir("barracks", 1).batir("combatacademy", 1)
          .agir(Parcours.RECRUTEMENT).agir(Parcours.MURAILLE).batir("depot_regional", 1).agir(Parcours.RECOLTE).agir(Parcours.DECORE);
        ville.payer();
        assertFalse(Parcours.ouvert(o("defense"), ville.etat()));
        assertEquals("ameliorer", Parcours.suivi(ville.etat(), null).id());
        ville.agir(Parcours.AMELIORATION_LACHEE);
        assertEquals(List.of("ameliorer"), ville.payer());
        assertTrue(Parcours.ouvert(o("defense"), ville.etat()));
    }

    @Test
    void caissesAfterLevel2ThenTheEnd()
    {
        final Ville ville = new Ville().fondee().ameliorer("townhall", 2);
        ville.payer();
        assertTrue(Parcours.ouvert(o("caisses"), ville.etat()));
        assertEquals(Parcours.Acte.DEFENDRE, o("caisses").acte());
        // Level 2 bought early: act 2's leftovers stay on the card (G14)
        assertEquals("loger", Parcours.suivi(ville.etat(), null).id());
        ville.acte2().ouvrir("carte").payer();
        assertEquals("ameliorer", Parcours.suivi(ville.etat(), null).id());
        assertEquals(List.of("ameliorer"), ville.batir("residence", 2).payer());
        assertEquals("doleances", Parcours.suivi(ville.etat(), null).id());
        assertEquals(List.of("doleances"), ville.agir(Parcours.SOIN).payer());
        // garnison → murailles → caisses → decoration → fin
        assertEquals("garnison", Parcours.suivi(ville.etat(), null).id());
        ville.batir("barracks", 1).batir("combatacademy", 1).agir(Parcours.RECRUTEMENT).payer();
        assertEquals("murailles", Parcours.suivi(ville.etat(), null).id());
        assertEquals(List.of("murailles"), ville.agir(Parcours.MURAILLE).payer());
        assertEquals("caisses", Parcours.suivi(ville.etat(), null).id());
        assertFalse(Parcours.ouvert(o("fin"), ville.etat()), "la fin attend les caisses");
        ville.batir("depot_regional", 1).agir(Parcours.RECOLTE).payer();
        assertEquals("decoration", Parcours.suivi(ville.etat(), null).id());
        assertFalse(Parcours.ouvert(o("fin"), ville.etat()), "la fin attend la décoration");
        assertEquals(List.of("decoration"), ville.agir(Parcours.DECORE).payer());
        // Then the war act (tuto n°2): the rival's assault, then the revenge, before any optional one
        assertFalse(Parcours.ouvert(o("fin"), ville.etat()), "la fin attend la vengeance");
        assertEquals("defense", Parcours.suivi(ville.etat(), null).id());
        assertEquals(List.of("defense"), ville.agir(Parcours.REPOUSSE).payer());
        assertEquals("vengeance", Parcours.suivi(ville.etat(), null).id());
        assertEquals(Parcours.GUERRE, Parcours.tache(o("vengeance"), ville.etat()).cle());
        ville.agir(Parcours.GUERRE);
        assertEquals(Parcours.ASSAUT, Parcours.tache(o("vengeance"), ville.etat()).cle());
        ville.agir(Parcours.ASSAUT);
        assertEquals(Parcours.CONQUETE, Parcours.tache(o("vengeance"), ville.etat()).cle());
        assertEquals(List.of(), ville.payer());
        assertEquals(List.of("vengeance"), ville.agir(Parcours.CONQUETE).payer());
        // The victory ends the course at once, whatever was followed; the optional ones come after it (T7)
        assertEquals("fin", Parcours.suivi(ville.etat(), null).id());
        assertEquals("fin", Parcours.suivi(ville.etat(), "ferme").id());
        assertEquals(List.of("fin"), ville.agir(Parcours.LUE).payer());
        assertEquals("relais", Parcours.suivi(ville.etat(), null).id());
        ville.batir("relais_commercial", 1).payer();
        assertEquals("route_imperiale", Parcours.suivi(ville.etat(), null).id());
        assertEquals(List.of("route_imperiale"), ville.agir(Parcours.ROUTE).payer());
        assertEquals("achat_caisse", Parcours.suivi(ville.etat(), null).id());
        assertEquals(List.of("achat_caisse"), ville.agir(Parcours.ACHAT_CAISSE).payer());
        assertEquals("vente_caisse", Parcours.suivi(ville.etat(), null).id());
        assertEquals(List.of("vente_caisse"), ville.agir(Parcours.VENTE_CAISSE).payer());
        assertEquals("vente_objet", Parcours.suivi(ville.etat(), null).id());
        assertEquals(List.of("vente_objet"), ville.agir(Parcours.VENTE_OBJET).payer());
        assertEquals("ferme", Parcours.suivi(ville.etat(), null).id());
        ville.batir("farmer", 1).batir("lumberjack", 1).batir("guardtower", 1).batir("tavern", 1).payer();
        assertNull(Parcours.suivi(ville.etat(), null));
    }

    @Test
    void starsOfTheFollowedObjective()
    {
        final Ville ville = new Ville().fondee();
        assertEquals(Set.of("residence"), Parcours.demandes(ville.etat(), o("loger")));
        assertEquals(Set.of("banque_regionale", "mine_couronnes"), Parcours.demandes(ville.etat(), o("or")));
        assertTrue(Parcours.demandes(ville.etat(), null).isEmpty());
        assertTrue(Parcours.demandes(ville.etat()).containsAll(Set.of("residence", "cook", "banque_regionale")));
    }

    @Test
    void reachedEarlyIsPaid()
    {
        final Ville ville = new Ville().batir("townhall", 1).batir("cook", 1).batir("chickenherder", 1).batir("barracks", 1);
        // « nourrir » comes after « stock », but its buildings are there: paid at once
        assertEquals(List.of("fonder", "nourrir"), ville.payer());
        assertFalse(Parcours.ouvert(o("nourrir"), ville.etat()));
        assertTrue(Parcours.fait(o("nourrir"), ville.etat()));
        // Half of « garnison »: nothing yet
        assertFalse(ville.payes.contains("garnison"));
    }

    @Test
    void progressOfACount()
    {
        final Ville ville = new Ville().fondee().batir("residence", 1).batir("residence", 0);
        final Parcours.Tache maisons = o("loger").taches().get(0);
        assertEquals(2, Parcours.avancement(maisons, ville.etat()));
        assertEquals(5, maisons.nombre());
        assertTrue(Parcours.demandes(ville.etat()).contains("residence"));
        final Parcours.Etat avant = ville.etat();
        ville.batir("residence", 0);
        assertEquals(List.of("loger"), ids(Parcours.avances(avant, ville.etat())));
    }

    @Test
    void paidStaysDoneWhenDemolished()
    {
        final Ville ville = new Ville().fondee();
        for (int i = 0; i < Parcours.HABITATIONS; i++)
        {
            ville.batir("residence", 1);
        }
        ville.payer();
        ville.batiments.get("residence").remove(0);
        assertTrue(Parcours.fait(o("loger"), ville.etat()));
        assertTrue(Parcours.aPayer(ville.etat()).isEmpty());
    }

    @Test
    void openingIsWaivedWhenTheBuildingIsGone()
    {
        final Ville ville = new Ville().batir("townhall", 1);
        ville.payer();
        ville.ouvrir("townhall").payer();
        ville.batir("warehouse", 1).payer();
        assertFalse(Parcours.fait(o("stock"), ville.etat()));
        ville.batiments.remove("warehouse");
        assertTrue(Parcours.fait(o("stock"), ville.etat()));
        // Never waived before it was built
        final Ville neuve = new Ville().batir("townhall", 1);
        neuve.payer();
        assertFalse(Parcours.tacheFaite(o("stock").taches().get(1), neuve.etat()));
    }

    @Test
    void secondPlayerOnlyHasTheWindows()
    {
        final Ville ville = new Ville().fondee();
        final Parcours.Etat second = new Parcours.Etat(ville.batiments, ville.actions, Set.of(), ville.payes, Set.of(), false, false);
        assertEquals("diriger", Parcours.suivi(second, null).id());
        assertTrue(Parcours.fait(o("fonder"), second));
        assertFalse(Parcours.fait(o("diriger"), second));
        assertFalse(Parcours.fait(o("stock"), second));
        // What is paid for the town opens what follows for him too
        assertTrue(Parcours.ouvert(o("loger"), second));
        // Nothing to pay again for him
        assertTrue(Parcours.aPayer(second).isEmpty());
    }

    @Test
    void followedIsTheLastMovedWhileOpen()
    {
        final Ville ville = new Ville().fondee().batir("banque_regionale", 1);
        assertEquals("or", Parcours.suivi(ville.etat(), Parcours.OR).id());
        // A done one is never followed
        assertEquals("binome", Parcours.suivi(ville.etat(), Parcours.STOCK).id());
        assertEquals("binome", Parcours.suivi(ville.etat(), "inconnu").id());
    }

    @Test
    void endAndOptional()
    {
        final Ville ville = new Ville().fondee();
        for (int i = 0; i < Parcours.HABITATIONS; i++)
        {
            ville.batir("residence", 1);
        }
        ville.batir("residence", 2);
        ville.batir("banque_regionale", 1).batir("mine_couronnes", 1).agir(Parcours.FILONS).batir("chickenherder", 1).batir("cook", 1)
          .batir("depot_regional", 1).agir(Parcours.RECOLTE).ameliorer("townhall", 2).batir("barracks", 1).batir("combatacademy", 1)
          .agir(Parcours.RECRUTEMENT).agir(Parcours.SOIN).agir(Parcours.CHEMIN).agir(Parcours.TERRASSEMENT).agir(Parcours.MURAILLE)
          .agir(Parcours.DECORE);
        ville.payer();
        ville.agir(Parcours.REPOUSSE).payer();
        ville.agir(Parcours.GUERRE).agir(Parcours.ASSAUT).agir(Parcours.CONQUETE).payer();
        // No invitation sent: « binome » stays open, but the end does not wait for it
        assertFalse(ville.payes.contains(Parcours.BINOME));
        assertTrue(Parcours.ouvert(o("fin"), ville.etat()));
        assertEquals("fin", Parcours.suivi(ville.etat(), null).id());
        assertFalse(Parcours.termine(ville.payes));
        ville.agir(Parcours.LUE);
        assertEquals(List.of("fin"), ville.payer());
        assertTrue(Parcours.termine(ville.payes));
        assertEquals("relais", Parcours.suivi(ville.etat(), null).id());
        ville.agir(Parcours.INVITATION).payer();
        assertEquals("relais", Parcours.suivi(ville.etat(), null).id());
        ville.batir("farmer", 1).batir("lumberjack", 1).batir("guardtower", 1).batir("tavern", 1).batir("relais_commercial", 1).commercer().payer();
        assertNull(Parcours.suivi(ville.etat(), null));
    }

    /** The mock-up's « 1 / 6 »: once the warehouse is done, « binome » leads the six of « Passe ta ville au niveau 2 ». */
    @Test
    void binomeIsTheFirstOfSix()
    {
        assertEquals(List.of("stock", "binome", "loger", "terraformation", "chemins", "or", "nourrir", "niveau2"),
          Parcours.objectifs().stream().filter(x -> x.acte() == Parcours.Acte.NIVEAU_2).map(Parcours.Objectif::id).toList());
        assertEquals(List.of(Parcours.DIRIGER), o("binome").apres());
        assertEquals(Parcours.Tache.Type.ACTION, o("binome").taches().get(0).type());
        // Open once the town hall was opened, before the warehouse
        final Ville ville = new Ville().batir("townhall", 1);
        ville.payer();
        assertFalse(Parcours.ouvert(o("binome"), ville.etat()));
        ville.ouvrir("townhall").payer();
        assertTrue(Parcours.ouvert(o("binome"), ville.etat()));
        // An invitation (or « Je joue seul ») pays it, without a Couronne
        assertEquals(List.of("binome"), ville.agir(Parcours.INVITATION).payer());
        assertTrue(Parcours.fait(o("binome"), ville.etat()));
    }

    /** Wall and decoration open with level 2 only: their categories are unlocked at the town hall's level 2. */
    @Test
    void blockBObjectivesWaitForLevel2()
    {
        for (final String id : List.of(Parcours.MURAILLES, Parcours.DECORATION))
        {
            assertEquals(Parcours.Acte.DEFENDRE, o(id).acte(), id);
            assertEquals(List.of(Parcours.NIVEAU2), o(id).apres(), id);
        }
        final Ville ville = new Ville().fondee();
        assertFalse(Parcours.ouvert(o("murailles"), ville.etat()));
        // Done early, it is paid all the same
        assertEquals(List.of("murailles"), ville.agir(Parcours.MURAILLE).payer());
        ville.ameliorer("townhall", 2).payer();
        assertFalse(Parcours.ouvert(o("murailles"), ville.etat()));
        assertEquals("loger", Parcours.suivi(ville.etat(), null).id());
    }

    /** Told right after level 2, by each player, and out of the way once the rival attacks. */
    @Test
    void theMapComesRightAfterLevel2AndHoldsNothing()
    {
        final Ville ville = new Ville().fondee();
        assertFalse(Parcours.ouvert(o("carte"), ville.etat()));
        ville.ameliorer("townhall", 2).payer();
        assertTrue(Parcours.ouvert(o("carte"), ville.etat()));
        for (final Parcours.Objectif each : Parcours.objectifs())
        {
            assertFalse(each.apres().contains("carte"), each.id());
        }
        final List<String> ordre = Parcours.objectifs().stream().map(Parcours.Objectif::id).toList();
        assertEquals(ordre.indexOf("niveau2") + 1, ordre.indexOf("carte"));
        assertTrue(Parcours.fait(o("carte"), new Ville().fondee().ouvrir("carte").etat()));
        // Never opened: it does not stay in front of the war
        ville.acte2().batir("residence", 2).agir(Parcours.SOIN).batir("barracks", 1).batir("combatacademy", 1).agir(Parcours.RECRUTEMENT).agir(Parcours.MURAILLE)
          .batir("depot_regional", 1).agir(Parcours.RECOLTE).agir(Parcours.DECORE).payer();
        assertFalse(Parcours.fait(o("carte"), ville.etat()));
        assertFalse(Parcours.ouvert(o("carte"), ville.etat()));
        assertEquals("defense", Parcours.suivi(ville.etat(), null).id());
    }

    /** Walls, then the Relais, then the road to the Empire: none of the last two holds the end. */
    @Test
    void wallsThenRelaisThenImperialRoad()
    {
        assertEquals(List.of(Parcours.MURAILLES), o("relais").apres());
        assertEquals(List.of(Parcours.RELAIS), o("route_imperiale").apres());
        assertTrue(o("route_imperiale").facultatif());
        final Ville ville = new Ville().fondee().ameliorer("townhall", 2);
        ville.payer();
        assertFalse(Parcours.ouvert(o("relais"), ville.etat()));
        ville.agir(Parcours.MURAILLE).payer();
        assertTrue(Parcours.ouvert(o("relais"), ville.etat()));
        assertFalse(Parcours.ouvert(o("route_imperiale"), ville.etat()));
        ville.batir("relais_commercial", 1).payer();
        assertTrue(Parcours.ouvert(o("route_imperiale"), ville.etat()));
    }

    /** A Relais built early: the card stays on the trade once it has moved, save for a road the town cannot pay. */
    @Test
    void relaisTotLaCarteSuitLeCommerce()
    {
        final Ville ville = new Ville().fondee().ameliorer("townhall", 2).agir(Parcours.MURAILLE);
        ville.payer();
        assertNull(Parcours.suiteCommerce(o("relais"), ville.etat(), true), "pas encore bâti");
        ville.batir("relais_commercial", 1).payer();
        assertEquals("route_imperiale", Parcours.suiteCommerce(o("relais"), ville.etat(), true).id());
        assertNull(Parcours.suiteCommerce(o("relais"), ville.etat(), false), "le trésor ne peut pas payer la route");
        ville.agir(Parcours.ROUTE).payer();
        assertEquals("achat_caisse", Parcours.suiteCommerce(o("route_imperiale"), ville.etat(), false).id());
        ville.agir(Parcours.ACHAT_CAISSE).agir(Parcours.VENTE_CAISSE).payer();
        assertEquals("vente_objet", Parcours.suiteCommerce(o("vente_caisse"), ville.etat(), false).id());
        ville.agir(Parcours.VENTE_OBJET).payer();
        assertNull(Parcours.suiteCommerce(o("vente_objet"), ville.etat(), true));
        assertNull(Parcours.suiteCommerce(o("stock"), ville.etat(), true), "le reste du parcours garde ses règles");
    }

    @Test
    void laCuisineAttendLeNiveauQuiLaDebloque()
    {
        assertEquals(Parcours.NIVEAU_CUISINE, fr.kodistan.interregne.colony.BuildingUnlocks.levelOf("kitchen"));
        final Ville ville = new Ville().fondee().ameliorer("townhall", 2);
        ville.payer();
        assertFalse(Parcours.ouvert(o("cuisine"), ville.etat()));
        ville.ameliorer("townhall", 3);
        assertTrue(Parcours.ouvert(o("cuisine"), ville.etat()));
        assertEquals("kitchen", Parcours.tache(o("cuisine"), ville.etat()).cle());
        final java.util.List<String> ordre = Parcours.ouverts(ville.etat()).stream().map(Parcours.Objectif::id).toList();
        assertTrue(ordre.indexOf("cuisine") < ordre.indexOf("ferme"), "avant les autres facultatifs : " + ordre);
        ville.batir("kitchen", 1).payer();
        assertEquals(Parcours.PLAT, Parcours.tache(o("cuisine"), ville.etat()).cle());
        ville.agir(Parcours.PLAT);
        assertTrue(Parcours.fait(o("cuisine"), ville.etat()));
    }

    /** The end card read, the Relais built, the other optional ones left: the road to the Empire is followed. */
    private static Ville auRelais()
    {
        final Ville ville = new Ville().fondee().acte2().ameliorer("townhall", 2).batir("residence", 2).agir(Parcours.SOIN).batir("barracks", 1)
          .batir("combatacademy", 1).agir(Parcours.RECRUTEMENT).agir(Parcours.MURAILLE).batir("depot_regional", 1).agir(Parcours.RECOLTE).agir(Parcours.DECORE)
          .agir(Parcours.REPOUSSE).agir(Parcours.GUERRE).agir(Parcours.ASSAUT).agir(Parcours.CONQUETE).agir(Parcours.LUE).batir("relais_commercial", 1);
        ville.payer();
        assertEquals("route_imperiale", Parcours.suivi(ville.etat(), null).id());
        return ville;
    }

    /** Whatever makes the followed objective's next task done, as the player would. */
    private static void faire(final Ville ville, final Parcours.Tache tache)
    {
        switch (tache.type())
        {
            case OUVRIR -> ville.ouvrir(tache.cle());
            case ACTION -> ville.agir(tache.cle());
            case BATIR ->
            {
                if (tache.niveau() > 1)
                {
                    ville.batiments.get(tache.cle()).set(0, tache.niveau());
                }
                else
                {
                    ville.batir(tache.cle(), 1);
                }
            }
        }
    }

    /** Does what the card asks until it asks nothing; the objectives followed, in order. */
    private static List<String> derouler(final Ville ville)
    {
        final List<String> suivis = new ArrayList<>();
        for (int i = 0; i < 100; i++)
        {
            final Parcours.Objectif suivi = Parcours.suivi(ville.etat(), suivis.isEmpty() ? null : suivis.get(suivis.size() - 1));
            if (suivi == null)
            {
                return suivis;
            }
            if (!suivis.contains(suivi.id()))
            {
                suivis.add(suivi.id());
            }
            final Parcours.Tache tache = Parcours.tache(suivi, ville.etat());
            assertNotNull(tache, suivi.id() + " suivi sans rien à faire");
            faire(ville, tache);
            ville.payer();
        }
        throw new AssertionError("le parcours ne finit pas : " + suivis);
    }

    @Test
    void theWholeCourseTradeIncluded()
    {
        final Ville ville = new Ville();
        final List<String> attendus = new ArrayList<>(ids(Parcours.objectifs()));
        attendus.remove("cuisine");
        assertEquals(attendus, derouler(ville), "la cuisine est encore verrouillée");
        ville.ameliorer("townhall", 3);
        assertEquals(List.of("cuisine"), derouler(ville));
        assertTrue(Parcours.objectifs().stream().allMatch(x -> Parcours.fait(x, ville.etat())));
    }

    @Test
    void theWholeCourseWithoutAPossibleRoad()
    {
        final Ville ville = new Ville().agir(Parcours.ROUTE_IMPOSSIBLE);
        final List<String> attendus = new ArrayList<>(ids(Parcours.objectifs()));
        attendus.removeAll(List.of("route_imperiale", "achat_caisse", "vente_caisse", "vente_objet", "cuisine"));
        assertEquals(attendus, derouler(ville));
        assertTrue(Parcours.ouverts(ville.etat()).isEmpty(), "aucun objectif bloqué");
    }

    /** Buying, selling a crate, selling an item: each opens after the one before, one done early counts. */
    @Test
    void tradeStepsOneAfterTheOther()
    {
        assertEquals(List.of("route_imperiale"), o("achat_caisse").apres());
        assertEquals(List.of("achat_caisse"), o("vente_caisse").apres());
        assertEquals(List.of("vente_caisse"), o("vente_objet").apres());
        for (final String id : List.of("achat_caisse", "vente_caisse", "vente_objet"))
        {
            assertTrue(o(id).facultatif(), id);
            assertEquals(Parcours.Acte.DECOUVRIR, o(id).acte(), id);
            assertEquals(o(id).titre(), o(id).taches().get(0).texte(), id);
        }
        assertEquals("Achète une caisse", o("achat_caisse").titre());
        assertEquals("L'Empire t'offre la première.", o("achat_caisse").raison());
        assertEquals("Vends une caisse", o("vente_caisse").titre());
        assertEquals("", o("vente_caisse").raison());
        assertEquals("Vends un objet", o("vente_objet").titre());
        assertEquals("Choisis dans ton entrepôt.", o("vente_objet").raison());
        assertEquals("Relais commercial › Empire", Parcours.ou("achat_caisse"));
        assertEquals("Relais commercial › Empire", Parcours.ou("vente_caisse"));
        assertEquals("Relais commercial › Ventes", Parcours.ou("vente_objet"));
        assertNull(Parcours.ou("ferme"));

        final Ville ville = auRelais();
        assertFalse(Parcours.ouvert(o("achat_caisse"), ville.etat()));
        final Ville achete = auRelais();
        achete.agir(Parcours.ROUTE).payer();
        assertTrue(Parcours.ouvert(o("achat_caisse"), achete.etat()));
        assertFalse(Parcours.ouvert(o("vente_caisse"), achete.etat()));
        assertFalse(Parcours.ouvert(o("vente_objet"), achete.etat()));
        // Sold before the first purchase: paid, and never asked
        assertEquals(List.of("route_imperiale", "vente_caisse"), ville.agir(Parcours.ROUTE).agir(Parcours.VENTE_CAISSE).payer());
        assertEquals("achat_caisse", Parcours.suivi(ville.etat(), null).id());
        ville.agir(Parcours.ACHAT_CAISSE).payer();
        assertEquals("vente_objet", Parcours.suivi(ville.etat(), null).id());
        // The Relais demolished: what is done stays done, the step left stays open
        ville.batiments.remove("relais_commercial");
        assertTrue(Parcours.fait(o("achat_caisse"), ville.etat()));
        assertEquals("vente_objet", Parcours.suivi(ville.etat(), null).id());
    }

    /** No road possible: the step is skipped even when it moved last, saved with the town, and open again on a new attempt. */
    @Test
    void anImpossibleRoadIsSkippedThenOpenedAgain()
    {
        final Ville ville = auRelais();
        final TutorialData data = new TutorialData();
        final TutorialData.Colony entry = data.colony("ville", "0,64,0");
        ville.actions.forEach(a -> data.act(entry, a));
        assertTrue(data.act(entry, Parcours.ROUTE_IMPOSSIBLE));

        final TutorialData relu = TutorialData.load(data.save(new net.minecraft.nbt.CompoundTag(), null), null);
        final TutorialData.Colony town = relu.colony("ville", "0,64,0");
        assertTrue(town.actions().contains(Parcours.ROUTE_IMPOSSIBLE), "gardée après un redémarrage");
        ville.actions.clear();
        ville.actions.addAll(town.actions());
        assertFalse(Parcours.ouvert(o("route_imperiale"), ville.etat()));
        assertFalse(Parcours.fait(o("route_imperiale"), ville.etat()));
        assertFalse(Parcours.ouvert(o("achat_caisse"), ville.etat()));
        assertEquals("ferme", Parcours.suivi(ville.etat(), Parcours.ROUTE_IMPERIALE).id());
        assertTrue(ville.payer().isEmpty(), "sauter n'est pas réussir");

        assertTrue(relu.desact(town, List.of(Parcours.ROUTE_IMPOSSIBLE)));
        ville.actions.clear();
        ville.actions.addAll(town.actions());
        assertTrue(Parcours.ouvert(o("route_imperiale"), ville.etat()));
        assertEquals("route_imperiale", Parcours.suivi(ville.etat(), null).id());
        assertEquals(List.of("route_imperiale"), ville.agir(Parcours.ROUTE).payer());
        assertEquals("achat_caisse", Parcours.suivi(ville.etat(), null).id());
    }

    /** The path comes right after the terraforming, before level 2; left undone, it no longer blocks the war nor holds the end. */
    @Test
    void cheminsRightAfterTheTerraforming()
    {
        assertEquals(Parcours.Acte.NIVEAU_2, o("chemins").acte());
        final Ville ville = new Ville().fondee().agir(Parcours.INVITATION);
        ville.payer();
        assertFalse(Parcours.ouvert(o("chemins"), ville.etat()));
        for (int i = 0; i < Parcours.HABITATIONS; i++)
        {
            ville.batir("residence", 0);
        }
        ville.payer();
        assertEquals(List.of(Parcours.TERRAFORMATION), o("chemins").apres());
        assertFalse(Parcours.ouvert(o("chemins"), ville.etat()));
        ville.agir(Parcours.TERRASSEMENT).payer();
        assertEquals("chemins", Parcours.suivi(ville.etat(), null).id());
        final Ville saute = new Ville().fondee().ameliorer("townhall", 2);
        saute.payer();
        assertEquals("loger", Parcours.suivi(saute.etat(), null).id());
        assertEquals(List.of("chemins"), ville.agir(Parcours.CHEMIN).payer());
        assertEquals("or", Parcours.suivi(ville.etat(), null).id());
    }

    /** « Aplanis une zone » opens with the houses, just before the path, is paid by one gesture, and holds neither level 2 nor the end. */
    @Test
    void terraformationJustBeforeThePath()
    {
        assertEquals(Parcours.Acte.NIVEAU_2, o("terraformation").acte());
        assertEquals(List.of(Parcours.LOGER), o("terraformation").apres());
        assertFalse(o("terraformation").facultatif());
        final Ville ville = new Ville().fondee().agir(Parcours.INVITATION);
        ville.payer();
        assertFalse(Parcours.ouvert(o("terraformation"), ville.etat()));
        for (int i = 0; i < Parcours.HABITATIONS; i++)
        {
            ville.batir("residence", 0);
        }
        ville.payer();
        assertTrue(Parcours.ouvert(o("terraformation"), ville.etat()));
        assertEquals("terraformation", Parcours.suivi(ville.etat(), null).id());
        assertEquals(List.of("terraformation"), ville.agir(Parcours.TERRASSEMENT).payer());
        assertEquals("chemins", Parcours.suivi(ville.etat(), null).id());
        // Done before the houses: paid all the same, never asked again
        final Ville tot = new Ville().fondee();
        assertEquals(List.of("terraformation"), tot.agir(Parcours.TERRASSEMENT).payer());
        // Left undone, it stays on the card once level 2 is reached (G14), and does not hold the end
        final Ville saute = new Ville().fondee();
        for (int i = 0; i < Parcours.HABITATIONS; i++)
        {
            saute.batir("residence", 0);
        }
        saute.ameliorer("townhall", 2);
        saute.payer();
        assertTrue(Parcours.ouvert(o("terraformation"), saute.etat()));
        assertEquals("terraformation", Parcours.suivi(saute.etat(), null).id());
        assertFalse(o("fin").apres().contains("terraformation"));
    }

    /**
     * Level 2 bought before the binôme, the path or the gold: nothing is refused, what is left of act 2 stays open (and
     * paid when done), and the card goes on with it (G14).
     */
    @Test
    void level2BoughtEarlyLeavesAct2Doable()
    {
        final Ville ville = new Ville().fondee();
        for (int i = 0; i < Parcours.HABITATIONS; i++)
        {
            ville.batir("residence", 0);
        }
        ville.batir("chickenherder", 1).batir("cook", 1).payer();
        assertEquals("binome", Parcours.suivi(ville.etat(), null, true).id());
        ville.ameliorer("townhall", 2);
        assertEquals(List.of("niveau2"), ville.payer());
        assertTrue(Parcours.ouvert(o("binome"), ville.etat()));
        assertTrue(Parcours.ouvert(o("terraformation"), ville.etat()));
        assertTrue(Parcours.ouvert(o("or"), ville.etat()));
        assertEquals("terraformation", Parcours.suivi(ville.etat(), null).id());
        assertEquals(List.of("chemins"), ville.agir(Parcours.CHEMIN).payer());
        ville.batir("residence", 2).agir(Parcours.SOIN).agir(Parcours.MURAILLE).agir(Parcours.DECORE).agir(Parcours.RECOLTE).agir(Parcours.RECRUTEMENT)
          .batir("barracks", 1).batir("combatacademy", 1).batir("depot_regional", 1).payer();
        // The rival's assault is never hidden by what was left
        assertEquals("defense", Parcours.suivi(ville.etat(), "terraformation").id());
        ville.agir(Parcours.REPOUSSE).payer();
        ville.agir(Parcours.GUERRE).agir(Parcours.ASSAUT).agir(Parcours.CONQUETE).payer();
        ville.agir(Parcours.LUE).payer();
        ville.batir("farmer", 1).batir("lumberjack", 1).batir("guardtower", 1).batir("tavern", 1).batir("relais_commercial", 1).commercer().payer();
        assertEquals("terraformation", Parcours.suivi(ville.etat(), null).id());
        ville.agir(Parcours.TERRASSEMENT).batir("banque_regionale", 1).batir("mine_couronnes", 1).agir(Parcours.FILONS).payer();
        // Nothing else left: the binôme
        assertEquals("binome", Parcours.suivi(ville.etat(), null).id());
    }

    /** A player alone who leaves the binôme aside after level 2: it hides neither the grievance, the wall, the decoration nor the war. */
    @Test
    void theBinomeLeftAsideHidesNothing()
    {
        final Ville ville = new Ville().fondee().acte2();
        ville.actions.remove(Parcours.INVITATION);
        ville.ameliorer("townhall", 2).ouvrir("carte").batir("residence", 2).payer();
        assertTrue(Parcours.ouvert(o("binome"), ville.etat()));
        assertEquals("doleances", Parcours.suivi(ville.etat(), "binome").id());
        ville.agir(Parcours.SOIN).batir("barracks", 1).batir("combatacademy", 1).agir(Parcours.RECRUTEMENT).payer();
        assertEquals("murailles", Parcours.suivi(ville.etat(), null).id());
        ville.agir(Parcours.MURAILLE).batir("depot_regional", 1).agir(Parcours.RECOLTE).payer();
        assertEquals("decoration", Parcours.suivi(ville.etat(), null).id());
        ville.agir(Parcours.DECORE).payer();
        assertEquals("defense", Parcours.suivi(ville.etat(), null).id());
    }

    /** No task says « même court » any more (a short trace cannot take a gate), and the wall says its offer. */
    @Test
    void texts()
    {
        for (final Parcours.Objectif objectif : Parcours.objectifs())
        {
            for (final Parcours.Tache tache : objectif.taches())
            {
                assertFalse(tache.texte().contains("même court"), tache.texte());
                assertTrue(tache.texte().length() <= 25, tache.texte());
            }
        }
        assertEquals("Offerte, quelle que soit sa taille : entoure toute ta ville.", o("murailles").raison());
        assertEquals("Aplanis une zone", o("terraformation").taches().get(0).texte());
    }

    @Test
    void speed()
    {
        final Ville ville = new Ville();
        assertTrue(Parcours.isAccelerated(ville.etat(), "townhall", 1));
        ville.fondee();
        assertFalse(Parcours.isAccelerated(ville.etat(), "warehouse", 1));
        assertFalse(Parcours.isAccelerated(ville.etat(), "warehouse", 2));
        assertTrue(Parcours.isAccelerated(ville.etat(), "townhall", 2));
        assertTrue(Parcours.isAccelerated(ville.etat(), "residence", 1));
        // Optional ones too
        assertTrue(Parcours.isAccelerated(ville.etat(), "tavern", 1));
        assertFalse(Parcours.isAccelerated(ville.etat(), "university", 1));
    }
}
