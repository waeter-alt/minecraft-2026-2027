package fr.kodistan.interregne.war;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rules of players' walls in an assault, validated by Duncan on 2026-12-19 (memory murs-joueurs-assaut). */
class WallPierceTest
{
    /** A flat world: natural ground under y = 0, air above, plus what a test puts in it. */
    private static final class World implements WallPierce.Grid
    {
        final Map<Long, WallPierce.Cell> cells = new HashMap<>();

        void put(final int x, final int y, final int z, final WallPierce.Cell cell)
        {
            cells.put(key(x, y, z), cell);
        }

        /** A wall of player blocks across the x axis at x, {@code thick} deep and {@code high} high. */
        World wall(final int x, final int thick, final int high, final WallPierce.Cell cell)
        {
            for (int t = 0; t < thick; t++)
            {
                for (int z = -20; z <= 20; z++)
                {
                    for (int y = 0; y < high; y++)
                    {
                        put(x + t, y, z, cell);
                    }
                }
            }
            return this;
        }

        @Override
        public WallPierce.Cell at(final int x, final int y, final int z)
        {
            final WallPierce.Cell cell = cells.get(key(x, y, z));
            return cell != null ? cell : y < 0 ? WallPierce.Cell.NATURAL : WallPierce.Cell.FREE;
        }

        private static long key(final int x, final int y, final int z)
        {
            return ((long) (x & 0xFFFFF) << 40) | ((long) (y & 0xFFFFF) << 20) | (z & 0xFFFFF);
        }
    }

    @Test
    void aMazeIsCutThroughOnlyWhenTheWayRoundIsMoreThanTwiceTheStraightLine()
    {
        assertFalse(WallPierce.detourTooLong(15, 10), "un petit détour se contourne");
        assertFalse(WallPierce.detourTooLong(20, 10), "deux fois la ligne droite se contourne encore");
        assertTrue(WallPierce.detourTooLong(21, 10), "au-delà de deux fois, on perce");
        assertFalse(WallPierce.detourTooLong(50, 2), "arrivée : on ne perce rien");
    }

    @Test
    void woodGivesWayFastStoneHoldsLongerNothingIsUnbreakable()
    {
        final int planks = WallPierce.breakTicks(2.0F, true);
        final int glass = WallPierce.breakTicks(0.3F, true);
        final int stoneBricks = WallPierce.breakTicks(1.5F, false);
        final int deepslateBricks = WallPierce.breakTicks(3.5F, false);
        final int obsidian = WallPierce.breakTicks(50F, false);
        final int bedrock = WallPierce.breakTicks(-1F, false);
        assertTrue(planks < stoneBricks, "le bois cède avant la pierre (" + planks + " / " + stoneBricks + ")");
        assertTrue(glass <= planks);
        assertTrue(stoneBricks < deepslateBricks);
        assertTrue(deepslateBricks <= obsidian);
        assertEquals(WallPierce.MAX_BLOCK_TICKS, obsidian, "l'obsidienne tient le plus longtemps, sans être imprenable");
        assertEquals(WallPierce.MAX_BLOCK_TICKS, bedrock, "rien n'est imprenable");
    }

    @Test
    void theDelayIsCappedTheyBreakFasterAndFasterThenACharge()
    {
        assertEquals(1.0D, WallPierce.speed(0), 1e-9);
        double last = 0;
        for (long t = 0; t <= WallPierce.DELAY_CAP; t += WallPierce.DELAY_CAP / 10)
        {
            final double speed = WallPierce.speed(t);
            assertTrue(speed >= last, "de plus en plus vite");
            last = speed;
            assertFalse(WallPierce.charged(t) && t < WallPierce.DELAY_CAP);
        }
        assertEquals(WallPierce.MAX_SPEEDUP, WallPierce.speed(WallPierce.DELAY_CAP * 3), 1e-9);
        assertTrue(WallPierce.charged(WallPierce.DELAY_CAP), "le retard plafonné, la charge ouvre le reste");
        assertEquals(60, WallPierce.DELAY_CAP / 20, "environ 60 s par assaut");
    }

    @Test
    void oneCorridorOneWideTwoHigh()
    {
        final World world = new World().wall(5, 3, 4, WallPierce.Cell.PLAYER);
        final WallPierce.Plan plan = WallPierce.plan(0, 0, 0, 12, 0, world);
        assertEquals(6, plan.blocks().size(), "3 d'épaisseur x 2 de haut, rien de plus");
        for (final int[] block : plan.blocks())
        {
            assertEquals(0, block[2], "un seul bloc de large");
            assertTrue(block[1] == 0 || block[1] == 1, "deux de haut");
        }
        assertEquals(12, plan.columns().get(plan.columns().size() - 1)[0], "le couloir mène au but");
    }

    @Test
    void aDiagonalCorridorStaysWalkable()
    {
        final World world = new World().wall(4, 2, 3, WallPierce.Cell.PLAYER);
        final WallPierce.Plan plan = WallPierce.plan(0, 0, 0, 10, 7, world);
        int[] previous = null;
        for (final int[] column : plan.columns())
        {
            if (previous != null)
            {
                assertEquals(1, Math.abs(column[0] - previous[0]) + Math.abs(column[2] - previous[2]), "un pas à la fois, jamais en diagonale");
            }
            previous = column;
        }
        assertEquals(10, previous[0]);
        assertEquals(7, previous[2]);
    }

    @Test
    void naturalTerrainIsNeverTouched()
    {
        final World world = new World().wall(5, 3, 4, WallPierce.Cell.NATURAL);
        final WallPierce.Plan plan = WallPierce.plan(0, 0, 0, 12, 0, world);
        assertFalse(plan.pierces(), "une falaise ne se perce pas");
        assertEquals(5, plan.columns().size(), "le couloir s'arrête au pied de la terre");
    }

    @Test
    void keptBlocksAreNeverCut()
    {
        final World world = new World().wall(5, 1, 4, WallPierce.Cell.KEPT);
        assertFalse(WallPierce.plan(0, 0, 0, 12, 0, world).pierces(), "un bâtiment ou le rempart ne se coupe pas");
    }

    @Test
    void aPlayerWallBeforeAHillIsCutTheHillLeftAlone()
    {
        final World world = new World().wall(3, 2, 3, WallPierce.Cell.PLAYER).wall(8, 2, 5, WallPierce.Cell.NATURAL);
        final WallPierce.Plan plan = WallPierce.plan(0, 0, 0, 12, 0, world);
        assertEquals(4, plan.blocks().size(), "seul le mur du joueur est percé");
        assertEquals(7, plan.columns().get(plan.columns().size() - 1)[0], "arrêt au pied de la colline");
    }

    @Test
    void theCorridorFollowsTheGroundUpOneStep()
    {
        final World world = new World().wall(6, 1, 3, WallPierce.Cell.PLAYER);
        // A one-block natural step at x = 4, the wall standing on it at x = 6
        for (int x = 4; x <= 12; x++)
        {
            world.put(x, 0, 0, WallPierce.Cell.NATURAL);
        }
        world.put(6, 0, 0, WallPierce.Cell.NATURAL);
        final WallPierce.Plan plan = WallPierce.plan(0, 0, 0, 10, 0, world);
        assertTrue(plan.pierces());
        for (final int[] block : plan.blocks())
        {
            assertEquals(6, block[0]);
            assertTrue(block[1] == 1 || block[1] == 2, "le couloir monte avec le sol");
        }
        assertEquals(1, plan.columns().get(plan.columns().size() - 1)[1]);
    }
}
