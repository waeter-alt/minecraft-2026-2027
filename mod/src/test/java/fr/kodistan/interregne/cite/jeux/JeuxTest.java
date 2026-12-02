package fr.kodistan.interregne.cite.jeux;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The casino's odds and the archery range's arithmetic: pure logic, no world.
 */
class JeuxTest
{
    // --- slot machine ----------------------------------------------------------------------------------------------

    @Test
    void slotMachineKeepsAShareButStaysFun()
    {
        final double rate = Slots.returnRate();
        assertTrue(rate > 0.85 && rate < 0.95, "return rate " + rate + ": the house must win over time, but not look stingy");
        final double jackpot = Slots.jackpotChance();
        assertTrue(jackpot < 1.0 / 1000 && jackpot > 1.0 / 10_000, "jackpot chance " + jackpot + ": rare, but a player can dream");
    }

    @Test
    void slotMachineAgreesWithItsOwnOdds()
    {
        final Random random = new Random(42);
        final int spins = 400_000;
        double paid = 0;
        int jackpots = 0;
        for (int i = 0; i < spins; i++)
        {
            final Slots.Spin spin = Slots.spin(random);
            paid += spin.multiplier();
            if (spin.jackpot())
            {
                jackpots++;
            }
        }
        assertEquals(Slots.returnRate(), paid / spins, 0.06, "what 400 000 spins actually paid");
        assertTrue(jackpots > 0 && jackpots < spins / 500, "jackpots in 400 000 spins: " + jackpots);
    }

    @Test
    void slotRulesPayWhatTheyShould()
    {
        assertEquals(Slots.Symbol.COURONNE.triple(), Slots.result(Slots.Symbol.COURONNE, Slots.Symbol.COURONNE, Slots.Symbol.COURONNE).multiplier());
        assertTrue(Slots.result(Slots.Symbol.GEMME, Slots.Symbol.GEMME, Slots.Symbol.GEMME).jackpot());
        assertFalse(Slots.result(Slots.Symbol.COURONNE, Slots.Symbol.COURONNE, Slots.Symbol.COURONNE).jackpot());
        assertEquals(Slots.TWO_CHERRIES, Slots.result(Slots.Symbol.CERISE, Slots.Symbol.POMME, Slots.Symbol.CERISE).multiplier());
        assertEquals(0, Slots.result(Slots.Symbol.CERISE, Slots.Symbol.POMME, Slots.Symbol.CLOCHE).multiplier());
        assertEquals(0, Slots.result(Slots.Symbol.POMME, Slots.Symbol.POMME, Slots.Symbol.CLOCHE).multiplier());
    }

    // --- roulette --------------------------------------------------------------------------------------------------

    @Test
    void rouletteLeavesTheHouseItsZero()
    {
        for (final Roulette.Bet bet : Roulette.Bet.values())
        {
            final double rate = Roulette.returnRate(bet);
            // A single number is tested on 17; the dozens and halves cover 12 or 18 pockets of 37
            assertTrue(rate < 1.0, bet + " must not favour the player: " + rate);
            assertTrue(rate > 0.3, bet + " pays on some pockets: " + rate);
        }
        assertEquals(36.0 / 37, Roulette.returnRate(Roulette.Bet.ROUGE), 1e-9);
        assertEquals(36.0 / 37, Roulette.returnRate(Roulette.Bet.DOUZAINE_1), 1e-9);
        assertEquals(36.0 / 37, Roulette.returnRate(Roulette.Bet.PLEIN), 1e-9);
    }

    @Test
    void rouletteBetsWinOnTheRightPockets()
    {
        assertTrue(Roulette.wins(Roulette.Bet.ROUGE, 0, 1));
        assertTrue(Roulette.wins(Roulette.Bet.NOIR, 0, 2));
        assertFalse(Roulette.wins(Roulette.Bet.ROUGE, 0, 2));
        assertTrue(Roulette.wins(Roulette.Bet.PAIR, 0, 36));
        assertTrue(Roulette.wins(Roulette.Bet.IMPAIR, 0, 35));
        assertTrue(Roulette.wins(Roulette.Bet.MANQUE, 0, 18));
        assertTrue(Roulette.wins(Roulette.Bet.PASSE, 0, 19));
        assertTrue(Roulette.wins(Roulette.Bet.DOUZAINE_2, 0, 13));
        assertFalse(Roulette.wins(Roulette.Bet.DOUZAINE_2, 0, 25));
        assertTrue(Roulette.wins(Roulette.Bet.PLEIN, 17, 17));
        assertFalse(Roulette.wins(Roulette.Bet.PLEIN, 17, 18));
        // The zero loses everything but a bet on the zero itself
        for (final Roulette.Bet bet : Roulette.Bet.values())
        {
            assertEquals(bet == Roulette.Bet.PLEIN, Roulette.wins(bet, 0, 0), bet + " on the zero");
        }
        assertEquals(3600, Roulette.payout(Roulette.Bet.PLEIN, 7, 7, 100));
        assertEquals(200, Roulette.payout(Roulette.Bet.ROUGE, 0, 3, 100));
        assertEquals(0, Roulette.payout(Roulette.Bet.ROUGE, 0, 4, 100));
        // Eighteen red pockets and eighteen black
        int red = 0;
        int black = 0;
        for (int n = 1; n <= 36; n++)
        {
            red += Roulette.red(n) ? 1 : 0;
            black += Roulette.black(n) ? 1 : 0;
        }
        assertEquals(18, red);
        assertEquals(18, black);
    }

    // --- the table of grand prizes ---------------------------------------------------------------------------------

    @Test
    void shippedPrizeTableReadsCleanly() throws Exception
    {
        final JsonObject json;
        try (Reader in = new InputStreamReader(JeuxTest.class.getResourceAsStream("/data/interregne/casino/gros_lots.json"), StandardCharsets.UTF_8))
        {
            json = JsonParser.parseReader(in).getAsJsonObject();
        }
        final List<String> warnings = new ArrayList<>();
        final GrosLots.Table table = GrosLots.parse(json, warnings::add);
        // The RPG Series items are not part of the unit-test game: only they may be missing, never a vanilla fallback
        for (final String missing : table.missing())
        {
            assertTrue(missing.startsWith("arsenal:") || missing.startsWith("jewelry:"), "unexpected missing item " + missing);
        }
        assertFalse(table.fallback().isEmpty(), "the fallback must always pay something");
        final Set<String> seen = new HashSet<>();
        json.getAsJsonArray("lots").forEach(e -> {
            final JsonObject o = e.getAsJsonObject();
            assertTrue(seen.add(o.get("objet").getAsString()), "duplicate lot " + o.get("objet"));
            assertTrue(o.get("poids").getAsInt() > 0, "weight of " + o.get("objet"));
            assertTrue(o.get("objet").getAsString().matches("(arsenal|jewelry):unique_[a-z0-9_]+"), "not a unique item: " + o.get("objet"));
        });
        assertTrue(seen.size() >= 30, "a jackpot should draw from a real choice, not " + seen.size());
    }

    @Test
    void jackpotDrawsByWeightAndFallsBackToTheRepli()
    {
        final ItemStack heavy = new ItemStack(Items.DIAMOND_SWORD);
        final ItemStack light = new ItemStack(Items.GOLDEN_SWORD);
        GrosLots.set(new GrosLots.Table(List.of(new GrosLots.Lot(heavy, 9), new GrosLots.Lot(light, 1)), List.of(new ItemStack(Items.DIAMOND)), List.of()));
        final Random random = new Random(7);
        int heavyCount = 0;
        for (int i = 0; i < 10_000; i++)
        {
            heavyCount += GrosLots.pick(random).is(heavy.getItem()) ? 1 : 0;
        }
        assertEquals(9000, heavyCount, 300);
        GrosLots.set(new GrosLots.Table(List.of(), List.of(new ItemStack(Items.DIAMOND, 16)), List.of()));
        assertEquals(16, GrosLots.pick(random).getCount());
        assertTrue(GrosLots.pick(random).is(Items.DIAMOND));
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
