package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaScore;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.openPlain;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * The gains of Influence told to the HUD's gauge (mod/docs/arenes-retours-1/9-jauge.md): a paid kill sends the killer,
 * and only them, an {@code influence} effect with the amount paid; an objective sends one when it pays; a shutdown shows
 * as a bounty, a kill in a streak as a streak. Its own batch: the score is shared by the whole server.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaInfluenceGainTests
{
    private static final String BATCH = "arene_influence_gain";
    /** A player's spawn invulnerability after joining, then a little margin (as ArenaScoreTests). */
    private static final int JOINED = 65;

    private ArenaInfluenceGainTests()
    {
    }

    private static void kill(final ServerPlayer victim, final ServerPlayer attacker)
    {
        victim.invulnerableTime = 0;
        victim.hurt(victim.damageSources().playerAttack(attacker), 1000);
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void aKillSendsTheInfluenceGain(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        ArenaScoring.reset();
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        final List<Map.Entry<ServerPlayer, ArenaFxPayload>> sent = new ArrayList<>();
        ArenaScoring.gainSinkForTest((player, payload) -> sent.add(Map.entry(player, payload)));
        openPlain(helper);
        final ServerPlayer killer = player(helper);
        final ServerPlayer victim = player(helper);
        enter(helper, killer);
        enter(helper, victim);
        helper.runAfterDelay(JOINED, () -> {
            try
            {
                helper.assertTrue(sent.isEmpty(), "un gain envoyé avant le premier kill : " + sent.size());
                kill(victim, killer);
                final int expected = Config.ARENA_INFLUENCE_KILL.get() + Config.ARENA_INFLUENCE_FIRST_BLOOD.get();
                helper.assertTrue(sent.size() == 1, "un kill payé doit envoyer exactement un gain, envoyés : " + sent.size());
                final ServerPlayer to = sent.get(0).getKey();
                final ArenaFxPayload gain = sent.get(0).getValue();
                helper.assertTrue(to == killer, "le gain est parti à un autre joueur que le tueur");
                helper.assertTrue(ArenaScoring.INFLUENCE_CHANNEL.equals(gain.channel()), "canal du gain : " + gain.channel());
                helper.assertTrue(ArenaScoring.GAIN_KILL.equals(gain.kind()), "sorte du gain d'un premier kill : " + gain.kind());
                helper.assertTrue(Math.round(gain.strength()) == expected, "montant du gain : " + gain.strength() + " au lieu de " + expected);
                helper.assertTrue(ArenaScoring.stats(killer).influence() == expected, "le gain montré n'est pas celui payé : "
                  + ArenaScoring.stats(killer).influence());

                // An objective: a gain is sent exactly when it pays, for the amount paid
                sent.clear();
                ArenaScoring.clientActivity(killer);
                final int earned = ArenaScoring.objective(killer, "test_jauge", 7);
                if (earned > 0)
                {
                    helper.assertTrue(sent.size() == 1 && sent.get(0).getKey() == killer && ArenaScoring.GAIN_OBJECTIVE.equals(sent.get(0).getValue().kind())
                      && Math.round(sent.get(0).getValue().strength()) == earned, "objectif payé " + earned + " sans le bon gain envoyé : " + sent.size());
                }
                else
                {
                    helper.assertTrue(sent.isEmpty(), "un objectif qui n'a rien payé a envoyé un gain");
                }

                // The source the gauge colours: a shutdown is a bounty, a kill in a streak a streak, else a kill
                helper.assertTrue(ArenaScoring.GAIN_BOUNTY.equals(ArenaScoring.gainKind(new ArenaScore.Result(null, false, false, 0, 4, true, 30))),
                  "une interruption de série n'est pas montrée comme une prime");
                helper.assertTrue(ArenaScoring.GAIN_STREAK.equals(ArenaScoring.gainKind(new ArenaScore.Result(null, false, false, 0, 4, false, 10))),
                  "un kill en série n'est pas montré comme une série");
                helper.assertTrue(ArenaScoring.GAIN_KILL.equals(ArenaScoring.gainKind(new ArenaScore.Result(null, false, false, 2, 2, false, 10))),
                  "un double kill hors série n'est pas montré comme un kill");
            }
            finally
            {
                ArenaScoring.gainSinkForTest(null);
                ArenaCamps.setResolver(null);
                for (final ServerPlayer player : new ServerPlayer[] {killer, victim})
                {
                    ArenaSessions.exit(player, true);
                    leave(player);
                }
            }
            helper.succeed();
        });
    }
}
