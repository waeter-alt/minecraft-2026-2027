package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.CroissantGimmick;
import fr.kodistan.interregne.arena.gimmick.CroissantParts;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Croissant de glace (mod/docs/arenes-gameplay.md, 4.1): the real arena placed and checked by {@code /arene verifier}
 * (bastions, slides, braziers, the tower's fire, anchors, no command block); the knockback multiplied; the speed on blue
 * ice given while sprinting and taken away at death; the Blizzard's cold away from the braziers and their heat; the Feu
 * de la tour that lights the great fire and keeps the side that took it from the cold.
 * <p>
 * The gimmick tests run on Les Portes, open without being placed (ArenaSessionTests), with a layout of the test's own
 * carrying the {@code glace} gimmick; they call {@link CroissantGimmick} directly. The arena's own timer may tick the
 * gimmick as well, so the counts are checked as « at least ».
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaCroissantTests
{
    private static final String ARENA = "portes";
    private static final int Y = 100;
    /** After a join, the spawn invulnerability is over (as in ArenaObjectiveTests). */
    private static final int JOINED = 80;
    private static final ResourceLocation ANCHOR = ResourceLocation.fromNamespaceAndPath("donjon", "ancrage");

    private ArenaCroissantTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The real arena

    /**
     * Le Croissant placed in its dimension: {@code /arene verifier} finds no problem; 4 bastions; the 6 braziers are lit
     * braziers, the great fire of the tower is an unlit one; a player can stand on each place of the Feu de la tour;
     * every anchor of the file is an anchor block; no command block.
     */
    @GameTest(template = "empty", batch = ArenaLayoutCheck.BATCH, timeoutTicks = ArenaLayoutCheck.IMPORT_TICKS)
    public static void layoutIsValid(final GameTestHelper helper)
    {
        ArenaLayoutCheck.importAndVerify(helper, "croissant", (level, arena) -> {
            final ArenaLayout layout = ArenaLayouts.get(arena);
            if (layout.safeZones().size() != 4 || layout.launchpads().size() < 12)
            {
                throw new GameTestAssertException("croissant : " + layout.safeZones().size() + " bastions et " + layout.launchpads().size() + " tremplins");
            }
            if (layout.gimmick() == null || !CroissantGimmick.TYPE.equals(layout.gimmick().type()))
            {
                throw new GameTestAssertException("croissant : pas de gimmick glace");
            }
            final List<BlockPos> braziers = layout.gimmick().positions("braseros");
            if (braziers.size() != 6)
            {
                throw new GameTestAssertException("croissant : " + braziers.size() + " braseros au lieu de 6");
            }
            for (final BlockPos brazier : braziers)
            {
                final BlockState state = level.getBlockState(brazier);
                if (!state.is(CroissantParts.BRAZIER.get()) || !state.getValue(CroissantParts.BrazierBlock.LIT))
                {
                    throw new GameTestAssertException("croissant : pas de brasero allumé en " + brazier.toShortString() + " ("
                      + state.getBlock().getName().getString() + ")");
                }
            }
            for (final BlockPos fire : layout.gimmick().positions("feu"))
            {
                final BlockState state = level.getBlockState(fire);
                if (!state.is(CroissantParts.BRAZIER.get()) || state.getValue(CroissantParts.BrazierBlock.LIT))
                {
                    throw new GameTestAssertException("croissant : le grand feu en " + fire.toShortString() + " n'est pas un brasero éteint");
                }
            }
            final ArenaLayout.Objective fire = layout.objective(layout.gimmick().text("objectif", CroissantGimmick.DEFAULT_OBJECTIVE));
            if (fire == null || !ArenaObjectives.ZONE.equals(fire.type()))
            {
                throw new GameTestAssertException("croissant : pas d'objectif zone pour le Feu de la tour");
            }
            for (final BlockPos place : fire.positions())
            {
                // the hill of the tower is centred on the great fire itself: one fights around it
                final boolean free = level.getBlockState(place).getCollisionShape(level, place).isEmpty() || level.getBlockState(place).is(CroissantParts.BRAZIER.get());
                if (!level.getBlockState(place.below()).isFaceSturdy(level, place.below(), Direction.UP) || !free)
                {
                    throw new GameTestAssertException("croissant : on ne tient pas au Feu de la tour en " + place.toShortString());
                }
            }
            final boolean donjon = BuiltInRegistries.BLOCK.containsKey(ANCHOR);
            if (layout.anchors().size() < 12)
            {
                throw new GameTestAssertException("croissant : " + layout.anchors().size() + " ancrages");
            }
            for (final BlockPos anchor : layout.anchors())
            {
                if (donjon && !ANCHOR.equals(BuiltInRegistries.BLOCK.getKey(level.getBlockState(anchor).getBlock())))
                {
                    throw new GameTestAssertException("croissant : pas d'ancrage en " + anchor.toShortString() + " ("
                      + level.getBlockState(anchor).getBlock().getName().getString() + ")");
                }
            }
            final BoundingBox box = arena.box();
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = box.minX(); x <= box.maxX(); x++)
            {
                for (int z = box.minZ(); z <= box.maxZ(); z++)
                {
                    for (int y = box.minY(); y <= box.maxY(); y++)
                    {
                        final BlockState state = level.getBlockState(pos.set(x, y, z));
                        if (state.is(Blocks.COMMAND_BLOCK) || state.is(Blocks.REPEATING_COMMAND_BLOCK) || state.is(Blocks.CHAIN_COMMAND_BLOCK))
                        {
                            throw new GameTestAssertException("croissant : bloc de commande en " + pos.toShortString());
                        }
                    }
                }
            }
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up of the gimmick tests

    private static ArenaLayout.Gimmick gimmick(final List<BlockPos> braziers, final List<BlockPos> fires)
    {
        final JsonObject data = new JsonObject();
        data.addProperty("type", CroissantGimmick.TYPE);
        data.add("braseros", positions(braziers));
        data.add("feu", positions(fires));
        data.addProperty("objectif", CroissantGimmick.DEFAULT_OBJECTIVE);
        data.addProperty("rayon", 5);
        return new ArenaLayout.Gimmick(CroissantGimmick.TYPE, data);
    }

    private static JsonArray positions(final List<BlockPos> list)
    {
        final JsonArray array = new JsonArray();
        for (final BlockPos pos : list)
        {
            final JsonArray xyz = new JsonArray();
            xyz.add(pos.getX());
            xyz.add(pos.getY());
            xyz.add(pos.getZ());
            array.add(xyz);
        }
        return array;
    }

    private static ArenaLayout layout(final List<BlockPos> braziers, final List<BlockPos> fires, final List<ArenaLayout.Objective> objectives)
    {
        return new ArenaLayout(List.of(), List.of(), List.of(), gimmick(braziers, fires), objectives, List.of());
    }

    private record Setup(MinecraftServer server, ArenaDefinition arena, ServerLevel level, ArenaLayout layout, List<ServerPlayer> players)
    {
        void stand(final ServerPlayer player, final BlockPos at)
        {
            player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        }

        List<ServerPlayer> fighters()
        {
            return ArenaTargets.fighters(level, arena);
        }

        void tick(final int times)
        {
            for (int i = 0; i < times; i++)
            {
                CroissantGimmick.INSTANCE.tick(level, arena, layout, fighters());
            }
        }

        void cleanup()
        {
            CroissantGimmick.INSTANCE.onClose(level, arena, layout);
            ArenaLayouts.clearOverride(ARENA);
            CroissantGimmick.INSTANCE.resetForTest();
            ArenaObjectives.resetForTest(level);
            ArenaObjectives.manualForTest(false);
            ArenaCamps.setResolver(null);
            for (final ServerPlayer player : players)
            {
                ArenaSessions.exit(player, true);
                ArenaSessionTests.leave(player);
            }
            ArenaPickupTests.clear(level, new BlockPos(-44, Y - 1, -44), new BlockPos(-16, Y + 10, -16));
            forceChunks(level, false);
        }
    }

    private static void run(final GameTestHelper helper, final ArenaLayout layout, final int players, final Consumer<Setup> body)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        ArenaScoring.reset();
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        ArenaObjectives.manualForTest(true);
        ArenaLayouts.override(ARENA, layout);
        ArenaObjectives.resetForTest(level);
        CroissantGimmick.INSTANCE.resetForTest();
        final List<ServerPlayer> list = new ArrayList<>();
        final Setup setup = new Setup(server, arena, level, layout, list);
        forceChunks(level, true);
        ArenaPickupTests.whenLoaded(helper, level, new BlockPos(-30, Y, -30), 200, () -> ArenaPickupTests.step(setup::cleanup, () -> {
            ArenaPickupTests.clear(level, new BlockPos(-44, Y, -44), new BlockPos(-16, Y + 10, -16));
            ArenaPickupTests.floor(level, new BlockPos(-44, Y - 1, -44), new BlockPos(-16, Y - 1, -16));
            for (int i = 0; i < players; i++)
            {
                final ServerPlayer player = ArenaSessionTests.player(helper);
                list.add(player);
                ArenaSessionTests.enter(helper, player);
                setup.stand(player, new BlockPos(-18 + i, Y, -18));
            }
            helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(setup::cleanup, () -> body.accept(setup)));
        }));
    }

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

    private static void brazier(final ServerLevel level, final BlockPos pos, final boolean lit)
    {
        level.setBlock(pos, CroissantParts.BRAZIER.get().defaultBlockState().setValue(CroissantParts.BrazierBlock.LIT, lit), Block.UPDATE_CLIENTS);
    }

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * The same blow, taken by a player of an arena without gimmick then by one of the Croissant: the second throws
     * {@code glace.knockback} (1.8) times as far.
     */
    @GameTest(template = "empty", batch = "arene_croissant_recul", timeoutTicks = 400)
    public static void knockbackIsStronger(final GameTestHelper helper)
    {
        run(helper, layout(List.of(), List.of(), List.of()), 1, setup -> {
            final ServerPlayer player = setup.players().get(0);
            final double resistance = player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            helper.assertTrue(resistance < 1, "le joueur de test ne prend aucun recul");

            ArenaLayouts.override(ARENA, ArenaLayout.EMPTY);
            player.setDeltaMovement(Vec3.ZERO);
            player.knockback(0.4, 1, 0);
            final double plain = Math.abs(player.getDeltaMovement().x);

            ArenaLayouts.override(ARENA, setup.layout());
            player.setDeltaMovement(Vec3.ZERO);
            player.knockback(0.4, 1, 0);
            final double ice = Math.abs(player.getDeltaMovement().x);

            final double factor = Config.ARENA_GLACE_KNOCKBACK.get();
            helper.assertTrue(plain > 0.01, "aucun recul sans gimmick : " + plain);
            helper.assertTrue(Math.abs(ice - plain * factor) < 1e-3, "recul sur la glace " + ice + " au lieu de " + plain + " x " + factor);
            setup.cleanup();
            helper.succeed();
        });
    }

    /**
     * Sprinting on blue ice gives the speed modifier {@code interregne:arene_glace_vitesse}; walking, or on stone, takes
     * it away; given again on the ice, it is gone after a death in the arena, and a dead player does not get it back.
     */
    @GameTest(template = "empty", batch = "arene_croissant_glace", timeoutTicks = 400)
    public static void iceSpeedGoesAtDeath(final GameTestHelper helper)
    {
        run(helper, layout(List.of(), List.of(), List.of()), 1, setup -> {
            final ServerPlayer player = setup.players().get(0);
            final BlockPos ice = new BlockPos(-25, Y - 1, -25);
            setup.level().setBlock(ice, Blocks.BLUE_ICE.defaultBlockState(), Block.UPDATE_CLIENTS);
            final AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);

            setup.stand(player, ice.above());
            player.setSprinting(true);
            setup.tick(1);
            helper.assertTrue(speed.hasModifier(CroissantGimmick.SPEED_ID), "pas de vitesse en sprintant sur la glace bleue");
            helper.assertTrue(Math.abs(speed.getModifier(CroissantGimmick.SPEED_ID).amount() - Config.ARENA_GLACE_ICE_SPEED.get()) < 1e-6,
              "vitesse sur la glace : " + speed.getModifier(CroissantGimmick.SPEED_ID).amount());

            player.setSprinting(false);
            setup.tick(1);
            helper.assertFalse(speed.hasModifier(CroissantGimmick.SPEED_ID), "la vitesse reste en marchant");

            player.setSprinting(true);
            setup.stand(player, new BlockPos(-20, Y, -20));
            setup.tick(1);
            helper.assertFalse(speed.hasModifier(CroissantGimmick.SPEED_ID), "la vitesse est donnée sur la pierre");

            setup.stand(player, ice.above());
            setup.tick(1);
            helper.assertTrue(speed.hasModifier(CroissantGimmick.SPEED_ID), "pas de vitesse au retour sur la glace");
            player.hurt(player.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(ArenaDeath.isDead(player), "le joueur n'est pas mort dans l'arène");
            helper.assertFalse(speed.hasModifier(CroissantGimmick.SPEED_ID), "la vitesse de glace survit à la mort");
            setup.tick(1);
            helper.assertFalse(speed.hasModifier(CroissantGimmick.SPEED_ID), "un mort reprend la vitesse de glace");
            setup.cleanup();
            helper.succeed();
        });
    }

    /**
     * A Blizzard: the player out of reach of the brazier is slowed, then frozen and hurt; the one by the brazier feels no
     * cold and is healed; the Blizzard's end takes the cold away.
     */
    @GameTest(template = "empty", batch = "arene_croissant_blizzard", timeoutTicks = 500)
    public static void blizzardChillsAwayFromTheBraziers(final GameTestHelper helper)
    {
        final BlockPos brazier = new BlockPos(-35, Y, -35);
        run(helper, layout(List.of(brazier), List.of(), List.of()), 2, setup -> {
            final ServerPlayer warm = setup.players().get(0);
            final ServerPlayer cold = setup.players().get(1);
            brazier(setup.level(), brazier, true);
            setup.stand(warm, brazier.east(3));
            setup.stand(cold, new BlockPos(-20, Y, -20));
            warm.setHealth(10);
            helper.assertTrue(CroissantGimmick.nearBrazier(warm.position(), List.of(brazier), 5), "le joueur près du brasero est hors de portée");
            helper.assertFalse(CroissantGimmick.nearBrazier(cold.position(), List.of(brazier), 5), "le joueur loin est à portée du brasero");

            CroissantGimmick.INSTANCE.onEventPhase(setup.level(), setup.arena(), setup.layout(), CroissantGimmick.BLIZZARD, ArenaEventClock.Phase.ACTIVE);
            helper.assertTrue(CroissantGimmick.INSTANCE.blizzard(), "le Blizzard ne souffle pas");
            setup.tick(CroissantGimmick.SLOW_TICKS + 10);
            helper.assertTrue(cold.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "pas de lenteur loin des braseros");
            helper.assertTrue(cold.getTicksFrozen() > 0, "pas de givre à l'écran loin des braseros");
            helper.assertFalse(warm.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "lenteur près du brasero");

            final float before = cold.getHealth();
            setup.tick(CroissantGimmick.FREEZE_TICKS + CroissantGimmick.FREEZE_EVERY_TICKS);
            helper.assertTrue(CroissantGimmick.INSTANCE.coldTicks(cold) >= CroissantGimmick.FREEZE_TICKS, "le froid ne s'accumule pas : "
              + CroissantGimmick.INSTANCE.coldTicks(cold));
            helper.assertTrue(cold.getHealth() < before, "le gel ne fait pas de dégâts : " + before + " -> " + cold.getHealth());
            helper.assertTrue(CroissantGimmick.INSTANCE.coldTicks(warm) == 0, "le joueur près du brasero a froid");
            helper.assertTrue(warm.getHealth() > 10, "le brasero ne soigne pas : " + warm.getHealth());

            CroissantGimmick.INSTANCE.onEventPhase(setup.level(), setup.arena(), setup.layout(), CroissantGimmick.BLIZZARD, ArenaEventClock.Phase.END);
            helper.assertFalse(CroissantGimmick.INSTANCE.blizzard(), "le Blizzard souffle encore après sa fin");
            helper.assertTrue(CroissantGimmick.INSTANCE.coldTicks(cold) == 0, "le froid reste après le Blizzard");
            setup.cleanup();
            helper.succeed();
        });
    }

    /**
     * Le Feu de la tour taken by one player: the great fire (an unlit brazier of the file) burns; in the Blizzard that
     * follows, the taker feels no cold far from every brazier while the other one freezes; the arena's closing puts the
     * fire out.
     */
    @GameTest(template = "empty", batch = "arene_croissant_feu", timeoutTicks = 500)
    public static void theTowerFireWarmsItsTakers(final GameTestHelper helper)
    {
        final BlockPos brazier = new BlockPos(-42, Y, -42);
        final BlockPos fire = new BlockPos(-30, Y + 4, -30);
        final JsonObject options = new JsonObject();
        options.addProperty("id", CroissantGimmick.DEFAULT_OBJECTIVE);
        options.addProperty("type", ArenaObjectives.ZONE);
        options.addProperty("rayon", 3);
        options.addProperty("hauteur", 4);
        final ArenaLayout.Objective objective = new ArenaLayout.Objective(CroissantGimmick.DEFAULT_OBJECTIVE, ArenaObjectives.ZONE,
          List.of(new BlockPos(-30, Y, -30)), 0, options);
        run(helper, layout(List.of(brazier), List.of(fire), List.of(objective)), 2, setup -> {
            final ServerPlayer taker = setup.players().get(0);
            final ServerPlayer other = setup.players().get(1);
            brazier(setup.level(), brazier, true);
            brazier(setup.level(), fire, false);
            setup.stand(taker, new BlockPos(-30, Y, -30));
            setup.stand(other, new BlockPos(-20, Y, -20));

            helper.assertTrue(ArenaObjectives.trigger(setup.level(), setup.arena(), CroissantGimmick.DEFAULT_OBJECTIVE, taker),
              "le Feu de la tour n'est pas un objectif de l'arène");
            helper.assertTrue(CroissantGimmick.INSTANCE.fireLit(), "le grand feu ne s'allume pas à la prise");
            helper.assertTrue(setup.level().getBlockState(fire).getValue(CroissantParts.BrazierBlock.LIT), "le brasero du grand feu reste éteint");
            helper.assertTrue(CroissantGimmick.INSTANCE.isWarm(taker), "le preneur n'est pas au chaud");
            helper.assertFalse(CroissantGimmick.INSTANCE.isWarm(other), "l'autre camp est au chaud");

            setup.stand(taker, new BlockPos(-20, Y, -24));
            CroissantGimmick.INSTANCE.onEventPhase(setup.level(), setup.arena(), setup.layout(), CroissantGimmick.BLIZZARD, ArenaEventClock.Phase.ACTIVE);
            setup.tick(CroissantGimmick.FREEZE_TICKS + 5);
            helper.assertTrue(CroissantGimmick.INSTANCE.coldTicks(taker) == 0, "le preneur du Feu a froid : " + CroissantGimmick.INSTANCE.coldTicks(taker));
            helper.assertFalse(taker.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "le preneur du Feu est ralenti par le froid");
            helper.assertTrue(CroissantGimmick.INSTANCE.coldTicks(other) >= CroissantGimmick.FREEZE_TICKS, "l'autre camp n'a pas froid");

            CroissantGimmick.INSTANCE.onClose(setup.level(), setup.arena(), setup.layout());
            helper.assertFalse(setup.level().getBlockState(fire).getValue(CroissantParts.BrazierBlock.LIT), "le grand feu reste allumé à la fermeture");
            helper.assertFalse(CroissantGimmick.INSTANCE.fireLit(), "le grand feu brûle encore après la fermeture");
            setup.cleanup();
            helper.succeed();
        });
    }
}
