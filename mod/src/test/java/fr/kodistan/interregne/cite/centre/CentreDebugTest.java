package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.cite.*;
import fr.kodistan.interregne.cite.build.*;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.DoorBlock;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

class CentreDebugTest
{
    @Test
    void column() throws Exception
    {
        final CitePlan plan = CitePlan.load();
        final CiteTerrain t = new CiteTerrain(plan);
        final Method walk = CiteChecks.class.getDeclaredMethod("walkOut", MemoryCanvas.class, int.class, int.class, int.class, Direction.class, Site.Area.class,
          java.util.function.IntBinaryOperator.class);
        walk.setAccessible(true);
        final Method pass = CiteChecks.class.getDeclaredMethod("passable", MemoryCanvas.class, int.class, int.class, int.class, java.util.function.IntBinaryOperator.class);
        pass.setAccessible(true);
        for (final var job : CiteRegistry.get().allJobs(plan))
        {
            if (job.element() == null || !job.element().id().equals("casino"))
            {
                continue;
            }
            final MemoryCanvas canvas = job.build(plan, t);
            canvas.forEach((x, y, z, s) -> {
                if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER)
                {
                    try
                    {
                        final boolean ok = (boolean) walk.invoke(null, canvas, x, y, z, Direction.SOUTH, (Site.Area) job.element().shape()::containsBlock, (java.util.function.IntBinaryOperator) t::ground);
                        final boolean b1 = (boolean) pass.invoke(null, canvas, x, y, z - 1, (java.util.function.IntBinaryOperator) t::ground);
                        final boolean b2 = (boolean) pass.invoke(null, canvas, x, y + 1, z - 1, (java.util.function.IntBinaryOperator) t::ground);
 for (int zz = z; zz <= z + 7; zz++)
                        {
                            final StringBuilder sb = new StringBuilder("y=cell z=" + zz + " ground=" + t.ground(x, zz) + ":");
                            for (int yy = 82; yy >= 76; yy--)
                            {
                                final var st = canvas.get(x, yy, zz);
                                sb.append(' ').append(canvas.drawn(x, yy, zz) ? (st.isAir() ? "_" : st.getBlock().getDescriptionId().replace("block.minecraft.", "").replace("block.interregne.", "i.")) : "-");
                            }
                            System.out.println(sb);
                        }
                        {
                            int feet = y; int pz = z;
                            for (int step = 1; step < 12; step++)
                            {
                                pz++;
                                boolean moved = false;
                                for (final int dy : new int[] {0, -1, 1})
                                {
                                    final int f = feet + dy;
                                    final boolean p1 = (boolean) pass.invoke(null, canvas, x, f, pz, (java.util.function.IntBinaryOperator) t::ground);
                                    final boolean p2 = (boolean) pass.invoke(null, canvas, x, f + 1, pz, (java.util.function.IntBinaryOperator) t::ground);
                                    final var below = canvas.get(x, f - 1, pz);
                                    final boolean st = canvas.drawn(x, f - 1, pz) ? !below.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).isEmpty() : f - 1 <= t.ground(x, pz);
                                    System.out.println("y=step z=" + pz + " f=" + f + " p1=" + p1 + " p2=" + p2 + " st=" + st);
                                    if (p1 && p2 && st) { feet = f; moved = true; break; }
                                }
                                if (!moved) { System.out.println("y=STUCK at " + pz); break; }
                            }
                        }
                        System.out.println("y=door " + x + " " + y + " " + z + " walk=" + ok + " behind=" + b1 + "," + b2 + " " + canvas.get(x, y, z - 1) + " " + canvas.get(x, y + 1, z - 1));
                    }
                    catch (final Exception e)
                    {
                        throw new RuntimeException(e);
                    }
                }
            });
        }
    }
}
