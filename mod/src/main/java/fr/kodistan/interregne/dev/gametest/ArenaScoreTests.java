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
 * blood once, a second kill within the window a double kill, nothing for the victim. One test only: the score is
 * shared by the whole server, so two tests of a batch killing side by side would fight over first blood.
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
        ArenaCamps.setResolver(p -> null);
        openPlain(helper);
        final ServerPlayer killer = player(helper);
        final ServerPlayer first = player(helper);
        final ServerPlayer second = player(helper);
        enter(helper, killer);
        enter(helper, first);
        enter(helper, second);
        helper.runAfterDelay(JOINED, () -> {
            final long kill = Config.ARENA_INFLUENCE_KILL.get();
            helper.assertTrue(Influence.get(server, killer.getUUID()) == 0, "de l'Influence avant le premier kill");
            kill(first, killer);
            final long afterFirst = Influence.get(server, killer.getUUID());
            final long expectedFirst = kill + Config.ARENA_INFLUENCE_FIRST_BLOOD.get();
            helper.assertTrue(afterFirst == expectedFirst, "premier kill : " + afterFirst + " Influence au lieu de " + expectedFirst);
            helper.assertTrue(Influence.get(server, first.getUUID()) == 0, "la victime a gagné ou perdu de l'Influence");
            helper.assertTrue(Influence.get(server, second.getUUID()) == 0, "un témoin a gagné de l'Influence");

            // Within the multi-kill window, another victim: a double kill, no second first blood
            kill(second, killer);
            final long expectedSecond = expectedFirst + kill + Config.ARENA_INFLUENCE_DOUBLE.get();
            final long afterSecond = Influence.get(server, killer.getUUID());
            helper.assertTrue(afterSecond == expectedSecond, "double kill : " + afterSecond + " Influence au lieu de " + expectedSecond);

            final ArenaScore.Stats killerStats = ArenaScoring.stats(killer);
            final ArenaScore.Stats victimStats = ArenaScoring.stats(first);
            helper.assertTrue(killerStats.kills() == 2 && killerStats.deaths() == 0 && killerStats.bestStreak() == 2
              && killerStats.influence() == expectedSecond, "score de session du tueur : " + killerStats);
            helper.assertTrue(victimStats.kills() == 0 && victimStats.deaths() == 1 && victimStats.influence() == 0,
              "score de session de la victime : " + victimStats);

            ArenaCamps.setResolver(null);
            for (final ServerPlayer player : new ServerPlayer[] {killer, first, second})
            {
                ArenaSessions.exit(player, true);
                leave(player);
            }
            helper.succeed();
        });
    }
}
