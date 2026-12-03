package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.rues.Rues;
import net.minecraft.core.Direction;

import java.util.List;
import java.util.Set;

/**
 * "decor" layer, across the plan: a lamp post on each side of every shop front inside the walls, so a door is never lost
 * in the dark at night (the street lamps alone leave the fronts between two posts unlit). Never on a cell the logical plan
 * keeps for walking: a post in front of a door would block the way to it.
 */
public final class Eclairage implements CiteStructure
{
    public static final String ID = "lampes_facades";

    private static final Set<String> BLOCKS = Set.of("batiment", "porte", "pont", "escalier", "plateforme", "parcelle", "place", "marche", "maisons", "zone_libre");
    private static final Set<Integer> OWN_LIGHT = Set.of(1, 32);

    public static void register(final CiteRegistry r)
    {
        r.structure(ID, CiteRegistry.DECOR, new Eclairage());
        r.pass(ID);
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
        final List<Element> blocked = plan.elements.stream().filter(e -> BLOCKS.contains(e.kind())).toList();
        for (final Element e : plan.elements)
        {
            if (!e.kind().equals("batiment") || OWN_LIGHT.contains(e.ref()) || !"rect".equals(e.shape().type()))
            {
                continue;
            }
            final Direction out = Site.entrance(plan, e);
            final double[] b = e.shape().bounds();
            final int x0 = (int) Math.ceil(b[0] - 0.5);
            final int z0 = (int) Math.ceil(b[1] - 0.5);
            final int x1 = (int) Math.floor(b[2] - 0.5);
            final int z1 = (int) Math.floor(b[3] - 0.5);
            final int[][] posts = switch (out)
            {
                case SOUTH -> new int[][] {{x0 - 1, z1 + 2}, {x1 + 1, z1 + 2}};
                case NORTH -> new int[][] {{x0 - 1, z0 - 2}, {x1 + 1, z0 - 2}};
                case EAST -> new int[][] {{x1 + 2, z0 - 1}, {x1 + 2, z1 + 1}};
                default -> new int[][] {{x0 - 2, z0 - 1}, {x0 - 2, z1 + 1}};
            };
            for (final int[] p : posts)
            {
                final double px = p[0] + 0.5;
                final double pz = p[1] + 0.5;
                if (terrain.insideWalls(px, pz) && Rues.nearCanal(plan, px, pz) == null && !Rues.within(blocked, px, pz) && !plan.clearance().reserved(p[0], p[1]))
                {
                    Lampadaires.lamp(c, p[0], terrain.ground(p[0], p[1]), p[1]);
                }
            }
        }
    }
}
