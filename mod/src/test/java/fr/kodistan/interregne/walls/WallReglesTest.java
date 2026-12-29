package fr.kodistan.interregne.walls;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rules a beginner met as refusals (« trop strict, trop de rouge »), as they now stand: only a building of the
 * town stops a wall, a tower is judged on its centre, the trace is pulled straight and kept inside the town, the gate
 * sets itself, a hollow is filled in, ground the client has not loaded is no reason, the roads' gates are the roads'.
 */
class WallReglesTest
{
    private static final int GRASS = 63;
    private static final WallLevels.Level LEVEL = WallLevels.of(1);
    private static final WallLayout.Claim ALWAYS = (x, z) -> true;
    private static final List<WallTrace.Point> TRACE = List.of(p(-14, 0), p(14, 0));
    private static final BlockState PLANKS = Blocks.OAK_PLANKS.defaultBlockState();

    private static WallTrace.Point p(final int x, final int z)
    {
        return new WallTrace.Point(x, z);
    }

    private static FakeLevel meadow(final int half)
    {
        final FakeLevel level = FakeLevel.flat(Blocks.DIRT.defaultBlockState(), GRASS - 1, half);
        for (int x = -half; x <= half; x++)
        {
            for (int z = -half; z <= half; z++)
            {
                level.set(x, GRASS, z, Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }
        return level;
    }

    /** The ground as the planner and the server read it, with these buildings' boxes. */
    private static WallLayout.Ground ground(final LevelReader reader, final List<BoundingBox> boxes)
    {
        final Map<Long, Terrain.Probe> memo = new HashMap<>();
        final var emprises = WallGround.emprises(boxes);
        return (x, z) -> memo.computeIfAbsent(((long) x << 32) | (z & 0xFFFFFFFFL), k -> WallGround.probe(reader, x, z, emprises, false, cell -> false));
    }

    private static WallLayout.Ground flat()
    {
        return (x, z) -> new Terrain.Probe(70, false, false, true);
    }

    // --- 1. Obstacles ---

    @Test
    void aPlayersLoneBlockAPathPlacedLeavesAndABareTrunkAreNoObstacle()
    {
        final FakeLevel level = meadow(20);
        level.set(0, GRASS + 1, 0, PLANKS);
        level.set(-5, GRASS, 1, Blocks.COBBLESTONE.defaultBlockState());
        level.set(5, GRASS + 1, -1, Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
        for (int y = GRASS + 1; y <= GRASS + 4; y++)
        {
            level.set(9, y, 0, Blocks.OAK_LOG.defaultBlockState());
        }
        level.set(-14, GRASS + 1, 2, Blocks.CARVED_PUMPKIN.defaultBlockState());
        final WallLayout layout = WallLayout.of(TRACE, false, List.of(), LEVEL, ground(level.reader(), List.of()), ALWAYS);
        assertEquals(0, layout.blocked(), "nothing a player left outside a building turns the wall red");
        for (final WallLayout.Column column : layout.columns())
        {
            if (column.x() == 0 && column.z() == 0)
            {
                assertEquals(GRASS + 1, column.bottom(), "the wall stands on the ground under the plank, in its place");
            }
            if (column.x() == -5 && column.z() == 1)
            {
                assertEquals(GRASS, column.bottom(), "a paving block set into the ground is replaced by the wall's foot");
            }
        }
    }

    @Test
    void theSiteClearsWhatAPlayerLeftAndNothingElse()
    {
        final FakeLevel level = meadow(20);
        // A pillar taller than the wall on a stretch, a plank under the first tower
        for (int y = GRASS + 1; y <= GRASS + 12; y++)
        {
            level.set(0, y, 0, PLANKS);
        }
        level.set(-13, GRASS + 1, 1, PLANKS);
        final LevelReader reader = level.reader();
        final WallLayout.Ground ground = ground(reader, List.of());
        final WallLayout layout = WallLayout.of(TRACE, false, List.of(), LEVEL, ground, ALWAYS);
        final Map<BlockPos, BlockState> world = new HashMap<>();
        for (final WallBlocks.Step step : WallBlocks.of(reader, layout, 1, ground))
        {
            world.put(step.pos(), step.state());
        }
        for (int y = GRASS + 1; y <= GRASS + 12; y++)
        {
            final BlockState now = world.get(new BlockPos(0, y, 0));
            assertNotNull(now, "the pillar's block at y " + y + " is replaced or cleared");
            assertFalse(now.is(Blocks.OAK_PLANKS));
        }
        assertNotNull(world.get(new BlockPos(-13, GRASS + 1, 1)), "the plank under the tower is replaced by the tower");
        assertFalse(world.containsKey(new BlockPos(0, GRASS, 0)), "the natural ground under the wall is left as it is");
    }

    @Test
    void anIntactWallIsNotTornDownToBeRebuilt()
    {
        final FakeLevel level = meadow(20);
        final LevelReader reader = level.reader();
        final WallLayout.Ground ground = ground(reader, List.of());
        final WallLayout layout = WallLayout.of(TRACE, false, List.of(), LEVEL, ground, ALWAYS);
        final Set<BlockPos> solid = new HashSet<>();
        for (final WallBlocks.Step step : WallBlocks.of(reader, layout, 1, ground))
        {
            if (!step.state().isAir())
            {
                solid.add(step.pos());
                level.set(step.pos().getX(), step.pos().getY(), step.pos().getZ(), step.state());
            }
        }
        // The same wall again, over itself (a repair): no step may clear a block the wall wants there
        final Map<Long, Terrain.Probe> remembered = new HashMap<>();
        final WallLayout.Ground under = (x, z) -> remembered.computeIfAbsent(((long) x << 32) | (z & 0xFFFFFFFFL), k -> new Terrain.Probe(GRASS, false, false, true));
        for (final WallBlocks.Step step : WallBlocks.of(reader, WallLayout.of(TRACE, false, List.of(), LEVEL, under, ALWAYS), 1, under))
        {
            assertFalse(step.state().isAir() && solid.contains(step.pos()), "a repair clears the wall's own block at " + step.pos());
        }
    }

    @Test
    void onlyABuildingsFootprintBlocksWithNoMarginBeyondIt()
    {
        final FakeLevel level = meadow(20);
        // A hut 5 x 5 on the trace: its box, one block wider, is refused; the next cell is free
        final BoundingBox hut = new BoundingBox(-2, GRASS, -2, 2, GRASS + 6, 2);
        for (int x = -2; x <= 2; x++)
        {
            for (int z = -2; z <= 2; z++)
            {
                level.set(x, GRASS + 1, z, PLANKS);
            }
        }
        final WallLayout layout = WallLayout.of(TRACE, false, List.of(), LEVEL, ground(level.reader(), List.of(hut)), ALWAYS);
        assertTrue(layout.causes()[WallLayout.BATIMENT] > 0, "a wall through a building is refused");
        for (final WallLayout.Column column : layout.columns())
        {
            final boolean in = Math.abs(column.x()) <= 3 && Math.abs(column.z()) <= 3;
            assertEquals(in ? WallLayout.Status.BLOCKED : WallLayout.Status.OK, column.status(), "column at " + column.x() + ", " + column.z());
        }
        // The same hut beside the wall, its widened box one cell from the wall's side: nothing red (the old margin was 2)
        final BoundingBox beside = new BoundingBox(-2, GRASS, 6, 2, GRASS + 6, 10);
        assertEquals(0, WallLayout.of(TRACE, false, List.of(), LEVEL, ground(meadow(20).reader(), List.of(beside)), ALWAYS).blocked());
        // And the site never touches the building
        final LevelReader reader = level.reader();
        final WallLayout.Ground ground = ground(reader, List.of(hut));
        for (final WallBlocks.Step step : WallBlocks.of(reader, layout, 1, ground))
        {
            assertFalse(Math.abs(step.pos().getX()) <= 3 && Math.abs(step.pos().getZ()) <= 3, "a block set inside the building's footprint at " + step.pos());
        }
    }

    // --- 2. Towers ---

    @Test
    void aTowerIsJudgedOnItsCentre()
    {
        final FakeLevel level = meadow(30);
        // The first tower's rim reaches into a hut's box, its centre does not
        final BoundingBox rim = new BoundingBox(-19, GRASS, -1, -18, GRASS + 5, 1);
        final LevelReader reader = level.reader();
        final WallLayout.Ground ground = ground(reader, List.of(rim));
        final WallLayout layout = WallLayout.of(TRACE, false, List.of(), LEVEL, ground, ALWAYS);
        assertEquals(WallLayout.Status.OK, layout.towers().getFirst().status(), "a rim cell in a building does not condemn the tower");
        assertEquals(0, layout.blocked());
        assertTrue(layout.spared(-17, 0), "that cell is left alone");
        for (final WallBlocks.Step step : WallBlocks.of(reader, layout, 1, ground))
        {
            assertFalse(step.pos().getX() <= -17 && Math.abs(step.pos().getZ()) <= 2, "the tower builds around the building, not in it: " + step.pos());
        }
        // Its centre in the box: refused
        final BoundingBox centre = new BoundingBox(-15, GRASS, -1, -13, GRASS + 5, 1);
        final WallLayout refused = WallLayout.of(TRACE, false, List.of(), LEVEL, ground(reader, List.of(centre)), ALWAYS);
        assertEquals(WallLayout.Status.BLOCKED, refused.towers().getFirst().status());
        // Its centre outside the town: orange
        final WallLayout outside = WallLayout.of(TRACE, false, List.of(), LEVEL, ground(reader, List.of()), (x, z) -> x > -14);
        assertEquals(WallLayout.Status.OUTSIDE, outside.towers().getFirst().status());
    }

    @Test
    void aTowerOnARoadSlidesAlongItsStretch()
    {
        final Set<Long> road = new HashSet<>();
        for (int z = -40; z <= 40; z++)
        {
            road.add(WallRegistry.cell(30, z));
        }
        // The mouse puts the tower 2 blocks short of a north-south road: it goes back along the stretch, clear of it
        final WallTrace.Point slid = WallLayout.offRoad(p(28, 0), p(0, 0), road::contains);
        assertEquals(0, slid.z(), "it stays on its stretch");
        assertTrue(slid.x() <= 30 - 9 && slid.x() >= 10, "clear of the road by a tower and a gatehouse: " + slid);
        assertEquals(p(10, 0), WallLayout.offRoad(p(10, 0), p(0, 0), road::contains), "far from any road: untouched");
        // Nowhere to slide to (a road all along the stretch): left where it is, and the layout says why
        final Set<Long> along = new HashSet<>();
        for (int x = -60; x <= 60; x++)
        {
            along.add(WallRegistry.cell(x, 0));
        }
        assertEquals(p(28, 0), WallLayout.offRoad(p(28, 0), p(0, 0), along::contains));
        final WallLayout.Ground ground = (x, z) -> WallLayout.overRoad(new Terrain.Probe(70, false, false, true), x, z, along::contains);
        final WallLayout layout = WallLayout.of(List.of(p(0, 0), p(28, 0)), false, List.of(), LEVEL, ground, ALWAYS);
        assertTrue(layout.causes()[WallLayout.ROUTE] > 0);
    }

    // --- 3. Magnets ---

    @Test
    void theTraceIsPulledNorthSouthOrEastWestFirst()
    {
        final WallTrace trace = new WallTrace();
        trace.add(p(0, 0));
        assertEquals(p(20, 0), trace.snap(p(20, 10), false), "27° off the axis: still the axis (the old magnet made it a diagonal)");
        assertEquals(p(0, -20), trace.snap(p(-12, -20), false), "31° off north: north");
        assertEquals(p(19, 19), trace.snap(p(20, 17), false), "40°: a diagonal is meant");
        assertEquals(p(20, 10), trace.snap(p(20, 10), true), "free angle");
        // The fourth tower of an enclosure stops in line with the first: the closing side is straight and takes a gate
        trace.add(p(40, 0));
        trace.add(p(40, 40));
        assertEquals(p(0, 40), trace.snap(p(2, 43), false));
        assertEquals(p(10, 40), trace.snap(p(10, 43), false), "far from the first tower's line: where the mouse is, on the axis");
        final List<WallTrace.Point> closed = List.of(p(0, 0), p(40, 0), p(40, 40), p(0, 40));
        assertEquals(0, WallLayout.of(closed, true, List.of(p(0, 20)), LEVEL, flat(), ALWAYS).blocked(), "a gate holds on the closing side");
    }

    @Test
    void aDraggedTowerIsPulledIntoLineWithItsNeighbours()
    {
        final WallTrace trace = new WallTrace();
        for (final WallTrace.Point point : List.of(p(0, 0), p(40, 0), p(40, 40), p(0, 40)))
        {
            trace.add(point);
        }
        trace.close();
        // The north-east tower dragged one block askew: back in line with both neighbours, so the gates still hold
        assertEquals(p(40, 0), trace.snapMove(1, p(41, 1), false));
        assertEquals(p(50, 0), trace.snapMove(1, p(50, 2), false), "pulled along the north side");
        assertEquals(p(50, 10), trace.snapMove(1, p(50, 10), false), "far from both lines: where the mouse is");
        assertEquals(p(41, 1), trace.snapMove(1, p(41, 1), true), "free");
    }

    @Test
    void aPointPastTheLimitIsBroughtBackInside()
    {
        // The town ends at x = 90; a tower needs 5 blocks of room
        final java.util.function.Predicate<WallTrace.Point> fits = point -> point.x() + 5 <= 90 && Math.abs(point.z()) <= 85;
        assertEquals(p(85, 0), WallTrace.ramener(p(130, 0), p(0, 0), fits), "back along the stretch to the limit");
        assertEquals(p(40, 10), WallTrace.ramener(p(40, 10), p(0, 0), fits), "inside: untouched");
        assertNull(WallTrace.ramener(p(130, 0), p(120, 0), fits), "nothing on the way fits");
    }

    // --- 4. Gates ---

    @Test
    void theGateSetsItselfOnTheLongestStraightStretch()
    {
        final List<WallTrace.Point> points = List.of(p(0, 0), p(20, 0), p(20, 60), p(0, 60));
        final WallTrace.Point gate = WallLayout.bestGate(points, true, List.of(), LEVEL, flat(), ALWAYS);
        assertNotNull(gate);
        assertEquals(30, gate.z(), "the middle of a long side");
        assertTrue(gate.x() == 20 || gate.x() == 0);
        assertEquals(0, WallLayout.of(points, true, List.of(gate), LEVEL, flat(), ALWAYS).blocked());
        // A building in the middle of that side: the gate goes beside it, or to the other long side
        final WallLayout.Ground hut = (x, z) -> new Terrain.Probe(70, x >= 14 && x <= 26 && z >= 26 && z <= 34, false, true);
        final List<WallTrace.Point> north = List.of(p(0, 0), p(60, 0));
        final WallLayout.Ground onNorth = (x, z) -> new Terrain.Probe(70, x >= 27 && x <= 33 && z >= 5 && z <= 9, false, true);
        final WallTrace.Point beside = WallLayout.bestGate(north, false, List.of(), LEVEL, onNorth, ALWAYS);
        assertNotNull(beside);
        assertEquals(WallLayout.Status.OK, WallLayout.of(north, false, List.of(beside), LEVEL, onNorth, ALWAYS).gates().getFirst().status());
        assertNotNull(WallLayout.bestGate(points, true, List.of(), LEVEL, hut, ALWAYS));
        // Nothing straight and long enough: none
        assertNull(WallLayout.bestGate(List.of(p(0, 0), p(10, 0)), false, List.of(), LEVEL, flat(), ALWAYS));
        assertNull(WallLayout.bestGate(List.of(p(0, 0), p(32, 32)), false, List.of(), LEVEL, flat(), ALWAYS));
    }

    /** Rises by one every two blocks from this distance on, four in all: no step of two, but four blocks across a gatehouse. */
    private static int pente(final int distance, final int depuis)
    {
        return Math.max(0, Math.min(4, (distance - depuis + 1) / 2));
    }

    @Test
    void laPorteNeDebouchePasContreUnTalus()
    {
        // verif2: the passage is dug down to its lowest ground, and the slope it goes through ends up as a bank at the exit.
        // Drawn from the south side, so that the gate goes there on flat ground
        final List<WallTrace.Point> carre = List.of(p(60, 40), p(0, 40), p(0, 0), p(60, 0));
        assertEquals(40, WallLayout.bestGate(carre, true, List.of(), LEVEL, flat(), ALWAYS).z());
        final WallLayout.Ground talus = (x, z) -> new Terrain.Probe(65 + pente(z, 36), false, false, true);
        final WallTrace.Point gate = WallLayout.bestGate(carre, true, List.of(), LEVEL, talus, ALWAYS);
        assertNotNull(gate);
        assertTrue(gate.z() < 36, "another side, not against the bank: " + gate);
        // A bank ten blocks past the gate is as much in the way
        final WallLayout.Ground loin = (x, z) -> new Terrain.Probe(z >= 53 ? 68 : 65, false, false, true);
        assertTrue(WallLayout.bestGate(carre, true, List.of(), LEVEL, loin, ALWAYS).z() < 40);
        // Slopes on every side, the east one the gentlest: the gate goes where there is the least to dig
        final WallLayout.Ground partout = (x, z) -> new Terrain.Probe(65 + (x > 56 && z > 5 && z < 35 ? Math.min(2, (x - 56) / 2)
          : Math.max(pente(z, 36), Math.max(pente(-z, -4), pente(-x, -4)))), false, false, true);
        final WallTrace.Point moindre = WallLayout.bestGate(carre, true, List.of(), LEVEL, partout, ALWAYS);
        assertNotNull(moindre);
        assertEquals(60, moindre.x(), "the side with the least to dig");
    }

    /** A square wall built in a world whose ground rises all round it: a bank stands against the way out. */
    private record Talus(FakeLevel level, WallLayout layout, Set<Long> cells)
    {
    }

    private static Talus talus()
    {
        final FakeLevel level = new FakeLevel();
        for (int x = -45; x <= 45; x++)
        {
            for (int z = -45; z <= 45; z++)
            {
                final int sol = GRASS + pente(Math.max(Math.abs(x), Math.abs(z)), 16);
                for (int y = GRASS - 6; y < sol; y++)
                {
                    level.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
                level.set(x, sol, z, Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }
        final LevelReader reader = level.reader();
        final List<WallTrace.Point> carre = List.of(p(-20, -20), p(20, -20), p(20, 20), p(-20, 20));
        final WallLayout.Ground ground = ground(reader, List.of());
        final WallTrace.Point at = WallLayout.bestGate(carre, true, List.of(), LEVEL, ground, ALWAYS);
        assertNotNull(at, "a bank all round leaves a gate all the same");
        final WallLayout layout = WallLayout.of(carre, true, List.of(at), LEVEL, ground, ALWAYS);
        final List<WallBlocks.Step> mur = WallBlocks.of(reader, layout, 1, ground);
        final Set<Long> cells = new HashSet<>();
        mur.forEach(step -> cells.add(WallRegistry.cell(step.pos().getX(), step.pos().getZ())));
        mur.forEach(step -> level.set(step.pos().getX(), step.pos().getY(), step.pos().getZ(), step.state()));
        return new Talus(level, layout, cells);
    }

    private static boolean touche(final List<WallBlocks.Step> steps, final int x, final int z)
    {
        return steps.stream().anyMatch(step -> step.pos().getX() == x && step.pos().getZ() == z);
    }

    @Test
    void lesAbordsLaissentCeQuUnJoueurAPose()
    {
        final Talus talus = talus();
        final FakeLevel level = talus.level();
        final LevelReader reader = level.reader();
        final java.util.function.BiPredicate<Integer, Integer> libre = (x, z) -> !talus.cells().contains(WallRegistry.cell(x, z));
        final BlockPos creuse = WallApproach.steps(reader, talus.layout(), libre).getFirst().pos();
        final int x = creuse.getX();
        final int z = creuse.getZ();
        final int sol = Terrain.probe(reader, x, z).ground();
        for (final net.minecraft.world.level.block.Block bloc : List.of(Blocks.CHEST, Blocks.OAK_FENCE, Blocks.OAK_STAIRS, Blocks.LANTERN, Blocks.TORCH,
          Blocks.OAK_SIGN, Blocks.WHITE_CARPET, Blocks.RAIL, Blocks.OAK_PLANKS))
        {
            level.set(x, sol + 1, z, bloc.defaultBlockState());
            assertFalse(touche(WallApproach.steps(reader, talus.layout(), libre), x, z), "on the ground: " + bloc);
            level.set(x, sol + 1, z, Blocks.AIR.defaultBlockState());
        }
        // Buried, where the digging would reach it
        final BlockState terre = reader.getBlockState(new BlockPos(x, sol - 1, z));
        level.set(x, sol - 1, z, Blocks.CHEST.defaultBlockState());
        assertFalse(touche(WallApproach.steps(reader, talus.layout(), libre), x, z), "a buried chest");
        level.set(x, sol - 1, z, terre);
        // Grass and trees are no one's
        level.set(x, sol + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
        assertTrue(touche(WallApproach.steps(reader, talus.layout(), libre), x, z), "grass");
        level.set(x, sol + 1, z, Blocks.OAK_LOG.defaultBlockState());
        level.set(x, sol + 2, z, Blocks.OAK_LOG.defaultBlockState());
        level.set(x, sol + 3, z, Blocks.OAK_LEAVES.defaultBlockState());
        final List<WallBlocks.Step> arbre = WallApproach.steps(reader, talus.layout(), libre);
        for (int y = sol + 1; y <= sol + 3; y++)
        {
            final BlockPos tronc = new BlockPos(x, y, z);
            assertTrue(arbre.stream().anyMatch(step -> step.pos().equals(tronc) && step.state().isAir()), "a tree is felled: " + tronc);
        }
    }

    @Test
    void lesAbordsNeTouchentPasLesTerresDAutrui()
    {
        final Talus talus = talus();
        final LevelReader reader = talus.level().reader();
        final java.util.function.BiPredicate<Integer, Integer> libre = (x, z) -> !talus.cells().contains(WallRegistry.cell(x, z));
        final List<WallBlocks.Step> tout = WallApproach.steps(reader, talus.layout(), libre);
        for (final WallBlocks.Step step : tout)
        {
            final int x = step.pos().getX();
            final int z = step.pos().getZ();
            assertFalse(touche(WallApproach.steps(reader, talus.layout(), (a, b) -> libre.test(a, b) && !(a == x && b == z)), x, z), "not ours: " + step.pos());
        }
        // The other town begins at the wall: nothing is dug on its side
        final List<WallBlocks.Step> chezSoi = WallApproach.steps(reader, talus.layout(), (x, z) -> libre.test(x, z) && Math.abs(x) <= 20 && Math.abs(z) <= 20);
        assertTrue(chezSoi.stream().allMatch(step -> Math.abs(step.pos().getX()) <= 20 && Math.abs(step.pos().getZ()) <= 20));
    }

    @Test
    void leChantierOuvreLePassageDevantLaPorte()
    {
        final Talus talus = talus();
        final FakeLevel level = talus.level();
        final LevelReader reader = level.reader();
        final WallLayout layout = talus.layout();
        final Set<Long> cells = talus.cells();
        final java.util.function.BiPredicate<Integer, Integer> libre = (x, z) -> !cells.contains(WallRegistry.cell(x, z));

        final List<WallBlocks.Step> abords = WallApproach.steps(reader, layout, libre);
        assertFalse(abords.isEmpty(), "the bank against the exit is dug");
        assertTrue(abords.size() < 150, "and only it: " + abords.size());
        assertTrue(abords.stream().noneMatch(step -> cells.contains(WallRegistry.cell(step.pos().getX(), step.pos().getZ()))), "never in the wall");
        abords.forEach(step -> level.set(step.pos().getX(), step.pos().getY(), step.pos().getZ(), step.state()));

        final WallLayout.Gate gate = layout.gates().getFirst();
        for (final int side : new int[] {-1, 1})
        {
            int avant = gate.floor();
            for (int k = 1; k <= 5; k++)
            {
                final int across = side * (gate.depth() + k);
                final Terrain.Probe sol = Terrain.probe(reader, gate.x() - across * gate.uz(), gate.z() + across * gate.ux());
                assertFalse(sol.blocked());
                assertTrue(Math.abs(sol.ground() - avant) <= 1, "a step of " + (sol.ground() - avant) + " at " + across);
                assertTrue(reader.getBlockState(new BlockPos(gate.x() - across * gate.uz(), sol.ground(), gate.z() + across * gate.ux())).is(Blocks.GRASS_BLOCK));
                avant = sol.ground();
            }
        }
        assertTrue(WallApproach.steps(reader, layout, libre).isEmpty(), "built again, nothing more is dug");
        // A building against the exit: the site touches nothing there
        assertTrue(WallApproach.steps(reader, layout, (x, z) -> false).isEmpty());
    }

    @Test
    void theGateThatSetsItselfStandsOnDryLandWithAWayInAndOut()
    {
        final List<WallTrace.Point> north = List.of(p(0, 0), p(80, 0));
        // A river across the middle of the wall, eleven blocks wide
        final WallLayout.Ground river = (x, z) -> new Terrain.Probe(70, false, x >= 35 && x <= 45, true);
        final WallTrace.Point dry = WallLayout.bestGate(north, false, List.of(), LEVEL, river, ALWAYS);
        assertNotNull(dry);
        assertTrue(dry.x() + WallLayout.GATE_HALF < 35 || dry.x() - WallLayout.GATE_HALF > 45, "on the bank, not in the river: " + dry);
        // The west half runs along a moat, four blocks in front of the wall: the gate goes to the other half
        final WallLayout.Ground moat = (x, z) -> new Terrain.Probe(70, false, x <= 50 && z >= 4 && z <= 8, true);
        final WallTrace.Point open = WallLayout.bestGate(north, false, List.of(), LEVEL, moat, ALWAYS);
        assertNotNull(open);
        assertTrue(open.x() - WallLayout.PASSAGE_HALF > 50, "one walks out of it on dry land: " + open);
        // A cliff in front of the west half: the same
        final WallLayout.Ground cliff = (x, z) -> new Terrain.Probe(x <= 50 && z >= 4 ? 80 : 70, false, false, true);
        final WallTrace.Point low = WallLayout.bestGate(north, false, List.of(), LEVEL, cliff, ALWAYS);
        assertNotNull(low);
        assertTrue(low.x() - WallLayout.PASSAGE_HALF > 50, "no cliff in front of it: " + low);
        // Water everywhere: no gate sets itself, the player chooses
        assertNull(WallLayout.bestGate(north, false, List.of(), LEVEL, (x, z) -> new Terrain.Probe(70, false, true, true), ALWAYS));
    }

    @Test
    void aGateWhoseStretchIsNoLongerStraightFindsTheNearestPlace()
    {
        final List<WallTrace.Point> square = List.of(p(0, 0), p(40, 0), p(40, 40), p(0, 40));
        final WallLayout before = WallLayout.of(square, true, List.of(), LEVEL, flat(), ALWAYS);
        assertTrue(before.holds(p(20, 0)));
        // The north-east tower pulled 8 blocks south: the north side is askew, the gate no longer holds there
        final List<WallTrace.Point> moved = List.of(p(0, 0), p(40, 8), p(40, 40), p(0, 40));
        final WallLayout after = WallLayout.of(moved, true, List.of(), LEVEL, flat(), ALWAYS);
        assertFalse(after.holds(p(20, 0)));
        final WallTrace.Point spot = after.nearestSpot(p(20, 0), List.of());
        assertNotNull(spot, "another straight stretch takes it");
        assertEquals(0, WallLayout.of(moved, true, List.of(spot), LEVEL, flat(), ALWAYS).blocked());
        // A trace with no straight stretch left: nowhere
        assertNull(WallLayout.of(List.of(p(0, 0), p(30, 30)), false, List.of(), LEVEL, flat(), ALWAYS).nearestSpot(p(15, 15), List.of()));
    }

    @Test
    void theRoadsGatesAreNotAmongTheFiveAndCostNothing()
    {
        final List<WallTrace.Point> square = List.of(p(0, 0), p(160, 0), p(160, 160), p(0, 160));
        final List<WallTrace.Point> five = List.of(p(80, 0), p(160, 80), p(80, 160), p(0, 80), p(40, 0));
        // A road crosses the north side at x = 120: its gate is the sixth
        final Set<Long> road = new HashSet<>();
        for (int z = -30; z <= 30; z++)
        {
            road.add(WallRegistry.cell(120, z));
        }
        final WallLayout.Ground ground = (x, z) -> WallLayout.overRoad(new Terrain.Probe(70, false, false, true), x, z, road::contains);
        final List<WallTrace.Point> gates = new ArrayList<>(five);
        gates.addAll(WallLayout.crossings(square, true, five, road::contains));
        assertEquals(6, gates.size());
        final WallLayout layout = WallLayout.of(square, true, gates, LEVEL, ground, ALWAYS);
        assertEquals(0, layout.blocked(), "five gates and a road's: all stand");
        assertEquals(5, layout.ownGates());
        assertEquals(60 + 120 + 240 + 480, layout.gatesCost(LEVEL), "the road's gate costs nothing");
        // A sixth gate of the player's own is one too many
        final List<WallTrace.Point> six = new ArrayList<>(five);
        six.add(p(40, 160));
        final WallLayout tooMany = WallLayout.of(square, true, six, LEVEL, flat(), ALWAYS);
        assertEquals(1, tooMany.causes()[WallLayout.TROP_DE_PORTES]);
    }

    // --- 5. Unloaded ground, ravines ---

    @Test
    void groundTheClientHasNotLoadedIsNoReason()
    {
        // Half the trace is not loaded: nothing red, nothing orange, the ghost keeps the known half's heights
        final WallLayout.Ground ground = (x, z) -> x > 0 ? Terrain.LIBRE : new Terrain.Probe(70, false, false, true);
        final WallLayout layout = WallLayout.of(TRACE, false, List.of(), LEVEL, ground, ALWAYS);
        assertEquals(0, layout.blocked());
        for (final WallLayout.Column column : layout.columns())
        {
            assertEquals(74, column.top(), "column at " + column.x());
            assertEquals(71, column.bottom(), "column at " + column.x());
        }
        assertEquals(71, layout.towers().getLast().bottom(), "a tower with nothing loaded under it takes the wall's heights");
        // The real reader says the same of a chunk it does not have
        final LevelReader nowhere = (LevelReader) java.lang.reflect.Proxy.newProxyInstance(LevelReader.class.getClassLoader(), new Class<?>[] {LevelReader.class},
          (proxy, method, args) -> method.getName().equals("hasChunk") ? Boolean.FALSE : null);
        final Terrain.Probe probe = WallGround.probe(nowhere, 5, 5, WallGround.emprises(List.of()), false, cell -> false);
        assertFalse(probe.loaded());
        assertFalse(probe.blocked());
        assertTrue(WallGround.probe(nowhere, 5, 5, WallGround.emprises(List.of(new BoundingBox(0, 0, 0, 9, 9, 9))), false, cell -> false).blocked(),
          "a building is a building, loaded or not");
    }

    @Test
    void aHollowIsFilledInUnderTheWallUpToALimit()
    {
        // A ravine 15 deep, 5 wide across the trace: it used to be refused past 12
        final FakeLevel level = meadow(20);
        for (int x = -2; x <= 2; x++)
        {
            for (int z = -20; z <= 20; z++)
            {
                for (int y = GRASS - 14; y <= GRASS; y++)
                {
                    level.set(x, y, z, Blocks.AIR.defaultBlockState());
                }
                level.set(x, GRASS - 15, z, Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }
        final LevelReader reader = level.reader();
        final WallLayout.Ground ground = ground(reader, List.of());
        final WallLayout layout = WallLayout.of(TRACE, false, List.of(), LEVEL, ground, ALWAYS);
        assertEquals(0, layout.blocked(), "a 15-deep ravine is bridged");
        int earth = 0;
        int masonry = 0;
        for (final WallBlocks.Step step : WallBlocks.of(reader, layout, 1, ground))
        {
            if (step.pos().getX() == 0 && step.pos().getZ() == 0 && !step.state().isAir())
            {
                if (step.state().is(Blocks.DIRT))
                {
                    earth++;
                }
                else
                {
                    masonry++;
                    assertTrue(step.pos().getY() > GRASS - 15 + earth, "masonry above the earth");
                }
            }
        }
        assertTrue(earth >= 8, "the hollow is filled with earth under the wall, got " + earth);
        assertTrue(masonry >= LEVEL.height() && masonry <= LEVEL.height() + WallLayout.PILE + 1, "the wall on top keeps its height, got " + masonry);

        // 30 deep: refused, with its own reason
        final WallLayout.Ground pit = (x, z) -> new Terrain.Probe(Math.abs(x) <= 2 ? 40 : 70, false, false, true);
        final WallLayout deep = WallLayout.of(TRACE, false, List.of(), LEVEL, pit, ALWAYS);
        assertTrue(deep.causes()[WallLayout.RAVIN] > 0);
        assertEquals(deep.blocked(), deep.causes()[WallLayout.RAVIN], "and nothing else is blamed");
    }

    // --- 6. The offer ---

    @Test
    void theFirstWallPaysOnlyItsGatesBeyondTheFirst()
    {
        final List<WallTrace.Point> square = List.of(p(0, 0), p(160, 0), p(160, 160), p(0, 160));
        final List<WallTrace.Point> gates = List.of(p(80, 0), p(160, 80), p(80, 160), p(0, 80), p(40, 0));
        assertEquals(0, WallLayout.of(square, true, gates.subList(0, 1), LEVEL, flat(), ALWAYS).gatesCost(LEVEL), "wall, towers and first gate: nothing");
        assertEquals(60, WallLayout.of(square, true, gates.subList(0, 2), LEVEL, flat(), ALWAYS).gatesCost(LEVEL));
        assertEquals(180, WallLayout.of(square, true, gates.subList(0, 3), LEVEL, flat(), ALWAYS).gatesCost(LEVEL));
        assertEquals(420, WallLayout.of(square, true, gates.subList(0, 4), LEVEL, flat(), ALWAYS).gatesCost(LEVEL));
        final WallLayout all = WallLayout.of(square, true, gates, LEVEL, flat(), ALWAYS);
        assertEquals(900, all.gatesCost(LEVEL));
        assertEquals(2126, all.cost(LEVEL), "the full price is unchanged");
    }

    // --- 7. Refusals ---

    @Test
    void everyRefusalSaysItsOwnReason()
    {
        final Set<String> seen = new HashSet<>();
        for (int cause = 0; cause < 6; cause++)
        {
            final int[] causes = new int[6];
            causes[cause] = 1;
            assertTrue(seen.add(Walls.raison(causes)), "cause " + cause + " has its own words");
        }
    }

    /** SandboxV2, relevé en jeu : seul un tracé en L tient. L'hôtel de ville, au milieu de la ville, n'y est pour rien. */
    @Test
    void uneVilleSansRectangleNAccusePasLHotelDeVille()
    {
        final java.util.List<WallEnclos.Boite> boites = java.util.List.of(new WallEnclos.Boite(57, 83, 81, 119), new WallEnclos.Boite(58, 26, 82, 50),
          new WallEnclos.Boite(33, 51, 57, 75), new WallEnclos.Boite(83, 51, 122, 75), new WallEnclos.Boite(40, 83, 52, 95));
        final java.util.function.BiPredicate<Integer, Integer> ville = (x, z) -> x >= -16 && z >= -64 && z < 160 && x < (z < 112 ? 160 : 128);
        final java.util.function.BiPredicate<Integer, Integer> mur = (x, z) -> ville.test(x - 2, z - 2) && ville.test(x + 3, z + 3) && ville.test(x + 3, z - 2) && ville.test(x - 2, z + 3);
        final java.util.function.BiPredicate<Integer, Integer> limite = (x, z) -> ville.test(x - 3, z - 3) && ville.test(x + 4, z + 4) && ville.test(x + 4, z - 3) && ville.test(x - 3, z + 4);
        final java.util.function.BiPredicate<Integer, Integer> tour = (x, z) -> limite.test(x, z)
          && boites.stream().noneMatch(b -> x >= b.minX() - 1 && x <= b.maxX() + 1 && z >= b.minZ() - 1 && z <= b.maxZ() + 1);
        assertNull(WallEnclos.proposer(boites, 1, tour, mur, 7, 4, 3));
        assertEquals(1, WallEnclos.coupable(boites, 1, tour, mur, 7, 4), "avec les voisins, l'hôtel de ville était accusé");
        assertEquals(-1, WallEnclos.coupable(boites, 1, limite, mur, 7, 4));
    }

    @Test
    void theTownIsInsideAClosedTraceWhateverItsCentre()
    {
        final List<WallTrace.Point> carre = List.of(p(0, 0), p(40, 0), p(40, 40), p(0, 40));
        final int[][] cotes = {{20, 0, 0, 1}, {40, 20, -1, 0}, {20, 40, 0, -1}, {0, 20, 1, 0}};
        for (final int[] cote : cotes)
        {
            final WallLayout layout = WallLayout.of(carre, true, List.of(p(cote[0], cote[1])), LEVEL, flat(), ALWAYS);
            final WallLayout.Gate gate = layout.gates().getFirst();
            for (final BlockPos centre : new BlockPos[] {null, new BlockPos(20, 70, 20), new BlockPos(-300, 70, -300), new BlockPos(300, 70, 300)})
            {
                final int across = layout.interieur(gate, centre);
                assertEquals(cote[2], -across * gate.uz(), "x, " + centre);
                assertEquals(cote[3], across * gate.ux(), "z, " + centre);
            }
            assertEquals(gate.depth() - 1, gate.recul());
        }
        final WallLayout ouvert = WallLayout.of(List.of(p(0, 0), p(40, 0)), false, List.of(p(20, 0)), LEVEL, flat(), ALWAYS);
        final WallLayout.Gate gate = ouvert.gates().getFirst();
        assertEquals(1, ouvert.interieur(gate, new BlockPos(20, 70, 50)) * gate.ux());
        assertEquals(-1, ouvert.interieur(gate, new BlockPos(20, 70, -50)) * gate.ux());
    }
}
