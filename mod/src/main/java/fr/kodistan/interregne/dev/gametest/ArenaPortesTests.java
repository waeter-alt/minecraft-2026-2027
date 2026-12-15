package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLaunch;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.PortesGimmick;
import fr.kodistan.interregne.arena.gimmick.PortesParts;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Les Portes (mod/docs/arenes-gameplay.md, 4.5): the real arena placed and checked by {@code /arene verifier} (balconies,
 * launchpads, anchors, no command block left, the 16 portals and the 6 golden frames of the file there); a pass through
 * a portal that keeps the speed, boosted and capped, never less than the minimum; the Scrambling, where no portal leads
 * to itself nor to its usual way out, put back at its end; the Porte dorée, whose frame lights up, that throws the first
 * one through above the crossroads with Speed, every cooldown cleared and no new item.
 * <p>
 * The gimmick tests run on Les Portes open without being placed (ArenaSessionTests), with a layout of the test's own: two
 * portals and a golden door built on a floor at y 100, far from the build.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaPortesTests
{
    private static final String ARENA = "portes";
    private static final int Y = 100;
    private static final int JOINED = 80;
    private static final ResourceLocation ANCHOR = ResourceLocation.fromNamespaceAndPath("donjon", "ancrage");

    /** Portal A faces west at x -40, portal B faces east at x -24, both 2 wide (z -30, -29) and 3 high. */
    private static final int AX = -40;
    private static final int BX = -24;
    private static final int PZ = -30;
    private static final BlockPos DOOR = new BlockPos(-30, Y, -38);
    private static final BlockPos JUMP = new BlockPos(-20, Y, -20);

    private ArenaPortesTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The real arena

    @GameTest(template = "empty", batch = ArenaLayoutCheck.BATCH, timeoutTicks = ArenaLayoutCheck.IMPORT_TICKS)
    public static void layoutIsValid(final GameTestHelper helper)
    {
        ArenaLayoutCheck.importAndVerify(helper, ARENA, (level, arena) -> {
            final ArenaLayout layout = ArenaLayouts.get(arena);
            if (layout.safeZones().size() != 4 || layout.launchpads().size() < 8)
            {
                throw new GameTestAssertException("portes : " + layout.safeZones().size() + " balcons et " + layout.launchpads().size() + " tremplins");
            }
            final PortesGimmick.Data data = PortesGimmick.INSTANCE.data(layout);
            if (data == null || data.portals().size() != 16 || data.doors().size() != 6)
            {
                throw new GameTestAssertException("portes : gimmick " + (data == null ? "absent" : data.portals().size() + " portails, " + data.doors().size() + " portes dorées"));
            }
            for (final PortesGimmick.Portal portal : data.portals())
            {
                final Block concrete = BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(portal.colour() + "_concrete"));
                for (final BlockPos pos : portal.frame())
                {
                    if (!level.getBlockState(pos).is(concrete))
                    {
                        throw new GameTestAssertException("portes : cadre " + portal.colour() + " absent en " + pos.toShortString());
                    }
                }
                final BlockPos arrival = BlockPos.containing(portal.arrival());
                if (!level.getBlockState(arrival).isAir() || !level.getBlockState(arrival.above()).isAir() || level.getBlockState(arrival.below()).isAir())
                {
                    throw new GameTestAssertException("portes : arrivée de " + portal.colour() + " " + portal.place() + " bouchée ou dans le vide en " + arrival.toShortString());
                }
            }
            for (final PortesGimmick.GoldenDoor door : data.doors())
            {
                for (final BlockPos pos : door.frame())
                {
                    if (!level.getBlockState(pos).is(PortesParts.GOLDEN_DOOR.get()))
                    {
                        throw new GameTestAssertException("portes : cadre doré absent en " + pos.toShortString());
                    }
                }
            }
            final ArenaLayout.Objective golden = layout.objective(PortesGimmick.DOOR);
            if (golden == null || !ArenaObjectives.DOOR.equals(golden.type()) || golden.positions().size() != data.doors().size())
            {
                throw new GameTestAssertException("portes : pas d'objectif porte_doree à " + data.doors().size() + " emplacements");
            }
            final boolean donjon = BuiltInRegistries.BLOCK.containsKey(ANCHOR);
            for (final BlockPos anchor : layout.anchors())
            {
                if (donjon && !ANCHOR.equals(BuiltInRegistries.BLOCK.getKey(level.getBlockState(anchor).getBlock())))
                {
                    throw new GameTestAssertException("portes : pas d'ancrage en " + anchor.toShortString());
                }
            }
            if (layout.anchors().size() < 30)
            {
                throw new GameTestAssertException("portes : " + layout.anchors().size() + " ancrages");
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
                            throw new GameTestAssertException("portes : bloc de commande en " + pos.toShortString());
                        }
                    }
                }
            }
            if (!ArenaImporter.commands(level.getServer(), arena).isEmpty())
            {
                throw new GameTestAssertException("portes : l'arène lance encore des commandes");
            }
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up of the gimmick tests

    private static JsonArray xyz(final double x, final double y, final double z)
    {
        final JsonArray a = new JsonArray();
        a.add(x);
        a.add(y);
        a.add(z);
        return a;
    }

    private static JsonArray frame(final int x)
    {
        final JsonArray frame = new JsonArray();
        for (int y = Y - 1; y <= Y + 3; y++)
        {
            frame.add(xyz(x, y, PZ - 1));
            frame.add(xyz(x, y, PZ + 2));
        }
        frame.add(xyz(x, Y + 3, PZ));
        frame.add(xyz(x, Y + 3, PZ + 1));
        return frame;
    }

    private static JsonObject portal(final int x, final double arrivalX, final float yaw)
    {
        final JsonObject p = new JsonObject();
        p.addProperty("couleur", "lime");
        p.add("de", xyz(x, Y, PZ));
        p.add("a", xyz(x, Y + 2, PZ + 1));
        p.add("arrivee", xyz(arrivalX, Y, PZ + 1));
        p.addProperty("angle", yaw);
        p.add("cadre", frame(x));
        return p;
    }

    /** Going in at A (x -40) one comes out east of B (x -24), facing east; in at B, out west of A, facing west. */
    private static ArenaLayout layout()
    {
        final JsonObject data = new JsonObject();
        data.addProperty("type", PortesGimmick.TYPE);
        final JsonArray portals = new JsonArray();
        portals.add(portal(AX, BX + 2.5, -90));
        portals.add(portal(BX, AX - 1.5, 90));
        data.add("portails", portals);
        final JsonArray doors = new JsonArray();
        final JsonObject door = new JsonObject();
        door.add("pos", xyz(DOOR.getX(), DOOR.getY(), DOOR.getZ()));
        door.add("saut", xyz(JUMP.getX(), JUMP.getY(), JUMP.getZ()));
        final JsonArray frame = new JsonArray();
        for (int y = 0; y < 4; y++)
        {
            frame.add(xyz(DOOR.getX() - 2, Y + y, DOOR.getZ()));
            frame.add(xyz(DOOR.getX() + 2, Y + y, DOOR.getZ()));
        }
        door.add("cadre", frame);
        doors.add(door);
        data.add("portesDorees", doors);
        data.addProperty("apogeePorte", 4);
        final JsonObject options = new JsonObject();
        options.addProperty("id", PortesGimmick.DOOR);
        options.addProperty("type", ArenaObjectives.DOOR);
        options.addProperty("premiere", 1);
        options.addProperty("duree", 30);
        options.addProperty("rayon", 1.5);
        options.addProperty("hauteur", 3);
        final ArenaLayout.Objective objective = new ArenaLayout.Objective(PortesGimmick.DOOR, ArenaObjectives.DOOR, List.of(DOOR), 0, options);
        return new ArenaLayout(List.of(), List.of(), List.of(), new ArenaLayout.Gimmick(PortesGimmick.TYPE, data), List.of(objective), List.of());
    }

    private record Setup(MinecraftServer server, ArenaDefinition arena, ServerLevel level, ArenaLayout layout, PortesGimmick.Data data,
                         List<ServerPlayer> players)
    {
        void stand(final ServerPlayer player, final double x, final double z)
        {
            player.teleportTo(level, x, Y, z, 0, 0);
        }

        int now()
        {
            return server.getTickCount();
        }

        void cleanup()
        {
            ArenaLayouts.clearOverride(ARENA);
            PortesGimmick.INSTANCE.resetForTest();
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

    private static void run(final GameTestHelper helper, final int players, final Consumer<Setup> body)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        ArenaScoring.reset();
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ArenaLayout layout = layout();
        ArenaObjectives.manualForTest(true);
        ArenaLayouts.override(ARENA, layout);
        ArenaObjectives.resetForTest(level);
        PortesGimmick.INSTANCE.resetForTest();
        final PortesGimmick.Data data = PortesGimmick.INSTANCE.data(layout);
        final List<ServerPlayer> list = new ArrayList<>();
        final Setup setup = new Setup(server, arena, level, layout, data, list);
        forceChunks(level, true);
        ArenaPickupTests.whenLoaded(helper, level, new BlockPos(-30, Y, -30), 200, () -> ArenaPickupTests.step(setup::cleanup, () -> {
            ArenaPickupTests.clear(level, new BlockPos(-44, Y, -44), new BlockPos(-16, Y + 10, -16));
            ArenaPickupTests.floor(level, new BlockPos(-44, Y - 1, -44), new BlockPos(-16, Y - 1, -16));
            for (final PortesGimmick.Portal portal : data.portals())
            {
                for (final BlockPos pos : portal.frame())
                {
                    level.setBlockAndUpdate(pos, Blocks.LIME_CONCRETE.defaultBlockState());
                }
            }
            for (final BlockPos pos : data.doors().get(0).frame())
            {
                level.setBlockAndUpdate(pos, PortesParts.GOLDEN_DOOR.get().defaultBlockState());
            }
            for (int i = 0; i < players; i++)
            {
                final ServerPlayer player = ArenaSessionTests.player(helper);
                list.add(player);
                ArenaSessionTests.enter(helper, player);
                setup.stand(player, -18.5 + i, -18.5);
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

    /** One tick of the gimmick with the player moved from {@code fromX} to {@code toX} in between (z through the opening). */
    private static void move(final Setup setup, final ServerPlayer player, final double fromX, final double toX)
    {
        setup.stand(player, fromX, PZ + 1);
        PortesGimmick.INSTANCE.tick(setup.level(), setup.arena(), setup.layout(), List.of(player));
        setup.stand(player, toX, PZ + 1);
        PortesGimmick.INSTANCE.tick(setup.level(), setup.arena(), setup.layout(), List.of(player));
    }

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * The speed out of a portal, computed: a walk comes out at the minimum, a run boosted, a rush capped; always along the
     * way out, a little upwards. Then for real: a player rushing through A comes out in front of B, faster than they went
     * in, no faster than the cap, cushioned; a slow walk through B comes out west of A at the boosted speed.
     */
    @GameTest(template = "empty", batch = "arene_portes_vitesse", timeoutTicks = 400)
    public static void theSpeedIsKeptAndCapped(final GameTestHelper helper)
    {
        final double boost = Config.ARENA_PORTES_BOOST.get();
        final double max = Config.ARENA_PORTES_MAX_SPEED.get();
        final Vec3 walk = PortesGimmick.exitSpeed(new Vec3(0.1, 0, 0), -90, boost, max);
        helper.assertTrue(Math.abs(walk.horizontalDistance() - PortesGimmick.MIN_EXIT_SPEED) < 1e-6, "une marche ne sort pas au minimum : " + walk);
        final Vec3 run = PortesGimmick.exitSpeed(new Vec3(0, 0, 0.6), -90, boost, max);
        helper.assertTrue(Math.abs(run.horizontalDistance() - Math.min(max, 0.6 * (1 + boost))) < 1e-6, "une course n'est pas relancée : " + run);
        helper.assertTrue(run.x > 0 && Math.abs(run.z) < 1e-6 && run.y >= PortesGimmick.EXIT_LIFT, "la sortie ne suit pas l'angle du portail : " + run);
        final Vec3 rush = PortesGimmick.exitSpeed(new Vec3(-4, 0.2, 3), 90, boost, max);
        helper.assertTrue(Math.abs(rush.horizontalDistance() - max) < 1e-6 && rush.x < 0, "la vitesse n'est pas plafonnée : " + rush);

        run(helper, 1, setup -> {
            final ServerPlayer player = setup.players().get(0);
            try
            {
                move(setup, player, AX - 3.5, AX + 0.5);
                helper.assertTrue(Math.abs(player.getX() - (BX + 2.5)) < 0.1 && Math.abs(player.getZ() - (PZ + 1)) < 0.1,
                  "pas sorti devant le portail jumeau : " + player.position());
                final Vec3 out = player.getDeltaMovement();
                helper.assertTrue(out.x > 0 && Math.abs(out.horizontalDistance() - max) < 1e-6, "vitesse de sortie d'un élan de 4 blocs : " + out + " (plafond " + max + ")");
                helper.assertTrue(player.getYRot() == -90, "le joueur ne regarde pas vers la sortie : " + player.getYRot());
                helper.assertTrue(ArenaLaunch.inFlight(player), "la sortie de portail n'est pas amortie");

                // A second pass at once is no pass: the portals cool down for the one who went through
                move(setup, player, BX + 0.8, BX + 0.2);
                helper.assertTrue(player.getX() > BX, "repassé aussitôt sorti");

                PortesGimmick.INSTANCE.resetForTest();
                move(setup, player, BX + 1.2, BX + 0.7);
                helper.assertTrue(Math.abs(player.getX() - (AX - 1.5)) < 0.1, "pas sorti à l'ouest de A en passant B : " + player.position());
                final Vec3 slow = player.getDeltaMovement();
                helper.assertTrue(slow.x < 0 && Math.abs(slow.horizontalDistance() - Math.max(PortesGimmick.MIN_EXIT_SPEED, 0.5 * (1 + boost))) < 1e-6,
                  "vitesse de sortie d'un pas d'un demi-bloc : " + slow);
            }
            finally
            {
                setup.cleanup();
            }
            helper.succeed();
        });
    }

    /**
     * The Scrambling: a thousand draws on the real 16 portals, none leads to itself nor to its twin, each portal once. In
     * the arena, its start changes the ways out and the frames' colours, its end puts both back.
     */
    @GameTest(template = "empty", batch = "arene_portes_brouillage", timeoutTicks = 400)
    public static void theScramblingLeadsElsewhereThenIsPutBack(final GameTestHelper helper)
    {
        final int[] twin = new int[16];
        for (int i = 0; i < 16; i++)
        {
            twin[i] = i ^ 1;
        }
        final Random random = new Random(7);
        for (int i = 0; i < 1000; i++)
        {
            final int[] ways = PortesGimmick.scramble(twin, random);
            helper.assertTrue(PortesGimmick.valid(ways, twin), "brouillage invalide : " + java.util.Arrays.toString(ways));
        }
        helper.assertTrue(PortesGimmick.valid(PortesGimmick.scramble(new int[] {1, 0, 3, 2}, random), new int[] {1, 0, 3, 2}),
          "brouillage impossible avec 4 portails");

        run(helper, 1, setup -> {
            final ServerPlayer player = setup.players().get(0);
            try
            {
                // With one pair only no such permutation exists: the start and the end are checked on two pairs
                final ServerLevel level = setup.level();
                final ArenaLayout layout4 = fourPortals(setup);
                PortesGimmick.INSTANCE.onEventPhase(level, setup.arena(), layout4, PortesGimmick.SCRAMBLE, ArenaEventClock.Phase.ACTIVE);
                final int[] ways = PortesGimmick.INSTANCE.scrambledForTest();
                helper.assertTrue(ways != null && PortesGimmick.INSTANCE.scrambling(), "le brouillage ne démarre pas");
                final PortesGimmick.Data four = PortesGimmick.INSTANCE.data(layout4);
                for (int i = 0; i < ways.length; i++)
                {
                    helper.assertTrue(PortesGimmick.INSTANCE.wayOut(four, i) != four.twin()[i], "le portail " + i + " mène encore à son jumeau");
                }
                final BlockPos frameBlock = four.portals().get(0).frame().get(0);
                helper.assertTrue(!level.getBlockState(frameBlock).is(Blocks.LIME_CONCRETE), "le cadre garde sa couleur pendant le brouillage");
                PortesGimmick.INSTANCE.onEventPhase(level, setup.arena(), layout4, PortesGimmick.SCRAMBLE, ArenaEventClock.Phase.END);
                helper.assertTrue(!PortesGimmick.INSTANCE.scrambling(), "le brouillage ne s'arrête pas");
                helper.assertTrue(level.getBlockState(frameBlock).is(Blocks.LIME_CONCRETE), "le cadre ne reprend pas sa couleur");
                helper.assertTrue(PortesGimmick.INSTANCE.wayOut(four, 0) == four.twin()[0], "le portail ne mène plus à son jumeau après le brouillage");
                helper.assertTrue(player.isAlive(), "le joueur est mort pendant le brouillage");
            }
            finally
            {
                setup.cleanup();
            }
            helper.succeed();
        });
    }

    /** The test's layout with a second pair (cyan) 8 blocks north of the lime one, its frames built. */
    private static ArenaLayout fourPortals(final Setup setup)
    {
        final JsonObject data = setup.layout().gimmick().data().deepCopy();
        final JsonArray portals = data.getAsJsonArray("portails");
        for (int i = 0; i < 2; i++)
        {
            final JsonObject copy = portals.get(i).getAsJsonObject().deepCopy();
            copy.addProperty("couleur", "cyan");
            final JsonArray frame = new JsonArray();
            for (int k = 0; k < copy.getAsJsonArray("cadre").size(); k++)
            {
                final JsonArray p = copy.getAsJsonArray("cadre").get(k).getAsJsonArray();
                frame.add(xyz(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble() - 8));
            }
            copy.add("cadre", frame);
            final JsonArray de = copy.getAsJsonArray("de");
            copy.add("de", xyz(de.get(0).getAsDouble(), de.get(1).getAsDouble(), de.get(2).getAsDouble() - 8));
            final JsonArray a = copy.getAsJsonArray("a");
            copy.add("a", xyz(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble() - 8));
            portals.add(copy);
            for (final var p : frame)
            {
                final JsonArray q = p.getAsJsonArray();
                setup.level().setBlockAndUpdate(BlockPos.containing(q.get(0).getAsDouble(), q.get(1).getAsDouble(), q.get(2).getAsDouble()),
                  Blocks.CYAN_CONCRETE.defaultBlockState());
            }
        }
        return new ArenaLayout(List.of(), List.of(), List.of(), new ArenaLayout.Gimmick(PortesGimmick.TYPE, data), List.of(), List.of());
    }

    /**
     * The Porte dorée: closed, its frame dark; open, its frame lit; the first one through is thrown (in flight, cushioned)
     * towards the jump's landing, with Speed and every cooldown cleared, and no item they did not have; the frame goes dark.
     */
    @GameTest(template = "empty", batch = "arene_portes_porte_doree", timeoutTicks = 400)
    public static void theGoldenDoorThrowsAboveTheCrossroads(final GameTestHelper helper)
    {
        run(helper, 1, setup -> {
            final ServerPlayer player = setup.players().get(0);
            final BlockPos frame = setup.data().doors().get(0).frame().get(0);
            try
            {
                final ServerLevel level = setup.level();
                ArenaObjectives.tickForTest(level, setup.arena(), 1);
                PortesGimmick.INSTANCE.showDoor(level, setup.data(), ArenaObjectives.doorPlace(PortesGimmick.DOOR));
                helper.assertTrue(!level.getBlockState(frame).getValue(PortesParts.GoldenDoorBlock.OPEN), "le cadre doré brille porte fermée");
                ArenaObjectives.tickForTest(level, setup.arena(), 20);
                helper.assertTrue(ArenaObjectives.doorPlace(PortesGimmick.DOOR) == 0, "la porte dorée ne s'ouvre pas");
                PortesGimmick.INSTANCE.showDoor(level, setup.data(), ArenaObjectives.doorPlace(PortesGimmick.DOOR));
                helper.assertTrue(level.getBlockState(frame).getValue(PortesParts.GoldenDoorBlock.OPEN), "le cadre doré ne s'allume pas porte ouverte");

                final Set<Item> before = items(player);
                player.getCooldowns().addCooldown(net.minecraft.world.item.Items.ENDER_PEARL, 200);
                player.removeEffect(MobEffects.MOVEMENT_SPEED);
                setup.stand(player, DOOR.getX() + 0.5, DOOR.getZ() + 0.5);
                ArenaObjectives.tickForTest(level, setup.arena(), 1);
                helper.assertTrue(ArenaLaunch.inFlight(player), "le passeur de la porte n'est pas lancé");
                final Vec3 v = player.getDeltaMovement();
                helper.assertTrue(v.y > 0.3 && v.x > 0 && v.z > 0, "le saut ne part pas vers l'atterrissage " + JUMP.toShortString() + " : " + v);
                helper.assertTrue(player.hasEffect(MobEffects.MOVEMENT_SPEED), "pas de Vitesse après la porte dorée");
                final Set<Item> after = items(player);
                after.removeAll(before);
                helper.assertTrue(after.isEmpty(), "la porte dorée donne un objet : " + after);
                helper.assertTrue(!player.getCooldowns().isOnCooldown(net.minecraft.world.item.Items.ENDER_PEARL), "recharges pas remises à zéro par la porte dorée");
                helper.assertTrue(ArenaObjectives.doorPlace(PortesGimmick.DOOR) == -1, "la porte dorée reste ouverte");
                helper.assertTrue(!level.getBlockState(frame).getValue(PortesParts.GoldenDoorBlock.OPEN), "le cadre doré reste allumé après le passage");
            }
            finally
            {
                setup.cleanup();
            }
            helper.succeed();
        });
    }

    /**
     * {@code portes.goldenDoorSeconds} really sets how long the Porte dorée stays shut: set to 7 s (the file's default is
     * 60), the door taken reopens after 7 s exactly, not one tick sooner; changed live to 9 s, the next wait is 9 s.
     */
    @GameTest(template = "empty", batch = "arene_portes_porte_doree_reglage", timeoutTicks = 400)
    public static void theGoldenDoorSettingSetsItsInterval(final GameTestHelper helper)
    {
        final int before = Config.ARENA_PORTES_GOLDEN_DOOR_SECONDS.get();
        run(helper, 1, setup -> {
            final ServerPlayer player = setup.players().get(0);
            try
            {
                final ServerLevel level = setup.level();
                for (final int seconds : new int[] {7, 9})
                {
                    Config.ARENA_PORTES_GOLDEN_DOOR_SECONDS.set(seconds);
                    PortesGimmick.INSTANCE.tick(level, setup.arena(), setup.layout(), List.of(player));
                    setup.stand(player, -18.5, -18.5);
                    int waited = 0;
                    while (ArenaObjectives.doorPlace(PortesGimmick.DOOR) < 0 && waited < 1300)
                    {
                        ArenaObjectives.tickForTest(level, setup.arena(), 1);
                        waited++;
                    }
                    helper.assertTrue(ArenaObjectives.doorPlace(PortesGimmick.DOOR) == 0, "la porte dorée ne s'ouvre pas");
                    setup.stand(player, DOOR.getX() + 0.5, DOOR.getZ() + 0.5);
                    ArenaObjectives.tickForTest(level, setup.arena(), 1);
                    helper.assertTrue(ArenaObjectives.doorPlace(PortesGimmick.DOOR) == -1, "la porte dorée ne se ferme pas au passage");
                    setup.stand(player, -18.5, -18.5);
                    ArenaObjectives.tickForTest(level, setup.arena(), seconds * 20 - 1);
                    helper.assertTrue(ArenaObjectives.doorPlace(PortesGimmick.DOOR) == -1, "la porte dorée rouvre avant " + seconds + " s");
                    ArenaObjectives.tickForTest(level, setup.arena(), 1);
                    helper.assertTrue(ArenaObjectives.doorPlace(PortesGimmick.DOOR) == 0,
                      "la porte dorée ne rouvre pas après " + seconds + " s (réglage goldenDoorSeconds sans effet)");
                }
            }
            finally
            {
                Config.ARENA_PORTES_GOLDEN_DOOR_SECONDS.set(before);
                setup.cleanup();
            }
            helper.succeed();
        });
    }

    private static Set<Item> items(final ServerPlayer player)
    {
        final Set<Item> items = new HashSet<>();
        for (final ItemStack stack : player.getInventory().items)
        {
            if (!stack.isEmpty())
            {
                items.add(stack.getItem());
            }
        }
        for (final ItemStack stack : player.getInventory().offhand)
        {
            if (!stack.isEmpty())
            {
                items.add(stack.getItem());
            }
        }
        return items;
    }
}
