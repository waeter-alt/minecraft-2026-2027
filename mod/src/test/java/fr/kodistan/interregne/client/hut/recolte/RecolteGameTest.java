package fr.kodistan.interregne.client.hut.recolte;

import fr.kodistan.interregne.region.DepotTuning;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A game of La récolte played by the tests: the countdown, the mock-up's rate of falling resources, catches, bounces and
 * misses, streaks, milestones, the heap's spring, the camera's step back, the dated sounds and the end.
 */
class RecolteGameTest
{
    private static final double STEP = 0.02;

    private static void run(final RecolteGame game, final double seconds)
    {
        for (double t = 0; t < seconds; t += STEP)
        {
            game.update(STEP);
        }
    }

    private static long count(final List<RecolteGame.SoundEvent> sounds, final RecolteGame.Sound kind)
    {
        return sounds.stream().filter(s -> s.sound() == kind).count();
    }

    private static List<Integer> delays(final List<RecolteGame.SoundEvent> sounds, final RecolteGame.Sound kind)
    {
        final List<Integer> out = new ArrayList<>();
        for (final RecolteGame.SoundEvent s : sounds)
        {
            if (s.sound() == kind)
            {
                out.add(s.delayMs());
            }
        }
        return out;
    }

    @Test
    void countdownOfThreeBeatsThenTenSecondsThenTheLockedResult()
    {
        final RecolteGame game = new RecolteGame(new Random(1));
        assertEquals(RecolteGame.State.IDLE, game.state());
        game.start();
        assertEquals(RecolteGame.State.READY, game.state());
        assertTrue(game.running());
        run(game, DepotTuning.READY_SECONDS - 0.06);
        assertEquals(RecolteGame.State.READY, game.state());
        assertTrue(game.items().isEmpty(), "nothing falls during the countdown");
        run(game, 0.1);
        assertEquals(RecolteGame.State.PLAY, game.state());
        assertEquals(3, count(game.drainSounds(), RecolteGame.Sound.TICK), "3, 2, 1: one beat every 0.3 s");
        run(game, DepotTuning.GAME_SECONDS - 0.2);
        assertEquals(RecolteGame.State.PLAY, game.state());
        run(game, 0.4);
        assertEquals(RecolteGame.State.DONE, game.state());
        assertTrue(game.items().isEmpty());
        assertTrue(game.locked(), "the result ignores stray clicks at first");
        run(game, RecolteGame.LOCK_SECONDS + 0.05);
        assertFalse(game.locked());
    }

    @Test
    void aStalledFrameDoesNotEatTheGame()
    {
        final RecolteGame game = new RecolteGame(new Random(2));
        game.start();
        run(game, 2);
        final double before = game.time();
        game.update(30);
        assertEquals(before + 0.05, game.time(), 1e-9, "at most 0.05 s per step, like the mock-up");
        assertEquals(RecolteGame.State.PLAY, game.state());
    }

    @Test
    void aboutSixtyResourcesFallNeverMoreThanTheServerBelieves()
    {
        assertEquals(61, DepotTuning.MAX_PLAUSIBLE_CATCHES);
        for (int seed = 0; seed < 20; seed++)
        {
            final RecolteGame game = new RecolteGame(new Random(seed));
            game.start();
            while (game.state() != RecolteGame.State.DONE)
            {
                game.update(1 / 60.0);
            }
            assertTrue(game.spawned() >= 55, "about 60 in 10 s, seed " + seed + ": " + game.spawned());
            assertTrue(game.spawned() <= DepotTuning.MAX_PLAUSIBLE_CATCHES, "seed " + seed + ": " + game.spawned());
            assertTrue(game.caught() + game.missed() <= game.spawned());
        }
    }

    @Test
    void followingTheResourcesCatchesThemAndTheBonusFollows()
    {
        final RecolteGame game = new RecolteGame(new Random(3));
        game.start();
        while (game.state() != RecolteGame.State.DONE)
        {
            RecolteGame.Item lowest = null;
            for (final RecolteGame.Item it : game.items())
            {
                if (!it.bounced && it.y < RecolteGame.RIM_Y && (lowest == null || it.y > lowest.y))
                {
                    lowest = it;
                }
            }
            if (lowest != null)
            {
                game.moveTo(lowest.x);
            }
            game.update(STEP);
        }
        assertTrue(game.caught() > 20, "a player who follows catches plenty: " + game.caught());
        assertEquals(DepotTuning.bonusPercent(game.caught()), game.bonusPercent());
    }

    @Test
    void theCrateFollowsTheMouseWithInertia()
    {
        final RecolteGame game = new RecolteGame(new Random(4));
        game.start();
        game.moveTo(300);
        game.update(STEP);
        assertTrue(game.boxX() > 160 && game.boxX() < 300, "not there at once: " + game.boxX());
        run(game, 0.5);
        assertEquals(300, game.boxX(), 0.5);
        game.moveTo(1000);
        run(game, 0.5);
        assertEquals(RecolteGame.W - RecolteGame.BOX_W / 2, game.boxX(), 0.5, "the crate stays in the scene");
    }

    @Test
    void theMouseIsCompensatedForTheCameraStepBack()
    {
        final RecolteGame game = new RecolteGame(new Random(5));
        game.freeze(RecolteGame.State.PLAY, 120, 0, 120, 120, 2, RecolteGame.heapHeight(120));
        final double zoom = game.zoom();
        assertTrue(zoom < 1);
        final double screenX = 250;
        game.moveTo(screenX);
        run(game, 0.3);
        final double world = (screenX - RecolteGame.W / 2.0 * (1 - game.zoom())) / game.zoom();
        assertEquals(world, game.boxX(), 3, "the crate sits where the cursor shows, not where its raw x would be");
    }

    @Test
    void catchAtTheCentreBounceOnTheRimMissOnTheGround()
    {
        final RecolteGame game = new RecolteGame(new Random(6));
        game.freeze(RecolteGame.State.PLAY, 0, 0, 0, 0, 1, 0);
        game.items().clear();
        game.placeBox(160);
        game.drainSounds();

        game.drop(160, RecolteGame.RIM_Y - 1, 100);
        game.update(STEP);
        assertEquals(1, game.caught());
        assertEquals(1, game.streak());
        List<RecolteGame.SoundEvent> sounds = game.drainSounds();
        assertEquals(1, count(sounds, RecolteGame.Sound.CATCH));
        assertEquals(RecolteGame.SCALE[1], sounds.get(0).semitone(), "the note climbs the scale with the streak");
        assertTrue(game.floaters().stream().anyMatch(f -> f.text.equals("+1 %")));
        assertFalse(game.particles().isEmpty(), "sparks");

        game.drop(160 + RecolteGame.BOX_W / 2, RecolteGame.RIM_Y - 1, 100);
        final RecolteGame.Item edge = game.items().get(game.items().size() - 1);
        game.update(STEP);
        assertEquals(1, game.caught(), "on the rim it bounces, it does not count");
        assertTrue(edge.bounced);
        assertTrue(edge.vy < 0 && edge.vx > 0, "thrown up and outwards");
        assertEquals(1, count(game.drainSounds(), RecolteGame.Sound.BONK));

        game.items().clear();
        game.drop(20, RecolteGame.GROUND - 1, 100);
        game.update(STEP);
        assertEquals(1, game.missed());
        assertEquals(0, game.streak());
        assertEquals(1, count(game.drainSounds(), RecolteGame.Sound.MISS));
        assertFalse(game.floaters().stream().anyMatch(f -> f.text.equals("série perdue")), "a short streak is not mourned");
    }

    @Test
    void aStreakOfFiveIsCelebratedAndItsLossTold()
    {
        final RecolteGame game = new RecolteGame(new Random(7));
        game.freeze(RecolteGame.State.PLAY, 0, 0, 0, 0, 1, 0);
        game.items().clear();
        for (int i = 0; i < 5; i++)
        {
            game.onCatch(160);
        }
        assertEquals(5, game.streak());
        assertTrue(game.floaters().stream().anyMatch(f -> f.text.equals("Série ×5 !")));
        game.drop(20, RecolteGame.GROUND - 1, 100);
        game.update(STEP);
        assertEquals(0, game.streak());
        assertEquals(5, game.best());
        assertTrue(game.floaters().stream().anyMatch(f -> f.text.equals("série perdue")));
    }

    /**
     * Played on a posed state: 65 and 80 are out of reach in a real game (about 61 resources fall at the mock-up's rate,
     * question 4 of the design), but they are kept as the mock-up has them.
     */
    @Test
    void milestonesFireOnceEachInOrder()
    {
        final RecolteGame game = new RecolteGame(new Random(8));
        game.freeze(RecolteGame.State.PLAY, 0, 0, 0, 0, 1, 0);
        game.items().clear();
        final List<String> fired = new ArrayList<>();
        RecolteGame.Banner shown = game.banner();
        for (int i = 0; i < 90; i++)
        {
            game.onCatch(160);
            if (game.banner() != null && game.banner() != shown)
            {
                shown = game.banner();
                fired.add(game.caught() + " " + shown.text);
            }
        }
        assertEquals(List.of("10 Petit tas !", "20 Beau tas !", "30 Gros tas !", "40 BONUS MAX  +40 %", "50 Une montagne !",
            "65 DÉMESURÉ !!", "80 LÉGENDAIRE"), fired);
        assertEquals(DepotTuning.BONUS_MAX, game.bonusPercent(), "the bonus stops at 40 however many are caught");
    }

    @Test
    void freezingPastAMilestoneDoesNotFireItAgain()
    {
        final RecolteGame game = new RecolteGame(new Random(9));
        game.freeze(RecolteGame.State.PLAY, 60, 0, 60, 60, 5, RecolteGame.heapHeight(60));
        final RecolteGame.Banner posed = game.banner();
        assertNotNull(posed);
        assertEquals("Une montagne !", posed.text);
        game.onCatch(160);
        assertSame(posed, game.banner(), "61: no milestone");
        for (int i = 0; i < 4; i++)
        {
            game.onCatch(160);
        }
        assertEquals("DÉMESURÉ !!", game.banner().text);
    }

    @Test
    void theArpeggiosAreDatedLikeTheMockUp()
    {
        final RecolteGame game = new RecolteGame(new Random(10));
        game.freeze(RecolteGame.State.PLAY, 9, 0, 9, 9, 3, RecolteGame.heapHeight(9));
        game.items().clear();
        game.onCatch(160);
        List<RecolteGame.SoundEvent> sounds = game.drainSounds();
        assertEquals(List.of(0, 60, 120, 180, 240), delays(sounds, RecolteGame.Sound.MILESTONE));
        assertEquals(0, count(sounds, RecolteGame.Sound.MILESTONE_HIGH));
        final RecolteGame.SoundEvent first = sounds.stream().filter(s -> s.sound() == RecolteGame.Sound.MILESTONE).findFirst().orElseThrow();
        final RecolteGame.SoundEvent third = sounds.stream().filter(s -> s.sound() == RecolteGame.Sound.MILESTONE).skip(2).findFirst().orElseThrow();
        assertEquals(120, third.atMs() - first.atMs());

        game.freeze(RecolteGame.State.PLAY, 39, 0, 39, 39, 6, RecolteGame.heapHeight(39));
        game.items().clear();
        game.onCatch(160);
        sounds = game.drainSounds();
        assertEquals(List.of(0, 60, 120, 180, 240), delays(sounds, RecolteGame.Sound.MILESTONE));
        assertEquals(List.of(320, 370, 420, 470), delays(sounds, RecolteGame.Sound.MILESTONE_HIGH), "BONUS MAX: the octave above");

        final RecolteGame end = new RecolteGame(new Random(11));
        end.start();
        while (end.state() != RecolteGame.State.DONE)
        {
            end.update(STEP);
        }
        assertEquals(List.of(0, 100, 200, 300), delays(end.drainSounds(), RecolteGame.Sound.END));
    }

    @Test
    void theHeapOvershootsThenSettlesOnItsSpring()
    {
        final RecolteGame game = new RecolteGame(new Random(12));
        game.freeze(RecolteGame.State.DONE, 10, 0, 10, 10, 10, RecolteGame.heapHeight(10));
        game.onCatch(160);
        final double target = RecolteGame.heapHeight(11);
        double peak = 0;
        for (int i = 0; i < 150; i++)
        {
            game.update(STEP);
            peak = Math.max(peak, game.heap());
        }
        assertTrue(peak > target + 0.1, "overshoots: " + peak + " for " + target);
        assertEquals(target, game.heap(), 0.05, "then comes back");
    }

    @Test
    void theCameraStepsBackOnlyForAHugeHeapAndNeverUnderTheFloor()
    {
        assertEquals(1, RecolteGame.targetZoom(0), 1e-9);
        assertEquals(150 / (RecolteGame.BOX_H + 120 + 40), RecolteGame.targetZoom(120), 1e-9, "the mock-up's formula");
        assertEquals(RecolteGame.MIN_ZOOM, RecolteGame.targetZoom(1000), 1e-9);

        final RecolteGame rest = new RecolteGame(new Random(13));
        rest.freeze(RecolteGame.State.DONE, 45, 0, 45, 45, 10, 0);
        for (int i = 0; i < 150; i++)
        {
            rest.update(STEP);
            assertTrue(rest.zoom() >= 0.999, "45 catches: no step back, even on the spring's overshoot: " + rest.zoom());
        }
        assertEquals(RecolteGame.heapHeight(45), rest.heap(), 0.05);

        final RecolteGame forced = new RecolteGame(new Random(14));
        forced.freeze(RecolteGame.State.PLAY, 45, 0, 45, 45, 5, 120);
        assertTrue(forced.zoom() < 0.85, "a forced heap steps back: " + forced.zoom());
        final RecolteGame huge = new RecolteGame(new Random(15));
        huge.freeze(RecolteGame.State.DONE, 80, 0, 80, 80, 10, 2000);
        for (int i = 0; i < 100; i++)
        {
            assertTrue(huge.zoom() >= RecolteGame.MIN_ZOOM - 1e-9, "never under 0.62: " + huge.zoom());
            huge.update(STEP);
        }
    }

    @Test
    void theGoldenRaysComeWithBonusMax()
    {
        final RecolteGame game = new RecolteGame(new Random(16));
        game.freeze(RecolteGame.State.PLAY, 39, 0, 39, 39, 6, RecolteGame.heapHeight(39));
        game.items().clear();
        assertEquals(0, game.glow(), 1e-9);
        game.onCatch(160);
        run(game, 2);
        assertTrue(game.glow() > 0.9);
        game.freeze(RecolteGame.State.PLAY, 45, 0, 45, 45, 6, RecolteGame.heapHeight(45));
        assertEquals(1, game.glow(), 1e-9);
    }

    @Test
    void freezeShowsWhatTheCapturesNeed()
    {
        final RecolteGame game = new RecolteGame(new Random(17));
        game.freeze(RecolteGame.State.READY, 0, 0, 0, 0, -0.5, 0);
        assertEquals(RecolteGame.State.READY, game.state());
        assertEquals(2, game.countdown());
        game.freeze(RecolteGame.State.PLAY, 22, 3, 12, 8, 5, RecolteGame.heapHeight(22));
        assertEquals("Beau tas !", game.banner().text);
        assertEquals(3, game.items().size(), "resources in flight");
        game.freeze(RecolteGame.State.DONE, 17, 4, 9, 0, 10, RecolteGame.heapHeight(17));
        assertEquals(RecolteGame.State.DONE, game.state());
        assertFalse(game.locked());
        assertFalse(game.particles().isEmpty(), "end confetti");
        assertEquals(17, game.bonusPercent());
        assertTrue(game.drainSounds().isEmpty(), "a posed state makes no sound");
    }

    @Test
    void abortBringsBackToIdle()
    {
        final RecolteGame game = new RecolteGame(new Random(18));
        game.start();
        run(game, 3);
        game.abort();
        assertEquals(RecolteGame.State.IDLE, game.state());
        assertFalse(game.running());
        assertTrue(game.items().isEmpty());
        assertTrue(game.drainSounds().isEmpty());
    }
}
