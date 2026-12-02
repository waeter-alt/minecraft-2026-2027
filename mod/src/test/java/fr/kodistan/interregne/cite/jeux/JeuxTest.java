package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The archery range's arithmetic and the casino's game footprints: pure logic, no world.
 */
class JeuxTest
{
    // --- casino ----------------------------------------------------------------------------------------------------

    @Test
    void everyGameTakesTheSpaceItsBlockBuilds()
    {
        final java.util.Map<Tables, Integer> cells = java.util.Map.of(Tables.MACHINE_OR, 2, Tables.SIC_BO, 2, Tables.TICKETS, 1, Tables.ROULETTE, 4, Tables.BLACKJACK, 6,
          Tables.POKER, 6, Tables.BACCARAT, 6, Tables.ROUE_GRANDE, 9);
        cells.forEach((game, count) -> {
            for (final Direction facing : Direction.Plane.HORIZONTAL)
            {
                assertEquals(count, game.footprint(facing).size(), game + " facing " + facing);
                assertEquals(count, new HashSet<>(game.footprint(facing).stream().map(Arrays::toString).toList()).size(), game + ": no cell twice");
            }
        });
        // A table turned east spans its width along z and its depth toward the west, as Kirri's own placement does
        assertTrue(Tables.BLACKJACK.footprint(Direction.EAST).stream().anyMatch(c -> c[0] == -1 && c[2] == 1));
    }

    @Test
    void theCasinoAsksForItsGamesAndLeavesThemRoom()
    {
        for (final var sample : new CasinoImperial().samples())
        {
            final MemoryCanvas canvas = new MemoryCanvas();
            new CasinoImperial().build(Site.flat(canvas, sample.width(), sample.depth(), 80, sample.seed(), "essai/" + sample.name()));
            final java.util.List<Marker> games = canvas.markers().stream().filter(m -> m.kind() == Marker.Kind.COMPTOIR && m.id().startsWith("kirriscasino:")).toList();
            assertTrue(games.stream().filter(m -> m.id().contains("slot_machine")).count() >= 12, "rows of slot machines, " + sample.name());
            for (final String table : new String[] {"roulette_table", "blackjack_table", "poker_table", "baccarat_table", "fortune_wheel_grand", "sicbo_table", "arcade_machine"})
            {
                assertTrue(games.stream().anyMatch(m -> m.id().equals("kirriscasino:" + table)), table + " in " + sample.name());
            }
            assertEquals(1, canvas.markers().stream().filter(m -> m.kind() == Marker.Kind.PNJ && m.id().equals(ChangeurBehaviour.VENDOR)).count(), "the changer");
            final Set<String> taken = new HashSet<>();
            for (final Marker m : games)
            {
                final Tables game = Arrays.stream(Tables.values()).filter(t -> t.id().equals(m.id())).findFirst().orElseThrow();
                for (final int[] cell : game.footprint(m.facing()))
                {
                    assertTrue(taken.add((m.x() + cell[0]) + "," + (m.y() + cell[1]) + "," + (m.z() + cell[2])), "two games on one block: " + m.id() + " at " + m.x() + "," + m.z());
                }
                // Where the players stand: free air in front of the game, at their feet and at their head
                final int fx = m.x() + m.facing().getStepX();
                final int fz = m.z() + m.facing().getStepZ();
                assertTrue(canvas.isAir(fx, m.y(), fz) && canvas.isAir(fx, m.y() + 1, fz), m.id() + " at " + m.x() + "," + m.z() + " has no room in front");
            }
        }
    }

    // --- archery ---------------------------------------------------------------------------------------------------

    @Test
    void closerToTheCentreScoresMore()
    {
        assertEquals(10, ArcheryRange.points(0.0));
        assertEquals(10, ArcheryRange.points(0.12));
        assertEquals(7, ArcheryRange.points(0.2));
        assertEquals(5, ArcheryRange.points(0.4));
        assertEquals(3, ArcheryRange.points(ArcheryRange.RADIUS));
        assertEquals(0, ArcheryRange.points(ArcheryRange.RADIUS + 0.01));
    }

    @Test
    void targetsStayOnTheLaneAndTurnWhereTheyAreToldTo()
    {
        for (int i = 0; i < ArcheryRange.TARGETS; i++)
        {
            double previous = ArcheryRange.across(i, 0);
            for (long tick = 1; tick <= 3000; tick++)
            {
                final double a = ArcheryRange.across(i, tick);
                assertTrue(Math.abs(a) <= ArcheryRange.HALF_WIDTH + 1e-9, "target " + i + " left the lane at tick " + tick + ": " + a);
                // No target jumps: at most its own speed per tick (the fastest is 0.18)
                assertTrue(Math.abs(a - previous) <= 0.1801, "target " + i + " jumped at tick " + tick);
                previous = a;
            }
            // The leg the game announces ends at an end of the run
            for (final long start : new long[] {0, 17, 250, 999})
            {
                final int until = ArcheryRange.untilTurn(i, start);
                assertTrue(until >= 1);
                assertEquals(ArcheryRange.HALF_WIDTH, Math.abs(ArcheryRange.across(i, start + until)), 0.2, "target " + i + " from " + start);
            }
        }
        // No two targets share a distance, so none ever clips another
        final Set<Integer> depths = new HashSet<>();
        for (int i = 0; i < ArcheryRange.TARGETS; i++)
        {
            assertTrue(depths.add(ArcheryRange.depth(i)));
            assertTrue(ArcheryRange.depth(i) <= ArcheryRange.DISTANCE);
        }
        assertEquals(ArcheryRange.DISTANCE, ArcheryRange.depth(0));
    }

    @Test
    void theBoardKeepsEachShootersBestAndPaysOnlyRecords()
    {
        final ArcheryScores board = new ArcheryScores();
        final UUID a = UUID.randomUUID();
        final UUID b = UUID.randomUUID();
        final ArcheryScores.Result first = board.submit(a, "Aelith", 100);
        assertTrue(first.record());
        assertEquals(1, first.rank());
        assertEquals(ArcheryScores.PRIME_PER_POINT * 100, first.prime());

        final ArcheryScores.Result second = board.submit(b, "Duncan", 80);
        assertFalse(second.record());
        assertEquals(0, second.prime());
        assertEquals(2, second.rank());

        // A worse game of Aelith changes nothing
        final ArcheryScores.Result worse = board.submit(a, "Aelith", 60);
        assertEquals(0, worse.rank());
        assertEquals(100, board.bestOf(a));

        // Beating the record pays per point gained over the old one, never the whole score again
        final ArcheryScores.Result better = board.submit(a, "Aelith", 150);
        assertTrue(better.record());
        assertEquals(ArcheryScores.PRIME_PER_POINT * 50, better.prime());
        assertEquals(150, board.record());
        assertEquals("Aelith", board.top(10).get(0).name());
        assertEquals("Duncan", board.top(10).get(1).name());

        // Tying the record is not beating it
        assertFalse(board.submit(b, "Duncan", 150).record());
    }

    @Test
    void theBoardTextListsTenLines()
    {
        final ArcheryScores board = new ArcheryScores();
        board.submit(UUID.randomUUID(), "Aelith", 412);
        board.submit(UUID.randomUUID(), "Duncan", 388);
        final String text = ArcheryBoard.text(board.top(ArcheryScores.BOARD)).getString();
        assertTrue(text.contains("Aelith") && text.contains("412") && text.contains("Duncan"));
        assertEquals(1 + ArcheryScores.BOARD, text.trim().split("\n").length, "a title and ten lines");
    }
}
