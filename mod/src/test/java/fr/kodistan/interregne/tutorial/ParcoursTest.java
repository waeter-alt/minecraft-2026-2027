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
        assertEquals(List.of("fonder", "diriger", "stock", "loger", "or", "nourrir", "niveau2", "garnison", "caisses", "fin",
          "ferme", "bucheron", "tour_de_garde", "taverne", "relais"), ids(Parcours.objectifs()));
        for (final Parcours.Objectif objectif : Parcours.objectifs())
        {
            assertFalse(objectif.taches().isEmpty(), objectif.id());
            assertTrue(objectif.taches().size() <= 3, objectif.id());
            objectif.apres().forEach(id -> assertNotNull(Parcours.byId(id), objectif.id() + " après " + id));
            assertFalse(objectif.titre().toLowerCase().contains("colonie"), objectif.id());
            assertFalse(objectif.raison().toLowerCase().contains("colonie"), objectif.id());
        }
        assertEquals(Set.of("townhall", "warehouse"), Parcours.fenetres());
        assertEquals(Set.of("filons", "recolte", "recrutement", "fin"), Parcours.actionsConnues());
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
        assertEquals(List.of("loger", "or", "nourrir", "niveau2", "ferme", "bucheron"), ids(Parcours.ouverts(ville.etat())));
        // The card proposes « loger » first, « niveau2 » after the three
        assertEquals("loger", Parcours.suivi(ville.etat(), null).id());
        // As soon as the town has what level 2 costs, the card follows it (T1)
        assertEquals("niveau2", Parcours.suivi(ville.etat(), Parcours.NOURRIR, true).id());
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
        assertEquals("niveau2", Parcours.suivi(ville.etat(), null).id());
        ville.ameliorer("townhall", 2);
        assertEquals(List.of("niveau2"), ville.payer());
        assertEquals("garnison", Parcours.suivi(ville.etat(), null).id());
    }

    @Test
    void caissesAfterLevel2ThenTheEnd()
    {
        final Ville ville = new Ville().fondee().ameliorer("townhall", 2);
        ville.payer();
        assertTrue(Parcours.ouvert(o("caisses"), ville.etat()));
        assertEquals(Parcours.Acte.DEFENDRE, o("caisses").acte());
        ville.batir("barracks", 1).batir("combatacademy", 1).agir(Parcours.RECRUTEMENT).payer();
        assertEquals("caisses", Parcours.suivi(ville.etat(), null).id());
        assertFalse(Parcours.ouvert(o("fin"), ville.etat()), "la fin attend les caisses");
        ville.batir("depot_regional", 1).agir(Parcours.RECOLTE).payer();
        assertEquals("fin", Parcours.suivi(ville.etat(), null).id());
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
        assertEquals("loger", Parcours.suivi(ville.etat(), Parcours.STOCK).id());
        assertEquals("loger", Parcours.suivi(ville.etat(), "inconnu").id());
    }

    @Test
    void endAndOptional()
    {
        final Ville ville = new Ville().fondee();
        for (int i = 0; i < Parcours.HABITATIONS; i++)
        {
            ville.batir("residence", 1);
        }
        ville.batir("banque_regionale", 1).batir("mine_couronnes", 1).agir(Parcours.FILONS).batir("chickenherder", 1).batir("cook", 1)
          .batir("depot_regional", 1).agir(Parcours.RECOLTE).ameliorer("townhall", 2).batir("barracks", 1).batir("combatacademy", 1)
          .agir(Parcours.RECRUTEMENT);
        ville.payer();
        assertEquals("fin", Parcours.suivi(ville.etat(), null).id());
        assertFalse(Parcours.termine(ville.payes));
        ville.agir(Parcours.LUE);
        assertEquals(List.of("fin"), ville.payer());
        assertTrue(Parcours.termine(ville.payes));
        // Only the optional ones are left
        assertEquals("ferme", Parcours.suivi(ville.etat(), null).id());
        assertTrue(Parcours.ouverts(ville.etat()).stream().allMatch(Parcours.Objectif::facultatif));
        ville.batir("farmer", 1).batir("lumberjack", 1).batir("guardtower", 1).batir("tavern", 1).batir("relais_commercial", 1).payer();
        assertNull(Parcours.suivi(ville.etat(), null));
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
