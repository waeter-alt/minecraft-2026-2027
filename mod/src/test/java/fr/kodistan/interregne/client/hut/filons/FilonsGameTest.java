package fr.kodistan.interregne.client.hut.filons;

import fr.kodistan.interregne.economy.mine.MineTuning;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A game of Les filons played by the tests: the countdown, three nuggets always there, hits and misses, the end after ten
 * seconds and the record.
 */
class FilonsGameTest
{
    private static void run(final FilonsGame game, final double seconds)
    {
        for (double t = 0; t < seconds; t += 0.02)
        {
            game.update(0.02);
        }
    }

    @Test
    void countdownThenTenSecondsThenTheResult()
    {
        final FilonsGame game = new FilonsGame(new Random(1), 0);
        assertEquals(FilonsGame.State.IDLE, game.state());
        game.start();
        assertEquals(FilonsGame.State.READY, game.state());
        assertFalse(game.shootAt(160, 90), "no shot during the countdown");
        assertEquals(0, game.shots());
        run(game, FilonsGame.READY_SECONDS + 0.05);
        assertEquals(FilonsGame.State.PLAY, game.state());
        run(game, MineTuning.GAME_SECONDS - 0.2);
        assertEquals(FilonsGame.State.PLAY, game.state());
        run(game, 0.4);
        assertEquals(FilonsGame.State.DONE, game.state());
        assertTrue(game.locked(), "the result ignores stray clicks at first");
        run(game, FilonsGame.LOCK_SECONDS + 0.05);
        assertFalse(game.locked());
    }

    @Test
    void aStalledFrameDoesNotEatTheGame()
    {
        final FilonsGame game = new FilonsGame(new Random(2), 0);
        game.start();
        run(game, 1);
        game.update(30);
        assertEquals(FilonsGame.State.PLAY, game.state(), "at most 0.05 s per step, like the prototype");
    }

    @Test
    void threeNuggetsAlwaysAndEachHitBringsAnother()
    {
        final FilonsGame game = new FilonsGame(new Random(3), 0);
        game.start();
        assertEquals(FilonsGame.COUNT, game.targets().size());
        run(game, 1);
        for (int i = 0; i < 20; i++)
        {
            final FilonsGame.Target target = game.targets().get(0);
            assertTrue(game.shoot(target.yaw, target.pitch), "a shot on a nugget breaks it");
            assertEquals(FilonsGame.COUNT, game.targets().size(), "another one comes");
            for (final FilonsGame.Target t : game.targets())
            {
                assertTrue(t.x - t.radius >= 16 && t.x + t.radius <= 304 && t.y - t.radius >= 32 && t.y + t.radius <= 170, "whole inside the rock face");
            }
        }
        assertEquals(20, game.hits());
        assertEquals(MineTuning.bonusPercent(20), game.bonusPercent());
    }

    @Test
    void aMissCountsAgainstPrecision()
    {
        final FilonsGame game = new FilonsGame(new Random(4), 0);
        game.start();
        run(game, 1);
        assertEquals(100, game.accuracy(), "100 % before the first shot");
        assertEquals("—", game.precision(), "but nothing to show the player yet");
        final FilonsGame.Target target = game.targets().get(0);
        game.shoot(target.yaw, target.pitch);
        // Up above the rock face, where no nugget ever is
        assertFalse(game.shootAt(160, 2));
        assertEquals(2, game.shots());
        assertEquals(1, game.hits());
        assertEquals(50, game.accuracy());
        assertEquals("50 %", game.precision());
    }

    /** « Record 0 », then « Nouveau record ! » at the very first try (verif3, 145-146). */
    @Test
    void theFirstGameSetsTheRecordWithoutBeatingOne()
    {
        final FilonsGame game = new FilonsGame(new Random(6), 0);
        game.start();
        assertNull(game.recordAffiche());
        run(game, 1);
        game.shoot(game.targets().get(0).yaw, game.targets().get(0).pitch);
        run(game, MineTuning.GAME_SECONDS + 1);
        assertTrue(game.newRecord(), "kept all the same");
        assertNull(game.ligneRecord());
        assertNull(game.recordAffiche());
        game.start();
        assertEquals("Record 1", game.recordAffiche());
        run(game, MineTuning.GAME_SECONDS + 2);
        assertEquals("Record : 1", game.ligneRecord());
    }

    @Test
    void beatingTheRecordIsANewRecord()
    {
        final FilonsGame game = new FilonsGame(new Random(6), 2);
        game.start();
        run(game, 1);
        for (int i = 0; i < 3; i++)
        {
            final FilonsGame.Target target = game.targets().get(0);
            game.shoot(target.yaw, target.pitch);
        }
        run(game, MineTuning.GAME_SECONDS + 1);
        assertTrue(game.newRecord());
        assertEquals(3, game.record());

        game.start();
        run(game, MineTuning.GAME_SECONDS + 2);
        assertFalse(game.newRecord(), "nothing broken: the record stays");
        assertEquals(3, game.record());
    }

    @Test
    void escapeStopsEverything()
    {
        final FilonsGame game = new FilonsGame(new Random(7), 0);
        game.start();
        run(game, 2);
        game.abort();
        assertEquals(FilonsGame.State.IDLE, game.state());
        assertFalse(game.running());
        assertTrue(game.targets().isEmpty());
    }
}
