package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CiteCirculation.Door;
import fr.kodistan.interregne.cite.CiteCirculation.Path;
import fr.kodistan.interregne.cite.CiteCirculation.Zone;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shop signs in the whole city ({@link CiteScene}), where the plan and the street are (conception B2b §10, Duncan's
 * point 7: a sign goes above or beside the door, on the façade on the alley, and reads from the alley). For every
 * building of the logical plan that carries a front sign ({@link Devanture}), at least one of its signs:
 * <ol>
 *   <li>faces the side the plan declares for its façade (an open entrance has no door to read a side from);</li>
 *   <li>stands by the door: at most three blocks along the façade from the edge of the opening (the bay a structure
 *   declares with {@link CiteStructure#baie()}, else its door leaves), from the opening's top row to four blocks above
 *   it;</li>
 *   <li>is seen from the street: from five eyes 1.6 blocks above the ground, the path cell in front of the plot's entrance
 *   and four cells of the street 6 and 12 blocks to either side of it, a ray to the sign's centre crosses no solid block
 *   ({@code geant_plein}, invisible but solid, counts as solid; {@code foyer_effets} as air). The ray from the entrance
 *   must pass, and two of the four from the street.</li>
 * </ol>
 * The rules around the sign (a wall behind it, room beside it) stay in {@code ShopFrontSignsTest}, on each structure alone.
 * Runs with CITE_B2B_STRICT=1 only while the structures are being rebuilt (conception B2b §8.2).
 */
class CiteSignsTest
{
    private static final int[] STREET_OFFSETS = {-12, -6, 6, 12};

    private final CiteScene   scene  = CiteScene.get();
    private final CitePlan    plan   = scene.plan;
    private final SceneWalker walker = new SceneWalker(scene);

    @Test
    void signsByTheirDoorAndSeenFromTheStreet()
    {
        Assumptions.assumeTrue(CiteDoorsTest.STRICT, "CITE_B2B_STRICT=1 : règle B2b, sautée tant que les structures sont refaites");
        final CiteCirculation c = plan.circulation;
        assertNotNull(c, "no logical plan");
        final List<String> failures = new ArrayList<>();
        int shops = 0;
        for (final CiteScene.Part part : scene.parts)
        {
            final Element e = part.job().element();
            final Door declared = e == null ? null : c.doors.get(e.id());
            final Direction facade = declared == null || declared.facade() == null ? null : CiteCirculation.cardinal(declared.facade());
            if (facade == null)
            {
                continue;
            }
            final List<int[]> signs = new ArrayList<>();
            part.canvas().forEach((x, y, z, s) -> {
                if (Devanture.isSign(s) && e.shape().containsBlock(x, z))
                {
                    signs.add(new int[] {x, y, z, Devanture.facingOf(s).get3DDataValue()});
                }
            });
            if (signs.isEmpty())
            {
                continue;
            }
            shops++;
            final List<String> why = new ArrayList<>();
            boolean ok = false;
            for (final int[] sign : signs)
            {
                final String problem = check(part, e, declared, facade, sign);
                if (problem == null)
                {
                    ok = true;
                    break;
                }
                why.add(problem);
            }
            if (!ok)
            {
                failures.add(e.id() + " : " + String.join(" ; ", why));
            }
        }
        System.out.println("CiteSignsTest : " + shops + " boutiques à enseigne contrôlées");
        assertTrue(shops >= 13, "only " + shops + " shops with a sign");
        assertTrue(failures.isEmpty(), failures.size() + " enseigne(s) mal placée(s) :\n  " + String.join("\n  ", failures));
    }

    /** Null when this sign keeps the three rules, else the first one it breaks. */
    private String check(final CiteScene.Part part, final Element e, final Door declared, final Direction facade, final int[] sign)
    {
        final String at = "enseigne en " + sign[0] + " " + sign[1] + " " + sign[2];
        final Direction out = Direction.from3DDataValue(sign[3]);
        if (out != facade)
        {
            return at + " tournée " + out + ", façade " + facade;
        }
        final int[] opening = opening(part, e, declared, facade);
        if (opening == null)
        {
            return at + " : ni porte ni seuil trouvé à l'entrée du bâtiment";
        }
        // opening = {along low, along high, sill y, height}
        final int along = facade.getAxis() == Direction.Axis.Z ? sign[0] : sign[2];
        final int off = Math.max(0, Math.max(opening[0] - along, along - opening[1]));
        final int top = opening[2] + opening[3] - 1;
        if (off > 3 || sign[1] < top || sign[1] > top + 4)
        {
            return at + " loin de l'ouverture (" + opening[0] + "…" + opening[1] + " le long de la façade, haut " + top + ") : écart " + off + ", hauteur " + sign[1];
        }
        final double tx = sign[0] + 0.5 + 0.4 * out.getStepX();
        final double ty = sign[1] + 0.5;
        final double tz = sign[2] + 0.5 + 0.4 * out.getStepZ();
        final int[] front = front(declared, facade);
        final SceneWalker.Cell entrance = walker.stand(front[0], front[1], e.y() + 1, 6);
        if (entrance == null || !clear(entrance, tx, ty, tz))
        {
            return at + " invisible depuis l'entrée de la parcelle" + (entrance == null ? " (rien où se tenir en " + front[0] + " " + front[1] + ")" : "");
        }
        final Direction lateral = facade.getClockWise();
        int seen = 0;
        for (final int k : STREET_OFFSETS)
        {
            final SceneWalker.Cell eye = streetCell(declared, front[0] + lateral.getStepX() * k, front[1] + lateral.getStepZ() * k, facade, entrance.y());
            if (eye != null && clear(eye, tx, ty, tz))
            {
                seen++;
            }
        }
        return seen >= 2 ? null : at + " vue depuis " + seen + " des 4 points de la rue seulement";
    }

    /**
     * The building's way in, {along low, along high, sill y, height}: the door leaves next to each other in one wall around
     * the door found at the declared building door (or the plot's entrance), widened to the structure's bay; an open
     * threshold with its bay. Null when there is neither.
     */
    private int[] opening(final CiteScene.Part part, final Element e, final Door declared, final Direction facade)
    {
        final CiteCirculation c = plan.circulation;
        final double[] p = c.buildingDoor(e.id());
        final Direction in = facade.getOpposite();
        final int cx = (int) Math.floor(p[0] + 0.5 * in.getStepX());
        final int cz = (int) Math.floor(p[1] + 0.5 * in.getStepZ());
        final boolean alongX = facade.getAxis() == Direction.Axis.Z;
        final CiteStructure.Baie baie = part.job().structure().structure().baie();
        int[] door = null;
        for (int dx = -1; dx <= 1 && door == null; dx++)
        {
            for (int dz = -1; dz <= 1 && door == null; dz++)
            {
                for (int y = e.y() - 6; y <= e.y() + 12; y++)
                {
                    final BlockState s = scene.drawnState(cx + dx, y, cz + dz);
                    if (s != null && s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER)
                    {
                        door = new int[] {cx + dx, y, cz + dz};
                        break;
                    }
                }
            }
        }
        int lo;
        int hi;
        int sill;
        if (door != null)
        {
            final int a = alongX ? door[0] : door[2];
            lo = a;
            hi = a;
            while (isLeaf(alongX ? lo - 1 : door[0], door[1], alongX ? door[2] : lo - 1))
            {
                lo--;
            }
            while (isLeaf(alongX ? hi + 1 : door[0], door[1], alongX ? door[2] : hi + 1))
            {
                hi++;
            }
            sill = door[1];
        }
        else if (c.openEntries.contains(e.id()))
        {
            final SceneWalker.Cell t = walker.stand(cx, cz, e.y() + 1, 3);
            if (t == null)
            {
                return null;
            }
            lo = alongX ? t.x() : t.z();
            hi = lo;
            sill = t.y();
        }
        else
        {
            return null;
        }
        if (baie == null)
        {
            return new int[] {lo, hi, sill, 2};
        }
        final double centre = (lo + hi) / 2.0;
        final double half = (baie.largeur() - 1) / 2.0;
        return new int[] {(int) Math.floor(centre - half), (int) Math.ceil(centre + half), sill, baie.hauteur()};
    }

    private boolean isLeaf(final int x, final int y, final int z)
    {
        final BlockState s = scene.drawnState(x, y, z);
        return s != null && s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
    }

    /** The town cell in front of the plot's entrance (CiteDoorsTest.front). */
    private static int[] front(final Door d, final Direction side)
    {
        final int x = side == Direction.EAST ? (int) Math.ceil(d.x()) - 1 : (int) Math.floor(d.x());
        final int z = side == Direction.SOUTH ? (int) Math.ceil(d.z()) - 1 : (int) Math.floor(d.z());
        return new int[] {x + side.getStepX(), z + side.getStepZ()};
    }

    /**
     * A standing cell of the street the plot looks at, on the line through (x, z) going out from the façade (up to four
     * blocks out): the street bends and widens, the eye stays on it. Null when the line meets no such cell.
     */
    private SceneWalker.Cell streetCell(final Door d, final int x, final int z, final Direction out, final int y)
    {
        for (int m = 0; m <= 4; m++)
        {
            final int px = x + out.getStepX() * m;
            final int pz = z + out.getStepZ() * m;
            if (!onStreet(d.looksAt(), px, pz))
            {
                continue;
            }
            final SceneWalker.Cell c = walker.stand(px, pz, y, 4);
            if (c != null)
            {
                return c;
            }
        }
        return null;
    }

    /** Whether a column belongs to the path or square the plot looks at (any street when the plan names none). */
    private boolean onStreet(final String target, final int x, final int z)
    {
        final CiteCirculation c = plan.circulation;
        final Path path = target == null ? null : c.path(target);
        if (path != null)
        {
            return path.containsBlock(x, z);
        }
        for (final List<Zone> zones : List.of(c.squares, c.cleared, c.bridges))
        {
            for (final Zone zone : zones)
            {
                if ((target == null || zone.id().equals(target)) && zone.drawn() && zone.containsBlock(x, z))
                {
                    return true;
                }
            }
        }
        if (target != null)
        {
            final Element e = plan.element(target);
            if (e != null)
            {
                return e.shape().containsBlock(x, z);
            }
        }
        for (final Path p : c.paths)
        {
            if (p.paved() && p.containsBlock(x, z))
            {
                return true;
            }
        }
        return false;
    }

    /** A ray from a standing body's eye (1.6 up) to the target crosses nothing solid, by steps of a quarter block. */
    private boolean clear(final SceneWalker.Cell eye, final double tx, final double ty, final double tz)
    {
        final double ex = eye.x() + 0.5;
        final double ey = eye.y() + 1.6;
        final double ez = eye.z() + 0.5;
        final double len = Math.sqrt((tx - ex) * (tx - ex) + (ty - ey) * (ty - ey) + (tz - ez) * (tz - ez));
        final int n = (int) (len * 4);
        for (int i = 1; i < n - 3; i++)
        {
            final double t = (double) i / n;
            final int x = (int) Math.floor(ex + (tx - ex) * t);
            final int y = (int) Math.floor(ey + (ty - ey) * t);
            final int z = (int) Math.floor(ez + (tz - ez) * t);
            if (scene.solid(x, y, z))
            {
                return false;
            }
            final BlockState s = scene.drawnState(x, y, z);
            if (s != null && "geant_plein".equals(CiteChecks.blockId(s)))
            {
                return false;
            }
        }
        return true;
    }
}
