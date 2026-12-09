package fr.kodistan.interregne.cite;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The south axis is walkable from the gate to the fountain: the generator turns any step of 2 into a retaining wall, so
 * along the axis and onto the square no neighbouring columns may differ by more than 1.
 */
class CiteAxeSudTest
{
    private final CitePlan    plan    = CitePlan.load();
    private final CiteTerrain terrain = new CiteTerrain(plan);

    @Test
    void theSouthAxisClimbsOntoTheFountainSquareWithoutAWall()
    {
        final CiteCirculation.Path axis = plan.circulation.paths.stream().filter(p -> p.id().equals("axe_sud")).findFirst().orElseThrow();
        int checked = 0;
        for (int x = -6; x <= 5; x++)
        {
            for (int z = 20; z <= 137; z++)
            {
                if (!axis.containsBlock(x, z) && !axis.containsBlock(x, z + 1))
                {
                    continue;
                }
                final int step = Math.abs(terrain.ground(x, z) - terrain.ground(x, z + 1));
                assertTrue(step <= 1, "step of " + step + " between (" + x + ", " + z + ") and (" + x + ", " + (z + 1) + ")");
                checked++;
            }
        }
        assertTrue(checked > 1000, "the axis was not found where expected");
        // The axis reaches the square's own level where it enters it
        for (int x = -5; x <= 4; x++)
        {
            assertEquals(78, terrain.ground(x, 30), "column " + x + " at the edge of the square");
        }
    }
}
