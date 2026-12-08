package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CiteCirculation.Path;
import fr.kodistan.interregne.cite.CiteClearance;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.rues.Rues;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Set;

/**
 * "decor" layer, across the plan: street lamps along the streets inside the walls, one every six blocks, alternating
 * sides, just outside the paved band (never in it: a post on the way is an obstacle). Each is a post of two stones topped
 * by the kit's street lantern (light 15). Only the roads and the paths of rank 1 and 2 are lit this way: the lanes of
 * rank 3 are too narrow, and the arms of the palace platform have the platform's own lamps. A lamp whose cell is reserved
 * by the logical plan, built on or wet is skipped: the next one takes over. Also the lamp itself, for the structures that
 * want one.
 */
public final class Lampadaires implements CiteStructure
{
    public static final String ID = "lampadaires_rues";

    private static final int EVERY = 6;
    private static final Set<String> NO_LAMP_ON = Set.of("batiment", "porte", "pont", "escalier", "plateforme", "parcelle", "place");

    public static void register(final CiteRegistry r)
    {
        r.structure(ID, CiteRegistry.DECOR, new Lampadaires());
        r.pass(ID);
    }

    /**
     * A street lamp standing on the ground block {@code g}: two blocks of post and the kit lantern.
     */
    public static void lamp(final Canvas c, final int x, final int g, final int z)
    {
        c.set(x, g + 1, z, Blocks.POLISHED_DEEPSLATE_WALL.defaultBlockState());
        c.set(x, g + 2, z, Blocks.POLISHED_DEEPSLATE_WALL.defaultBlockState());
        c.set(x, g + 3, z, Mats.LANTERNE_RUE.get());
    }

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

    @Override
    public void build(final Site site)
    {
        final CitePlan plan = site.plan();
        if (plan == null)
        {
            return;
        }
        final CiteTerrain terrain = new CiteTerrain(plan);
        final Canvas c = site.canvas();
        final List<Element> blocked = plan.elements.stream().filter(e -> NO_LAMP_ON.contains(e.kind())).toList();
        int side = 1;
        final CiteClearance mask = plan.clearance();
        for (final Line road : plan.roads)
        {
            if (!lit(plan, road))
            {
                continue;
            }
            final double[][] p = road.points();
            double run = 0;
            double next = EVERY / 2.0;
            for (int i = 0; i + 1 < p.length; i++)
            {
                final double dx = p[i + 1][0] - p[i][0];
                final double dz = p[i + 1][1] - p[i][1];
                final double len = Math.hypot(dx, dz);
                while (len > 0 && next <= run + len)
                {
                    final double t = (next - run) / len;
                    final double off = road.width() / 2 + 0.5;
                    final double px = p[i][0] + dx * t - dz / len * side * off;
                    final double pz = p[i][1] + dz * t + dx / len * side * off;
                    side = -side;
                    next += EVERY;
                    final int x = (int) Math.floor(px);
                    final int z = (int) Math.floor(pz);
                    if (terrain.insideWalls(x + 0.5, z + 0.5) && !mask.reserved(x, z) && Rues.nearCanal(plan, x + 0.5, z + 0.5) == null
                          && terrain.water(x, z) == Integer.MIN_VALUE && !Rues.within(blocked, x + 0.5, z + 0.5))
                    {
                        lamp(c, x, terrain.ground(x, z), z);
                    }
                }
                run += len;
            }
        }
    }

    /** A road of the plan, or a path of rank 1 or 2 that is not an arm of the palace platform. */
    private static boolean lit(final CitePlan plan, final Line road)
    {
        final Path path = plan.circulation == null ? null : plan.circulation.path(road.name());
        return path == null || path.rank() <= 2 && !path.id().startsWith("bras_palais");
    }
}
