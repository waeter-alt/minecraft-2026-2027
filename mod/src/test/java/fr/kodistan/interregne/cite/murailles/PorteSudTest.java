package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.murailles.Rempart.Kind;
import fr.kodistan.interregne.cite.murailles.Rempart.Round;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The south gate as conception cite-b2a §3 wants it: a passage 11 wide and at least 6 high through the whole gatehouse,
 * a way from the city to the far bank with no full step (half steps only, the drawbridge's included), and gate towers whose
 * prow stays inside the gatehouse's box.
 */
class PorteSudTest
{
    private static final Rempart REMPART = MurailleVueTest.REMPART;

    private static MemoryCanvas way;

    /** The gatehouse, the barbican and the bridge, as the generator leaves them. */
    private static MemoryCanvas way()
    {
        if (way == null)
        {
            way = new MemoryCanvas();
            MurailleVueTest.build("porte_sud/porte_principale_et_barbacane_pont").forEach(way::set);
            MurailleVueTest.build("pont_levis/pont_de_la_porte").forEach(way::set);
        }
        return way;
    }

    private static VoxelShape shape(final MemoryCanvas c, final int x, final int y, final int z)
    {
        if (!c.drawn(x, y, z))
        {
            return y <= MurailleVueTest.TERRAIN.ground(x, z) ? Shapes.block() : Shapes.empty();
        }
        return c.get(x, y, z).getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    @Test
    void thePassageIsElevenWideAndSixHigh()
    {
        final MemoryCanvas c = way();
        final int g = PorteSud.passageFloor(REMPART);
        final List<String> problems = new ArrayList<>();
        for (int z = PorteSud.Z0; z <= PorteSud.Z1; z++)
        {
            for (int x = -5; x <= 5; x++)
            {
                for (int y = g + 1; y <= g + 6; y++)
                {
                    if (!shape(c, x, y, z).isEmpty() && problems.size() < 12)
                    {
                        problems.add(c.get(x, y, z).getBlock().getName().getString() + " in the passage at " + x + " " + y + " " + z);
                    }
                }
                assertFalse(shape(c, x, g, z).isEmpty(), "the passage has a floor at " + x + " " + z);
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    /** Top of what one stands on in one half (north or south) of a column, near the level one comes from. */
    private static double standOn(final MemoryCanvas c, final int x, final int z, final boolean south, final double from)
    {
        final VoxelShape half = south ? Shapes.box(0, 0, 0.5, 1, 1, 1) : Shapes.box(0, 0, 0, 1, 1, 0.5);
        for (int y = (int) Math.floor(from) + 1; y >= (int) Math.floor(from) - 3; y--)
        {
            final VoxelShape in = Shapes.joinUnoptimized(shape(c, x, y, z), half, BooleanOp.AND);
            if (in.isEmpty())
            {
                continue;
            }
            final double top = y + in.max(Direction.Axis.Y);
            boolean clear = true;
            for (int k = y + 1; k <= (int) Math.floor(top + 1.8); k++)
            {
                clear &= Shapes.joinUnoptimized(shape(c, x, k, z), half, BooleanOp.AND).isEmpty();
            }
            if (clear)
            {
                return top;
            }
        }
        return Double.NaN;
    }

    @Test
    void fromTheCityToTheFarBankThereIsNoStep()
    {
        final MemoryCanvas c = way();
        final List<String> problems = new ArrayList<>();
        for (final int x : new int[] {-3, 0, 3})
        {
            double level = PorteSud.passageFloor(REMPART) + 1;
            for (int z = PorteSud.Z0; z <= 328 && problems.size() < 12; z++)
            {
                for (final boolean south : new boolean[] {false, true})
                {
                    final double next = standOn(c, x, z, south, level);
                    if (Double.isNaN(next))
                    {
                        problems.add("nowhere to stand at " + x + " " + z + (south ? " (south half)" : " (north half)") + " coming from " + level);
                        break;
                    }
                    if (Math.abs(next - level) > 0.5 + 1e-6)
                    {
                        problems.add("a step of " + (next - level) + " at " + x + " " + z + (south ? " (south half)" : " (north half)"));
                    }
                    level = next;
                }
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void theGateTowersHaveAProwInsideTheBox()
    {
        final MemoryCanvas c = new MemoryCanvas();
        PorteSud.towers(c, REMPART);
        final List<String> out = new ArrayList<>();
        c.forEach((x, y, z, s) ->
        {
            if ((z > PorteSud.Z1 || x < PorteSud.X0 || x > PorteSud.X1) && out.size() < 8)
            {
                out.add(x + " " + y + " " + z);
            }
        });
        assertTrue(out.isEmpty(), "gate tower blocks outside the gatehouse's box: " + out);
        // Over the gatehouse and under the roofs, the drum narrows to a point toward the countryside
        final int y = REMPART.gateFloor + 10;
        int n = 0;
        for (final Round t : REMPART.rounds(Kind.PORTE))
        {
            assertTrue(!c.get(t.x(), y, t.z() + t.r()).isAir(), t.id() + ": the point of the prow at z " + (t.z() + t.r()));
            int wide = 0;
            for (int dx = -t.r() - 3; dx <= t.r() + 3; dx++)
            {
                if (!c.get(t.x() + dx, y, t.z() + 4).isAir())
                {
                    wide = Math.max(wide, Math.abs(dx));
                }
            }
            // A round drum would be 4 blocks wide either side of its axis there (5 with its pilasters)
            assertTrue(wide <= 3, t.id() + ": the prow is " + wide + " blocks wide either side, four blocks from its centre");
            n++;
        }
        assertTrue(n == 2);
    }

    @Test
    void theGuardRoomStandsOverTheWalkNotOnItsLevel()
    {
        final MemoryCanvas c = way();
        final int f = REMPART.gateFloor;
        // The walk goes on through the room at the gatehouse's floor, under a roof
        assertFalse(c.get(0, f, 150).isAir(), "the room's floor is the walk");
        for (int y = f + 1; y <= f + 3; y++)
        {
            assertTrue(shape(c, 0, y, 150).isEmpty(), "headroom in the guard room at " + y);
        }
        boolean roofed = false;
        for (int y = f + 4; y <= f + 20; y++)
        {
            roofed |= !c.get(0, y, 150).isAir();
        }
        assertTrue(roofed, "the guard room has a roof");
    }
}
