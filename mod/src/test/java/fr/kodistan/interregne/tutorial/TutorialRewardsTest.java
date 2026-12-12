package fr.kodistan.interregne.tutorial;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.Defaults;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateRequirements;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The course's rewards, against the default economy: one at each step, a total that does not break the economy, and the
 * crates that keep the course from getting stuck.
 */
class TutorialRewardsTest
{
    @BeforeAll
    static void settings()
    {
        Defaults.load();
    }

    @Test
    void aRewardAtEveryStep()
    {
        for (final Parcours.Etape etape : Parcours.steps(Parcours.Chapitre.COLONIE))
        {
            assertTrue(TutorialRewards.of(etape.id()).couronnes() > 0, etape.id() + " sans récompense");
        }
    }

    @Test
    void totalStaysSmall()
    {
        assertEquals(170, TutorialRewards.totalCouronnes());
        final long founding = Config.FOUNDING_TREASURY.get();
        assertTrue(TutorialRewards.totalCouronnes() * 100 <= founding * 35,
          TutorialRewards.totalCouronnes() + " Couronnes, plus de 35 % de " + founding);
        // The 6 steps of tutoriel-1b add 40: Taverne, Relais, Tour, Académie 5; Caserne, Recrutement 10
        long added = 0;
        for (final String id : java.util.List.of(Parcours.TAVERNE, Parcours.RELAIS, Parcours.CASERNE, Parcours.TOUR_DE_GARDE,
          Parcours.ACADEMIE, Parcours.RECRUTEMENT))
        {
            added += TutorialRewards.of(id).couronnes();
        }
        assertEquals(40, added);
    }

    @Test
    void cratesOfThePoulaillerAreWhatTheTownHallLevel2Needs()
    {
        final Map<Crate, Integer> given = new HashMap<>();
        TutorialRewards.of(Parcours.POULAILLER).caissesEntrepot().forEach((id, count) -> {
            final Crate crate = Crate.byId(id);
            assertNotNull(crate, id);
            given.merge(crate, count, Integer::sum);
        });
        assertEquals(CrateRequirements.forLevel(2), given);
    }

    @Test
    void startingStocks()
    {
        assertEquals(3, TutorialRewards.of(Parcours.DEPOT).caissesRegionDepot());
        assertEquals(40, TutorialRewards.of(Parcours.MINE).stockMine());
        // Every other step gives only Couronnes
        for (final Parcours.Etape etape : Parcours.steps())
        {
            final TutorialRewards.Reward reward = TutorialRewards.of(etape.id());
            if (!etape.id().equals(Parcours.DEPOT))
            {
                assertEquals(0, reward.caissesRegionDepot(), etape.id());
            }
            if (!etape.id().equals(Parcours.MINE))
            {
                assertEquals(0, reward.stockMine(), etape.id());
            }
            if (!etape.id().equals(Parcours.POULAILLER) && !etape.id().equals(Parcours.ENTREPOT))
            {
                assertTrue(reward.caissesEntrepot().isEmpty(), etape.id());
            }
            if (!etape.id().equals(Parcours.ENTREPOT))
            {
                assertTrue(reward.objetsEntrepot().isEmpty(), etape.id());
            }
        }
    }

    @Test
    void warehouseStartingStock()
    {
        final TutorialRewards.Reward reward = TutorialRewards.of(Parcours.ENTREPOT);
        assertEquals(10, reward.couronnes());
        assertEquals(Map.of("bois", 2, "pierre", 2), reward.caissesEntrepot());
        // Real crates only
        reward.caissesEntrepot().keySet().forEach(id -> assertNotNull(Crate.byId(id), id));
        // Modest: a few tools and some bread, no full stack, all vanilla ids
        assertEquals(Map.of("minecraft:bread", 16, "minecraft:stone_pickaxe", 1, "minecraft:stone_axe", 1, "minecraft:stone_shovel", 1),
          reward.objetsEntrepot());
        reward.objetsEntrepot().forEach((id, count) -> {
            assertTrue(id.startsWith("minecraft:"), id);
            assertTrue(count > 0 && count < 64, id + " x" + count);
        });
        // The four-argument constructor gives no items
        assertTrue(new TutorialRewards.Reward(5, 0, Map.of(), 0).objetsEntrepot().isEmpty());
    }
}
