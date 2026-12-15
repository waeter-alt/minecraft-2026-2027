package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaScore;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.politics.Influence;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.openPlain;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * The score in the real arena (mod/docs/mode-pvp.md, 3.8): a kill pays the killer the Influence the config says, first
 * blood once, a second kill within the window a double kill, on up to a sixth victim paid like a fifth, nothing for the
 * victim. One test only: the score is shared by the whole server, so two tests of a batch killing side by side would
 * fight over first blood.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaScoreTests
{
    private static final String BATCH = "arene_score";
    /** A player's spawn invulnerability after joining (ServerPlayer.spawnInvulnerableTime), then a little margin. */
    private static final int JOINED = 65;

    private ArenaScoreTests()
    {
    }

    private static void kill(final ServerPlayer victim, final ServerPlayer attacker)
    {
        // The cooldown of a mock player never counts down
        victim.invulnerableTime = 0;
        victim.hurt(victim.damageSources().playerAttack(attacker), 1000);
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void aKillPaysTheKillerTheConfiguredInfluence(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        ArenaScoring.reset();
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        openPlain(helper);
        final ServerPlayer killer = player(helper);
        final ServerPlayer first = player(helper);
        final ServerPlayer second = player(helper);
        enter(helper, killer);
        enter(helper, first);
        enter(helper, second);
        // Victims three to six, for the multi-kill up to the sextuple
        final ServerPlayer[] others = new ServerPlayer[4];
        for (int i = 0; i < others.length; i++)
        {
            others[i] = player(helper);
            enter(helper, others[i]);
        }
        helper.runAfterDelay(JOINED, () -> {
            final long kill = Config.ARENA_INFLUENCE_KILL.get();
            helper.assertTrue(ArenaScoring.colonyInfluence(killer) == 0, "de l'Influence avant le premier kill");
            kill(first, killer);
            final long afterFirst = ArenaScoring.colonyInfluence(killer);
            final long expectedFirst = kill + Config.ARENA_INFLUENCE_FIRST_BLOOD.get();
            helper.assertTrue(afterFirst == expectedFirst, "premier kill : " + afterFirst + " Influence au lieu de " + expectedFirst);
            helper.assertTrue(ArenaScoring.colonyInfluence(first) == 0, "la victime a gagné ou perdu de l'Influence");
            helper.assertTrue(ArenaScoring.colonyInfluence(second) == 0, "un témoin a gagné de l'Influence");

            // Within the multi-kill window, another victim: a double kill, no second first blood
            kill(second, killer);
            final long expectedSecond = expectedFirst + kill + Config.ARENA_INFLUENCE_DOUBLE.get();
            final long afterSecond = ArenaScoring.colonyInfluence(killer);
            helper.assertTrue(afterSecond == expectedSecond, "double kill : " + afterSecond + " Influence au lieu de " + expectedSecond);

            final ArenaScore.Stats killerStats = ArenaScoring.stats(killer);
            final ArenaScore.Stats victimStats = ArenaScoring.stats(first);
            helper.assertTrue(killerStats.kills() == 2 && killerStats.deaths() == 0 && killerStats.bestStreak() == 2
              && killerStats.influence() == expectedSecond, "score de session du tueur : " + killerStats);
            helper.assertTrue(victimStats.kills() == 0 && victimStats.deaths() == 1 && victimStats.influence() == 0,
              "score de session de la victime : " + victimStats);

            // Third to sixth distinct victim: each step its own amount, the sixth paid like the fifth, series from the third
            final long streak = Config.ARENA_INFLUENCE_STREAK.get();
            final long[] steps = {Config.ARENA_INFLUENCE_TRIPLE.get(), Config.ARENA_INFLUENCE_QUADRA.get(),
              Config.ARENA_INFLUENCE_PENTA.get(), Config.ARENA_INFLUENCE_PENTA.get()};
            long expected = expectedSecond;
            for (int i = 0; i < others.length; i++)
            {
                kill(others[i], killer);
                expected += kill + steps[i] + streak;
                final long after = Influence.get(server, killer.getUUID());
                helper.assertTrue(after == expected, "kill " + (i + 3) + " d'affilée : " + after + " Influence au lieu de " + expected);
            }

            ArenaCamps.setResolver(null);
            for (final ServerPlayer player : new ServerPlayer[] {killer, first, second, others[0], others[1], others[2], others[3]})
            {
                ArenaSessions.exit(player, true);
                leave(player);
            }
            helper.succeed();
        });
    }
}
