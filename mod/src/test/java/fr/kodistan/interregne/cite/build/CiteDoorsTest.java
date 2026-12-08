package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CiteCirculation.Door;
import fr.kodistan.interregne.cite.CiteCirculation.Lot;
import fr.kodistan.interregne.cite.CiteCirculation.Path;
import fr.kodistan.interregne.cite.CiteCirculation.Zone;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Doors of the logical plan in the generated city (conception B1 §4, §2.5), on {@link CiteScene}:
 * <ul>
 *   <li>{@code doorsReachPath}: every declared door of a building or a lot is a door block (lower half) in the edge row of
 *   its plot on its declared side, within one block of the declared point along that side; from the cell in front of it a
 *   walker ({@link SceneWalker}: one block up or down per step, two free blocks, real collisions) reaches the path or square
 *   it looks at in 40 steps at most. A stall has a counter (the market's stall block) instead of a door.</li>
 *   <li>{@code movedPlotsMeetTheirStreet}: a moved plot's height differs by one block at most from the town ground in front
 *   of its door, unless the walk from that door to its street succeeds anyway (a ramp the generator laid).</li>
 * </ul>
 */
class CiteDoorsTest
{
    private static final int MAX_STEPS = 40;
    private static final int MAX_CELLS = 400_000;

    private final CiteScene  scene  = CiteScene.get();
    private final CitePlan   plan   = scene.plan;
    private final SceneWalker walker = new SceneWalker(scene);

    /** A declared door to check: who, its point, its side (null for a stall), what it looks at, its plot, the plot's y. */
    private record Declared(String id, Door door, Direction side, Element plot)
    {
    }

    @Test
    void doorsReachPath()
    {
        final CiteCirculation c = plan.circulation;
        assertNotNull(c, "no logical plan");
        final List<String> failures = new ArrayList<>();
        int checked = 0;
        for (final Declared d : declared())
        {
            checked++;
            final String failure = d.side() == null ? stall(d) : door(d);
            if (failure != null)
            {
                failures.add(failure);
            }
        }
        assertTrue(checked >= 25, "only " + checked + " declared doors");
        assertTrue(failures.isEmpty(), failures.size() + " door(s) out of " + checked + ":\n  " + String.join("\n  ", failures));
    }

    @Test
    void movedPlotsMeetTheirStreet()
    {
        final CiteCirculation c = plan.circulation;
        assertNotNull(c, "no logical plan");
        final List<String> failures = new ArrayList<>();
        int checked = 0;
        for (final Declared d : declared())
        {
            final String owner = d.id().contains(".") ? d.id().substring(0, d.id().indexOf('.')) : d.id();
            if (d.side() == null || !c.moved.contains(owner))
            {
                continue;
            }
            checked++;
            final int[] front = front(d);
            final int ground = scene.terrain.ground(front[0], front[1]);
            final int y = plan.element(owner).y();
            if (Math.abs(y - ground) <= 1)
            {
                continue;
            }
            final int[] found = findDoor(d);
            final SceneWalker.Walk walk = found == null ? null : walkOut(d, found);
            if (walk == null || !walk.found())
            {
                failures.add(d.id() + " : y " + y + ", sol devant la porte " + ground + " en " + front[0] + " " + front[1] + ", sans rampe franchissable");
            }
        }
        assertTrue(checked >= 14, "only " + checked + " doors of moved plots");
        assertTrue(failures.isEmpty(), failures.size() + " moved plot(s) off their street:\n  " + String.join("\n  ", failures));
    }

    /** Every building door and every lot door of the logical plan, in plan order. */
    private List<Declared> declared()
    {
        final CiteCirculation c = plan.circulation;
        final List<Declared> list = new ArrayList<>();
        for (final Map.Entry<String, Door> e : c.doors.entrySet())
        {
            final Element plot = plan.element(e.getKey());
            final Direction side = e.getValue().facade() == null ? null : CiteCirculation.cardinal(e.getValue().facade());
            if (plot == null || side == null)
            {
                continue;
            }
            list.add(new Declared(e.getKey(), e.getValue(), side, plot));
        }
        for (final Map.Entry<String, List<Lot>> e : c.lots.entrySet())
        {
            final Element parent = plan.element(e.getKey());
            for (final Lot lot : e.getValue())
            {
                if (lot.door() == null || parent == null)
                {
                    continue;
                }
                final Direction side = lot.facade() == null ? null : CiteCirculation.cardinal(lot.facade());
                final Element plot = new Element(e.getKey() + "." + lot.id(), parent.ref(), lot.id(), parent.kind(), parent.y(), lot.shape(), parent.structure(), null,
                  lot.data());
                list.add(new Declared(plot.id(), lot.door(), side, plot));
            }
        }
        return list;
    }

    /** Null when the door is there and leads to its street, else what is wrong. */
    private String door(final Declared d)
    {
        if ("parcelle".equals(d.plot().kind()))
        {
            return bareEdge(d);
        }
        final int[] found = findDoor(d);
        if (found == null)
        {
            final int[] cell = edgeCell(d);
            return d.id() + " : pas de porte dans la rangée du bord " + d.door().facade() + " à ±1 de " + cell[0] + " " + cell[1];
        }
        final SceneWalker.Walk walk = walkOut(d, found);
        if (walk == null)
        {
            return d.id() + " : porte en " + found[0] + " " + found[1] + " " + found[2] + ", rien où poser le pied devant " + column(found[0] + d.side().getStepX(),
              found[1], found[2] + d.side().getStepZ());
        }
        if (!walk.found())
        {
            return d.id() + " : porte en " + found[0] + " " + found[1] + " " + found[2] + ", « " + d.door().looksAt() + " » hors d'atteinte en " + MAX_STEPS
              + " pas";
        }
        return null;
    }

    /**
     * A bare plot (kind "parcelle": a hut plot the generator leaves empty) has no door block: the edge cell at its declared
     * point must be standable and lead to what it looks at.
     */
    private String bareEdge(final Declared d)
    {
        final int[] cell = edgeCell(d);
        final SceneWalker.Cell start = walker.stand(cell[0], cell[1], d.plot().y() + 1, 6);
        if (start == null)
        {
            return d.id() + " : parcelle nue, rien où poser le pied au bord en " + cell[0] + " " + cell[1];
        }
        final SceneWalker.Walk walk = walker.walk(start, (x, y, z) -> looksAt(d.door().looksAt(), x, z), MAX_STEPS, MAX_CELLS);
        return walk.found() ? null : d.id() + " : parcelle nue, bord en " + cell[0] + " " + cell[1] + ", « " + d.door().looksAt() + " » hors d'atteinte";
    }

    /**
     * A stall: its counter within two blocks of the declared point, and the square it looks at within reach. The counter
     * blocks near the declared point (the middle of the front) are tried nearest first, and the first one with room to stand
     * in front is walked from: on a turned stall, an end of the counter row sits behind a corner post, which says nothing
     * about whether the stall can be served.
     */
    private String stall(final Declared d)
    {
        final double px = d.door().x();
        final double pz = d.door().z();
        final List<int[]> counters = new ArrayList<>();
        for (int x = (int) Math.floor(px) - 2; x <= (int) Math.floor(px) + 2; x++)
        {
            for (int z = (int) Math.floor(pz) - 2; z <= (int) Math.floor(pz) + 2; z++)
            {
                if (Math.hypot(x + 0.5 - px, z + 0.5 - pz) > 2.0)
                {
                    continue;
                }
                final int g = scene.terrain.ground(x, z);
                for (int y = g - 3; y <= g + 4; y++)
                {
                    final BlockState s = scene.drawnState(x, y, z);
                    if (s != null && isCounter(s))
                    {
                        counters.add(new int[] {x, y, z});
                        break;
                    }
                }
            }
        }
        if (counters.isEmpty())
        {
            return d.id() + " : pas de comptoir à 2 blocs de " + px + " " + pz;
        }
        counters.sort(java.util.Comparator.comparingDouble(k -> Math.hypot(k[0] + 0.5 - px, k[2] + 0.5 - pz)));
        // In front of the counter, away from the stall's centre
        final double[] centre = d.plot().shape().v();
        final double dx = px - centre[0];
        final double dz = pz - centre[1];
        final Direction out = Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
        for (final int[] k : counters)
        {
            final SceneWalker.Cell start = walker.stand(k[0] + out.getStepX(), k[2] + out.getStepZ(), k[1], 2);
            if (start != null)
            {
                final SceneWalker.Walk walk = walker.walk(start, (wx, wy, wz) -> looksAt(d.door().looksAt(), wx, wz), MAX_STEPS, MAX_CELLS);
                return walk.found() ? null : d.id() + " : comptoir en " + k[0] + " " + k[1] + " " + k[2] + ", « " + d.door().looksAt() + " » hors d'atteinte";
            }
        }
        final int[] k = counters.get(0);
        return d.id() + " : comptoir en " + k[0] + " " + k[1] + " " + k[2] + " (et " + (counters.size() - 1) + " autres), rien où poser le pied devant";
    }

    private static boolean isCounter(final BlockState s)
    {
        final String path = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return path.equals("etal_marche") || path.equals("barrel");
    }

    /** The plot cell just inside the declared point: the cell a door on that side would fill. */
    private static int[] edgeCell(final Declared d)
    {
        final double px = d.door().x();
        final double pz = d.door().z();
        final int x = switch (d.side())
        {
            case EAST -> (int) Math.ceil(px) - 1;
            case WEST -> (int) Math.floor(px);
            default -> (int) Math.floor(px);
        };
        final int z = switch (d.side())
        {
            case SOUTH -> (int) Math.ceil(pz) - 1;
            case NORTH -> (int) Math.floor(pz);
            default -> (int) Math.floor(pz);
        };
        return new int[] {x, z};
    }

    /** The town cell in front of the declared door. */
    private static int[] front(final Declared d)
    {
        final int[] cell = edgeCell(d);
        return new int[] {cell[0] + d.side().getStepX(), cell[1] + d.side().getStepZ()};
    }

    /**
     * The lower half of a door in the edge row (exactly) within one block along the side, {x, y, z}; the nearest one to the
     * declared point. Null when there is none.
     */
    private int[] findDoor(final Declared d)
    {
        final int[] cell = edgeCell(d);
        final boolean alongX = d.side().getAxis() == Direction.Axis.Z;
        int[] best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int k = -1; k <= 1; k++)
        {
            final int x = alongX ? cell[0] + k : cell[0];
            final int z = alongX ? cell[1] : cell[1] + k;
            final int g = scene.terrain.ground(x, z);
            for (int y = Math.min(g, d.plot().y()) - 6; y <= Math.max(g, d.plot().y()) + 12; y++)
            {
                final BlockState s = scene.drawnState(x, y, z);
                if (s == null || !(s.getBlock() instanceof DoorBlock) || s.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER)
                {
                    continue;
                }
                final double dist = Math.abs(k) + Math.abs(y - d.plot().y() - 1) * 0.01;
                if (dist < bestDistance)
                {
                    bestDistance = dist;
                    best = new int[] {x, y, z};
                }
            }
        }
        return best;
    }

    /** What stands in a column around a door's sill, for a failure message: y=block (collision). */
    private String column(final int x, final int y, final int z)
    {
        final StringBuilder b = new StringBuilder("(sol " + scene.terrain.ground(x, z) + " ;");
        for (int dy = -3; dy <= 3; dy++)
        {
            final BlockState s = scene.drawnState(x, y + dy, z);
            b.append(' ').append(y + dy).append('=').append(s == null ? "-" : BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath()).append('/')
              .append(scene.collision(x, y + dy, z));
        }
        return b.append(')').toString();
    }

    /** The walk from the cell in front of a found door to what it looks at; null when nobody can stand there. */
    private SceneWalker.Walk walkOut(final Declared d, final int[] door)
    {
        final SceneWalker.Cell start = walker.stand(door[0] + d.side().getStepX(), door[2] + d.side().getStepZ(), door[1], 1);
        if (start == null)
        {
            return null;
        }
        final String target = d.door().looksAt();
        return walker.walk(start, (x, y, z) -> looksAt(target, x, z), MAX_STEPS, MAX_CELLS);
    }

    private final Map<String, Element> refs = new LinkedHashMap<>();

    /** Whether a column belongs to the path, square, forecourt or element a door looks at. */
    private boolean looksAt(final String target, final int x, final int z)
    {
        if (target == null)
        {
            return false;
        }
        final CiteCirculation c = plan.circulation;
        final Path path = c.path(target);
        if (path != null)
        {
            return path.containsBlock(x, z);
        }
        for (final List<Zone> zones : List.of(c.squares, c.cleared, c.bridges))
        {
            for (final Zone zone : zones)
            {
                if (!zone.id().equals(target))
                {
                    continue;
                }
                if (zone.drawn())
                {
                    return zone.containsBlock(x, z);
                }
                final Element e = zone.ref() == null ? null : refs.computeIfAbsent(zone.ref(), plan::element);
                return e != null && e.shape().containsBlock(x, z);
            }
        }
        final Element e = refs.computeIfAbsent(target, plan::element);
        return e != null && e.shape().containsBlock(x, z);
    }
}
