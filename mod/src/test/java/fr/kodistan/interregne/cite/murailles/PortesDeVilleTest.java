package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteShots;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.murailles.Rempart.CityGate;
import fr.kodistan.interregne.cite.murailles.Rempart.Cote;
import fr.kodistan.interregne.cite.rues.Rues;
import fr.kodistan.interregne.cite.rues.Seuils;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The gate towers of the inner walls (conception B2a §4.2 a): the wall walk goes on through each one, the street goes under
 * it with room for a rider, the curtain leaves the tower's box to it, its roof climbs toward its ridge. Kept apart from
 * MurailleTest, which the other wall tasks change.
 */
class PortesDeVilleTest
{
    private static final Rempart REMPART = MurailleVueTest.REMPART;

    private static List<MemoryCanvas> scene;

    /** The curtains, the gate towers, the streets and the thresholds, the later one over the earlier as the world gets them. */
    private static List<MemoryCanvas> scene()
    {
        if (scene == null)
        {
            final List<String> order = new ArrayList<>();
            for (final CityGate g : REMPART.cityGates())
            {
                order.add("courtine_" + g.cote().index);
            }
            order.add(PortesDeVille.ID);
            order.add(Rues.ID);
            order.add(Seuils.ID);
            final List<MemoryCanvas> parts = new ArrayList<>();
            for (final String id : order)
            {
                parts.add(MurailleVueTest.build(id));
            }
            scene = parts;
        }
        return scene;
    }

    private static BlockState at(final int x, final int y, final int z)
    {
        final List<MemoryCanvas> parts = scene();
        for (int i = parts.size() - 1; i >= 0; i--)
        {
            if (parts.get(i).drawn(x, y, z))
            {
                return parts.get(i).get(x, y, z);
            }
        }
        return null;
    }

    private static boolean solid(final int x, final int y, final int z)
    {
        final BlockState s = at(x, y, z);
        if (s == null)
        {
            return y <= MurailleVueTest.TERRAIN.ground(x, z);
        }
        return !(s.getBlock() instanceof DoorBlock) && !(s.getBlock() instanceof LadderBlock) && !s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    private static boolean standing(final int x, final int feet, final int z)
    {
        return !solid(x, feet, z) && !solid(x, feet + 1, z) && solid(x, feet - 1, z);
    }

    /** Every standing place reachable from {@code start} without leaving the box nor the heights y0..y1, walking a block up or down. */
    private static LongOpenHashSet reach(final int[] start, final int x0, final int z0, final int x1, final int z1, final int y0, final int y1)
    {
        final LongOpenHashSet seen = new LongOpenHashSet();
        final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        seen.add(BlockPos.asLong(start[0], start[1], start[2]));
        queue.enqueue(BlockPos.asLong(start[0], start[1], start[2]));
        while (!queue.isEmpty())
        {
            final long p = queue.dequeueLong();
            final int x = BlockPos.getX(p);
            final int y = BlockPos.getY(p);
            final int z = BlockPos.getZ(p);
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                final int nx = x + d.getStepX();
                final int nz = z + d.getStepZ();
                if (nx < x0 || nx > x1 || nz < z0 || nz > z1)
                {
                    continue;
                }
                for (final int dy : new int[] {1, 0, -1})
                {
                    final int ny = y + dy;
                    if (ny >= y0 && ny <= y1 && standing(nx, ny, nz))
                    {
                        if (seen.add(BlockPos.asLong(nx, ny, nz)))
                        {
                            queue.enqueue(BlockPos.asLong(nx, ny, nz));
                        }
                        break;
                    }
                }
            }
        }
        return seen;
    }

    /** The standing place nearest to {@code y} in the column under the frame point (s, d) of a wall, or null. */
    private static int[] stand(final Cote w, final double s, final double d, final int y, final int span)
    {
        final double[] p = w.at(s, d);
        final int x = (int) Math.floor(p[0]);
        final int z = (int) Math.floor(p[1]);
        for (int k = 0; k <= span; k++)
        {
            for (final int yy : new int[] {y + k, y - k})
            {
                if (standing(x, yy, z))
                {
                    return new int[] {x, yy, z};
                }
            }
        }
        return null;
    }

    private static int[] box(final CityGate g, final double margin)
    {
        final int[] b = MurailleVueTest.box(g.cote(), g.s0() - margin, g.s1() + margin, g.d0() - margin, g.d1() + margin);
        return b;
    }

    @Test
    void everyInnerPassageHasItsGateTower()
    {
        int passages = 0;
        for (final Cote w : REMPART.cotes)
        {
            if (!w.outer)
            {
                passages += w.seg.openings.size();
            }
        }
        assertTrue(passages > 0, "no passage through an inner wall in the plan");
        assertTrue(REMPART.cityGates().size() == passages, REMPART.cityGates().size() + " gate towers for " + passages + " passages");
    }

    @Test
    void theWallWalkGoesOnThroughEveryGateTower()
    {
        final List<String> problems = new ArrayList<>();
        for (final CityGate g : REMPART.cityGates())
        {
            final Cote w = g.cote();
            final int floor = PortesDeVille.floor(g);
            final int[] before = stand(w, g.s0() - 3, 0, w.walkAt(g.s0() - 3) + 1, 2);
            final int[] after = stand(w, g.s1() + 3, 0, w.walkAt(g.s1() + 3) + 1, 2);
            if (before == null || after == null)
            {
                problems.add("wall " + w.index + ": no wall walk to stand on either side of the gate tower at s=" + (int) g.opening().s());
                continue;
            }
            final int[] b = box(g, 6);
            // On the walk and in the hall only: going down to the street and back up would prove nothing
            final LongOpenHashSet reached = reach(before, b[0], b[1], b[2], b[3], floor - 2, PortesDeVille.highFloor(g) + 4);
            if (!reached.contains(BlockPos.asLong(after[0], after[1], after[2])))
            {
                problems.add("wall " + w.index + ": the wall walk stops at the gate tower at s=" + (int) g.opening().s() + " (from " + before[0] + " " + before[1] + " " + before[2]
                  + " to " + after[0] + " " + after[1] + " " + after[2] + ", " + reached.size() + " places reached)");
            }
            // And the hall itself is crossed at its floor
            final int[] hall = stand(w, g.opening().s(), 0, PortesDeVille.floorAt(g, g.opening().s()) + 1, 0);
            if (hall == null || !reached.contains(BlockPos.asLong(hall[0], hall[1], hall[2])))
            {
                problems.add("wall " + w.index + ": the hall of the gate tower at s=" + (int) g.opening().s() + " is not on the way of the wall walk");
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void theStreetGoesUnderEveryGateTowerWithRoomToSpare()
    {
        final List<String> problems = new ArrayList<>();
        for (final CityGate g : REMPART.cityGates())
        {
            final Cote w = g.cote();
            final Rues.Grid grid = Rues.grid(MurailleVueTest.PLAN);
            final double[] a = w.at(g.opening().s(), g.d0() - 6);
            final double[] c = w.at(g.opening().s(), g.d1() + 6);
            final int ax = (int) Math.floor(a[0]);
            final int az = (int) Math.floor(a[1]);
            final int cx = (int) Math.floor(c[0]);
            final int cz = (int) Math.floor(c[1]);
            final int[] from = stand(w, g.opening().s(), g.d0() - 6, Math.max(grid.level(ax, az), MurailleVueTest.TERRAIN.ground(ax, az)) + 1, 3);
            final int[] to = stand(w, g.opening().s(), g.d1() + 6, Math.max(grid.level(cx, cz), MurailleVueTest.TERRAIN.ground(cx, cz)) + 1, 3);
            if (from == null || to == null)
            {
                problems.add("wall " + w.index + ": no street to stand on either side of the gate tower at s=" + (int) g.opening().s());
                continue;
            }
            final int[] b = box(g, 8);
            final int floor = PortesDeVille.floor(g);
            final LongOpenHashSet reached = reach(from, b[0], b[1], b[2], b[3], Math.min(from[1], to[1]) - 6, floor - 3);
            if (!reached.contains(BlockPos.asLong(to[0], to[1], to[2])))
            {
                problems.add("wall " + w.index + ": cannot walk under the gate tower at s=" + (int) g.opening().s());
            }
            // Headroom in the middle of the vault, all the way through
            for (double d = g.d0(); d < g.d1(); d += 0.5)
            {
                final double[] p = w.at(g.opening().s(), d);
                final int x = (int) Math.floor(p[0]);
                final int z = (int) Math.floor(p[1]);
                final int street = Math.max(grid.level(x, z), MurailleVueTest.TERRAIN.ground(x, z));
                for (int y = street + 1; y <= street + 4; y++)
                {
                    final BlockState s = at(x, y, z);
                    if (solid(x, y, z) && problems.size() < 20)
                    {
                        problems.add("wall " + w.index + ": " + s.getBlock().getName().getString() + " in the vault at " + x + " " + y + " " + z + " (street at " + street + ")");
                    }
                }
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void theCurtainNoLongerDressesThePassageOfAGateTower()
    {
        for (final CityGate g : REMPART.cityGates())
        {
            final MemoryCanvas curtain = MurailleVueTest.build("courtine_" + g.cote().index);
            final int[] b = box(g, 1);
            final List<String> drawn = new ArrayList<>();
            for (int x = b[0]; x <= b[2]; x++)
            {
                for (int z = b[1]; z <= b[3]; z++)
                {
                    // Under the walk: the vault is the tower's (what the curtain draws above it, the hall covers)
                    for (int y = 40; y < PortesDeVille.floor(g) && g.holds(x, z) && drawn.size() < 5; y++)
                    {
                        final BlockState s = curtain.drawn(x, y, z) ? curtain.get(x, y, z) : null;
                        if (s != null && (s.getBlock() instanceof net.minecraft.world.level.block.LanternBlock || s.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock))
                        {
                            drawn.add(s.getBlock().getName().getString() + " at " + x + " " + y + " " + z);
                        }
                    }
                }
            }
            assertTrue(drawn.isEmpty(), "the curtain " + g.cote().index + " still dresses the passage of its gate tower: " + drawn);
        }
    }

    @Test
    void roofTilesClimbTowardTheRidge()
    {
        final MemoryCanvas c = MurailleVueTest.build(PortesDeVille.ID);
        final List<String> problems = new ArrayList<>();
        final Set<Long> roofs = new HashSet<>(c.roofBlocks());
        assertFalse(roofs.isEmpty(), "no roof on the gate towers");
        for (final long p : roofs)
        {
            final int x = BlockPos.getX(p);
            final int y = BlockPos.getY(p);
            final int z = BlockPos.getZ(p);
            final BlockState s = c.get(x, y, z);
            if (!(s.getBlock() instanceof StairBlock) || s.getValue(StairBlock.HALF) != Half.BOTTOM)
            {
                continue;
            }
            final Direction f = s.getValue(StairBlock.FACING);
            final boolean ahead = !c.get(x + f.getStepX(), y, z + f.getStepZ()).isAir() || !c.get(x + f.getStepX(), y + 1, z + f.getStepZ()).isAir();
            if (!ahead && problems.size() < 8)
            {
                problems.add("roof stair at " + x + " " + y + " " + z + " faces " + f + " with nothing ahead of it");
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void shots()
    {
        final File dir = CiteShots.folder("murailles");
        final MemoryCanvas all = new MemoryCanvas();
        scene().forEach(part -> part.forEach(all::set));
        int i = 0;
        for (final CityGate g : REMPART.cityGates())
        {
            MurailleVueTest.vue(all, dir, "porte-ville-" + ++i, box(g, 10), 6, 0, 1, 2, 3);
        }
        assertTrue(i > 0);
    }
}
