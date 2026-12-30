package fr.kodistan.interregne.tutorial;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.Defaults;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateRequirements;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The objectives' rewards against the default economy (conception tuto-refonte, section 2): one for each, 175 Couronnes at
 * most, and the crates the town hall's level 2 asks whatever the order the three objectives are done in.
 */
class TutorialRewardsTest
{
    @BeforeAll
    static void settings()
    {
        Defaults.load();
    }

    /** The Relais' steps: the prices are the game's, the tutorial adds nothing (the first crate is the Empire's gift). */
    private static final List<String> SANS_RECOMPENSE = List.of(Parcours.ROUTE_IMPERIALE, Parcours.ACHAT_CAISSE, Parcours.VENTE_CAISSE, Parcours.VENTE_OBJET,
      Parcours.CUISINE);

    @Test
    void theRelaisStepsPayNothing()
    {
        for (final String id : SANS_RECOMPENSE)
        {
            assertNotNull(Parcours.byId(id), id);
            assertEquals(0, TutorialRewards.of(id).couronnes(), id);
            assertEquals("", TutorialRewards.ligne(id), id);
        }
    }

    @Test
    void aRewardForEveryObjective()
    {
        for (final Parcours.Objectif objectif : Parcours.objectifs())
        {
            if (!Parcours.BINOME.equals(objectif.id()) && !Parcours.DOLEANCES.equals(objectif.id()) && !Parcours.CARTE.equals(objectif.id()) && !Parcours.AMELIORER.equals(objectif.id()) && !SANS_RECOMPENSE.contains(objectif.id()))
            {
                assertTrue(TutorialRewards.of(objectif.id()).couronnes() > 0, objectif.id() + " sans récompense");
            }
        }
        // Inviting is not paid: a player alone would be paid less for the same course
        assertEquals(0, TutorialRewards.of(Parcours.BINOME).couronnes());
    }

    /** Block B: the four new objectives were taken from four old ones, the total stays 170. */
    @Test
    void blockBRewards()
    {
        assertEquals(5, TutorialRewards.of(Parcours.CHEMINS).couronnes());
        // « terraformation » (tuto-interface 9.6): as the path, on top of the 170; no crate, no item
        assertEquals(TutorialRewards.of(Parcours.CHEMINS), TutorialRewards.of(Parcours.TERRAFORMATION));
        assertEquals(10, TutorialRewards.of(Parcours.MURAILLES).couronnes());
        assertEquals(5, TutorialRewards.of(Parcours.DECORATION).couronnes());
        assertEquals(15, TutorialRewards.of(Parcours.OR).couronnes());
        assertEquals(20, TutorialRewards.of(Parcours.NIVEAU2).couronnes());
        assertEquals(15, TutorialRewards.of(Parcours.GARNISON).couronnes());
        assertEquals(5, TutorialRewards.of(Parcours.FIN).couronnes());
        assertEquals(10, TutorialRewards.of(Parcours.CAISSES).couronnes());
        // tuto n°2 (la guerre contre la rivale) : 5 + 5, pris à la garnison et aux caisses ; le total reste 175
        assertEquals(5, TutorialRewards.of(Parcours.DEFENSE).couronnes());
        assertEquals(5, TutorialRewards.of(Parcours.VENGEANCE).couronnes());
        assertEquals("+10 Couronnes", TutorialRewards.ligne(Parcours.MURAILLES));
    }

    /** « fonder » says the founding treasury with its own Couronnes: one figure, one announcement. */
    @Test
    void foundingLineAddsTheTreasury()
    {
        assertEquals("+505 Couronnes", TutorialRewards.ligneFondation(500));
        assertEquals(TutorialRewards.ligne(Parcours.FONDER), TutorialRewards.ligneFondation(0));
    }

    @Test
    void totalIsAtMost175()
    {
        assertTrue(TutorialRewards.totalCouronnes() <= 175, TutorialRewards.totalCouronnes() + " Couronnes");
        assertEquals(175, TutorialRewards.totalCouronnes());
        final long founding = Config.FOUNDING_TREASURY.get();
        assertTrue(TutorialRewards.totalCouronnes() * 100 <= founding * 35, TutorialRewards.totalCouronnes() + " Couronnes, plus de 35 % de " + founding);
        assertEquals(Map.of("bois", 3, "pierre", 3), TutorialRewards.totalCaisses());
    }

    @Test
    void optionalOnesGive5Each()
    {
        for (final Parcours.Objectif objectif : Parcours.objectifs())
        {
            // The imperial road adds no reward (routes-citadelle, 1.7): opening it is paid from the treasury
            if (objectif.facultatif() && !SANS_RECOMPENSE.contains(objectif.id()))
            {
                assertEquals(5, TutorialRewards.of(objectif.id()).couronnes(), objectif.id());
            }
        }
    }

    /**
     * Whatever the order « loger », « or » and « nourrir » are done in, once they are all done the warehouse has
     * received what the town hall's level 2 asks.
     */
    @Test
    void cratesForLevel2WhateverTheOrder()
    {
        final Map<Crate, Integer> needed = CrateRequirements.forLevel(2);
        // « caisses » comes after level 2 (tour 1, T3): the two crates come from « loger » and « nourrir »
        final List<String> three = List.of(Parcours.LOGER, Parcours.OR, Parcours.NOURRIR);
        for (final List<String> order : permutations(three))
        {
            final Map<Crate, Integer> given = new HashMap<>();
            // What comes before « niveau2 » in any order: the founding objectives and the three
            final List<String> before = new ArrayList<>(List.of(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK));
            before.addAll(order);
            for (final String id : before)
            {
                TutorialRewards.of(id).caissesEntrepot().forEach((crateId, count) -> {
                    final Crate crate = Crate.byId(crateId);
                    assertNotNull(crate, crateId);
                    given.merge(crate, count, Integer::sum);
                });
            }
            needed.forEach((crate, count) -> assertTrue(given.getOrDefault(crate, 0) >= count, order + " : " + crate + " " + given));
        }
    }

    /** « Améliore une habitation » pays nothing: what « niveau2 » has just brought covers its whole price. */
    @Test
    void niveau2CoversTheUpgrade()
    {
        final TutorialRewards.Reward niveau2 = TutorialRewards.of(Parcours.NIVEAU2);
        assertEquals(0, TutorialRewards.of(Parcours.AMELIORER).couronnes());
        assertTrue(niveau2.couronnes() >= fr.kodistan.interregne.colony.BuildCosts.forLevel("residence", 2));
        final Map<Crate, Integer> recu = new HashMap<>();
        niveau2.caissesEntrepot().forEach((id, count) -> recu.put(Crate.byId(id), count));
        assertEquals(Map.of(), Amelioration.manque(CrateRequirements.forLevel(2), recu));
        // Spent elsewhere: just what is missing, whatever the kind
        assertEquals(CrateRequirements.forLevel(2), Amelioration.manque(CrateRequirements.forLevel(2), Map.of(Crate.BLE, 9)));
        assertEquals(Map.of(Crate.PIERRE, 1), Amelioration.manque(CrateRequirements.forLevel(2), Map.of(Crate.BOIS, 3)));
    }

    @Test
    void startingStocks()
    {
        assertEquals(3, TutorialRewards.CAISSES_DEPOT);
        assertEquals(40, TutorialRewards.STOCK_MINE);
        for (final Parcours.Objectif objectif : Parcours.objectifs())
        {
            final TutorialRewards.Reward reward = TutorialRewards.of(objectif.id());
            assertEquals(0, reward.caissesRegionDepot(), objectif.id());
            assertEquals(0, reward.stockMine(), objectif.id());
            if (!objectif.id().equals(Parcours.STOCK))
            {
                assertTrue(reward.objetsEntrepot().isEmpty(), objectif.id());
            }
            reward.caissesEntrepot().keySet().forEach(id -> assertNotNull(Crate.byId(id), id));
        }
        assertEquals(Map.of("minecraft:bread", 16, "minecraft:stone_pickaxe", 1, "minecraft:stone_axe", 1, "minecraft:stone_shovel", 1),
          TutorialRewards.of(Parcours.STOCK).objetsEntrepot());
    }

    @Test
    void bannerLine()
    {
        assertEquals("+15 Couronnes, +1 caisse de bois à l'entrepôt", TutorialRewards.ligne(Parcours.LOGER));
        assertEquals("+20 Couronnes, +2 caisses de bois, +2 caisses de pierre à l'entrepôt", TutorialRewards.ligne(Parcours.NIVEAU2));
        assertEquals("+15 Couronnes, +1 caisse de bois (à l'entrepôt, une fois bâti)", TutorialRewards.ligne(Parcours.LOGER, false));
        assertEquals("+10 Couronnes", TutorialRewards.ligne(Parcours.MURAILLES, false), "rien à dire sans caisse");
    }

    private static List<List<String>> permutations(final List<String> items)
    {
        if (items.size() <= 1)
        {
            return List.of(items);
        }
        final List<List<String>> all = new ArrayList<>();
        for (int i = 0; i < items.size(); i++)
        {
            final List<String> rest = new ArrayList<>(items);
            final String first = rest.remove(i);
            for (final List<String> tail : permutations(rest))
            {
                final List<String> one = new ArrayList<>();
                one.add(first);
                one.addAll(tail);
                all.add(one);
            }
        }
        return all;
    }
}
