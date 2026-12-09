package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.ShapeFix;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A walker that starts in the street in front of the church and goes everywhere a visitor can: through the doors, up
 * the stairs, down to the portal hall. If the keeper, the altar, the loft, the clock room, the belfry, the crown and the
 * front of each of the ten gates can all be reached on foot, a stair is not blocked and no room is sealed.
 */
class EgliseWalkTest
{
    private static final CitePlan PLAN = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);

    private static boolean passable(final MemoryCanvas c, final int x, final int y, final int z)
    {
        if (!c.drawn(x, y, z))
        {
            return y > TERRAIN.ground(x, z);
        }
        final BlockState s = c.get(x, y, z);
        return s.isAir() || s.getBlock() instanceof DoorBlock || (s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() && s.getFluidState().isEmpty());
    }

    private static boolean standing(final MemoryCanvas c, final int x, final int y, final int z)
    {
        if (c.drawn(x, y, z))
        {
            final BlockState s = c.get(x, y, z);
            return !(s.getBlock() instanceof DoorBlock) && !s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        }
        return y <= TERRAIN.ground(x, z);
    }

    private static boolean feetOk(final MemoryCanvas c, final int x, final int y, final int z)
    {
        return passable(c, x, y, z) && passable(c, x, y + 1, z) && standing(c, x, y - 1, z);
    }

    @Test
    void everyPartOfTheChurchCanBeWalkedTo()
    {
        final CiteRegistry.Job job = CiteRegistry.get().allJobs(PLAN).stream().filter(j -> j.structure().id().equals(Eglise.CATHEDRALE) && j.element() != null)
          .findFirst().orElseThrow();
        final MemoryCanvas c = job.build(PLAN, TERRAIN);
        ShapeFix.apply(c);
        final int x0 = (int) Math.ceil(job.element().shape().bounds()[0] - 0.5);
        final int z0 = (int) Math.ceil(job.element().shape().bounds()[1] - 0.5);
        final int g = job.element().y();

        // Start in the street, three blocks in front of the steps
        final int sx = x0 + 13;
        final int sz = z0 + 47;
        final int sy = TERRAIN.ground(sx, sz) + 1;
        final LongOpenHashSet seen = new LongOpenHashSet();
        final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        seen.add(BlockPos.asLong(sx, sy, sz));
        queue.enqueue(BlockPos.asLong(sx, sy, sz));
        while (!queue.isEmpty() && seen.size() < 600_000)
        {
            final long p = queue.dequeueLong();
            final int x = BlockPos.getX(p);
            final int y = BlockPos.getY(p);
            final int z = BlockPos.getZ(p);
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                for (final int dy : new int[] {0, 1, -1, -2})
                {
                    final int nx = x + d.getStepX();
                    final int nz = z + d.getStepZ();
                    final int ny = y + dy;
                    if (nx < x0 - 6 || nx > x0 + 34 || nz < z0 - 6 || nz > z0 + 52 || ny < g - 12 || ny > g + 80)
                    {
                        continue;
                    }
                    if (!feetOk(c, nx, ny, nz) || (dy == 1 && !passable(c, x, y + 2, z)))
                    {
                        continue;
                    }
                    if (seen.add(BlockPos.asLong(nx, ny, nz)))
                    {
                        queue.enqueue(BlockPos.asLong(nx, ny, nz));
                    }
                }
            }
        }

        final List<String> unreachable = new ArrayList<>();
        final int[][] targets = {
          {13, 2, 5, 0}, {16, 1, 20, 0}, {10, 12, 36, 0}, {11, 26, 36, 0}, {11, 36, 33, 0}, {8, 44, 27, 0}};
        final String[] names = {"the altar", "the middle of the nave", "the loft under the rose", "the clock room", "the belfry", "the crown"};
        for (int i = 0; i < targets.length; i++)
        {
            final int[] t = targets[i];
            if (!seen.contains(BlockPos.asLong(x0 + t[0], g + t[1], z0 + t[2])))
            {
                unreachable.add(names[i] + " at local " + t[0] + "," + t[1] + "," + t[2]);
            }
        }
        // The keeper's dais and the front of each gate
        final int[] keeper = c.markers().stream().filter(m -> m.id().equals(PortalService.KEEPER)).map(m -> new int[] {m.x(), m.y(), m.z()}).findFirst().orElseThrow();
        if (!seen.contains(BlockPos.asLong(keeper[0], keeper[1], keeper[2] + 1)) && !seen.contains(BlockPos.asLong(keeper[0] + 1, keeper[1], keeper[2])))
        {
            unreachable.add("the portal keeper at " + keeper[0] + "," + keeper[1] + "," + keeper[2]);
        }
        for (final int jamb : SalleDesPortails.JAMBS)
        {
            if (jamb == 28)
            {
                continue;
            }
            for (final int hx : new int[] {8, 18})
            {
                if (!seen.contains(BlockPos.asLong(x0 + hx, g + SalleDesPortails.FLOOR + 1, z0 + jamb + 2)))
                {
                    unreachable.add("the gate at z " + jamb + " on the " + (hx == 8 ? "west" : "east") + " wall");
                }
            }
        }
        assertTrue(unreachable.isEmpty(), "Not reachable on foot (visited " + seen.size() + " places):\n  " + String.join("\n  ", unreachable));
    }
}
