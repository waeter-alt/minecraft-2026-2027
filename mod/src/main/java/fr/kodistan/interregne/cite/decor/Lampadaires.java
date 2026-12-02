package fr.kodistan.interregne.cite.decor;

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
 * "decor" layer, across the plan: street lamps along every street inside the walls, one every ten blocks, alternating
 * sides, on the kerb. Each is a post of two stones topped by the kit's street lantern (light 15), so the city is lit at
 * night without a dark corner. Also the lamp itself, for the structures that want one.
 */
public final class Lampadaires implements CiteStructure
{
    public static final String ID = "lampadaires_rues";

    private static final int EVERY = 10;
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
        for (final Line road : plan.roads)
        {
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
                    final double off = road.width() / 2 - 0.5;
                    final double px = p[i][0] + dx * t - dz / len * side * off;
                    final double pz = p[i][1] + dz * t + dx / len * side * off;
                    side = -side;
                    next += EVERY;
                    final int x = (int) Math.floor(px);
                    final int z = (int) Math.floor(pz);
                    if (terrain.insideWalls(x + 0.5, z + 0.5) && Rues.onRoad(plan, x + 0.5, z + 0.5) && Rues.nearCanal(plan, x + 0.5, z + 0.5) == null
                          && !Rues.within(blocked, x + 0.5, z + 0.5))
                    {
                        lamp(c, x, terrain.ground(x, z), z);
                    }
                }
                run += len;
            }
        }
    }
}
