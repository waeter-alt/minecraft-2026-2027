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
        assertEquals(130, TutorialRewards.totalCouronnes());
        final long founding = Config.FOUNDING_TREASURY.get();
        assertTrue(TutorialRewards.totalCouronnes() * 100 <= founding * 30,
          TutorialRewards.totalCouronnes() + " Couronnes, plus de 30 % de " + founding);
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
            if (!etape.id().equals(Parcours.POULAILLER))
            {
                assertTrue(reward.caissesEntrepot().isEmpty(), etape.id());
            }
        }
    }
}
