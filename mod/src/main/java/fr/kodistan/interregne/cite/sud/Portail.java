package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The plot's gate where the logical plan declares its door (plan-circulation.json › batiments › porte), for a building
 * drawn with a yard or a forecourt in front of its own door: the plan wants the door on the plot's edge, the building keeps
 * its look until B2 redraws it. A door (one or two leaves) between two posts under a lintel, on the front row of the plot,
 * and a low fence along the rest of that row so the gate is the way in.
 * <p>
 * Local frame of the plot (front at z = depth - 1, facing south), as every structure draws.
 */
public final class Portail
{
    private Portail()
    {
    }

    /** Whether the plan declares this plot's door. */
    public static boolean declared(final Site site)
    {
        return door(site) != null;
    }

    /**
     * The local x of the front-row column nearest the declared door, or -1 when the plan declares none.
     */
    public static int declaredX(final Site site)
    {
        final CiteCirculation.Door door = door(site);
        if (door == null)
        {
            return -1;
        }
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        final int z = site.depth() - 1;
        for (int x = 0; x < site.width(); x++)
        {
            final double d = Math.hypot(site.planX(x, z) + 0.5 - door.x(), site.planZ(x, z) + 0.5 - door.z());
            if (d < bestDistance - 1e-9)
            {
                bestDistance = d;
                best = x;
            }
        }
        return best;
    }

    private static CiteCirculation.Door door(final Site site)
    {
        if (site.plan() == null || site.plan().circulation == null || site.element() == null)
        {
            return null;
        }
        return site.plan().circulation.doors.get(site.element().id());
    }

    /**
     * The gate: {@code leaves} door leaves from column x on the plot's front row, its sill at yg, posts and a lintel of
     * {@code post}, and {@code fence} (null for none) on the rest of the front row where the plot has nothing at a walker's
     * height.
     */
    public static void gate(final Site site, final Canvas c, final int x, final int leaves, final int yg, final Mat door, final BlockState post,
      final BlockState floor, final BlockState fence)
    {
        final int z = site.depth() - 1;
        if (fence != null)
        {
            for (int fx = 0; fx < site.width(); fx++)
            {
                if ((fx < x - 1 || fx > x + leaves) && site.inside(fx, z) && c.isAir(fx, yg + 1, z) && !c.isAir(fx, yg, z))
                {
                    c.set(fx, yg + 1, z, fence);
                }
            }
        }
        for (int i = 0; i < leaves; i++)
        {
            if (c.get(x + i, yg + 1, z - 1).getBlock() instanceof DoorBlock)
            {
                // The building's own door right behind the gate: the gate is the door now, this one an open doorway
                c.clear(x + i, yg + 1, z - 1, x + i, yg + 2, z - 1);
            }
            c.set(x + i, yg, z, floor);
            c.clear(x + i, yg + 1, z, x + i, yg + 2, z);
            Brush.door(c, x + i, yg + 1, z, Direction.SOUTH, door, leaves == 2 && i == 0);
            c.set(x + i, yg + 3, z, post);
        }
        for (final int px : new int[] {x - 1, x + leaves})
        {
            for (int y = yg + 1; y <= yg + 3; y++)
            {
                c.set(px, y, z, post);
            }
        }
    }
}
