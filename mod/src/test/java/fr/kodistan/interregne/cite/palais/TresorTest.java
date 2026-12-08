package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The treasury's mound grows with the Empire's treasury: which tiers a balance earns, what each column holds as tiers are
 * added, and the turn of the palace in the world.
 */
class TresorTest
{
    @Test
    void balancesEarnTiers()
    {
        assertEquals(0, Tresor.tiersFor(0));
        assertEquals(1, Tresor.tiersFor(1));
        assertEquals(1, Tresor.tiersFor(999));
        assertEquals(2, Tresor.tiersFor(1_000));
        assertEquals(3, Tresor.tiersFor(10_000));
        assertEquals(3, Tresor.tiersFor(99_999));
        assertEquals(4, Tresor.tiersFor(100_000));
        assertEquals(4, Tresor.tiersFor(Long.MAX_VALUE));
    }

    @Test
    void noTierMeansNoMound()
    {
        for (int x = 0; x < 24; x++)
        {
            for (int z = 20; z < 48; z++)
            {
                for (int dy = 0; dy < Tresor.HEIGHT; dy++)
                {
                    assertTrue(Tresor.stateAt(0, x, z, dy).isAir(), "air at " + x + " " + z + " " + dy);
                }
            }
        }
    }

    @Test
    void eachTierRisesAboveTheLast()
    {
        // The crown column, x 11 z 34, climbs one block per tier
        for (int tiers = 1; tiers <= 4; tiers++)
        {
            final int[] top = {-1};
            for (int dy = 0; dy < Tresor.HEIGHT; dy++)
            {
                if (!Tresor.stateAt(tiers, 11, 34, dy).isAir())
                {
                    top[0] = dy;
                }
            }
            assertEquals(tiers - 1, top[0], "height of the crown with " + tiers + " tiers");
        }
    }

    @Test
    void aTierOnlyStandsWithinItsRectangle()
    {
        // Tier 1 alone: nothing over the apron's inside is higher than the floor row; outside the apron, nothing at all
        assertTrue(Tresor.stateAt(1, 11, 34, 1).isAir());
        assertTrue(Tresor.stateAt(1, 4, 34, 0).isAir(), "outside the apron");
        assertTrue(Tresor.stateAt(1, 19, 34, 0).isAir(), "outside the apron");
        assertTrue(!Tresor.stateAt(1, 5, 28, 0).isAir(), "the anchor's own column is in the apron");
        assertEquals(Blocks.GOLD_BLOCK, Tresor.stateAt(2, 8, 31, 0).getBlock(), "tier 2 rests on gold blocks");
    }

    @Test
    void theDrawnPalaceHoldsTheFullMound()
    {
        final CitePlan plan = CitePlan.load();
        final var job = CiteRegistry.get().allJobs(plan).stream().filter(j -> j.name().equals("palais_imperial/palais_imperial")).findFirst().orElseThrow();
        final var canvas = job.build(plan, new fr.kodistan.interregne.cite.CiteTerrain(plan));
        final int a = job.element().y() + 3;
        final int ox = -50;
        final int oz = -250;
        int checked = 0;
        for (int x = Tresor.TIERS[0][0]; x <= Tresor.TIERS[0][2]; x++)
        {
            for (int z = Tresor.TIERS[0][1]; z <= Tresor.TIERS[0][3]; z++)
            {
                for (int dy = 0; dy < Tresor.HEIGHT; dy++)
                {
                    final BlockState wanted = Tresor.stateAt(4, x, z, dy);
                    assertEquals(wanted, canvas.get(ox + x, a + dy, oz + z), "mound at " + x + " " + z + " +" + dy);
                    checked++;
                }
            }
        }
        assertTrue(checked == 14 * 14 * Tresor.HEIGHT);
        assertTrue(canvas.markers().stream().anyMatch(m -> m.id().equals("interregne:tresor_de_la_banque")), "the hoard's anchor marker");
        assertTrue(canvas.markers().stream().anyMatch(m -> m.id().equals("interregne:tableau_intendants")), "the dashboard's marker");
    }

    @Test
    void thePalaceTurnIsReadFromTheAnchorsFacing()
    {
        final BlockPos anchor = new BlockPos(100, 70, 200);
        // Facing south is the palace as drawn: columns keep their offsets
        assertEquals(Rotation.NONE, ImperialHoard.turnOf(Direction.SOUTH));
        assertEquals(anchor.offset(6, 2, 4), ImperialHoard.column(anchor, Rotation.NONE, Tresor.ANCHOR_X + 6, 2, Tresor.ANCHOR_Z + 4));
        // Turned to the west, the palace's south-going offset (+z) points west (-x), as Direction rotates
        final Rotation west = ImperialHoard.turnOf(Direction.WEST);
        assertEquals(Direction.WEST, west.rotate(Direction.SOUTH));
        assertEquals(anchor.offset(-4, 0, 0), ImperialHoard.column(anchor, west, Tresor.ANCHOR_X, 0, Tresor.ANCHOR_Z + 4));
        assertNotEquals(Rotation.NONE, west);
    }
}
