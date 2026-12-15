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
 * The objectives' rewards against the default economy (conception tuto-refonte, section 2): one for each, 170 Couronnes at
 * most, and the crates the town hall's level 2 asks whatever the order the four objectives are done in.
 */
class TutorialRewardsTest
{
    @BeforeAll
    static void settings()
    {
        Defaults.load();
    }

    @Test
    void aRewardForEveryObjective()
    {
        for (final Parcours.Objectif objectif : Parcours.objectifs())
        {
            assertTrue(TutorialRewards.of(objectif.id()).couronnes() > 0, objectif.id() + " sans récompense");
        }
    }

    @Test
    void totalIsAtMost170()
    {
        assertTrue(TutorialRewards.totalCouronnes() <= 170, TutorialRewards.totalCouronnes() + " Couronnes");
        assertEquals(170, TutorialRewards.totalCouronnes());
        final long founding = Config.FOUNDING_TREASURY.get();
        assertTrue(TutorialRewards.totalCouronnes() * 100 <= founding * 35, TutorialRewards.totalCouronnes() + " Couronnes, plus de 35 % de " + founding);
        assertEquals(Map.of("bois", 3, "pierre", 3), TutorialRewards.totalCaisses());
    }

    @Test
    void optionalOnesGive5Each()
    {
        for (final Parcours.Objectif objectif : Parcours.objectifs())
        {
            if (objectif.facultatif())
            {
                assertEquals(5, TutorialRewards.of(objectif.id()).couronnes(), objectif.id());
            }
        }
    }

    /**
     * Whatever the order « loger », « or », « nourrir » and « caisses » are done in, once they are all done the warehouse has
     * received what the town hall's level 2 asks; and those of the four that give crates give nothing else needed.
     */
    @Test
    void cratesForLevel2WhateverTheOrder()
    {
        final Map<Crate, Integer> needed = CrateRequirements.forLevel(2);
        final List<String> four = List.of(Parcours.LOGER, Parcours.OR, Parcours.NOURRIR, Parcours.CAISSES);
        for (final List<String> order : permutations(four))
        {
            final Map<Crate, Integer> given = new HashMap<>();
            // What comes before « niveau2 » in any order: the founding objectives and the four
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

    @Test
    void startingStocks()
    {
        assertEquals(3, TutorialRewards.of(Parcours.CAISSES).caissesRegionDepot());
        assertEquals(40, TutorialRewards.of(Parcours.OR).stockMine());
        for (final Parcours.Objectif objectif : Parcours.objectifs())
        {
            final TutorialRewards.Reward reward = TutorialRewards.of(objectif.id());
            if (!objectif.id().equals(Parcours.CAISSES))
            {
                assertEquals(0, reward.caissesRegionDepot(), objectif.id());
            }
            if (!objectif.id().equals(Parcours.OR))
            {
                assertEquals(0, reward.stockMine(), objectif.id());
            }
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
        assertEquals("+15 Couronnes, +1 caisse de bois", TutorialRewards.ligne(Parcours.LOGER));
        assertEquals("+25 Couronnes, +2 caisses de bois, +2 caisses de pierre", TutorialRewards.ligne(Parcours.NIVEAU2));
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
