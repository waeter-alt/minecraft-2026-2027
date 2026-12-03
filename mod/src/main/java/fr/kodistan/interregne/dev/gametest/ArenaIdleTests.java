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
        // Shoved again while the pusher's own client reports activity: the pusher's activity must not rub off on the victim
        helper.runAfterDelay(JOINED + (int) afk - 5, () -> {
            ArenaScoring.clientActivity(killer);
            victim.setPos(victim.getX() - 0.4, victim.getY(), victim.getZ());
        });
        helper.runAfterDelay(JOINED + (int) afk, () -> {
            hit(victim, killer, 1);
            hit(victim, killer, 1000);
            final ArenaScore.Stats stats = ArenaScoring.stats(killer);
            helper.assertTrue(Influence.get(server, killer.getUUID()) == 0, "kill d'une victime inactive payé : "
              + Influence.get(server, killer.getUUID()) + " Influence");
            helper.assertTrue(stats.kills() == 1 && stats.influence() == 0, "score du tueur : " + stats);
            finish(helper, killer, victim);
        });
    }

    /**
     * A victim who stands still but looks around (Shoulder Surfing: the camera turns, the body the server sees does not)
     * is not idle: the activity packet of her client keeps her active, and her kill pays. The witness stands still too and
     * only turns her body on the server, which is no activity: her kill pays nothing.
     *
     * <p>The packet is not really sent (a fake player has no client): the test calls what its handler calls. The handler
     * itself (registration in ArenaNetwork) is only covered by reading and by the two-account test.
     */
    @GameTest(template = "empty", batch = "arene_idle_regard", timeoutTicks = 1500)
    public static void aStillVictimWhoLooksAroundPays(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ServerPlayer killer = start(helper);
        final ServerPlayer looker = player(helper);
        final ServerPlayer witness = player(helper);
        enter(helper, killer);
        enter(helper, looker);
        enter(helper, witness);
        final int afk = Config.ARENA_AFK_SECONDS.get() * 20;
        for (int at = JOINED; at < JOINED + afk + 20; at += 20)
        {
            helper.runAfterDelay(at, () -> {
                ArenaScoring.clientActivity(looker);
                witness.setYRot(witness.getYRot() + 30);
                witness.setXRot(witness.getXRot() > 0 ? -20 : 20);
            });
        }
        helper.runAfterDelay(JOINED + afk + 20, () -> {
            killIdleThenActive(helper, server, killer, witness, looker);
            finish(helper, killer, looker, witness);
        });
    }

    /**
     * A victim who stands still but jumps every 10 s is not idle: her kill pays. The witness, idle, is hit then lifted by the
     * knockback (the server sees a jump right after the blow): that jump is not hers, and her kill pays nothing.
     */
    @GameTest(template = "empty", batch = "arene_idle_saut", timeoutTicks = 1500)
    public static void aStillVictimWhoJumpsPays(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ServerPlayer killer = start(helper);
        final ServerPlayer jumper = player(helper);
        final ServerPlayer witness = player(helper);
        enter(helper, killer);
        enter(helper, jumper);
        enter(helper, witness);
        final int afk = Config.ARENA_AFK_SECONDS.get() * 20;
        for (int at = JOINED + 200; at < JOINED + afk + 20; at += 200)
        {
            helper.runAfterDelay(at, jumper::jumpFromGround);
        }
        helper.runAfterDelay(JOINED + afk - 10, () -> hit(witness, killer, 1));
        helper.runAfterDelay(JOINED + afk - 7, witness::jumpFromGround);
        helper.runAfterDelay(JOINED + afk + 20, () -> {
            killIdleThenActive(helper, server, killer, witness, jumper);
            finish(helper, killer, jumper, witness);
        });
    }

    private static ServerPlayer start(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        ArenaScoring.reset();
        ArenaCamps.setResolver(p -> null);
        open(helper);
        return player(helper);
    }

    /** The idle one first: an unpaid kill takes no first blood, so the active one's pays the kill and the first blood. */
    private static void killIdleThenActive(final GameTestHelper helper, final MinecraftServer server, final ServerPlayer killer,
      final ServerPlayer idle, final ServerPlayer active)
    {
        hit(idle, killer, 1000);
        helper.assertTrue(Influence.get(server, killer.getUUID()) == 0, "kill de la victime inactive payé : "
          + Influence.get(server, killer.getUUID()) + " Influence");
        hit(active, killer, 1000);
        final long expected = Config.ARENA_INFLUENCE_KILL.get() + Config.ARENA_INFLUENCE_FIRST_BLOOD.get();
        final ArenaScore.Stats stats = ArenaScoring.stats(killer);
        helper.assertTrue(Influence.get(server, killer.getUUID()) == expected, "kill de la victime active : "
          + Influence.get(server, killer.getUUID()) + " Influence au lieu de " + expected);
        helper.assertTrue(stats.kills() == 2 && stats.influence() == expected, "score du tueur : " + stats);
    }

    private static void finish(final GameTestHelper helper, final ServerPlayer... players)
    {
        ArenaCamps.setResolver(null);
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            leave(player);
        }
        helper.succeed();
    }
}
