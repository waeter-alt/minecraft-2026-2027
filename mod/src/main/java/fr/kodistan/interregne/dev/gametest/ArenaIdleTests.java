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
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.open;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * The idle victim guard (mod/docs/mode-pvp.md, 3.8): a victim who does nothing for the AFK time pays nothing, even when
 * blows push them around. Each test has its own batch: the score is shared by the whole server.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaIdleTests
{
    private static final int JOINED = 65;

    private ArenaIdleTests()
    {
    }

    private static void hit(final ServerPlayer victim, final ServerPlayer attacker, final float amount)
    {
        victim.invulnerableTime = 0;
        victim.hurt(victim.damageSources().playerAttack(attacker), amount);
    }

    /** Stands still for the AFK time, then two blows (the first pushes), then the kill: paid nothing. */
    @GameTest(template = "empty", batch = "arene_idle", timeoutTicks = 1500)
    public static void aVictimWhoStandsStillAndIsPushedPaysNothing(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        ArenaScoring.reset();
        ArenaCamps.setResolver(p -> null);
        open(helper);
        final ServerPlayer killer = player(helper);
        final ServerPlayer victim = player(helper);
        enter(helper, killer);
        enter(helper, victim);
        final long afk = Config.ARENA_AFK_SECONDS.get() * 20L;
        // Shoved by another player's body, not by a key: a move that is not the player's own
        helper.runAfterDelay(JOINED + (int) afk - 10, () -> victim.setPos(victim.getX() + 0.4, victim.getY(), victim.getZ()));
        helper.runAfterDelay(JOINED + (int) afk, () -> {
            hit(victim, killer, 1);
            hit(victim, killer, 1000);
            final ArenaScore.Stats stats = ArenaScoring.stats(killer);
            helper.assertTrue(Influence.get(server, killer.getUUID()) == 0, "kill d'une victime inactive payé : "
              + Influence.get(server, killer.getUUID()) + " Influence");
            helper.assertTrue(stats.kills() == 1 && stats.influence() == 0, "score du tueur : " + stats);
            ArenaCamps.setResolver(null);
            for (final ServerPlayer player : new ServerPlayer[] {killer, victim})
            {
                ArenaSessions.exit(player, true);
                leave(player);
            }
            helper.succeed();
        });
    }
}
