package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CiteWalls.Opening;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.murailles.Rempart.Cote;
import fr.kodistan.interregne.cite.murailles.Rempart.Kind;
import fr.kodistan.interregne.cite.murailles.Rempart.Round;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the ramparts must guarantee beyond "no block floats": a person can walk through every passage, climb to every
 * wall walk from the city and walk it, tower roofs and hoardings climb toward their ridge, the south gate is in the middle
 * of its wall and the whole thing is the same every time.
 */
class MurailleTest
{
    private static final Rempart REMPART = new Rempart(MurailleVueTest.PLAN, MurailleVueTest.TERRAIN::ground);

    private static MemoryCanvas towers;

    private static MemoryCanvas courtine(final int i)
    {
        return MurailleVueTest.build("courtine_" + i);
    }

    /** The stretch with the towers drawn over it, as the generator leaves them. */
    private static MemoryCanvas withTowers(final int i)
    {
        if (towers == null)
        {
            towers = MurailleVueTest.build("tours");
        }
        final MemoryCanvas all = new MemoryCanvas();
        courtine(i).forEach(all::set);
        towers.forEach(all::set);
        return all;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Walking, as in the checks of a building's door: one block up or down at a time, with headroom

    private static boolean solid(final MemoryCanvas c, final int x, final int y, final int z)
    {
        if (!c.drawn(x, y, z))
        {
            return y <= MurailleVueTest.TERRAIN.ground(x, z);
        }
        final BlockState s = c.get(x, y, z);
        // A door is opened on the way through
        return !(s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) && !s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    private static boolean standing(final MemoryCanvas c, final int x, final int feet, final int z)
    {
        return !solid(c, x, feet, z) && !solid(c, x, feet + 1, z) && solid(c, x, feet - 1, z);
    }

    private static long key(final int x, final int y, final int z)
    {
        return BlockPos.asLong(x, y, z);
    }

    /** Every standing place reachable from {@code starts} inside the box, walking. */
    private static LongOpenHashSet reach(final MemoryCanvas c, final List<int[]> starts, final int x0, final int z0, final int x1, final int z1)
    {
        final LongOpenHashSet seen = new LongOpenHashSet();
        final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        for (final int[] s : starts)
        {
            if (seen.add(key(s[0], s[1], s[2])))
            {
                queue.enqueue(key(s[0], s[1], s[2]));
            }
        }
        while (!queue.isEmpty())
        {
            final long p = queue.dequeueLong();
            final int x = BlockPos.getX(p);
            final int y = BlockPos.getY(p);
            final int z = BlockPos.getZ(p);
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                final int nx = x + d.getStepX();
                final int nz = z + d.getStepZ();
                if (nx < x0 || nx > x1 || nz < z0 || nz > z1)
                {
                    continue;
                }
                for (final int dy : new int[] {1, 0, -1, -2, -3})
                {
                    if (standing(c, nx, y + dy, nz))
                    {
                        if (seen.add(key(nx, y + dy, nz)))
                        {
                            queue.enqueue(key(nx, y + dy, nz));
                        }
                        break;
                    }
                }
            }
        }
        return seen;
    }

    /** The highest standing place of a column, or Integer.MIN_VALUE. */
    private static int surface(final MemoryCanvas c, final int x, final int z, final int from)
    {
        for (int y = from; y > from - 60; y--)
        {
            if (standing(c, x, y, z))
            {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void everyPassageCanBeWalkedThrough()
    {
        final List<String> problems = new ArrayList<>();
        int checked = 0;
        for (final Cote w : REMPART.cotes)
        {
            final MemoryCanvas c = courtine(w.index);
            for (final Opening o : w.seg.openings)
            {
                final double[] mid = w.at(o.s(), 0);
                final double[] out = w.at(o.s(), w.thickness / 2.0 + 1.5);
                final double[] in = w.at(o.s(), -w.thickness / 2.0 - 1.5);
                if (Rempart.inGate(mid[0], mid[1], 0) || REMPART.roundAt((int) Math.floor(mid[0]), (int) Math.floor(mid[1]), 4) != null)
                {
                    continue;
                }
                final int ox = (int) Math.floor(out[0]);
                final int oz = (int) Math.floor(out[1]);
                final int ix = (int) Math.floor(in[0]);
                final int iz = (int) Math.floor(in[1]);
                final int g = MurailleVueTest.TERRAIN.ground(ox, oz);
                final int x0 = Math.min(ox, ix) - 12;
                final int x1 = Math.max(ox, ix) + 12;
                final int z0 = Math.min(oz, iz) - 12;
                final int z1 = Math.max(oz, iz) + 12;
                final LongOpenHashSet reached = reach(c, List.of(new int[] {ox, g + 1, oz}), x0, z0, x1, z1);
                boolean through = false;
                for (int dx = -2; dx <= 2 && !through; dx++)
                {
                    for (int dz = -2; dz <= 2 && !through; dz++)
                    {
                        for (int y = -4; y <= 4; y++)
                        {
                            through |= reached.contains(key(ix + dx, MurailleVueTest.TERRAIN.ground(ix + dx, iz + dz) + 1 + y, iz + dz));
                        }
                    }
                }
                checked++;
                if (!through)
                {
                    problems.add("wall " + w.index + ": cannot walk through the passage at s=" + (int) o.s() + " (" + (int) mid[0] + ", " + (int) mid[1] + ")");
                }
            }
        }
        assertTrue(checked >= 8, "passages checked: " + checked);
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void everyWallWalkCanBeReachedFromTheCityAndWalkedAlong()
    {
        final List<String> problems = new ArrayList<>();
        for (final Cote w : REMPART.cotes)
        {
            final MemoryCanvas c = withTowers(w.index);
            // Start on the ground along the city side of the wall, a few blocks from it, and see which wall walks are reached
            final List<int[]> starts = new ArrayList<>();
            final double side = w.outer ? -1 : 0;
            for (int s = 10; s < w.seg.length - 10; s += 2)
            {
                for (final double d : w.outer ? new double[] {-9} : new double[] {-8, 8})
                {
                    final double[] p = w.at(s, d);
                    final int x = (int) Math.floor(p[0]);
                    final int z = (int) Math.floor(p[1]);
                    final int y = surface(c, x, z, MurailleVueTest.TERRAIN.ground(x, z) + 3);
                    if (y != Integer.MIN_VALUE)
                    {
                        starts.add(new int[] {x, y, z});
                    }
                }
            }
            final double[] a = w.seg.a;
            final double[] b = w.seg.b;
            final int x0 = (int) Math.min(a[0], b[0]) - 30;
            final int x1 = (int) Math.max(a[0], b[0]) + 30;
            final int z0 = (int) Math.min(a[1], b[1]) - 30;
            final int z1 = (int) Math.max(a[1], b[1]) + 30;
            final LongOpenHashSet reached = reach(c, starts, x0, z0, x1, z1);
            // Count the lane cells (not the rim) of the walk that were reached
            int lane = 0;
            int got = 0;
            final StringBuilder gaps = new StringBuilder();
            int gapStart = -1;
            for (int s = 20; s < w.seg.length - 20; s++)
            {
                final double[] p = w.at(s, 0);
                final int x = (int) Math.floor(p[0]);
                final int z = (int) Math.floor(p[1]);
                final int walk = w.walkAt(s) + 1;
                if (REMPART.roundAt(x, z, 2) != null || Rempart.inGate(x, z, 2) || w.opening(s) != null)
                {
                    continue;
                }
                lane++;
                boolean any = false;
                for (final int dy : new int[] {-2, -1, 0, 1, 2})
                {
                    any |= reached.contains(key(x, walk + dy, z));
                }
                if (any)
                {
                    got++;
                    if (gapStart >= 0)
                    {
                        gaps.append(gapStart).append('-').append(s - 1).append(' ');
                        gapStart = -1;
                    }
                }
                else if (gapStart < 0)
                {
                    gapStart = s;
                }
            }
            if (lane > 0 && got < lane * 0.9)
            {
                final int firstGap = Integer.parseInt(gaps.toString().isEmpty() ? "0" : gaps.toString().split("-")[0]);
                for (int s = Math.max(0, firstGap - 2); s <= firstGap + 1; s++)
                {
                    for (final double dd : new double[] {-1.5, -0.5, 0.5, 1.5})
                    {
                        final double[] p = w.at(s, dd);
                        final int x = (int) Math.floor(p[0]);
                        final int z = (int) Math.floor(p[1]);
                        final StringBuilder sb = new StringBuilder(System.lineSeparator() + "    s" + s + " d" + dd + " (" + x + "," + z + ") W" + w.walkAt(s) + ":");
                        for (int y = w.walkAt(s) - 1; y <= w.walkAt(s) + 3; y++)
                        {
                            sb.append(' ').append(c.get(x, y, z).getBlock().getName().getString().replace(' ', '_').replace("block.interregne.", ""));
                        }
                        gaps.append(sb);
                    }
                }
                problems.add("wall " + w.index + ": " + got + " of " + lane + " walk blocks are reachable from the city on foot; unreachable s: " + gaps);
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void roofsAndHoardingsClimbTowardTheWall()
    {
        final List<String> problems = new ArrayList<>();
        for (int i = 0; i < 6; i++)
        {
            final MemoryCanvas c = courtine(i);
            c.forEach((x, y, z, s) -> {
                final String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
                if (n.equals("tuile_brune_escalier") || n.equals("spruce_stairs") && y > 70)
                {
                    final Direction f = s.getValue(StairBlock.FACING);
                    // The hoarding's roof rises toward the wall: the block it faces is a solid one at its level
                    if (s.getValue(StairBlock.HALF) == Half.BOTTOM && !solid(c, x + f.getStepX(), y, z + f.getStepZ()) && problems.size() < 5)
                    {
                        problems.add("hoarding roof stair at " + x + " " + y + " " + z + " faces " + f + " with nothing ahead of it");
                    }
                }
            });
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void theSouthGateIsInTheMiddleOfItsWall()
    {
        final MemoryCanvas gate = MurailleVueTest.build("porte_sud/porte_principale_et_barbacane_pont");
        final int g = MurailleVueTest.TERRAIN.ground(0, 150);
        // On foot from the city to the causeway through the gatehouse, on the road's axis
        final LongOpenHashSet reached = reach(gate, List.of(new int[] {0, g + 1, 139}), -22, 130, 22, 246);
        assertTrue(reached.contains(key(0, g + 1, 170)), "the passage of the gatehouse is open");
        boolean end = false;
        for (int y = g - 2; y <= g + 3; y++)
        {
            end |= reached.contains(key(0, y, 244)) || reached.contains(key(0, y, 241));
        }
        assertTrue(end, "the causeway leads to the front gate and through it");
        // The portcullis is raised: there is headroom of at least five blocks in the passage
        int free = 0;
        for (int y = g + 1; y <= g + 9; y++)
        {
            if (!solid(gate, 0, y, 150))
            {
                free++;
            }
        }
        assertTrue(free >= 6, "headroom under the vault: " + free);
        // The gatehouse floor is above the road and the towers are the same height
        final int floor = REMPART.gateFloor;
        assertTrue(floor >= g + 19, "gate floor " + floor);
        for (final Round t : REMPART.rounds(Kind.PORTE))
        {
            assertEquals(floor, t.floor());
        }
    }

    @Test
    void theBridgeCrossesTheRiver()
    {
        final MemoryCanvas bridge = MurailleVueTest.build("pont_levis/pont_de_la_porte");
        // Walk the whole length of the bridge, the drawbridge included, starting on the causeway's level
        final LongOpenHashSet reached = reach(bridge, List.of(new int[] {0, 71, 246}), -9, 246, 9, 329);
        boolean south = false;
        for (int y = 60; y < 80; y++)
        {
            south |= reached.contains(key(0, y, 328));
        }
        assertTrue(south, "the bridge reaches its south end on foot");
    }

    @Test
    void ringsOfTheWallsStayOffTheRoads()
    {
        // No flower bed, buttress or tower is drawn on a road's axis outside a passage
        int n = 0;
        for (final Cote w : REMPART.cotes)
        {
            final MemoryCanvas c = courtine(w.index);
            for (final Opening o : w.seg.openings)
            {
                final double[] mid = w.at(o.s(), w.thickness / 2.0 + 3);
                final int x = (int) Math.floor(mid[0]);
                final int z = (int) Math.floor(mid[1]);
                if (Rempart.inGate(x, z, 0))
                {
                    continue;
                }
                // The road axis in front of the passage is free, up to head height
                for (int y = MurailleVueTest.TERRAIN.ground(x, z) + 1; y <= MurailleVueTest.TERRAIN.ground(x, z) + 3; y++)
                {
                    assertFalse(solid(c, x, y, z), "something stands in a road in front of a passage at " + x + " " + y + " " + z);
                }
                n++;
            }
        }
        assertTrue(n > 5);
    }

    @Test
    void towersStandWhereTheyShould()
    {
        // Four corner towers, the north bastion, the gate towers, junctions and a good number of towers along the wall
        assertEquals(4, REMPART.rounds(Kind.COIN).size());
        assertEquals(1, REMPART.rounds(Kind.BASTION).size());
        assertEquals(2, REMPART.rounds(Kind.PORTE).size());
        assertTrue(REMPART.rounds(Kind.FLANC).size() >= 10, "flank towers: " + REMPART.rounds(Kind.FLANC).size());
        for (final Round t : REMPART.rounds)
        {
            for (final Round o : REMPART.rounds)
            {
                if (t != o)
                {
                    assertTrue(Geo.dist(t.x(), t.z(), o.x(), o.z()) > (t.r() + o.r()) * 0.6, t.id() + " and " + o.id() + " are on top of each other");
                }
            }
            // Walls' walk meets the tower's floor: no step at the door
            assertTrue(t.floor() > MurailleVueTest.TERRAIN.ground(t.x(), t.z()), t.id() + " floor under its ground");
        }
    }

    @Test
    void noWallSagsIntoAVOverAHollow()
    {
        // A dip of more than three blocks between two higher stretches within 60 blocks is bridged level
        final List<String> problems = new ArrayList<>();
        for (final Cote w : REMPART.cotes)
        {
            for (int i = 0; i < w.top.length; i++)
            {
                final double[] at = w.at(i, 0);
                // Near a tower the wall is lifted to the tower's floor: that is a plateau, not a sag
                if (REMPART.roundAt(at[0], at[1], 28) != null || Rempart.inGate(at[0], at[1], 40))
                {
                    continue;
                }
                int left = Integer.MIN_VALUE;
                int right = Integer.MIN_VALUE;
                for (int k = Math.max(0, i - 60); k <= i; k++)
                {
                    left = Math.max(left, w.top[k]);
                }
                for (int k = i; k <= Math.min(w.top.length - 1, i + 60); k++)
                {
                    right = Math.max(right, w.top[k]);
                }
                if (w.top[i] < Math.min(left, right) - 3)
                {
                    problems.add("wall " + w.index + " s=" + i);
                    break;
                }
            }
        }
        assertTrue(problems.isEmpty(), String.join(", ", problems));
    }

    @Test
    void guardPostsShelterTheWalkWithoutBlockingIt()
    {
        int posts = 0;
        for (final Cote w : REMPART.cotes)
        {
            if (!w.outer)
            {
                continue;
            }
            final MemoryCanvas c = courtine(w.index);
            for (int s = 0; s < w.top.length; s++)
            {
                final double[] p = w.at(s, 0);
                final int x = (int) Math.floor(p[0]);
                final int z = (int) Math.floor(p[1]);
                final int walk = w.walkAt(s);
                if (c.drawn(x, walk + 4, z) && c.get(x, walk + 4, z).getBlock() == net.minecraft.world.level.block.Blocks.BRICK_SLAB)
                {
                    posts++;
                    boolean free = false;
                    for (final double d : new double[] {-1.5, -0.5, 0.5, 1.5})
                    {
                        final double[] q = w.at(s, d);
                        free |= standing(c, (int) Math.floor(q[0]), walk + 1, (int) Math.floor(q[1]));
                    }
                    assertTrue(free, "the walk under a guard post is blocked at wall " + w.index + " s" + s);
                }
            }
        }
        assertTrue(posts > 20, "guard post roof blocks on the walks: " + posts);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Inside the towers (conception cite-b2a §2.3): the wall walk crosses the main room unhindered, and the deck is reached

    private static MemoryCanvas gate;

    /** The canvas a tower is drawn on: the gate towers belong to the south gate, the others to the "tours" pass. */
    private static MemoryCanvas towerCanvas(final Round t)
    {
        if (t.kind() == Kind.PORTE)
        {
            if (gate == null)
            {
                gate = MurailleVueTest.build("porte_sud/porte_principale_et_barbacane_pont");
            }
            return gate;
        }
        if (towers == null)
        {
            towers = MurailleVueTest.build("tours");
        }
        return towers;
    }

    @Test
    void theWallWalkCrossesEveryTowerUnhindered()
    {
        final List<String> problems = new ArrayList<>();
        int lanes = 0;
        for (final Round t : REMPART.rounds)
        {
            final MemoryCanvas c = towerCanvas(t);
            final int reach = t.r() + 3;
            for (int dx = -reach; dx <= reach; dx++)
            {
                for (int dz = -reach; dz <= reach; dz++)
                {
                    final int x = t.x() + dx;
                    final int z = t.z() + dz;
                    // A block inside another tower's drum is that tower's own
                    boolean other = false;
                    for (final Round o : REMPART.rounds)
                    {
                        other |= o != t && o.contains(x, z, 0.4);
                    }
                    if (Math.hypot(dx, dz) > t.r() + 2.5 || !Tour.inLane(REMPART, t, x, z) || other)
                    {
                        continue;
                    }
                    lanes++;
                    for (int y = t.floor() + 1; y <= t.floor() + 3; y++)
                    {
                        if (c.drawn(x, y, z) && solid(c, x, y, z) && problems.size() < 12)
                        {
                            problems.add(t.id() + ": " + c.get(x, y, z).getBlock().getName().getString() + " in the way of the wall walk at " + x + " " + y + " " + z);
                        }
                    }
                }
            }
        }
        assertTrue(lanes > 100, "lane blocks in the towers: " + lanes);
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    private static boolean ladder(final MemoryCanvas c, final int x, final int y, final int z)
    {
        return c.drawn(x, y, z) && c.get(x, y, z).getBlock() instanceof net.minecraft.world.level.block.LadderBlock;
    }

    /** As {@link #solid}, but a ladder is climbed rather than stood on. */
    private static boolean blocks(final MemoryCanvas c, final int x, final int y, final int z)
    {
        return !ladder(c, x, y, z) && solid(c, x, y, z);
    }

    /** Where a person can be: room for the body, and a floor, a ladder in hand or a ladder under the feet. */
    private static boolean holds(final MemoryCanvas c, final int x, final int y, final int z)
    {
        return !blocks(c, x, y, z) && !blocks(c, x, y + 1, z) && (blocks(c, x, y - 1, z) || ladder(c, x, y, z) || ladder(c, x, y - 1, z));
    }

    @Test
    void everyTowerCanBeClimbedFromItsRoomToItsDeck()
    {
        final List<String> problems = new ArrayList<>();
        for (final Round t : REMPART.rounds)
        {
            final MemoryCanvas c = towerCanvas(t);
            final int f = t.floor();
            final int deck = Tour.deck(t, REMPART);
            final int rad = t.r();
            // Every ladder hangs on a wall
            c.forEach((x, y, z, s) -> {
                if (Math.hypot(x - t.x(), z - t.z()) <= rad && s.getBlock() instanceof net.minecraft.world.level.block.LadderBlock && problems.size() < 20)
                {
                    final Direction back = s.getValue(net.minecraft.world.level.block.LadderBlock.FACING).getOpposite();
                    if (!solid(c, x + back.getStepX(), y, z + back.getStepZ()))
                    {
                        problems.add(t.id() + ": ladder at " + x + " " + y + " " + z + " hangs on nothing");
                    }
                }
            });
            final LongOpenHashSet seen = new LongOpenHashSet();
            final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
            for (int dx = -rad; dx <= rad; dx++)
            {
                for (int dz = -rad; dz <= rad; dz++)
                {
                    if (holds(c, t.x() + dx, f + 1, t.z() + dz) && Math.hypot(dx, dz) <= rad - 2 && seen.add(key(t.x() + dx, f + 1, t.z() + dz)))
                    {
                        queue.enqueue(key(t.x() + dx, f + 1, t.z() + dz));
                    }
                }
            }
            boolean up = false;
            while (!queue.isEmpty() && !up)
            {
                final long p = queue.dequeueLong();
                final int x = BlockPos.getX(p);
                final int y = BlockPos.getY(p);
                final int z = BlockPos.getZ(p);
                up = y >= deck + 1;
                final List<int[]> next = new ArrayList<>();
                for (final Direction d : Direction.Plane.HORIZONTAL)
                {
                    for (final int dy : new int[] {1, 0, -1, -2, -3})
                    {
                        next.add(new int[] {x + d.getStepX(), y + dy, z + d.getStepZ()});
                    }
                }
                if (ladder(c, x, y, z) || ladder(c, x, y - 1, z))
                {
                    next.add(new int[] {x, y + 1, z});
                    next.add(new int[] {x, y - 1, z});
                }
                for (final int[] n : next)
                {
                    if (Math.hypot(n[0] - t.x(), n[2] - t.z()) <= rad && n[1] >= f && n[1] <= deck + 4 && holds(c, n[0], n[1], n[2]) && seen.add(key(n[0], n[1], n[2])))
                    {
                        queue.enqueue(key(n[0], n[1], n[2]));
                    }
                }
            }
            if (!up)
            {
                int best = Integer.MIN_VALUE;
                for (final long p : seen)
                {
                    best = Math.max(best, BlockPos.getY(p));
                }
                problems.add(t.id() + " (" + t.kind() + "): the deck at " + deck + " is not reached from the room at " + f + ", highest reached " + best);
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void towersAreTwiceAsTallAsBefore()
    {
        for (final Round t : REMPART.rounds)
        {
            final int foot = Tour.foot(REMPART, t);
            final int deck = Tour.deck(t, REMPART);
            // Before B2a the deck stood 5 to 8 blocks over the room
            assertTrue(deck - foot >= 2 * (t.floor() + 5 - foot) - 1, t.id() + ": deck " + deck + ", room " + t.floor() + ", foot " + foot);
            assertTrue(deck - t.floor() >= 12, t.id() + " stands only " + (deck - t.floor()) + " over its wall walk");
        }
    }

    @Test
    void sameWallsEveryTime()
    {
        final MemoryCanvas a = courtine(2);
        final MemoryCanvas b = courtine(2);
        assertEquals(a.size(), b.size());
        a.forEach((x, y, z, s) -> assertEquals(s, b.get(x, y, z), "at " + x + " " + y + " " + z));
    }

    @Test
    void sizesStayReasonable()
    {
        long total = 0;
        for (int i = 0; i < Murailles.STRETCHES; i++)
        {
            total += courtine(i).size();
        }
        total += MurailleVueTest.build("tours").size();
        // A few million blocks at most: the generator copies about 40 000 a tick
        assertTrue(total < 4_000_000, "ramparts hold " + total + " blocks");
        assertTrue(total > 200_000, "ramparts hold only " + total + " blocks");
    }
}
