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

    // The targets themselves (state, overlaps, falls) are checked by ArcheryRangeTest.

    @Test
    void theBoardKeepsEachShootersBestAndPaysOnlyRecords()
    {
        final ArcheryScores board = new ArcheryScores();
        final UUID a = UUID.randomUUID();
        final UUID b = UUID.randomUUID();
        final ArcheryScores.Result first = board.submit(a, "Aelith", 100);
        assertTrue(first.record());
        assertEquals(1, first.rank());
        assertEquals(ArcheryScores.PRIME_MAX, first.prime(), "capped per game");

        final ArcheryScores.Result second = board.submit(b, "Duncan", 80);
        assertFalse(second.record());
        assertEquals(0, second.prime());
        assertEquals(2, second.rank());

        // A worse game of Aelith changes nothing
        final ArcheryScores.Result worse = board.submit(a, "Aelith", 60);
        assertEquals(0, worse.rank());
        assertEquals(100, board.bestOf(a));

        // Beating the record pays per point gained over the old one, never the whole score again, and never over the cap
        final ArcheryScores.Result better = board.submit(a, "Aelith", 150);
        assertTrue(better.record());
        assertEquals(ArcheryScores.PRIME_MAX, better.prime());
        assertEquals(150, board.record());
        assertEquals("Aelith", board.top(10).get(0).name());
        assertEquals("Duncan", board.top(10).get(1).name());

        // Tying the record is not beating it
        assertFalse(board.submit(b, "Duncan", 150).record());
    }

    @Test
    void theRecordPaysTwentyAPointAboveTheOldOneUpToAHundred()
    {
        final ArcheryScores board = new ArcheryScores();
        assertEquals(100, board.submit(UUID.randomUUID(), "Aelith", 38).prime(), "first record at 38 points: 760 capped at 100");
        assertEquals(40, board.submit(UUID.randomUUID(), "Duncan", 40).prime(), "record beaten by 2 points");
        assertEquals(0, board.submit(UUID.randomUUID(), "Luca", 40).prime(), "a tie pays nothing");
        assertEquals(100, board.submit(UUID.randomUUID(), "Luca", 45).prime(), "5 points above: exactly the cap");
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
