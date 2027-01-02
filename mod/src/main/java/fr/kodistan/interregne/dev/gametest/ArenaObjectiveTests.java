package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.arena.objective.ArenaCarriedEntity;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.politics.Influence;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The objectives (mod/docs/arenes-gameplay.md, 2.4) in the real open arena, Les Portes, with a layout of the test's own
 * on a stone floor high in its box: a hill captured alone pays nothing, then contested, then paid against an opponent,
 * then moved after its timeout; a relic picked up by walking over it, its 30 s hold paid, sent back at its carrier's
 * exit, dropped at a death and back at its base 10 s later; a door that pays the first one through, then closes. The
 * test ticks the objectives by hand ({@link ArenaObjectives#tickForTest}). One batch per test: the objectives of the
 * open arena are shared by the whole server.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaObjectiveTests
{
    private static final String ARENA = "portes";
    private static final int Y = 108;
    /** After a join, the spawn invulnerability is over (as in ArenaScoreTests), with a margin for the entry protection. */
    private static final int JOINED = 80;

    private ArenaObjectiveTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up

    private static ArenaLayout.Objective objective(final String id, final String type, final List<BlockPos> positions, final JsonObject options)
    {
        options.addProperty("id", id);
        options.addProperty("type", type);
        return new ArenaLayout.Objective(id, type, List.copyOf(positions), 0, options);
    }

    private static ArenaLayout layout(final ArenaLayout.Objective objective)
    {
        return new ArenaLayout(List.of(), List.of(), List.of(), null, List.of(objective), List.of());
    }

    private record Setup(MinecraftServer server, ArenaDefinition arena, ServerLevel level, List<ServerPlayer> players)
    {
        void tick(final int ticks)
        {
            ArenaObjectives.tickForTest(level, arena, ticks);
        }

        void stand(final ServerPlayer player, final BlockPos at)
        {
            player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        }

        long influence(final ServerPlayer player)
        {
            return ArenaScoring.colonyInfluence(player);
        }

        void cleanup()
        {
            ArenaLayouts.clearOverride(ARENA);
            ArenaObjectives.resetForTest(level);
            ArenaObjectives.manualForTest(false);
            ArenaObjectives.submergedForTest(null);
            ArenaCamps.setResolver(null);
            for (final ServerPlayer player : players)
            {
                ArenaSessions.exit(player, true);
                ArenaSessionTests.leave(player);
            }
            ArenaPickupTests.clear(level, new BlockPos(-44, Y - 1, -44), new BlockPos(-16, Y + 3, -16));
            forceChunks(level, false);
        }
    }

    /** Les Portes open, the test's layout in place, a floor, then {@code body} once the floor's chunks are loaded. */
    private static void run(final GameTestHelper helper, final ArenaLayout.Objective objective, final int players,
      final java.util.function.Consumer<Setup> body)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        ArenaScoring.reset();
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        final ArenaDefinition arena = ArenaSessionTests.openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        // A player an earlier batch left in the arena (a failed test) would be an opponent here: « no gain » is part of the checks
        for (final ServerPlayer left : List.copyOf(ArenaSessions.playersIn(server, ARENA)))
        {
            ArenaSessions.exit(left, true);
        }
        ArenaObjectives.manualForTest(true);
        ArenaLayouts.override(ARENA, layout(objective));
        ArenaObjectives.resetForTest(level);
        final List<ServerPlayer> list = new ArrayList<>();
        final Setup setup = new Setup(server, arena, level, list);
        forceChunks(level, true);
        ArenaPickupTests.whenLoaded(helper, level, new BlockPos(-40, Y, -40), 200, () -> ArenaPickupTests.step(setup::cleanup, () -> {
            ArenaPickupTests.clear(level, new BlockPos(-44, Y, -44), new BlockPos(-16, Y + 3, -16));
            ArenaPickupTests.floor(level, new BlockPos(-44, Y - 1, -44), new BlockPos(-16, Y - 1, -16));
            for (int i = 0; i < players; i++)
            {
                final ServerPlayer player = ArenaSessionTests.player(helper);
                list.add(player);
                ArenaSessionTests.enter(helper, player);
                setup.stand(player, new BlockPos(-18 + i, Y, -18));
            }
            body.accept(setup);
        }));
    }

    /** The chunks under the test's floor (x and z from -44 to -16), so that the relic's entity can appear. */
    private static void forceChunks(final ServerLevel level, final boolean forced)
    {
        for (int x = -44 >> 4; x <= -16 >> 4; x++)
        {
            for (int z = -44 >> 4; z <= -16 >> 4; z++)
            {
                level.setChunkForced(x, z, forced);
            }
        }
    }

    private static ArenaGimmickPayload.Objective seen(final ServerPlayer player, final int index)
    {
        return ArenaEvents.state(player).objectives().get(index);
    }

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * A hill: captured alone, the bar fills in the paced time but pays nothing (no opponent, said in the state), and moves
     * to its other place after the move delay; then filled half, frozen while contested, paid once the opponent is out;
     * then, nobody on it, it moves at its timeout and not a tick before.
     */
    @GameTest(template = "empty", batch = "arene_objectif_zone", timeoutTicks = 400)
    public static void aHillIsCapturedContestedPaidAndMoves(final GameTestHelper helper)
    {
        final List<BlockPos> places = List.of(new BlockPos(-40, Y, -40), new BlockPos(-30, Y, -40), new BlockPos(-40, Y, -30));
        final JsonObject options = new JsonObject();
        options.addProperty("rayon", 2);
        options.addProperty("hauteur", 3);
        run(helper, objective("forge", ArenaObjectives.ZONE, places, options), 1, setup -> {
            final ServerPlayer alone = setup.players().get(0);
            setup.tick(1);
            helper.assertTrue(ArenaObjectives.hillCount("forge") == 1, "colline pas ouverte");
            final int first = ArenaObjectives.hillPlace("forge", 0);
            helper.assertTrue(first == 1 || first == 2, "à 1 joueur, la colline doit être à un des 2 emplacements centraux : " + first);
            setup.stand(alone, places.get(first));
            helper.assertTrue(seen(alone, 0).unpaid(), "l'état ne dit pas « aucun gain » sans adversaire");

            // 1 player: 6 s of capture
            setup.tick(119);
            helper.assertTrue(ArenaObjectives.hillWait("forge", 0) == 0, "capturée trop tôt");
            final float before = ArenaObjectives.hillProgress(setup.level(), "forge", 0);
            helper.assertTrue(before > 0.95F, "la barre n'est pas montée : " + before);
            setup.tick(1);
            helper.assertTrue(ArenaObjectives.hillWait("forge", 0) == Config.ARENA_OBJECTIVE_MOVE_SECONDS.get() * 20,
              "la colline ne passe pas en attente après la capture : " + ArenaObjectives.hillWait("forge", 0));
            helper.assertTrue(setup.influence(alone) == 0, "une capture sans adversaire a payé " + setup.influence(alone));
            final int second = ArenaObjectives.hillPlace("forge", 0);
            helper.assertTrue(second != first && (second == 1 || second == 2), "la colline ne change pas d'emplacement : " + second);
            helper.assertTrue(ArenaEvents.state(alone).extra().getCompound(ArenaObjectives.EXTRA_ANNOUNCE).getString("cle").equals("captured"),
              "la capture n'est pas annoncée");

            // An opponent comes in
            final ServerPlayer rival = ArenaSessionTests.player(helper);
            setup.players().add(rival);
            ArenaSessionTests.enter(helper, rival);
            setup.stand(rival, new BlockPos(-18, Y, -20));
            setup.stand(alone, places.get(second));
            setup.tick(Config.ARENA_OBJECTIVE_MOVE_SECONDS.get() * 20);
            helper.assertTrue(ArenaObjectives.hillWait("forge", 0) == 0, "la colline ne rouvre pas après son délai");
            helper.assertTrue(!seen(alone, 0).unpaid(), "« aucun gain » avec un adversaire dans l'arène");
            setup.tick(60);
            final float half = ArenaObjectives.hillProgress(setup.level(), "forge", 0);
            helper.assertTrue(half > 0.4F && half < 0.6F, "moitié de capture attendue : " + half);
            setup.stand(rival, places.get(second).east());
            setup.tick(20);
            helper.assertTrue(ArenaObjectives.hillContested("forge", 0), "deux camps dedans : pas contestée");
            helper.assertTrue(seen(alone, 0).contested(), "l'état ne dit pas « contestée »");
            helper.assertTrue(ArenaObjectives.hillProgress(setup.level(), "forge", 0) == half, "la barre bouge pendant la contestation");

            setup.stand(rival, new BlockPos(-18, Y, -20));
            setup.tick(60);
            final long paid = Config.ARENA_INFLUENCE_OBJECTIVE_DEFAULT.get();
            helper.assertTrue(setup.influence(alone) == paid, "capture contre un adversaire : " + setup.influence(alone) + " au lieu de " + paid);
            helper.assertTrue(setup.influence(rival) == 0, "l'adversaire a gagné de l'Influence");

            // Nobody on it: it moves at its timeout
            setup.stand(alone, new BlockPos(-18, Y, -18));
            setup.tick(Config.ARENA_OBJECTIVE_MOVE_SECONDS.get() * 20);
            final int third = ArenaObjectives.hillPlace("forge", 0);
            helper.assertTrue(ArenaObjectives.hillWait("forge", 0) == 0, "pas rouverte");
            setup.tick(Config.ARENA_OBJECTIVE_TIMEOUT_SECONDS.get() * 20 - 1);
            helper.assertTrue(ArenaObjectives.hillPlace("forge", 0) == third, "déplacée avant son délai");
            setup.tick(1);
            helper.assertTrue(ArenaObjectives.hillPlace("forge", 0) != third, "pas déplacée après "
              + Config.ARENA_OBJECTIVE_TIMEOUT_SECONDS.get() + " s sans personne");
            setup.cleanup();
            helper.succeed();
        });
    }

    /** A place the event makes deadly (the Piège's trapdoor in a Surge): no hill is put on it while another is left. */
    @GameTest(template = "empty", batch = "arene_objectif_menace", timeoutTicks = 400)
    public static void noHillIsPutOnADeadlyPlace(final GameTestHelper helper)
    {
        final List<BlockPos> places = List.of(new BlockPos(-40, Y, -40), new BlockPos(-30, Y, -40), new BlockPos(-40, Y, -30));
        final JsonObject options = new JsonObject();
        options.addProperty("rayon", 2);
        run(helper, objective("noyau", ArenaObjectives.ZONE, places, options), 1, setup -> {
            final ServerPlayer alone = setup.players().get(0);
            try
            {
                ArenaObjectives.menacedForTest(pos -> !pos.equals(places.get(1)));
                setup.tick(1);
                helper.assertTrue(ArenaObjectives.hillPlace("noyau", 0) == 1, "posé sur une case mortelle");
                ArenaObjectives.menacedForTest(pos -> !pos.equals(places.get(2)));
                helper.assertTrue(ArenaObjectives.trigger(setup.level(), setup.arena(), "noyau", alone), "capture forcée refusée");
                helper.assertTrue(ArenaObjectives.hillPlace("noyau", 0) == 2, "déplacé sur une case mortelle");
                // All deadly: it is put somewhere all the same
                ArenaObjectives.menacedForTest(pos -> true);
                helper.assertTrue(ArenaObjectives.trigger(setup.level(), setup.arena(), "noyau", alone), "seconde capture forcée refusée");
                helper.assertTrue(ArenaObjectives.hillCount("noyau") == 1, "plus d'objectif quand tout est mortel");
            }
            finally
            {
                ArenaObjectives.menacedForTest(null);
            }
            setup.cleanup();
            helper.succeed();
        });
    }

    /**
     * A drowned place (the Feu's rising lava): no hill is put on it; a hill in play that it reaches, open or waiting,
     * leaves at once and keeps its wait; with every place drowned, none opens and one in play stays where it is.
     */
    @GameTest(template = "empty", batch = "arene_objectif_noyee", timeoutTicks = 400)
    public static void aDrownedHillMovesAway(final GameTestHelper helper)
    {
        final List<BlockPos> places = List.of(new BlockPos(-40, Y, -40), new BlockPos(-30, Y, -40), new BlockPos(-40, Y, -30));
        final JsonObject options = new JsonObject();
        options.addProperty("rayon", 2);
        options.addProperty("hauteur", 3);
        run(helper, objective("forge", ArenaObjectives.ZONE, places, options), 1, setup -> {
            final ServerPlayer alone = setup.players().get(0);
            ArenaObjectives.submergedForTest(pos -> true);
            setup.tick(1);
            helper.assertTrue(ArenaObjectives.hillCount("forge") == 0, "une colline posée alors que tout est noyé");

            ArenaObjectives.submergedForTest(places.get(1)::equals);
            setup.tick(1);
            final int first = ArenaObjectives.hillPlace("forge", 0);
            helper.assertTrue(first == 0 || first == 2, "colline posée sur la case noyée : " + first);
            final float height = ArenaEvents.state(alone).extra().getList(ArenaObjectives.EXTRA_LIST, Tag.TAG_COMPOUND)
              .getCompound(0).getFloat("hauteur");
            helper.assertTrue(height == 3, "hauteur de la zone non envoyée : " + height);

            setup.stand(alone, places.get(first));
            setup.tick(40);
            helper.assertTrue(ArenaObjectives.hillProgress(setup.level(), "forge", 0) > 0, "la barre n'est pas montée");
            ArenaObjectives.submergedForTest(places.get(first)::equals);
            setup.tick(1);
            final int second = ArenaObjectives.hillPlace("forge", 0);
            helper.assertTrue(second != first, "la colline noyée reste à sa place");
            helper.assertTrue(ArenaObjectives.hillProgress(setup.level(), "forge", 0) == 0, "la barre suit la colline déplacée");
            helper.assertTrue(ArenaObjectives.hillWait("forge", 0) == 0, "déplacée pour noyade, elle doit rester ouverte");
            helper.assertTrue(ArenaEvents.state(alone).extra().getCompound(ArenaObjectives.EXTRA_ANNOUNCE).getString("cle").equals("moved"),
              "le déplacement n'est pas annoncé");

            // Every place drowned: it stays, rather than jump each tick
            ArenaObjectives.submergedForTest(pos -> true);
            setup.tick(5);
            helper.assertTrue(ArenaObjectives.hillPlace("forge", 0) == second, "elle saute d'une case noyée à l'autre");

            // Waiting after a capture, then drowned at its next place: moved, the wait goes on
            ArenaObjectives.submergedForTest(null);
            helper.assertTrue(ArenaObjectives.trigger(setup.level(), setup.arena(), "forge", alone), "capture forcée refusée");
            final int next = ArenaObjectives.hillPlace("forge", 0);
            final int wait = ArenaObjectives.hillWait("forge", 0);
            helper.assertTrue(wait > 1, "pas d'attente après la capture : " + wait);
            ArenaObjectives.submergedForTest(places.get(next)::equals);
            setup.tick(1);
            helper.assertTrue(ArenaObjectives.hillPlace("forge", 0) != next, "la colline en attente reste sur la case noyée");
            helper.assertTrue(ArenaObjectives.hillWait("forge", 0) == wait - 1, "son attente change : " + ArenaObjectives.hillWait("forge", 0));
            setup.cleanup();
            helper.succeed();
        });
    }

    /**
     * A relic: shown at its base, picked up by walking over it (the carrier glows), its 30 s hold paid once, back at its
     * base, where the one just paid cannot take it back before its delay and a step off it; picked up again, sent back
     * at once when its carrier leaves; carried, then dropped where its carrier is killed, and back at its base 10 s
     * later, not before.
     */
    @GameTest(template = "empty", batch = "arene_objectif_porteur", timeoutTicks = 400)
    public static void aRelicIsCarriedHeldPaidDroppedAndSentBack(final GameTestHelper helper)
    {
        final BlockPos base = new BlockPos(-35, Y, -35);
        run(helper, objective("relique", ArenaObjectives.CARRIER, List.of(base), new JsonObject()), 3, setup -> {
            final ServerPlayer carrier = setup.players().get(0);
            final ServerPlayer rival = setup.players().get(1);
            final ServerPlayer killer = setup.players().get(2);
            helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                setup.tick(1);
                helper.assertTrue(ArenaObjectives.atBase("relique"), "la relique n'est pas à sa base");
                final AABB around = new AABB(base).inflate(2);
                helper.assertTrue(!setup.level().getEntitiesOfClass(ArenaCarriedEntity.class, around).isEmpty(), "la relique ne se voit pas à sa base");

                setup.stand(carrier, base);
                setup.tick(1);
                helper.assertTrue(carrier.getUUID().equals(ArenaObjectives.carrier("relique")), "pas ramassée en passant dessus");
                helper.assertTrue(carrier.hasEffect(MobEffects.GLOWING), "le porteur ne brille pas");
                helper.assertTrue(setup.level().getEntitiesOfClass(ArenaCarriedEntity.class, around).isEmpty(), "la relique reste au sol une fois portée");

                final int hold = Config.ARENA_CARRIER_HOLD_SECONDS.get() * 20;
                setup.stand(carrier, base.offset(5, 0, 0));
                setup.tick(hold - 1);
                helper.assertTrue(setup.influence(carrier) == 0, "payée avant la fin de la tenue");
                setup.tick(1);
                final long paid = Config.ARENA_INFLUENCE_OBJECTIVE_DEFAULT.get();
                helper.assertTrue(setup.influence(carrier) == paid, "tenue de " + Config.ARENA_CARRIER_HOLD_SECONDS.get() + " s : "
                  + setup.influence(carrier) + " au lieu de " + paid);
                helper.assertTrue(ArenaObjectives.atBase("relique"), "la relique ne revient pas à sa base après la tenue");
                helper.assertTrue(!carrier.hasEffect(MobEffects.GLOWING), "l'ancien porteur brille encore");

                // The one just paid cannot camp its base: kept off it for a while, then until stepping off
                setup.stand(carrier, base);
                setup.tick(1);
                helper.assertTrue(ArenaObjectives.atBase("relique"), "le gagnant reprend la relique dès le tick suivant");
                setup.tick(ArenaObjectives.REPICK_SECONDS * 20);
                helper.assertTrue(ArenaObjectives.atBase("relique"), "le gagnant la reprend sans être descendu de la base");
                setup.stand(carrier, base.offset(5, 0, 0));
                setup.tick(1);

                // Its carrier leaves the arena: back at once
                setup.stand(carrier, base);
                setup.tick(1);
                helper.assertTrue(carrier.getUUID().equals(ArenaObjectives.carrier("relique")), "pas reprise après le délai et un pas hors de la base");
                ArenaSessions.exit(carrier, true);
                helper.assertTrue(ArenaObjectives.atBase("relique"), "la relique n'est pas rendue à la sortie de son porteur");

                // Dropped at a death, then back 10 s later
                setup.stand(rival, base);
                setup.tick(1);
                helper.assertTrue(rival.getUUID().equals(ArenaObjectives.carrier("relique")), "pas ramassée par le second");
                setup.stand(rival, base.offset(4, 0, 2));
                final Vec3 dying = rival.position();
                rival.invulnerableTime = 0;
                rival.hurt(rival.damageSources().playerAttack(killer), 1000);
                final Vec3 ground = ArenaObjectives.groundOf("relique");
                helper.assertTrue(ArenaObjectives.carrier("relique") == null, "le mort porte encore la relique");
                helper.assertTrue(ground != null && ground.distanceTo(dying) < 1, "la relique n'est pas à terre là où son porteur est mort : " + ground);
                setup.stand(killer, new BlockPos(-20, Y, -20));
                setup.tick(ArenaObjectives.DROP_SECONDS * 20 - 1);
                helper.assertTrue(ArenaObjectives.groundOf("relique") != null, "revenue avant ses " + ArenaObjectives.DROP_SECONDS + " s au sol");
                setup.tick(1);
                helper.assertTrue(ArenaObjectives.atBase("relique"), "pas revenue à sa base après " + ArenaObjectives.DROP_SECONDS + " s au sol");
                setup.cleanup();
                helper.succeed();
            }));
        });
    }

    /**
     * A door: closed at first, open after its first delay at the place announced, the first one through is paid (and the
     * gimmicks told), then it closes and opens next at its other place; nobody through, it closes after its time.
     */
    @GameTest(template = "empty", batch = "arene_objectif_porte", timeoutTicks = 300)
    public static void aDoorPaysTheFirstThroughThenCloses(final GameTestHelper helper)
    {
        final List<BlockPos> places = List.of(new BlockPos(-40, Y, -35), new BlockPos(-30, Y, -35));
        final JsonObject options = new JsonObject();
        options.addProperty("premiere", 1);
        options.addProperty("duree", 5);
        options.addProperty("intervalle", 3);
        final AtomicInteger told = new AtomicInteger();
        final ArenaObjectives.CaptureListener listener = (level, arena, objective, where, winners) -> told.incrementAndGet();
        ArenaObjectives.addCaptureListener(listener);
        run(helper, objective("porte_doree", ArenaObjectives.DOOR, places, options), 2, setup -> {
            final ServerPlayer runner = setup.players().get(0);
            final ServerPlayer rival = setup.players().get(1);
            try
            {
                setup.tick(1);
                helper.assertTrue(ArenaObjectives.doorPlace("porte_doree") == -1, "la porte est ouverte dès l'ouverture");
                final int next = ArenaObjectives.doorNext("porte_doree");
                setup.tick(19);
                helper.assertTrue(ArenaObjectives.doorPlace("porte_doree") == next, "la porte ne s'ouvre pas à l'emplacement annoncé");

                setup.stand(runner, places.get(next));
                setup.tick(1);
                final long paid = Config.ARENA_INFLUENCE_OBJECTIVE_DEFAULT.get();
                helper.assertTrue(setup.influence(runner) == paid, "porte franchie : " + setup.influence(runner) + " au lieu de " + paid);
                helper.assertTrue(setup.influence(rival) == 0, "l'autre joueur a gagné");
                helper.assertTrue(told.get() == 1, "les gimmicks ne sont pas prévenus de la porte franchie : " + told.get());
                helper.assertTrue(ArenaObjectives.doorPlace("porte_doree") == -1, "la porte ne se referme pas");
                final int after = ArenaObjectives.doorNext("porte_doree");
                helper.assertTrue(after != next, "la porte rouvrira au même endroit");

                setup.tick(60);
                helper.assertTrue(ArenaObjectives.doorPlace("porte_doree") == after, "la porte ne rouvre pas après son intervalle");
                setup.tick(99);
                helper.assertTrue(ArenaObjectives.doorPlace("porte_doree") == after, "refermée avant sa durée");
                setup.tick(1);
                helper.assertTrue(ArenaObjectives.doorPlace("porte_doree") == -1, "pas refermée après sa durée");
                helper.assertTrue(setup.influence(runner) == paid, "payée sans être franchie");
            }
            finally
            {
                ArenaObjectives.removeCaptureListener(listener);
            }
            setup.cleanup();
            helper.succeed();
        });
    }
}
