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
import fr.kodistan.interregne.arena.gimmick.TenebresGimmick;
import fr.kodistan.interregne.arena.gimmick.TenebresParts;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaFxPayload;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Les Ténèbres (mod/docs/arenes-gameplay.md, 4.6): the real arena placed and checked by {@code /arene verifier} (4
 * tribunes, the listening points on sculk sensors, anchors, the Flame's base, no command block); the noise that a
 * sprint makes heard by an enemy and that a crouch keeps silent; the blackout's Darkness put back on a player who
 * respawns in the middle of it; the Flame that turns up at the blackout, lights its carrier's surroundings, and goes
 * back to its base when the carrier leaves.
 * <p>
 * The gimmick tests run on Les Portes, open without being placed (ArenaSessionTests), with a layout of the test's own
 * carrying the {@code tenebres} gimmick; they call {@link TenebresGimmick} directly and tick the objectives by hand.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaTenebresTests
{
    private static final String ARENA = "portes";
    private static final int Y = 100;
    private static final int JOINED = 80;
    private static final ResourceLocation ANCHOR = ResourceLocation.fromNamespaceAndPath("donjon", "ancrage");
    private static final BlockPos SENSOR = new BlockPos(-30, Y, -30);
    private static final BlockPos FLAME_BASE = new BlockPos(-30, Y, -24);

    private ArenaTenebresTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The real arena

    @GameTest(template = "empty", batch = ArenaLayoutCheck.BATCH, timeoutTicks = ArenaLayoutCheck.IMPORT_TICKS)
    public static void layoutIsValid(final GameTestHelper helper)
    {
        ArenaLayoutCheck.importAndVerify(helper, "tenebres", (level, arena) -> {
            final ArenaLayout layout = ArenaLayouts.get(arena);
            if (layout.safeZones().size() != 4)
            {
                throw new GameTestAssertException("tenebres : " + layout.safeZones().size() + " tribunes");
            }
            if (layout.gimmick() == null || !"tenebres".equals(layout.gimmick().type()))
            {
                throw new GameTestAssertException("tenebres : pas de gimmick tenebres");
            }
            final List<BlockPos> sensors = layout.gimmick().positions("capteurs");
            if (sensors.size() < 40)
            {
                throw new GameTestAssertException("tenebres : " + sensors.size() + " points d'écoute");
            }
            for (final BlockPos sensor : sensors)
            {
                if (!level.getBlockState(sensor).is(Blocks.SCULK_SENSOR))
                {
                    throw new GameTestAssertException("tenebres : pas de capteur en " + sensor.toShortString() + " ("
                      + level.getBlockState(sensor).getBlock().getName().getString() + ")");
                }
            }
            final boolean donjon = BuiltInRegistries.BLOCK.containsKey(ANCHOR);
            for (final BlockPos anchor : layout.anchors())
            {
                if (donjon && !ANCHOR.equals(BuiltInRegistries.BLOCK.getKey(level.getBlockState(anchor).getBlock())))
                {
                    throw new GameTestAssertException("tenebres : pas d'ancrage en " + anchor.toShortString());
                }
            }
            if (layout.anchors().size() < 12)
            {
                throw new GameTestAssertException("tenebres : " + layout.anchors().size() + " ancrages");
            }
            final ArenaLayout.Objective flame = layout.objective(TenebresGimmick.FLAME);
            if (flame == null || !ArenaObjectives.CARRIER.equals(flame.type()))
            {
                throw new GameTestAssertException("tenebres : pas de Flamme à porter");
            }
            final BlockPos base = flame.positions().get(0);
            if (!level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP) || !level.getBlockState(base).isAir())
            {
                throw new GameTestAssertException("tenebres : on ne tient pas sur la base de la Flamme " + base.toShortString());
            }
            if (!ArenaImporter.commands(level.getServer(), arena).isEmpty())
            {
                throw new GameTestAssertException("tenebres : l'import liste encore des commandes");
            }
            final BoundingBox box = arena.box();
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int lights = 0;
            for (int x = box.minX(); x <= box.maxX(); x++)
            {
                for (int z = box.minZ(); z <= box.maxZ(); z++)
                {
                    for (int y = box.minY(); y <= box.maxY(); y++)
                    {
                        final BlockState state = level.getBlockState(pos.set(x, y, z));
                        if (state.is(Blocks.COMMAND_BLOCK) || state.is(Blocks.REPEATING_COMMAND_BLOCK) || state.is(Blocks.CHAIN_COMMAND_BLOCK))
                        {
                            throw new GameTestAssertException("tenebres : bloc de commande en " + pos.toShortString());
                        }
                        if (state.is(Blocks.LANTERN) || state.is(Blocks.SOUL_LANTERN))
                        {
                            lights++;
                        }
                    }
                }
            }
            if (lights < 30)
            {
                throw new GameTestAssertException("tenebres : " + lights + " lanternes, l'arène est trop noire pour s'y repérer");
            }
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up of the gimmick tests

    private static ArenaLayout.Gimmick gimmick()
    {
        final JsonObject data = new JsonObject();
        data.addProperty("type", "tenebres");
        final JsonArray sensors = new JsonArray();
        final JsonArray one = new JsonArray();
        one.add(SENSOR.getX());
        one.add(SENSOR.getY());
        one.add(SENSOR.getZ());
        sensors.add(one);
        data.add("capteurs", sensors);
        return new ArenaLayout.Gimmick("tenebres", data);
    }

    private static ArenaLayout.Objective flame()
    {
        final JsonObject options = new JsonObject();
        options.addProperty("id", TenebresGimmick.FLAME);
        options.addProperty("type", ArenaObjectives.CARRIER);
        options.addProperty("objet", BuiltInRegistries.ITEM.getKey(TenebresParts.FLAME_ITEM.get()).toString());
        options.addProperty("auDepart", false);
        return new ArenaLayout.Objective(TenebresGimmick.FLAME, ArenaObjectives.CARRIER, List.of(FLAME_BASE), 0, options);
    }

    private record Setup(MinecraftServer server, ArenaDefinition arena, ServerLevel level, ArenaLayout layout, List<ServerPlayer> players,
                         List<ServerPlayer> heard)
    {
        void stand(final ServerPlayer player, final BlockPos at)
        {
            player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        }

        void tick(final int times)
        {
            for (int i = 0; i < times; i++)
            {
                TenebresGimmick.INSTANCE.tick(level, arena, layout, ArenaTargets.fighters(level, arena));
            }
        }

        void cleanup()
        {
            TenebresGimmick.INSTANCE.sinkForTest(null);
            TenebresGimmick.INSTANCE.onClose(level, arena, layout);
            TenebresGimmick.INSTANCE.resetForTest();
            ArenaLayouts.clearOverride(ARENA);
            ArenaObjectives.resetForTest(level);
            ArenaObjectives.manualForTest(false);
            ArenaCamps.setResolver(null);
            for (final ServerPlayer player : players)
            {
                player.removeEffect(MobEffects.DARKNESS);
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
        TenebresGimmick.INSTANCE.resetForTest();
        final List<ServerPlayer> heard = new ArrayList<>();
        TenebresGimmick.INSTANCE.sinkForTest((player, wave) -> {
            if (TenebresGimmick.FX_WAVE.equals(wave.kind()))
            {
                heard.add(player);
            }
        });
        final List<ServerPlayer> list = new ArrayList<>();
        final Setup setup = new Setup(server, arena, level, layout, list, heard);
        forceChunks(level, true);
        ArenaPickupTests.whenLoaded(helper, level, new BlockPos(-30, Y, -30), 200, () -> ArenaPickupTests.step(setup::cleanup, () -> {
            ArenaPickupTests.clear(level, new BlockPos(-44, Y, -44), new BlockPos(-16, Y + 10, -16));
            ArenaPickupTests.floor(level, new BlockPos(-44, Y - 1, -44), new BlockPos(-16, Y - 1, -16));
            level.setBlockAndUpdate(SENSOR, Blocks.SCULK_SENSOR.defaultBlockState());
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

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * A runner sprints 3 blocks from a listening point: the enemy 10 blocks away gets a wave, the runner none. The same
     * runner crouching, then on a black carpet, sends nothing; out of every point's reach, nothing either.
     */
    @GameTest(template = "empty", batch = "arene_tenebres_bruit", timeoutTicks = 400)
    public static void aSprintIsHeardACrouchIsNot(final GameTestHelper helper)
    {
        final ArenaLayout layout = new ArenaLayout(List.of(), List.of(), List.of(), gimmick(), List.of(), List.of());
        run(helper, layout, 2, setup -> {
            final ServerPlayer runner = setup.players().get(0);
            final ServerPlayer listener = setup.players().get(1);
            setup.stand(runner, SENSOR.offset(3, 0, 0));
            setup.stand(listener, SENSOR.offset(3, 0, 10));

            runner.setShiftKeyDown(true);
            runner.setSprinting(true);
            setup.tick(1);
            helper.assertTrue(setup.heard().isEmpty(), "un joueur accroupi fait du bruit");

            runner.setShiftKeyDown(false);
            setup.level().setBlockAndUpdate(runner.blockPosition(), Blocks.BLACK_CARPET.defaultBlockState());
            setup.tick(1);
            helper.assertTrue(setup.heard().isEmpty(), "une course sur le tapis noir fait du bruit");
            setup.level().setBlockAndUpdate(runner.blockPosition(), Blocks.AIR.defaultBlockState());

            setup.tick(1);
            helper.assertTrue(setup.heard().size() == 1 && setup.heard().get(0) == listener,
              "la course près d'un capteur n'envoie pas d'onde à l'ennemi : " + setup.heard().size());

            setup.heard().clear();
            setup.tick(TenebresGimmick.NOISE_COOLDOWN_TICKS + 1);
            helper.assertTrue(setup.heard().size() == 1, "une course continue n'envoie pas une onde par seconde : " + setup.heard().size());

            setup.heard().clear();
            runner.setSprinting(false);
            setup.tick(TenebresGimmick.NOISE_COOLDOWN_TICKS + 1);
            helper.assertTrue(setup.heard().isEmpty(), "une marche fait du bruit");

            setup.stand(runner, SENSOR.offset(Config.ARENA_TENEBRES_NOISE_RADIUS.get() + 4, 0, 0));
            runner.setSprinting(true);
            setup.tick(TenebresGimmick.NOISE_COOLDOWN_TICKS + 1);
            helper.assertTrue(setup.heard().isEmpty(), "une course loin de tout capteur est entendue");

            setup.stand(listener, SENSOR.offset(0, 0, 3));
            final List<ServerPlayer> blow = TenebresGimmick.INSTANCE.noise(setup.level(), setup.arena(), setup.layout(), listener,
              TenebresGimmick.Noise.BLOW);
            helper.assertTrue(blow.size() == 1 && blow.get(0) == runner, "un coup près d'un capteur n'est pas entendu");
            runner.setSprinting(false);
            setup.cleanup();
            helper.succeed();
        });
    }

    /**
     * A spell of a kit (Spell Engine: an indirect magic hurt from its caster) and a shot are heard as a shot, a bare
     * hand as a blow; a hurt with no player behind it, or on oneself, is no one's noise. The caster close to a
     * listening point gets a wave sent to the enemy.
     */
    @GameTest(template = "empty", batch = "arene_tenebres_sort", timeoutTicks = 400)
    public static void aSpellGivesItsCasterAway(final GameTestHelper helper)
    {
        final ArenaLayout layout = new ArenaLayout(List.of(), List.of(), List.of(), gimmick(), List.of(), List.of());
        run(helper, layout, 2, setup -> {
            final ServerPlayer caster = setup.players().get(0);
            final ServerPlayer target = setup.players().get(1);
            setup.stand(caster, SENSOR.offset(3, 0, 0));
            setup.stand(target, SENSOR.offset(3, 0, 10));
            final var sources = target.damageSources();
            helper.assertTrue(TenebresParts.noiseOf(sources.indirectMagic(caster, caster), target) == TenebresGimmick.Noise.SHOT,
              "un sort n'est pas entendu comme un tir");
            helper.assertTrue(TenebresParts.noiseOf(sources.playerAttack(caster), target) == TenebresGimmick.Noise.BLOW,
              "un coup de poing n'est pas entendu comme un coup");
            helper.assertTrue(TenebresParts.noiseOf(sources.magic(), target) == null, "un dégât sans lanceur fait du bruit");
            helper.assertTrue(TenebresParts.noiseOf(sources.indirectMagic(target, target), target) == null, "se blesser soi-même fait du bruit");

            final List<ServerPlayer> told = TenebresGimmick.INSTANCE.noise(setup.level(), setup.arena(), setup.layout(), caster,
              TenebresParts.noiseOf(sources.indirectMagic(caster, caster), target));
            helper.assertTrue(told.size() == 1 && told.get(0) == target, "le sort près d'un capteur n'envoie pas d'onde à l'ennemi");
            setup.cleanup();
            helper.succeed();
        });
    }

    /**
     * During the blackout every living fighter has Darkness; one who dies loses it (the respawn clears every effect) and
     * has it back within a second of coming back; after the blackout, nobody keeps it.
     */
    @GameTest(template = "empty", batch = "arene_tenebres_panne", timeoutTicks = 600)
    public static void theDarknessComesBackAfterARespawn(final GameTestHelper helper)
    {
        final ArenaLayout layout = new ArenaLayout(List.of(), List.of(), List.of(), gimmick(), List.of(flame()), List.of());
        run(helper, layout, 2, setup -> {
            final ServerPlayer victim = setup.players().get(0);
            final ServerPlayer other = setup.players().get(1);
            TenebresGimmick.INSTANCE.onEventPhase(setup.level(), setup.arena(), setup.layout(), TenebresGimmick.BLACKOUT, ArenaEventClock.Phase.ACTIVE);
            helper.assertTrue(TenebresGimmick.INSTANCE.blackout(), "la panne ne commence pas");
            helper.assertTrue(victim.hasEffect(MobEffects.DARKNESS) && other.hasEffect(MobEffects.DARKNESS), "pas d'Obscurité au début de la panne");

            victim.hurt(victim.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(ArenaDeath.isDead(victim), "pas mort");
            helper.runAfterDelay(Config.ARENA_RESPAWN_SECONDS.get() * 20 + 3, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                helper.assertTrue(!ArenaDeath.isDead(victim), "pas réapparu");
                setup.tick(20);
                helper.assertTrue(victim.hasEffect(MobEffects.DARKNESS), "l'Obscurité n'est pas remise après la réapparition");
                helper.assertTrue(other.hasEffect(MobEffects.DARKNESS), "l'Obscurité s'éteint sur un joueur resté en vie");

                TenebresGimmick.INSTANCE.onEventPhase(setup.level(), setup.arena(), setup.layout(), TenebresGimmick.BLACKOUT, ArenaEventClock.Phase.END);
                helper.assertTrue(!victim.hasEffect(MobEffects.DARKNESS) && !other.hasEffect(MobEffects.DARKNESS), "l'Obscurité reste après la panne");
                setup.tick(20);
                helper.assertTrue(!victim.hasEffect(MobEffects.DARKNESS), "l'Obscurité revient hors panne");
                setup.cleanup();
                helper.succeed();
            }));
        });
    }

    /**
     * The Flame is not at its base before the first blackout; the blackout brings it, a fighter picks it up and glows;
     * within 6 blocks of them nobody has Darkness, farther away everyone; the carrier leaves the arena, the Flame is
     * back at its base, carried by nobody.
     */
    @GameTest(template = "empty", batch = "arene_tenebres_flamme", timeoutTicks = 400)
    public static void theFlameLightsItsCarrierAndGoesBackWhenTheyLeave(final GameTestHelper helper)
    {
        final ArenaLayout layout = new ArenaLayout(List.of(), List.of(), List.of(), gimmick(), List.of(flame()), List.of());
        run(helper, layout, 3, setup -> {
            final ServerPlayer carrier = setup.players().get(0);
            final ServerPlayer near = setup.players().get(1);
            final ServerPlayer far = setup.players().get(2);

            ArenaObjectives.tickForTest(setup.level(), setup.arena(), 1);
            setup.stand(carrier, FLAME_BASE);
            ArenaObjectives.tickForTest(setup.level(), setup.arena(), 1);
            helper.assertTrue(ArenaObjectives.carrier(TenebresGimmick.FLAME) == null, "la Flamme se ramasse avant la première panne");

            TenebresGimmick.INSTANCE.onEventPhase(setup.level(), setup.arena(), setup.layout(), TenebresGimmick.BLACKOUT, ArenaEventClock.Phase.ACTIVE);
            setup.stand(carrier, FLAME_BASE.offset(3, 0, 0));
            ArenaObjectives.tickForTest(setup.level(), setup.arena(), 1);
            setup.stand(carrier, FLAME_BASE);
            ArenaObjectives.tickForTest(setup.level(), setup.arena(), 1);
            helper.assertTrue(carrier.getUUID().equals(ArenaObjectives.carrier(TenebresGimmick.FLAME)), "la Flamme n'est pas ramassée pendant la panne");
            ArenaObjectives.tickForTest(setup.level(), setup.arena(), 2);
            helper.assertTrue(carrier.hasEffect(MobEffects.GLOWING), "le porteur de la Flamme ne brille pas");

            setup.stand(near, FLAME_BASE.offset(4, 0, 0));
            setup.stand(far, FLAME_BASE.offset(14, 0, 0));
            setup.tick(20);
            helper.assertTrue(!carrier.hasEffect(MobEffects.DARKNESS), "le porteur de la Flamme est dans l'Obscurité");
            helper.assertTrue(!near.hasEffect(MobEffects.DARKNESS), "la Flamme n'éclaire pas à 4 blocs");
            helper.assertTrue(far.hasEffect(MobEffects.DARKNESS), "la Flamme éclaire à 14 blocs");

            ArenaSessions.exit(carrier, true);
            ArenaObjectives.tickForTest(setup.level(), setup.arena(), 1);
            helper.assertTrue(ArenaObjectives.carrier(TenebresGimmick.FLAME) == null, "la Flamme reste portée par un joueur sorti");
            helper.assertTrue(ArenaObjectives.atBase(TenebresGimmick.FLAME), "la Flamme ne revient pas à sa base quand son porteur sort");
            setup.cleanup();
            helper.succeed();
        });
    }
}
