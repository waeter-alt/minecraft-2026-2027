package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaKO;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaMannequins;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;
import net.minecraft.core.BlockPos;
import fr.kodistan.interregne.arena.ArenaScore;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.entity.ArenaMannequin;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.politics.Influence;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The training dummy (demande de Duncan du 2026-12-12): killed in an arena by a player, it dies as an enemy player
 * does. The events that make the announcer speak and the crowd cheer go out (their reading by the client is
 * {@code MannequinAnnouncerTest}), the knock-out plays, the score and the Influence go to the killer, and the dummy
 * leaves no body.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaMannequinTests
{
    private static final int JOINED = 65;

    private ArenaMannequinTests()
    {
    }

    @GameTest(template = "empty", batch = "arene_mannequin_hostile", timeoutTicks = 200)
    public static void theHostileDummyChasesASurvivalPlayer(final GameTestHelper helper)
    {
        for (int x = 0; x <= 8; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                // The barriers around a test stand between the two: the dummy, like a zombie, has to see its target
                for (int y = 2; y <= 4; y++)
                {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        final ServerPlayer player = ArenaSessionTests.player(helper);
        player.setGameMode(GameType.SURVIVAL);
        final Vec3 target = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 7)));
        player.moveTo(target.x, target.y, target.z, 0, 0);
        final ArenaMannequin dummy = ArenaMannequins.spawn(ArenaMannequins.HOSTILE.get(), helper.getLevel(),
          Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 1))), 0);
        helper.assertTrue(dummy != null, "mannequin hostile refusé");
        final double start = dummy.distanceTo(player);
        helper.succeedWhen(() -> {
            helper.assertTrue(dummy.getTarget() == player, "le mannequin hostile ne vise pas le joueur : ticks " + dummy.tickCount + ", attaquable " + player.canBeSeenAsEnemy()
              + ", mode " + player.gameMode.getGameModeForPlayer() + ", distance " + dummy.distanceTo(player) + ", présent "
              + helper.getLevel().players().contains(player) + ", vu " + dummy.hasLineOfSight(player));
            helper.assertTrue(dummy.distanceTo(player) < start - 2, "le mannequin hostile n'avance pas vers le joueur");
            dummy.discard();
            ArenaSessionTests.leave(player);
        });
    }

    @GameTest(template = "empty", batch = "arene_mannequin", timeoutTicks = 200)
    public static void killingTheDummyIsAPlayerKill(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        ArenaScoring.reset();
        ArenaScoring.newOpening();
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        ArenaLayouts.override("portes", ArenaLayout.EMPTY);
        final fr.kodistan.interregne.arena.ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ServerPlayer killer = ArenaSessionTests.player(helper);
        final net.minecraft.world.level.ChunkPos[] forced = new net.minecraft.world.level.ChunkPos[1];
        final net.minecraft.server.level.ServerLevel[] forcedIn = new net.minecraft.server.level.ServerLevel[1];
        final List<ArenaEventPayload> events = new ArrayList<>();
        final List<ArenaFxPayload> gains = new ArrayList<>();
        ArenaScoring.eventSinkForTest((level, event) -> events.add(event));
        ArenaScoring.gainSinkForTest((player, gain) -> gains.add(gain));
        final Runnable cleanup = () -> {
            ArenaScoring.eventSinkForTest(null);
            ArenaScoring.gainSinkForTest(null);
            ArenaCamps.setResolver(null);
            ArenaLayouts.clearOverride("portes");
            ArenaSessions.exit(killer, true);
            ArenaSessionTests.leave(killer);
            if (forced[0] != null)
            {
                forcedIn[0].setChunkForced(forced[0].x, forced[0].z, false);
            }
        };
        ArenaSessionTests.enter(helper, killer);
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(cleanup, () -> {
            if (Config.ARENA_OBJECTIVE_NEEDS_OPPONENT.get())
            {
                helper.assertTrue(ArenaScoring.objectiveUnpaid(killer) == ArenaScore.ObjectiveUnpaid.NO_OPPONENT,
                  "seul dans l'arène, un objectif paie déjà : le test ne prouve rien");
            }
            final Vec3 at = killer.position().add(killer.getLookAngle().multiply(2, 0, 2));
            final net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos(BlockPos.containing(at));
            // Let go at the end only if forced here
            forcedIn[0] = killer.serverLevel();
            forced[0] = forcedIn[0].getForcedChunks().contains(chunk.toLong()) ? null : chunk;
            // The level only finds an entity once its chunk shows its entities: asking a fixed number of ticks after the
            // spawn made the test fail now and then (2026-12-22, again after a wait of 20 ticks). The chunk is forced
            // and awaited first, then the dummy waited for until the arena's own lookup finds it.
            ArenaPickupTests.whenLoaded(helper, killer.serverLevel(), BlockPos.containing(at), 0, () -> ArenaPickupTests.step(cleanup, () -> {
                final ArenaMannequin dummy = ArenaMannequins.spawn(killer.serverLevel(), at, 0);
                helper.assertTrue(dummy != null, "mannequin refusé par le niveau de l'arène");
                helper.assertTrue(ArenaMannequin.arenaAt(killer.serverLevel(), dummy.position()) != null, "mannequin hors de la boîte de l'arène");
                whenSeen(helper, arena, dummy, System.nanoTime() + 30_000_000_000L, cleanup, () -> killTheDummy(helper, killer, dummy, events, gains, cleanup));
            }));
        }));
    }

    private static void whenSeen(final GameTestHelper helper, final fr.kodistan.interregne.arena.ArenaDefinition arena, final ArenaMannequin dummy,
      final long deadline, final Runnable cleanup, final Runnable then)
    {
        if (ArenaMannequin.in((net.minecraft.server.level.ServerLevel) dummy.level(), arena).contains(dummy))
        {
            then.run();
            return;
        }
        if (System.nanoTime() > deadline)
        {
            dummy.discard();
            cleanup.run();
            helper.fail("le niveau de l'arène ne voit pas le mannequin après 30 s");
            return;
        }
        helper.runAfterDelay(1, () -> whenSeen(helper, arena, dummy, deadline, cleanup, then));
    }

    private static void killTheDummy(final GameTestHelper helper, final ServerPlayer killer, final ArenaMannequin dummy, final List<ArenaEventPayload> events,
      final List<ArenaFxPayload> gains, final Runnable cleanup)
    {
        ArenaPickupTests.step(cleanup, () -> {
            // It stands for a player of another colony: an objective now pays even with objectiveNeedsOpponent
            helper.assertTrue(ArenaScoring.objectiveUnpaid(killer) != ArenaScore.ObjectiveUnpaid.NO_OPPONENT,
              "le mannequin ne compte pas comme adversaire pour la garde anti-farm");

            final long influence = ArenaScoring.colonyInfluence(killer);
            final int kills = ArenaScoring.stats(killer).kills();
            final int knockOuts = ArenaKO.playedForTest();
            dummy.hurt(dummy.damageSources().playerAttack(killer), 1000);

            helper.assertTrue(dummy.isRemoved(), "le mannequin tué reste dans l'arène");
            helper.assertTrue(ArenaKO.playedForTest() == knockOuts + 1, "pas d'éjection à la mort du mannequin");
            final ArenaEventPayload kill = events.stream().filter(e -> e.kind() == ArenaEventPayload.Kind.KILL).findFirst().orElse(null);
            helper.assertTrue(kill != null, "aucun événement de kill envoyé à l'arène : " + events);
            helper.assertTrue(kill.hasKiller() && kill.killer().equals(killer.getUUID()), "kill pas crédité au tueur : " + kill);
            helper.assertTrue(ArenaMannequin.NAME.equals(kill.victimName()), "nom de la victime dans le fil : " + kill.victimName());
            helper.assertTrue(kill.paid(), "le kill du mannequin ne paie pas : " + kill);
            helper.assertTrue(events.stream().anyMatch(e -> e.kind() == ArenaEventPayload.Kind.FIRST_BLOOD),
              "pas de premier sang (la voix de l'annonceuse) : " + events);
            helper.assertTrue(ArenaScoring.stats(killer).kills() == kills + 1, "le score du tueur n'a pas bougé");
            final long earned = ArenaScoring.colonyInfluence(killer) - influence;
            helper.assertTrue(earned > 0, "aucune Influence pour le kill du mannequin");
            helper.assertTrue(gains.stream().anyMatch(g -> ArenaScoring.INFLUENCE_CHANNEL.equals(g.channel()) && g.strength() == earned),
              "la jauge n'a pas reçu le gain de " + earned + " : " + gains);
            cleanup.run();
            helper.succeed();
        });
    }
}
