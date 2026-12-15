package fr.kodistan.interregne.cite.maisons;

import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.build.Auvent;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Random;

/**
 * A "maisons" zone of the plan filled with town houses: rows facing the zone's street, a three-block lane behind each
 * row, a cross lane every two or three houses. Lanes are paved and lit; what no house fits becomes a little garden
 * (flowers, bushes, a tree, a well), a cat on the lanes, hens in the gardens, a peddler's stall when there is room.
 */
public final class QuartierMaisons implements CiteStructure
{
    public static final String ID = "quartier_maisons";

    private static final int LANE = 3;

    private static final byte FREE = 0;
    private static final byte LOT  = 1;
    private static final byte ALLEY = 2;
    private static final byte OUT  = 3;

    private final MaisonColombages house = new MaisonColombages();

    @Override
    public void build(final Site site)
    {
        final int width = site.width();
        final int depth = site.depth();
        final Random r = site.random();
        final byte[][] role = new byte[width][depth];
        for (int x = 0; x < width; x++)
        {
            for (int z = 0; z < depth; z++)
            {
                role[x][z] = site.inside(x, z) && site.roadDistance(x, z) > 1 ? FREE : OUT;
            }
        }

        final List<CiteCirculation.Lot> lots = declaredLots(site);
        if (!lots.isEmpty())
        {
            // The logical plan places each house: one per declared lot, its door on the declared side; the rest is garden
            for (final CiteCirculation.Lot lot : lots)
            {
                for (int x = 0; x < width; x++)
                {
                    for (int z = 0; z < depth; z++)
                    {
                        if (lot.shape().containsBlock(site.planX(x, z), site.planZ(x, z)))
                        {
                            role[x][z] = LOT;
                        }
                    }
                }
                house.buildOnLot(lotSite(site, lot));
            }
            gardens(site, site.canvas(), role, r);
            return;
        }

        int front = depth - 1;
        int houses = 0;
        while (front + 1 >= MaisonColombages.MIN_D)
        {
            final int rowDepth = Math.min(front + 1, MaisonColombages.MIN_D + 2 + r.nextInt(MaisonColombages.MAX_D - MaisonColombages.MIN_D - 1));
            int x = 0;
            int sinceLane = 0;
            final int laneEvery = 2 + r.nextInt(2);
            while (x + MaisonColombages.MIN_W <= width)
            {
                final int wanted = MaisonColombages.MIN_W + r.nextInt(MaisonColombages.MAX_W - MaisonColombages.MIN_W + 1);
                int placedW = 0;
                int placedD = 0;
                int placedShift = 0;
                // A lot may stand back from the row's front (staying within the row, so the lane behind stays free): along a
                // slanting edge the houses step like the edge
                for (int shift = 0; shift <= 6 && placedW == 0; shift++)
                {
                    for (int w = Math.min(wanted, width - x); w >= MaisonColombages.MIN_W && placedW == 0; w--)
                    {
                        for (int d = rowDepth - shift; d >= MaisonColombages.MIN_D && placedW == 0; d--)
                        {
                            if (fits(role, x, front - shift - d + 1, w, d))
                            {
                                placedW = w;
                                placedD = d;
                                placedShift = shift;
                            }
                        }
                    }
                }
                if (placedW == 0)
                {
                    x++;
                    continue;
                }
                final int lotZ = front - placedShift - placedD + 1;
                mark(role, x, lotZ, placedW, placedD, LOT);
                // The strip in front of a lot that stands back is paved: the door always opens on a lane
                mark(role, x, front - placedShift + 1, placedW, placedShift, ALLEY);
                house.build(site.lot(x, lotZ, placedW, placedD, Direction.SOUTH, site.seed() * 31 + houses, "maison-" + houses));
                houses++;
                x += placedW;
                if (++sinceLane >= laneEvery && x + LANE < width)
                {
                    mark(role, x, front - rowDepth + 1, LANE, rowDepth, ALLEY);
                    x += LANE;
                    sinceLane = 0;
                }
            }
            final int laneFront = front - rowDepth;
            mark(role, 0, laneFront - LANE + 1, width, LANE, ALLEY);
            front = laneFront - LANE;
        }

        final Canvas c = site.canvas();
        lanes(site, c, role, r);
        gardens(site, c, role, r);
    }

    /** The lots the logical plan declares for this group of houses, none without a plan. */
    static List<CiteCirculation.Lot> declaredLots(final Site site)
    {
        final CitePlan plan = site.plan();
        final Element e = site.element();
        if (plan == null || plan.circulation == null || e == null)
        {
            return List.of();
        }
        return plan.circulation.lotsOf(e.id());
    }

    /**
     * A declared lot as a plot of its own, in plan coordinates, facing its declared side, on the ground of its group: the
     * lot's rectangle is in plan coordinates, and its side is not the group's.
     */
    static Site lotSite(final Site group, final CiteCirculation.Lot lot)
    {
        final Element parent = group.element();
        final Element plot = new Element(parent.id() + "." + lot.id(), parent.ref(), lot.id(), parent.kind(), parent.y(), lot.shape(), parent.structure(),
          new JsonPrimitive(lot.facade()), lot.data());
        // The group's frame turned back: plan column -> the group's local column, for its ground
        final int ox = group.planX(0, 0);
        final int oz = group.planZ(0, 0);
        final int axx = group.planX(1, 0) - ox;
        final int axz = group.planZ(1, 0) - oz;
        final int azx = group.planX(0, 1) - ox;
        final int azz = group.planZ(0, 1) - oz;
        return Site.of(group.plan(), (x, z) -> group.ground(axx * (x - ox) + axz * (z - oz), azx * (x - ox) + azz * (z - oz)), plot, group.planCanvas(),
          MaisonColombages.ID);
    }

    private static boolean fits(final byte[][] role, final int x0, final int z0, final int w, final int d)
    {
        if (x0 < 0 || z0 < 0 || x0 + w > role.length || z0 + d > role[0].length)
        {
            return false;
        }
        for (int x = x0; x < x0 + w; x++)
        {
            for (int z = z0; z < z0 + d; z++)
            {
                if (role[x][z] != FREE)
                {
                    return false;
                }
            }
        }
        return true;
    }

    private static void mark(final byte[][] role, final int x0, final int z0, final int w, final int d, final byte what)
    {
        for (int x = Math.max(0, x0); x < Math.min(role.length, x0 + w); x++)
        {
            for (int z = Math.max(0, z0); z < Math.min(role[0].length, z0 + d); z++)
            {
                if (role[x][z] == FREE)
                {
                    role[x][z] = what;
                }
            }
        }
    }

    /**
     * Cobbled lanes following the ground, a lantern post every seven blocks or so, a cat.
     */
    private static void lanes(final Site site, final Canvas c, final byte[][] role, final Random r)
    {
        final long seed = site.seed();
        boolean cat = false;
        for (int x = 0; x < role.length; x++)
        {
            for (int z = 0; z < role[0].length; z++)
            {
                if (role[x][z] != ALLEY)
                {
                    continue;
                }
                final int g = site.ground(x, z);
                final double n = Brush.noise(seed, x, g, z);
                c.set(x, g, z, n < 0.5 ? Palettes.PAVE.get() : n < 0.7 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : n < 0.85 ? Blocks.ANDESITE.defaultBlockState()
                  : Blocks.GRAVEL.defaultBlockState());
                c.clear(x, g + 1, z, x, g + 3, z);
                // Posts stand at a lane's edge, never in its middle
                final boolean edge = isEdge(role, x, z);
                if (edge && Math.floorMod(x * 7 + z * 13, 23) == 0)
                {
                    c.set(x, g + 1, z, Palettes.RAMBARDE.get());
                    c.set(x, g + 2, z, Palettes.RAMBARDE.get());
                    final BlockState lantern = Palettes.LANTERNE.get();
                    c.set(x, g + 3, z, lantern.hasProperty(LanternBlock.HANGING) ? lantern.setValue(LanternBlock.HANGING, false) : lantern);
                }
                else if (edge && Brush.noise(seed + 3, x, g, z) < 0.04)
                {
                    c.set(x, g + 1, z, Brush.noise(seed + 5, x, g, z) < 0.5 ? Blocks.BARREL.defaultBlockState() : Brush.pottedFlower(seed, x, g, z));
                }
                else if (!cat && !edge && r.nextFloat() < 0.02f)
                {
                    site.animal(x, g + 1, z, "minecraft:cat", "chat");
                    cat = true;
                }
            }
        }
    }

    private static boolean isEdge(final byte[][] role, final int x, final int z)
    {
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            final int nx = x + d.getStepX();
            final int nz = z + d.getStepZ();
            if (nx < 0 || nz < 0 || nx >= role.length || nz >= role[0].length || role[nx][nz] != ALLEY)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * What no house took: grass with flowers and bushes, a tree where there is room for one, hens; the biggest patch gets a
     * well, and a peddler's stall when it is big enough.
     */
    private static void gardens(final Site site, final Canvas c, final byte[][] role, final Random r)
    {
        final long seed = site.seed();
        int bestX = -1;
        int bestZ = -1;
        int bestRoom = 0;
        int hens = 0;
        for (int x = 0; x < role.length; x++)
        {
            for (int z = 0; z < role[0].length; z++)
            {
                if (role[x][z] != FREE)
                {
                    continue;
                }
                final int g = site.ground(x, z);
                c.set(x, g, z, Blocks.GRASS_BLOCK.defaultBlockState());
                final int room = room(role, x, z);
                if (room > bestRoom)
                {
                    bestRoom = room;
                    bestX = x;
                    bestZ = z;
                }
                final double n = Brush.noise(seed + 11, x, g, z);
                if (room >= 2 && Math.floorMod(x * 5 + z * 3, 11) == 0 && n < 0.5)
                {
                    tree(c, x, g + 1, z, seed);
                }
                else if (n < 0.33)
                {
                    c.setIfAir(x, g + 1, z, Brush.flower(seed, x, g, z));
                }
                else if (n < 0.40)
                {
                    c.setIfAir(x, g + 1, z, Palettes.HAIE.get());
                }
                else if (hens < 2 && n > 0.97)
                {
                    site.animal(x, g + 1, z, "minecraft:chicken", "poule-" + hens);
                    hens++;
                }
            }
        }
        if (bestRoom >= 2)
        {
            well(site, c, bestX, bestZ);
        }
        if (bestRoom >= 3)
        {
            stall(site, c, role, bestX, bestZ + 3);
        }
    }

    /**
     * How far the free square around (x, z) reaches: 0 when a neighbour is taken.
     */
    private static int room(final byte[][] role, final int x, final int z)
    {
        int k = 0;
        while (k < 4)
        {
            final int n = k + 1;
            for (int dx = -n; dx <= n; dx++)
            {
                for (int dz = -n; dz <= n; dz++)
                {
                    final int px = x + dx;
                    final int pz = z + dz;
                    if (px < 0 || pz < 0 || px >= role.length || pz >= role[0].length || role[px][pz] != FREE)
                    {
                        return k;
                    }
                }
            }
            k++;
        }
        return k;
    }

    /**
     * A small round tree: a short trunk and a ball of leaves that never rot.
     */
    private static void tree(final Canvas c, final int x, final int y, final int z, final long seed)
    {
        final boolean birch = Brush.noise(seed, x, y, z) < 0.3;
        final BlockState log = (birch ? Blocks.BIRCH_LOG : Blocks.OAK_LOG).defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        final BlockState leaves = (birch ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        final int trunk = 3 + (int) (Brush.noise(seed + 1, x, y, z) * 2);
        for (int dy = 0; dy < trunk; dy++)
        {
            c.set(x, y + dy, z, log);
        }
        final int top = y + trunk;
        for (int dx = -2; dx <= 2; dx++)
        {
            for (int dz = -2; dz <= 2; dz++)
            {
                for (int dy = -1; dy <= 2; dy++)
                {
                    final int dist = dx * dx + dz * dz + dy * dy * 2;
                    if (dist <= 5 && c.isAir(x + dx, top + dy, z + dz))
                    {
                        c.set(x + dx, top + dy, z + dz, leaves);
                    }
                }
            }
        }
    }

    /**
     * A stone well with a little roof, centred on (x, z).
     */
    private static void well(final Site site, final Canvas c, final int x, final int z)
    {
        final int g = site.ground(x, z);
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                c.set(x + dx, g, z + dz, Palettes.PIERRE.get());
                c.clear(x + dx, g + 1, z + dz, x + dx, g + 4, z + dz);
                c.set(x + dx, g + 1, z + dz, dx == 0 && dz == 0 ? Blocks.WATER.defaultBlockState() : Blocks.COBBLESTONE_WALL.defaultBlockState());
            }
        }
        c.set(x, g, z, Blocks.WATER.defaultBlockState());
        c.set(x, g - 1, z, Palettes.PIERRE.get());
        for (final int[] corner : new int[][] {{-1, -1}, {1, 1}})
        {
            c.set(x + corner[0], g + 2, z + corner[1], Palettes.RAMBARDE.get());
            c.set(x + corner[0], g + 3, z + corner[1], Palettes.RAMBARDE.get());
        }
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                c.set(x + dx, g + 4, z + dz, Palettes.TUILE_ROUGE.slab().slab(false));
            }
        }
        c.set(x, g + 3, z, Blocks.CHAIN.defaultBlockState());
    }

    /**
     * A peddler's stall: a counter of barrels under a striped awning, the peddler behind it.
     */
    private static void stall(final Site site, final Canvas c, final byte[][] role, final int x, final int z)
    {
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                final int px = x + dx;
                final int pz = z + dz;
                if (px < 0 || pz < 0 || px >= role.length || pz >= role[0].length || role[px][pz] != FREE)
                {
                    return;
                }
            }
        }
        final int g = site.ground(x, z);
        for (int dx = -1; dx <= 1; dx++)
        {
            c.set(x + dx, g, z, Palettes.PAVE.get());
            c.set(x + dx, g, z - 1, Palettes.PAVE.get());
            c.clear(x + dx, g + 1, z, x + dx, g + 3, z);
            c.clear(x + dx, g + 1, z - 1, x + dx, g + 3, z - 1);
            c.set(x + dx, g + 1, z, dx == 0 ? Blocks.BARREL.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState());
            c.set(x + dx, g + 2, z, dx == 0 ? Brush.pottedFlower(site.seed(), x, g, z) : Palettes.RAMBARDE.get());
        }
        // The awning: sloped over the peddler, flat over his counter (Duncan's point 17)
        Auvent.pose(c, x - 1, x + 1, g + 4, z - 1, Direction.SOUTH, "rouge", 2);
        for (final int dx : new int[] {-1, 1})
        {
            c.set(x + dx, g + 1, z - 1, Palettes.RAMBARDE.get());
            c.set(x + dx, g + 2, z - 1, Palettes.RAMBARDE.get());
            c.set(x + dx, g + 3, z - 1, Palettes.RAMBARDE.get());
            c.set(x + dx, g + 3, z, Palettes.RAMBARDE.get());
        }
        site.vendor(x, g + 1, z - 1, Direction.SOUTH, "colporteur");
    }
}
