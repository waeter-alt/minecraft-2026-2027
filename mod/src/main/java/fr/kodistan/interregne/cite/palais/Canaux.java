package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.CiteCirculation.Zone;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.rues.Rues;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

/**
 * The waters of the platform: the palace canal (5 wide, along the foot of the gardens, crossed by white footbridges) and the
 * high basin where it meets the stair's channel. The common street pass leaves the platform alone, so this pass digs them,
 * in the same way: stone curbs, water one block below the walk.
 * <p>
 * The canal stops two blocks short of the platform's edge, closed by a wall, so that no water ever finds a way out.
 * <p>
 * The bridges the logical plan declares on the platform (the arms along the basin's rim, the tops of the flights) get a
 * quartz deck on every block of water they cover, with balustrades along their sides only.
 */
final class Canaux implements CiteStructure
{
    static final String CANAL = "Canal du palais";
    static final double BASSIN_X = 0;
    static final double BASSIN_Z = -140;
    static final double BASSIN_R = 12;
    private static final int[] BRIDGES = {34, 72, 108};

    @Override
    public boolean needsDoor()
    {
        return false;
    }

    @Override
    public int clearHeight()
    {
        return 0;
    }

    /** Whether a plan column is taken by the canal (water and its curbs) or the basin: gardens leave it alone. */
    static boolean occupied(final CitePlan plan, final int x, final int z)
    {
        final double cx = x + 0.5;
        final double cz = z + 0.5;
        if (Math.hypot(cx - BASSIN_X, cz - BASSIN_Z) <= BASSIN_R + 1.5)
        {
            return true;
        }
        final Line canal = canal(plan);
        return canal != null && Geo.distToPolyline(canal.points(), false, cx, cz) <= canal.width() / 2 + 1.6;
    }

    @Nullable
    private static Line canal(final CitePlan plan)
    {
        for (final Line l : plan.canals)
        {
            if (l.name().equals(CANAL))
            {
                return l;
            }
        }
        return null;
    }

    @Override
    public void build(final Site site)
    {
        final CitePlan plan = site.plan();
        final Element platform = plan == null ? null : plan.element("plateforme_du_palais");
        final Line canal = plan == null ? null : canal(plan);
        if (platform == null || canal == null)
        {
            return;
        }
        final Canvas c = site.canvas();
        final Pen p = new Pen(c);
        for (int x = -206; x <= 206; x++)
        {
            for (int z = -281; z <= -128; z++)
            {
                if (!platform.shape().containsBlock(x, z))
                {
                    continue;
                }
                final int g = site.ground(x, z);
                final double cx = x + 0.5;
                final double cz = z + 0.5;
                final double d = Geo.distToPolyline(canal.points(), false, cx, cz);
                if (d > canal.width() / 2 + 1 || Math.hypot(cx - BASSIN_X, cz - BASSIN_Z) < BASSIN_R)
                {
                    continue;
                }
                if (!within(platform, x, z, 1))
                {
                    // Too near the platform's edge: a plain wall closes the canal
                    p.set(x, g, z, Pen.QUARTZ.get());
                    continue;
                }
                final Zone declared = Rues.bridgeAt(plan, x, z);
                canalCell(p, g, x, z, d <= canal.width() / 2, bridge(x) || declared != null, declared);
            }
        }
        bassin(site, plan, platform, p);
        p.finishRails();
    }

    /** Whether every column within {@code r} of (x, z) is on the platform. */
    private static boolean within(final Element platform, final int x, final int z, final int r)
    {
        for (int dx = -r - 1; dx <= r + 1; dx++)
        {
            for (int dz = -r - 1; dz <= r + 1; dz++)
            {
                if (!platform.shape().containsBlock(x + dx, z + dz))
                {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean bridge(final int x)
    {
        for (final int b : BRIDGES)
        {
            if (Math.abs(Math.abs(x) - b) <= 1)
            {
                return true;
            }
        }
        return false;
    }

    private static void canalCell(final Pen p, final int g, final int x, final int z, final boolean water, final boolean bridge, @Nullable final Zone declared)
    {
        if (water)
        {
            p.set(x, g - 3, z, Pen.STONE.get());
            p.set(x, g - 2, z, Blocks.WATER.defaultBlockState());
            p.set(x, g - 1, z, Blocks.WATER.defaultBlockState());
            p.set(x, g, z, bridge ? Pen.QUARTZ.get() : Pen.AIR);
        }
        else
        {
            for (int y = g - 3; y <= g - 1; y++)
            {
                p.set(x, y, z, Pen.STONE.get());
            }
            p.set(x, g, z, Pen.QUARTZ.get());
        }
        // A declared bridge keeps its balustrades along its sides; the garden footbridges keep theirs on the curbs
        if (declared != null ? Rues.parapetAt(declared, x, z) : bridge && !water)
        {
            p.rail(x, g + 1, z);
        }
        else if (declared != null)
        {
            p.set(x, g + 1, z, Pen.AIR);
        }
    }

    /** The high basin: a quartz rim, water, a fountain, lamps; open on its south side onto the stair's channel. */
    private static void bassin(final Site site, final CitePlan plan, final Element platform, final Pen p)
    {
        final int cx = (int) BASSIN_X;
        final int cz = (int) BASSIN_Z;
        final int r = (int) BASSIN_R;
        final int g = site.ground(0, cz);
        for (int x = cx - r - 1; x <= cx + r + 1; x++)
        {
            for (int z = cz - r - 1; z <= cz + r + 1; z++)
            {
                if (!platform.shape().containsBlock(x, z) || !Pen.disc(cx, cz, r + 0.4, x, z))
                {
                    continue;
                }
                final boolean ring = Pen.outline(cx, cz, r + 0.4, x, z) || !Pen.disc(cx, cz, r - 1.0, x, z);
                final boolean channel = x >= -2 && x <= 1 && z >= cz + 6;
                final Zone declared = Rues.bridgeAt(plan, x, z);
                if (declared != null)
                {
                    // An arm of the path crosses the rim here: a flat quartz deck over rim and water alike
                    if (!ring || channel)
                    {
                        p.set(x, g - 3, z, Pen.STONE.get());
                        p.set(x, g - 2, z, Blocks.WATER.defaultBlockState());
                        p.set(x, g - 1, z, Blocks.WATER.defaultBlockState());
                    }
                    p.set(x, g, z, Pen.QUARTZ.get());
                    if (Rues.parapetAt(declared, x, z))
                    {
                        p.rail(x, g + 1, z);
                    }
                    else
                    {
                        p.set(x, g + 1, z, Pen.AIR);
                    }
                }
                else if (ring && !channel)
                {
                    p.set(x, g, z, Pen.QUARTZ.get());
                    p.set(x, g + 1, z, Pen.QUARTZ_B.slab(false));
                }
                else
                {
                    p.set(x, g - 3, z, Pen.STONE.get());
                    p.set(x, g - 2, z, Blocks.WATER.defaultBlockState());
                    p.set(x, g - 1, z, Blocks.WATER.defaultBlockState());
                    p.set(x, g, z, Pen.AIR);
                    p.set(x, g + 1, z, Pen.AIR);
                }
            }
        }
        // The fountain: a pedestal, a gilded column, a gem, spouts round the foot
        for (int x = cx - 1; x <= cx + 1; x++)
        {
            for (int z = cz - 1; z <= cz + 1; z++)
            {
                p.box(x, g - 2, z, x, g + 1, z, Pen.QUARTZ);
            }
        }
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            p.set(cx + 2 * d.getStepX(), g, cz + 2 * d.getStepZ(), Pen.QUARTZ.get());
            // These stand on the pedestal's quartz, not over the water: they keep their basin
            p.bec(cx + d.getStepX() * 2, g + 1, cz + d.getStepZ() * 2, d);
        }
        p.box(cx, g + 2, cz, cx, g + 5, cz, Pen.PILLAR);
        p.set(cx, g + 6, cz, Pen.GOLD.get());
        p.set(cx, g + 7, cz, Pen.GEMME.get());
        // Lamps round the rim
        for (int i = 0; i < 12; i++)
        {
            final double a = i * Math.PI / 6;
            final int lx = cx + (int) Math.round(Math.cos(a) * r);
            final int lz = cz + (int) Math.round(Math.sin(a) * r);
            if (platform.shape().containsBlock(lx, lz) && !(lx >= -2 && lx <= 1 && lz >= cz + 6) && site.ground(lx, lz) == g && Rues.bridgeAt(plan, lx, lz) == null
                  && p.c.get(lx, g + 1, lz).getBlock() != Blocks.AIR)
            {
                p.c.set(lx, g + 2, lz, Pen.LAMPE.get());
            }
        }
    }
}
