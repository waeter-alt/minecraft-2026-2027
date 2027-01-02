package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaKillCredit;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.entity.ArenaLavaBomb;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.FeuGimmick;
import fr.kodistan.interregne.arena.gimmick.FeuParts;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Le Feu (mod/docs/arenes-gameplay.md, 4.2): the real arena placed and checked by {@code /arene verifier} (4 boxes on
 * the rampart, the Forge, the chimneys, closed beds, no command block); the lava that throws back and whose kill goes
 * to the last hitter; the Eruption that raises a bed layer by layer, never lets lava out of an open bed, and puts it
 * all back; the flood of the underground, layer by layer then down, without a drop flowing, the chimneys dry and the
 * one at the bottom spat into one; a lava bomb that lands where its shadow was, hurts and pushes, and breaks nothing; the Forge whose capture
 * gives the Molten blade; the chimney that lifts; the Forge ardente (no lava, no fire, standing on the lava, a bomb that
 * only pushes), gone with the Forge.
 * <p>
 * The gimmick tests run on Les Portes, open without being placed (ArenaSessionTests), with a layout of the test's own
 * carrying the {@code feu} gimmick; they call {@link FeuGimmick} directly.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaFeuTests
{
    private static final String ARENA = "portes";
    private static final int Y = 100;
    /** After a join, the spawn invulnerability is over (as in ArenaObjectiveTests). */
    private static final int JOINED = 80;
    private static final BlockPos FROM = new BlockPos(-44, Y - 1, -44);
    private static final BlockPos TO = new BlockPos(-16, Y + 12, -16);

    private ArenaFeuTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The real arena

    /**
     * Le Feu placed in its dimension: {@code /arene verifier} finds no problem; 4 boxes, the feu gimmick with its surface
     * bed, its flood and 4 chimneys whose shafts are free and open at the ground, the Forge's places are places to stand,
     * at least 12 anchors, no lava source in a bed at rest, no empty layer in the flood, a whole Eruption that leaves
     * every block as it found it, and no command block in the build.
     */
    @GameTest(template = "empty", batch = ArenaLayoutCheck.BATCH, timeoutTicks = ArenaLayoutCheck.IMPORT_TICKS)
    public static void layoutIsValid(final GameTestHelper helper)
    {
        ArenaLayoutCheck.importAndVerify(helper, "feu", (level, arena) -> {
            final ArenaLayout layout = ArenaLayouts.get(arena);
            fail(layout.safeZones().size() != 4, "feu : " + layout.safeZones().size() + " loges");
            fail(layout.gimmick() == null || !FeuGimmick.TYPE.equals(layout.gimmick().type()), "feu : pas de gimmick feu");
            final List<BoundingBox> chimneys = layout.gimmick().boxes("cheminees");
            fail(chimneys.size() != 4, "feu : " + chimneys.size() + " cheminées");
            for (final BoundingBox chimney : chimneys)
            {
                for (final BlockPos pos : BlockPos.betweenClosed(chimney.minX(), chimney.minY() + 3, chimney.minZ(), chimney.maxX(), chimney.maxY() - 1, chimney.maxZ()))
                {
                    fail(!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty(), "feu : cheminée bouchée en " + pos.toShortString());
                }
            }
            fail(layout.gimmick().objects("lits").size() != 1 || !layout.gimmick().has("crue"), "feu : lit de surface ou crue absents");
            for (final BoundingBox chimney : chimneys)
            {
                final int mouth = FeuGimmick.mouth(level, chimney);
                fail(mouth != 87, "feu : la bouche d'une cheminée est lue à y " + mouth + " au lieu de 87");
            }
            final ArenaLayout.Objective forge = layout.objective(FeuGimmick.DEFAULT_FORGE);
            fail(forge == null || !ArenaObjectives.ZONE.equals(forge.type()) || forge.positions().size() < 2, "feu : pas de Forge à tenir");
            for (final BlockPos place : forge.positions())
            {
                fail(!level.getBlockState(place.below()).isFaceSturdy(level, place.below(), Direction.UP) || !level.getBlockState(place).isAir(),
                  "feu : on ne tient pas sur la Forge en " + place.toShortString());
            }
            fail(layout.anchors().size() < 12, "feu : " + layout.anchors().size() + " ancrages");
            final BoundingBox box = arena.box();
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = box.minX(); x <= box.maxX(); x++)
            {
                for (int z = box.minZ(); z <= box.maxZ(); z++)
                {
                    for (int y = box.minY(); y <= box.maxY(); y++)
                    {
                        final BlockState state = level.getBlockState(pos.set(x, y, z));
                        fail(state.is(Blocks.COMMAND_BLOCK) || state.is(Blocks.REPEATING_COMMAND_BLOCK) || state.is(Blocks.CHAIN_COMMAND_BLOCK),
                          "feu : bloc de commande en " + pos.toShortString());
                    }
                }
            }
            // The whole Eruption on the placed build: beds planned from it, every cell put back at the end
            for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++)
            {
                for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++)
                {
                    level.setChunkForced(x, z, true);
                    level.getChunk(x, z);
                }
            }
            try
            {
                eruptionOnTheBuild(level, arena, layout);
            }
            finally
            {
                for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++)
                {
                    for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++)
                    {
                        level.setChunkForced(x, z, false);
                    }
                }
            }
        });
    }

    private static void eruptionOnTheBuild(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        final List<FeuGimmick.Bed> beds = bedsOf(layout);
        for (final FeuGimmick.Bed bed : beds)
        {
            for (final BlockPos cell : BlockPos.betweenClosed(bed.box().minX(), bed.box().minY(), bed.box().minZ(), bed.box().maxX(), bed.box().maxY(),
              bed.box().maxZ()))
            {
                fail(level.getFluidState(cell).isSource() && lava(level, cell), "feu : source de lave dans un lit au repos en " + cell.toShortString());
            }
        }
        final List<BoundingBox> chimneys = layout.gimmick().boxes("cheminees");
        final BoundingBox crue = layout.gimmick().box("crue");
        final Map<BlockPos, BlockState> rest = snapshot(level, crue);
        final List<FeuGimmick.Layer> flood = FeuGimmick.flood(level, crue, 78, chimneys);
        final int cells = flood.stream().mapToInt(layer -> layer.cells().size()).sum();
        final StringBuilder counts = new StringBuilder();
        flood.forEach(layer -> counts.append(' ').append(crue.minY() + layer.step()).append('=').append(layer.cells().size()));
        InterregneMod.LOGGER.info("GameTest crue du Feu : {} cases, par couche :{}", cells, counts);
        fail(flood.size() != 78 - crue.minY() + 1, "feu : couche vide dans la crue :" + counts);
        fail(cells < 15000, "feu : la crue ne remplit que " + cells + " cases");

        // The whole Eruption at the calendar's pace: one call of the gimmick's tick is one tick of it
        FeuGimmick.INSTANCE.startEruption(level, arena, layout);
        long slowest = 0;
        int last = FeuGimmick.INSTANCE.raisedCells();
        int peak = last;
        boolean checkedTop = false;
        for (int tick = 0; tick < 2400 && (!checkedTop || FeuGimmick.INSTANCE.floodLevel() > 0 || FeuGimmick.INSTANCE.raisedCells() > 0); tick++)
        {
            final long from = System.nanoTime();
            FeuGimmick.INSTANCE.tick(level, arena, layout, List.of());
            slowest = Math.max(slowest, System.nanoTime() - from);
            final int raised = FeuGimmick.INSTANCE.raisedCells();
            fail(raised - last > FeuGimmick.CELLS_PER_TICK, "feu : " + (raised - last) + " cases posées en un tick");
            // at the top once every cell of the last level is in: nothing more comes
            final boolean full = raised == last;
            last = raised;
            peak = Math.max(peak, raised);
            if (!checkedTop && FeuGimmick.INSTANCE.floodLevel() == flood.size() && full)
            {
                checkedTop = true;
                for (final FeuGimmick.Layer layer : flood)
                {
                    for (final BlockPos cell : layer.cells())
                    {
                        fail(!lava(level, cell), "feu : case de crue sans lave en " + cell.toShortString());
                    }
                }
                for (final BoundingBox chimney : chimneys)
                {
                    for (final BlockPos pos : BlockPos.betweenClosed(chimney.minX(), chimney.minY(), chimney.minZ(), chimney.maxX(), chimney.maxY(),
                      chimney.maxZ()))
                    {
                        fail(lava(level, pos), "feu : lave dans une cheminée en " + pos.toShortString());
                    }
                }
            }
        }
        InterregneMod.LOGGER.info("GameTest crue du Feu : {} cases au sommet, tick le plus long {} ms", peak, slowest / 1_000_000.0);
        fail(!checkedTop, "feu : la crue n'atteint pas son sommet (" + peak + " cases)");
        fail(FeuGimmick.INSTANCE.raisedCells() != 0, "feu : la crue ne redescend pas");
        compare(level, rest, "après la redescente");

        // Raised at once, then ended by the event; then held halfway by the dev command
        FeuGimmick.INSTANCE.devTrigger(level, arena, layout, "montee");
        fail(FeuGimmick.INSTANCE.raisedCells() < cells, "feu : « montee » ne remplit que " + FeuGimmick.INSTANCE.raisedCells() + " cases");
        FeuGimmick.INSTANCE.onEventPhase(level, arena, layout, FeuGimmick.ERUPTION, ArenaEventClock.Phase.END);
        compare(level, rest, "après la fin de l'Éruption");
        fail(!FeuGimmick.INSTANCE.devTrigger(level, arena, layout, "crue50"), "feu : « crue50 » inconnu");
        fail(FeuGimmick.INSTANCE.floodLevel() != Math.round(flood.size() / 2F) || !lava(level, flood.get(0).cells().get(0)),
          "feu : « crue50 » tient le palier " + FeuGimmick.INSTANCE.floodLevel());
        FeuGimmick.INSTANCE.onClose(level, arena, layout);
        compare(level, rest, "après la fermeture");
    }

    private static Map<BlockPos, BlockState> snapshot(final ServerLevel level, final BoundingBox box)
    {
        final Map<BlockPos, BlockState> states = new HashMap<>();
        for (final BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
        {
            states.put(pos.immutable(), level.getBlockState(pos));
        }
        return states;
    }

    private static void compare(final ServerLevel level, final Map<BlockPos, BlockState> states, final String when)
    {
        states.forEach((pos, state) -> fail(!level.getBlockState(pos).equals(state),
          "feu : bloc changé " + when + " en " + pos.toShortString() + " : " + state + " devenu " + level.getBlockState(pos)));
    }

    private static void fail(final boolean failed, final String message)
    {
        if (failed)
        {
            throw new GameTestAssertException(message);
        }
    }

    private static List<FeuGimmick.Bed> bedsOf(final ArenaLayout layout)
    {
        final List<FeuGimmick.Bed> list = new ArrayList<>();
        for (final JsonObject bed : layout.gimmick().objects("lits"))
        {
            final JsonArray a = bed.getAsJsonArray("de");
            final JsonArray b = bed.getAsJsonArray("a");
            list.add(new FeuGimmick.Bed(BoundingBox.fromCorners(new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()),
              new BlockPos(b.get(0).getAsInt(), b.get(1).getAsInt(), b.get(2).getAsInt())), bed.has("inonde") && bed.get("inonde").getAsBoolean()));
        }
        return list;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up of the gimmick tests

    private static JsonArray array(final BlockPos pos)
    {
        final JsonArray array = new JsonArray();
        array.add(pos.getX());
        array.add(pos.getY());
        array.add(pos.getZ());
        return array;
    }

    private static JsonObject boxJson(final BlockPos a, final BlockPos b, final boolean flood)
    {
        final JsonObject box = new JsonObject();
        box.add("de", array(a));
        box.add("a", array(b));
        box.addProperty("inonde", flood);
        return box;
    }

    private static ArenaLayout layout(final List<JsonObject> beds, final List<JsonObject> chimneys, final List<ArenaLayout.Objective> objectives)
    {
        final JsonObject data = new JsonObject();
        data.addProperty("type", FeuGimmick.TYPE);
        data.add("volcan", array(new BlockPos(-30, Y + 10, -30)));
        final JsonArray lits = new JsonArray();
        beds.forEach(lits::add);
        data.add("lits", lits);
        final JsonArray shafts = new JsonArray();
        chimneys.forEach(shafts::add);
        data.add("cheminees", shafts);
        data.addProperty("forge", "forge");
        return new ArenaLayout(List.of(), List.of(), List.of(), new ArenaLayout.Gimmick(FeuGimmick.TYPE, data), objectives, List.of());
    }

    private record Setup(MinecraftServer server, ArenaDefinition arena, ServerLevel level, ArenaLayout layout, List<ServerPlayer> players)
    {
        void stand(final ServerPlayer player, final BlockPos at)
        {
            player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        }

        void cleanup()
        {
            FeuGimmick.INSTANCE.resetForTest(level);
            ArenaLayouts.clearOverride(ARENA);
            ArenaObjectives.resetForTest(level);
            ArenaObjectives.manualForTest(false);
            ArenaCamps.setResolver(null);
            for (final ServerPlayer player : players)
            {
                ArenaSessions.exit(player, true);
                ArenaSessionTests.leave(player);
            }
            for (final ArenaLavaBomb bomb : level.getEntitiesOfClass(ArenaLavaBomb.class, new AABB(FROM.getCenter(), TO.getCenter()).inflate(40)))
            {
                bomb.discard();
            }
            ArenaPickupTests.clear(level, FROM, TO);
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
        FeuGimmick.INSTANCE.resetForTest(level);
        final List<ServerPlayer> list = new ArrayList<>();
        final Setup setup = new Setup(server, arena, level, layout, list);
        forceChunks(level, true);
        ArenaPickupTests.whenLoaded(helper, level, new BlockPos(-30, Y, -30), 200, () -> ArenaPickupTests.step(setup::cleanup, () -> {
            ArenaPickupTests.clear(level, FROM, TO);
            ArenaPickupTests.floor(level, FROM, new BlockPos(TO.getX(), Y - 1, TO.getZ()));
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
        for (int x = FROM.getX() >> 4; x <= TO.getX() >> 4; x++)
        {
            for (int z = FROM.getZ() >> 4; z <= TO.getZ() >> 4; z++)
            {
                level.setChunkForced(x, z, forced);
            }
        }
    }

    private static void set(final ServerLevel level, final BlockPos pos, final Block block)
    {
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** A stone basin: floor at {@code y - 1}, lava at {@code y} inside, walls up to {@code top} around {@code a..b}. */
    private static void basin(final ServerLevel level, final BlockPos a, final BlockPos b, final int top)
    {
        for (final BlockPos pos : BlockPos.betweenClosed(a.getX() - 1, a.getY() - 1, a.getZ() - 1, b.getX() + 1, top, b.getZ() + 1))
        {
            final boolean inside = pos.getX() >= a.getX() && pos.getX() <= b.getX() && pos.getZ() >= a.getZ() && pos.getZ() <= b.getZ();
            if (pos.getY() == a.getY() - 1 || !inside)
            {
                set(level, pos, Blocks.STONE);
            }
            else if (pos.getY() == a.getY())
            {
                set(level, pos, Blocks.LAVA);
            }
            else
            {
                set(level, pos, Blocks.AIR);
            }
        }
    }

    private static boolean lava(final ServerLevel level, final BlockPos pos)
    {
        return level.getFluidState(pos).is(FluidTags.LAVA);
    }

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Two fighters, the victim in a pool of lava: the lava's own burn does nothing; the bounce hits once, throws up and
     * leaves a short fire, and not again at once. Hit by the other, then bounced at low health: dead, and the kill goes
     * to the hitter.
     */
    @GameTest(template = "empty", batch = "arene_feu_lave", timeoutTicks = 400)
    public static void lavaThrowsBackAndTheKillGoesToTheHitter(final GameTestHelper helper)
    {
        run(helper, layout(List.of(), List.of(), List.of()), 2, setup -> {
            final ServerPlayer victim = setup.players().get(0);
            final ServerPlayer hitter = setup.players().get(1);
            final ServerLevel level = setup.level();
            final BlockPos pool = new BlockPos(-30, Y, -30);
            basin(level, pool.offset(-1, 0, -1), pool.offset(1, 0, 1), Y + 1);
            setup.stand(victim, pool);
            helper.assertTrue(FeuGimmick.touchesLava(level, victim), "le joueur dans le bassin ne touche pas la lave");

            victim.invulnerableTime = 0;
            final float full = victim.getHealth();
            victim.hurt(level.damageSources().lava(), 4);
            helper.assertTrue(victim.getHealth() == full, "la lave brûle encore à petit feu : " + full + " -> " + victim.getHealth());

            helper.assertTrue(FeuGimmick.INSTANCE.bounce(level, victim), "pas de rebond");
            helper.assertTrue(victim.getHealth() < full, "le rebond ne fait pas de dégâts");
            helper.assertTrue(victim.getDeltaMovement().y > 0.9, "le rebond ne projette pas vers le haut : " + victim.getDeltaMovement());
            helper.assertTrue(victim.getRemainingFireTicks() > 0 && victim.getRemainingFireTicks() <= FeuGimmick.BOUNCE_FIRE_TICKS,
              "feu du rebond : " + victim.getRemainingFireTicks() + " ticks");
            helper.assertTrue(!FeuGimmick.INSTANCE.bounce(level, victim), "deux rebonds d'affilée");
            // Where the throw would land him: a test player has no client to move him, and left in the pool the
            // arena's own tick bounces him again 10 ticks later, so the bounce below fell in its cooldown
            setup.stand(victim, new BlockPos(-18, Y, -18));

            helper.runAfterDelay(FeuGimmick.BOUNCE_COOLDOWN_TICKS + 2, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                victim.invulnerableTime = 0;
                victim.hurt(level.damageSources().playerAttack(hitter), 1);
                victim.setHealth(1);
                setup.stand(victim, pool);
                helper.assertTrue(FeuGimmick.INSTANCE.bounce(level, victim), "pas de second rebond");
                final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(victim.getUUID());
                helper.assertTrue(kill != null && ArenaDeath.isDead(victim), "le joueur à 1 PV ne meurt pas au rebond");
                helper.assertTrue(Objects.equals(kill.killer(), hitter.getUUID()), "kill crédité à " + kill.killer() + " au lieu du dernier frappeur");
                setup.cleanup();
                helper.succeed();
            }));
        });
    }

    /**
     * The Eruption on a closed basin (two layers above its lava) and an open one (its second layer has a gap in its
     * wall): the first layer rises at the start, the second a pace of the calendar later, the open layer never
     * (nothing flows out); at the end every cell is air again and the lava at rest is still there. A source left in a
     * bed (a crash) is taken away by the opening.
     */
    /** From the Eruption's notice on, the Forge of the basement calls nobody; the two dry ones still do. */
    @GameTest(template = "empty", batch = "arene_feu_menace")
    public static void onlyTheBasementsForgeIsDeadlyInAnEruption(final GameTestHelper helper)
    {
        final ArenaLayout real = ArenaLayouts.get(Arenas.get("feu"));
        final ArenaEventClock.Status notice = new ArenaEventClock.Status(FeuGimmick.ERUPTION, ArenaEventClock.Phase.WARNING, 50, 100);
        for (final BlockPos forge : real.objectives().get(0).positions())
        {
            helper.assertTrue(FeuGimmick.INSTANCE.menaces(real, notice, forge) == forge.getY() < 80, "Forge mal jugée au préavis : " + forge);
            helper.assertFalse(FeuGimmick.INSTANCE.menaces(real, ArenaEventClock.Status.REST, forge), "Forge dite mortelle au repos : " + forge);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "arene_feu_eruption", timeoutTicks = 500)
    public static void theEruptionRaisesTheLavaThenTakesItBack(final GameTestHelper helper)
    {
        final BlockPos closedA = new BlockPos(-40, Y, -40);
        final BlockPos closedB = new BlockPos(-36, Y, -36);
        final BlockPos openA = new BlockPos(-30, Y, -40);
        final BlockPos openB = new BlockPos(-26, Y, -36);
        final List<JsonObject> beds = List.of(boxJson(closedA.above(), closedB.above(2), false), boxJson(openA.above(), openB.above(2), false));
        run(helper, layout(beds, List.of(), List.of()), 1, setup -> {
            final ServerLevel level = setup.level();
            basin(level, closedA, closedB, Y + 3);
            basin(level, openA, openB, Y + 3);
            final BlockPos gap = new BlockPos(openB.getX() + 1, Y + 2, -38);
            set(level, gap, Blocks.AIR);
            final BlockPos outside = gap.east();
            set(level, outside, Blocks.AIR);

            FeuGimmick.INSTANCE.onEventPhase(level, setup.arena(), setup.layout(), FeuGimmick.ERUPTION, ArenaEventClock.Phase.ACTIVE);
            helper.assertTrue(lava(level, closedA.above()) && lava(level, closedB.above()), "la première couche ne monte pas");
            helper.assertTrue(!lava(level, closedA.above(2)), "la seconde couche monte trop tôt");
            helper.assertTrue(lava(level, openA.above()), "la première couche du bassin ouvert (fermée) ne monte pas");
            helper.runAfterDelay(2, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                tickUntil(helper, setup, 2);
                helper.assertTrue(lava(level, closedA.above(2)) && lava(level, closedB.above(2)), "la seconde couche ne monte pas");
                for (final BlockPos pos : BlockPos.betweenClosed(openA.above(2), openB.above(2)))
                {
                    helper.assertTrue(!lava(level, pos), "de la lave posée dans une couche ouverte en " + pos.toShortString());
                }
                helper.runAfterDelay(40, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                    helper.assertTrue(!lava(level, gap) && !lava(level, outside), "la lave a coulé hors de son lit");
                    FeuGimmick.INSTANCE.onEventPhase(level, setup.arena(), setup.layout(), FeuGimmick.ERUPTION, ArenaEventClock.Phase.END);
                    for (final BlockPos pos : BlockPos.betweenClosed(closedA.above(), closedB.above(2)))
                    {
                        helper.assertTrue(level.getBlockState(pos).isAir(), "lave restée en " + pos.toShortString() + " après l'Éruption");
                    }
                    helper.assertTrue(lava(level, closedA) && lava(level, closedB), "la lave au repos a disparu");
                    helper.assertTrue(FeuGimmick.INSTANCE.raisedCells() == 0, "des cases notées restent");

                    set(level, closedA.above(), Blocks.LAVA);
                    FeuGimmick.INSTANCE.onOpen(level, setup.arena(), setup.layout());
                    helper.assertTrue(level.getBlockState(closedA.above()).isAir(), "une source restée dans un lit survit à l'ouverture");
                    setup.cleanup();
                    helper.succeed();
                }));
            }));
        });
    }

    /** The gimmick's own ticks until the lava stands at this level. */
    private static void tickUntil(final GameTestHelper helper, final Setup setup, final int wanted)
    {
        for (int tick = 0; tick < 3000 && FeuGimmick.INSTANCE.floodLevel() != wanted; tick++)
        {
            FeuGimmick.INSTANCE.tick(setup.level(), setup.arena(), setup.layout(), List.of());
        }
        helper.assertTrue(FeuGimmick.INSTANCE.floodLevel() == wanted, "palier " + FeuGimmick.INSTANCE.floodLevel() + " au lieu de " + wanted);
    }

    /**
     * The flood in a walled basin with an opening in one wall and a chimney in a corner: its first layer at the start,
     * then by level up to the top; nothing flows through the opening, the chimney stays dry; whoever is under the lava at
     * the bottom ends up in the chimney, hit once; back down by level; the closing gives every block back, light
     * included, and nothing flows afterwards.
     */
    @GameTest(template = "empty", batch = "arene_feu_crue", timeoutTicks = 600)
    public static void theFloodRisesByLevelAndNothingFlows(final GameTestHelper helper)
    {
        // under arena.feu.floodTop (78), over the arena's deathBelow
        final BlockPos a = new BlockPos(-40, 66, -40);
        final BlockPos b = new BlockPos(-34, 66, -34);
        final BlockPos boxA = a.above();
        final BlockPos boxB = b.above(6);
        final BlockPos shaftA = new BlockPos(-36, 66, -36);
        final BlockPos shaftB = new BlockPos(-35, 73, -35);
        final BlockPos light = new BlockPos(-39, 68, -39);
        final BlockPos gap = new BlockPos(a.getX() - 1, 68, -37);
        final BlockPos outside = gap.west();
        final JsonObject crue = boxJson(boxA, boxB, false);
        final ArenaLayout layout = layout(List.of(), List.of(boxJson(shaftA, shaftB, false)), List.of());
        layout.gimmick().data().add("crue", crue);
        run(helper, layout, 1, setup -> {
            final ServerLevel level = setup.level();
            final ServerPlayer player = setup.players().get(0);
            basin(level, a, b, 73);
            for (final BlockPos pos : BlockPos.betweenClosed(shaftA.getX(), 66, shaftA.getZ(), shaftB.getX(), 66, shaftB.getZ()))
            {
                set(level, pos, Blocks.STONE);
            }
            set(level, light, Blocks.LIGHT);
            set(level, gap, Blocks.AIR);
            set(level, outside, Blocks.AIR);
            set(level, outside.below(), Blocks.STONE);
            final BoundingBox whole = BoundingBox.fromCorners(new BlockPos(a.getX() - 2, 65, a.getZ() - 2), new BlockPos(b.getX() + 1, 73, b.getZ() + 1));
            final Map<BlockPos, BlockState> rest = snapshot(level, whole);
            final BlockPos cell = new BlockPos(-38, 67, -38);

            FeuGimmick.INSTANCE.onEventPhase(level, setup.arena(), setup.layout(), FeuGimmick.ERUPTION, ArenaEventClock.Phase.ACTIVE);
            helper.assertTrue(FeuGimmick.INSTANCE.floodLevel() == 1 && lava(level, cell) && !lava(level, cell.above()),
              "au départ, la première couche seule n'est pas montée");
            tickUntil(helper, setup, 3);
            helper.assertTrue(lava(level, cell.above(2)) && !lava(level, cell.above(3)), "à mi-montée, la crue n'est pas à sa troisième couche");
            tickUntil(helper, setup, 6);
            helper.assertTrue(lava(level, cell.above(5)) && lava(level, light) && !lava(level, cell.above(6)), "le sommet de la crue est faux");
            for (final BlockPos pos : BlockPos.betweenClosed(shaftA.above(), shaftB))
            {
                helper.assertTrue(!lava(level, pos), "de la lave dans la cheminée en " + pos.toShortString());
            }
            helper.assertTrue(FeuGimmick.INSTANCE.submerged(level, cell.above(2)), "une case noyée n'est pas dite noyée");

            setup.stand(player, new BlockPos(-39, 67, -37));
            final GameType mode = player.gameMode.getGameModeForPlayer();
            player.setGameMode(GameType.SPECTATOR);
            final Vec3 watching = player.position();
            FeuGimmick.INSTANCE.tick(level, setup.arena(), setup.layout(), List.of(player));
            helper.assertTrue(player.position().equals(watching), "un spectateur dans la lave est emporté : " + player.position());
            player.setGameMode(mode);
            final float full = player.getHealth();
            FeuGimmick.INSTANCE.tick(level, setup.arena(), setup.layout(), List.of(player));
            final float after = player.getHealth();
            helper.assertTrue(player.getX() > shaftA.getX() && player.getX() < shaftB.getX() + 1 && player.getZ() > shaftA.getZ()
              && player.getZ() < shaftB.getZ() + 1, "le joueur sous la lave n'est pas recraché dans la cheminée : " + player.position());
            helper.assertTrue(after < full, "le joueur sous la lave ne prend pas son coup");
            helper.assertTrue(player.getRemainingFireTicks() <= 0 && player.getDeltaMovement().y > 0.5,
              "la cheminée ne porte pas le joueur recraché : " + player.getDeltaMovement() + ", feu " + player.getRemainingFireTicks());
            FeuGimmick.INSTANCE.tick(level, setup.arena(), setup.layout(), List.of(player));
            helper.assertTrue(player.getHealth() == after, "un second coup dans la cheminée");
            setup.stand(player, new BlockPos(-18, Y, -18));

            // the fluid ticks of the layers fire meanwhile (30 ticks): all cancelled
            helper.runAfterDelay(60, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                helper.assertTrue(level.getBlockState(gap).isAir() && level.getBlockState(outside).isAir(), "la lave a coulé par l'ouverture");
                for (final BlockPos pos : BlockPos.betweenClosed(whole.minX(), whole.minY(), whole.minZ(), whole.maxX(), whole.maxY(), whole.maxZ()))
                {
                    helper.assertTrue(!lava(level, pos) || level.getFluidState(pos).isSource(), "lave coulante en " + pos.toShortString());
                }
                tickUntil(helper, setup, 2);
                helper.assertTrue(lava(level, cell.above()) && !lava(level, cell.above(2)), "à la redescente, la crue n'est pas à sa deuxième couche");
                FeuGimmick.INSTANCE.onClose(level, setup.arena(), setup.layout());
                compare(level, rest, "après la fermeture");
                helper.assertTrue(FeuGimmick.INSTANCE.raisedCells() == 0, "des cases notées restent");
                helper.runAfterDelay(40, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                    compare(level, rest, "après le dégel");
                    setup.cleanup();
                    helper.succeed();
                }));
            }));
        });
    }

    /**
     * A bomb from above, aimed at a fighter's feet: its shadow is sent before it lands, it lands, hurts the fighter and
     * pushes them; a fighter out of its radius is untouched; it breaks no block and is gone.
     */
    @GameTest(template = "empty", batch = "arene_feu_bombe", timeoutTicks = 400)
    public static void aLavaBombLandsOnItsShadowAndHurts(final GameTestHelper helper)
    {
        run(helper, layout(List.of(), List.of(), List.of()), 2, setup -> {
            final ServerLevel level = setup.level();
            final ServerPlayer target = setup.players().get(0);
            final ServerPlayer far = setup.players().get(1);
            setup.stand(target, new BlockPos(-30, Y, -30));
            setup.stand(far, new BlockPos(-22, Y, -30));
            final float targetBefore = target.getHealth();
            final float farBefore = far.getHealth();
            final int shadows = FeuGimmick.INSTANCE.shadowsSent();
            final Vec3 landing = new Vec3(-29.5, Y, -29.5);
            final ArenaLavaBomb bomb = FeuGimmick.INSTANCE.bomb(level, setup.arena(), new Vec3(-30, Y + 10, -38), landing);
            helper.assertTrue(bomb != null && bomb.isAlive(), "pas de bombe");
            helper.assertTrue(!bomb.shouldBeSaved(), "la bombe serait sauvée");
            final int flight = bomb.ticksLeft();
            // Le chunk d'arrivée ne fait pas toujours tourner ses entités dès le premier tick d'un monde de test neuf :
            // la bombe peut atterrir quelques ticks après son vol. On attend donc qu'elle disparaisse (au plus 60 ticks de plus).
            whenLanded(helper, bomb, flight + 5, 60, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                helper.assertTrue(!bomb.isAlive(), "la bombe n'a pas atterri");
                helper.assertTrue(FeuGimmick.INSTANCE.shadowsSent() > shadows, "aucune ombre envoyée avant l'impact");
                helper.assertTrue(target.getHealth() < targetBefore, "la bombe ne blesse pas : " + targetBefore + " -> " + target.getHealth());
                helper.assertTrue(far.getHealth() == farBefore, "un joueur hors du rayon est touché");
                helper.assertTrue(level.getBlockState(BlockPos.containing(landing).below()).is(Blocks.STONE), "la bombe a cassé le sol");
                helper.assertTrue(level.getBlockState(BlockPos.containing(landing)).isAir(), "la bombe a posé un bloc");
                setup.cleanup();
                helper.succeed();
            }));
        });
    }

    /** Lance {@code check} une fois la bombe disparue, ou au bout de {@code margin} ticks d'attente si elle vole encore. */
    private static void whenLanded(final GameTestHelper helper, final ArenaLavaBomb bomb, final int delay, final int margin, final Runnable check)
    {
        helper.runAfterDelay(delay, () -> {
            if (bomb.isAlive() && margin > 0)
            {
                whenLanded(helper, bomb, 1, margin - 1, check);
                return;
            }
            check.run();
        });
    }

    /**
     * The volcano never aims under a roof: a fighter covered by rock (the cavern, the islet under the Forge) is not a
     * target, no bomb's arc meets a block, and a fighter out in the open still is.
     */
    @GameTest(template = "empty", batch = "arene_feu_bombe_toit", timeoutTicks = 400)
    public static void aLavaBombNeverGoesThroughRock(final GameTestHelper helper)
    {
        run(helper, layout(List.of(), List.of(), List.of()), 2, setup -> {
            final ServerLevel level = setup.level();
            final ServerPlayer covered = setup.players().get(0);
            final ServerPlayer open = setup.players().get(1);
            final BlockPos under = new BlockPos(-38, Y, -38);
            for (final BlockPos pos : BlockPos.betweenClosed(under.offset(-4, 3, -4), under.offset(4, 3, 4)))
            {
                set(level, pos, Blocks.STONE);
            }
            setup.stand(covered, under);
            setup.stand(open, new BlockPos(-22, Y, -22));
            final Vec3 volcano = new Vec3(-29.5, Y + 11.5, -29.5);
            helper.assertTrue(!FeuGimmick.clearFlight(level, volcano, new Vec3(-37.5, Y, -37.5)), "l'arc vers le joueur abrité passe à travers le toit");
            helper.assertTrue(FeuGimmick.clearFlight(level, volcano, new Vec3(-21.5, Y, -21.5)), "l'arc vers le joueur à découvert est jugé bouché");
            int aimedOpen = 0;
            for (int i = 0; i < 40; i++)
            {
                final ArenaLavaBomb bomb = FeuGimmick.INSTANCE.launchBomb(level, setup.arena(), setup.layout(), List.of(covered, open));
                if (bomb == null)
                {
                    continue;
                }
                final Vec3 at = bomb.landing();
                helper.assertTrue(Math.abs(at.x - under.getX() - 0.5) > 4.5 || Math.abs(at.z - under.getZ() - 0.5) > 4.5 || at.y > Y + 3,
                  "une bombe vise le joueur sous le toit : " + at);
                helper.assertTrue(FeuGimmick.clearFlight(level, volcano, at), "une bombe tirée traverse un bloc : " + at);
                if (at.distanceToSqr(open.position()) < 9)
                {
                    aimedOpen++;
                }
                bomb.discard();
            }
            helper.assertTrue(aimedOpen > 0, "le joueur à découvert n'est jamais visé");
            setup.cleanup();
            helper.succeed();
        });
    }

    /**
     * The Forge taken: its capturer gets the Molten blade, whose blows hurt more than before and set on fire; a dead
     * player loses it. A chimney lifts whoever stands in it, then pops them out at its top.
     */
    @GameTest(template = "empty", batch = "arene_feu_forge", timeoutTicks = 400)
    public static void theForgeGivesTheMoltenBladeAndTheChimneyLifts(final GameTestHelper helper)
    {
        final JsonObject options = new JsonObject();
        options.addProperty("rayon", 3);
        options.addProperty("hauteur", 3);
        final ArenaLayout.Objective forge = new ArenaLayout.Objective("forge", ArenaObjectives.ZONE, List.of(new BlockPos(-30, Y, -30)), 0, options);
        final BlockPos shaftA = new BlockPos(-40, Y, -20);
        final BlockPos shaftB = new BlockPos(-39, Y + 8, -19);
        run(helper, layout(List.of(), List.of(boxJson(shaftA, shaftB, false)), List.of(forge)), 2, setup -> {
            final ServerLevel level = setup.level();
            final ServerPlayer smith = setup.players().get(0);
            final ServerPlayer victim = setup.players().get(1);
            setup.stand(smith, new BlockPos(-24, Y, -24));
            setup.stand(victim, new BlockPos(-23, Y, -24));

            victim.invulnerableTime = 0;
            float before = victim.getHealth();
            victim.hurt(level.damageSources().playerAttack(smith), 4);
            final float plain = before - victim.getHealth();
            helper.assertTrue(plain > 0, "le coup témoin ne porte pas");
            victim.setHealth(victim.getMaxHealth());

            helper.assertTrue(ArenaObjectives.trigger(level, setup.arena(), "forge", smith), "la Forge ne se prend pas");
            helper.assertTrue(FeuGimmick.INSTANCE.isMolten(smith), "pas de Lame en fusion après la prise de la Forge");
            helper.assertTrue(smith.hasEffect(FeuParts.forgeArdente()), "pas d'effet Forge ardente après la prise de la Forge");
            helper.assertTrue(!FeuGimmick.INSTANCE.isMolten(victim), "Lame en fusion donnée à qui n'a pas pris la Forge");
            victim.invulnerableTime = 0;
            victim.clearFire();
            before = victim.getHealth();
            victim.hurt(level.damageSources().playerAttack(smith), 4);
            final float molten = before - victim.getHealth();
            helper.assertTrue(molten > plain + 0.01F, "la Lame en fusion ne frappe pas plus fort : " + plain + " puis " + molten);
            helper.assertTrue(victim.getRemainingFireTicks() > 0, "la Lame en fusion n'enflamme pas");

            // The chimney: inside its shaft, lifted; at its top, popped out towards the volcano and cushioned
            final BoundingBox shaft = BoundingBox.fromCorners(shaftA, shaftB);
            setup.stand(victim, shaftA);
            helper.assertTrue(!FeuGimmick.INSTANCE.lift(level, victim, shaft, new Vec3(-30, Y + 10, -30)), "pop en bas de la cheminée");
            helper.assertTrue(victim.getDeltaMovement().y >= 0.85, "la cheminée ne soulève pas : " + victim.getDeltaMovement());
            setup.stand(victim, shaftB.above());
            helper.assertTrue(FeuGimmick.INSTANCE.lift(level, victim, shaft, new Vec3(-30, Y + 10, -30)), "pas de pop en haut de la cheminée");
            helper.assertTrue(victim.getDeltaMovement().x > 0 && victim.getDeltaMovement().y > 0.5, "le pop ne pousse pas vers le volcan : "
              + victim.getDeltaMovement());

            ArenaSessions.exit(smith, true);
            helper.assertTrue(!FeuGimmick.INSTANCE.isMolten(smith), "la Lame en fusion survit à la sortie");
            helper.assertTrue(!smith.hasEffect(FeuParts.forgeArdente()), "l'effet Forge ardente survit à la sortie");
            setup.cleanup();
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Forge ardente

    /**
     * The Forge's capturer in a pool of lava for 60 ticks, burnt by the lava and by fire each tick: no health lost, not
     * on fire, never thrown, and they stand on the lava source. The Forge cooled: no effect, no standing on the lava, and
     * the same player is thrown back as anyone else.
     */
    @GameTest(template = "empty", batch = "arene_feu_forge_ardente", timeoutTicks = 400)
    public static void theForgeMakesItsCampImmuneToLava(final GameTestHelper helper)
    {
        run(helper, layout(List.of(), List.of(), List.of()), 1, setup -> {
            final ServerPlayer smith = setup.players().get(0);
            final ServerLevel level = setup.level();
            final BlockPos pool = new BlockPos(-30, Y, -30);
            basin(level, pool.offset(-1, 0, -1), pool.offset(1, 0, 1), Y + 1);
            setup.stand(smith, pool);
            helper.assertTrue(FeuGimmick.touchesLava(level, smith), "le joueur dans le bassin ne touche pas la lave");
            helper.assertTrue(!smith.canStandOnFluid(Fluids.LAVA.getSource(false)), "on tient sur la lave sans la Forge");

            FeuGimmick.INSTANCE.giveMolten(smith);
            helper.assertTrue(smith.hasEffect(FeuParts.forgeArdente()), "pas d'effet Forge ardente");
            final MobEffectInstance effect = smith.getEffect(FeuParts.forgeArdente());
            helper.assertTrue(effect != null && effect.getDuration() <= FeuGimmick.MOLTEN_SECONDS * 20, "l'effet dure plus que la Forge");
            helper.assertTrue(smith.canStandOnFluid(Fluids.LAVA.getSource(false)), "la Forge ardente ne fait pas tenir sur la lave");
            helper.assertTrue(!smith.canStandOnFluid(Fluids.WATER.getSource(false)), "la Forge ardente fait tenir sur l'eau");
            smith.setDeltaMovement(Vec3.ZERO);
            final float full = smith.getHealth();
            burn(helper, setup, smith, pool, 60, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                helper.assertTrue(smith.getHealth() == full, "la Forge ardente laisse brûler : " + full + " -> " + smith.getHealth());
                helper.assertTrue(smith.getRemainingFireTicks() <= 0, "le joueur de la Forge est en feu : " + smith.getRemainingFireTicks());
                helper.assertTrue(smith.getDeltaMovement().y < 0.5, "le joueur de la Forge rebondit sur la lave : " + smith.getDeltaMovement());

                FeuGimmick.INSTANCE.cool(smith);
                helper.assertTrue(!smith.hasEffect(FeuParts.forgeArdente()), "l'effet survit à la fin de la Forge");
                helper.assertTrue(!smith.canStandOnFluid(Fluids.LAVA.getSource(false)), "on tient encore sur la lave après la Forge");
                helper.assertTrue(FeuGimmick.INSTANCE.bounce(level, smith), "pas de rebond après la Forge");
                helper.assertTrue(smith.getDeltaMovement().y > 0.9, "sans la Forge, la lave ne projette pas : " + smith.getDeltaMovement());
                helper.assertTrue(smith.getHealth() < full, "sans la Forge, le rebond ne blesse pas");
                setup.cleanup();
                helper.succeed();
            }));
        });
    }

    /**
     * One tick in the pool, burnt by the lava, by fire and by being on fire, then the gimmick's tick; again the next
     * tick, {@code ticks} times, then {@code then}. One runnable scheduled at a time: a GameTest's runnable that
     * schedules many while the test's tick map is walked may be run a second time.
     */
    private static void burn(final GameTestHelper helper, final Setup setup, final ServerPlayer smith, final BlockPos pool, final int ticks,
      final Runnable then)
    {
        if (ticks <= 0)
        {
            then.run();
            return;
        }
        ArenaPickupTests.step(setup::cleanup, () -> {
            final ServerLevel level = setup.level();
            setup.stand(smith, pool);
            smith.invulnerableTime = 0;
            smith.lavaHurt();
            smith.invulnerableTime = 0;
            smith.hurt(level.damageSources().inFire(), 2);
            smith.invulnerableTime = 0;
            smith.hurt(level.damageSources().onFire(), 2);
            FeuGimmick.INSTANCE.tick(level, setup.arena(), setup.layout(), List.of(smith));
        });
        helper.runAfterDelay(1, () -> burn(helper, setup, smith, pool, ticks - 1, then));
    }

    /**
     * A bomb lands between two fighters, one of the Forge's camp: both are pushed away, the Forge's one neither hurt nor
     * set on fire, the other hurt.
     */
    @GameTest(template = "empty", batch = "arene_feu_forge_bombe", timeoutTicks = 400)
    public static void aBombPushesButSparesTheForgeCamp(final GameTestHelper helper)
    {
        run(helper, layout(List.of(), List.of(), List.of()), 2, setup -> {
            final ServerLevel level = setup.level();
            final ServerPlayer smith = setup.players().get(0);
            final ServerPlayer other = setup.players().get(1);
            setup.stand(smith, new BlockPos(-31, Y, -30));
            setup.stand(other, new BlockPos(-29, Y, -30));
            FeuGimmick.INSTANCE.giveMolten(smith);
            smith.setDeltaMovement(Vec3.ZERO);
            other.setDeltaMovement(Vec3.ZERO);
            final float smithBefore = smith.getHealth();
            final float otherBefore = other.getHealth();
            final Vec3 landing = new Vec3(-29.5, Y, -29.5);
            final ArenaLavaBomb bomb = FeuGimmick.INSTANCE.bomb(level, setup.arena(), new Vec3(-30, Y + 10, -38), landing);
            helper.assertTrue(bomb != null && bomb.isAlive(), "pas de bombe");
            helper.runAfterDelay(bomb.ticksLeft() + 5, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                helper.assertTrue(!bomb.isAlive(), "la bombe n'a pas atterri");
                final Vec3 push = smith.getDeltaMovement();
                helper.assertTrue(Math.sqrt(push.x * push.x + push.z * push.z) > 0.3 && push.x < 0,
                  "la bombe ne pousse plus le joueur de la Forge : " + push);
                helper.assertTrue(smith.getHealth() == smithBefore, "la bombe blesse le joueur de la Forge : " + smithBefore + " -> " + smith.getHealth());
                helper.assertTrue(smith.getRemainingFireTicks() <= 0, "la bombe enflamme le joueur de la Forge");
                helper.assertTrue(other.getHealth() < otherBefore, "la bombe ne blesse plus l'autre joueur : " + otherBefore + " -> " + other.getHealth());
                setup.cleanup();
                helper.succeed();
            }));
        });
    }

    /**
     * A short Forge (30 ticks): the effect never lasts longer, and when the Forge ends the gimmick takes the effect away
     * itself (a test player is not ticked: the effect would not run out on its own).
     */
    @GameTest(template = "empty", batch = "arene_feu_forge_fin", timeoutTicks = 300)
    public static void theForgeArdenteGoesWithTheForge(final GameTestHelper helper)
    {
        run(helper, layout(List.of(), List.of(), List.of()), 1, setup -> {
            final ServerLevel level = setup.level();
            final ServerPlayer smith = setup.players().get(0);
            FeuGimmick.INSTANCE.giveMolten(smith, 30);
            final MobEffectInstance effect = smith.getEffect(FeuParts.forgeArdente());
            helper.assertTrue(effect != null && effect.getDuration() <= 30, "effet absent ou plus long que la Forge : " + effect);
            helper.runAfterDelay(40, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                FeuGimmick.INSTANCE.tick(level, setup.arena(), setup.layout(), List.of(smith));
                helper.assertTrue(!FeuGimmick.INSTANCE.isMolten(smith), "la Forge ne finit pas");
                helper.assertTrue(!smith.hasEffect(FeuParts.forgeArdente()), "l'effet Forge ardente survit à la Forge");
                helper.assertTrue(!smith.canStandOnFluid(Fluids.LAVA.getSource(false)), "on tient encore sur la lave après la Forge");
                setup.cleanup();
                helper.succeed();
            }));
        });
    }
}
