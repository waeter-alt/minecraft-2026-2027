package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.murailles.Rempart.Kind;
import fr.kodistan.interregne.cite.murailles.Rempart.Round;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * The main gate of the city, plan item 31: a gatehouse with two round towers on the enclosure, a vaulted passage with a
 * raised portcullis, machicolations and the arms of the Empire over the arch; then the barbican, a walled causeway that
 * advances over the river on arches, ending in a small gate with a drawbridge (the bridge itself is {@link PontLevis}).
 * Drawn in plan coordinates, symmetric about x = 0.
 */
public final class PorteSud implements CiteStructure
{
    private static final BlockState AIR  = Blocks.AIR.defaultBlockState();
    private static final Mat        BANC = Mat.kit("banc", Blocks.OAK_STAIRS);

    /** Gatehouse block: x from -20 to 19, z from 141 to 159. */
    static final int X0 = -20;
    static final int X1 = 19;
    static final int Z0 = 141;
    static final int Z1 = 159;
    /** The causeway runs from z 160 to the front gate. */
    static final int DECK_Z0 = 160;
    static final int DECK_Z1 = 245;
    /** Level of the deck, the road. */
    static final int DECK = 70;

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
        final Canvas c = site.planCanvas();
        final Rempart r = Rempart.of(site);
        gatehouse(c, r);
        for (final Round t : r.rounds(Kind.PORTE))
        {
            Tour.draw(c, r, t, (x, z) -> x >= X0 && x <= X1);
        }
        blason(c, r.gateFloor);
        causeway(c, r);
        frontGate(c, r);
        sentries(site, r);
    }

    /**
     * Two pairs of guards: in the vaulted passage, at the edge of the road, and on the causeway before the front gate. They watch
     * the road side by side rather than each other.
     */
    private static void sentries(final Site site, final Rempart r)
    {
        for (final int side : new int[] {-4, 4})
        {
            final int zp = 150;
            site.planFigurant(side, r.ground.applyAsInt(side, zp) + 1, zp, Direction.SOUTH, "garde_imperial", "porte" + side);
            final int zb = 226;
            site.planFigurant(side, DECK + 1, zb, Direction.SOUTH, "garde_imperial", "pont" + side);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    private static boolean carved(final int x, final int y, final int g, final double extra)
    {
        final int spring = g + 4;
        if (Math.abs(x) > 5)
        {
            return false;
        }
        if (y <= spring)
        {
            return y > g;
        }
        return x * x + (y - spring) * (y - spring) <= (5.5 + extra) * (5.5 + extra);
    }

    private static void gatehouse(final Canvas c, final Rempart r)
    {
        final int f = r.gateFloor;
        final long seed = 4242;
        for (int x = X0; x <= X1; x++)
        {
            for (int z = Z0; z <= Z1; z++)
            {
                final int g = r.ground.applyAsInt(x, z);
                final boolean faceX = x == X0 || x == X1;
                final boolean faceZ = z == Z0 || z == Z1;
                for (int y = g - 3; y <= f; y++)
                {
                    final int rel = f - y;
                    final BlockState state;
                    if (carved(x, y, g, 0))
                    {
                        state = AIR;
                    }
                    else if (y == f)
                    {
                        state = Math.floorMod(x + z, 6) == 0 ? Pierre.course() : Palettes.PAVE.get();
                    }
                    else if (carved(x, y, g, 1.0) && (z == Z1 || z == Z0 || Math.floorMod(z - Z0, 6) == 0))
                    {
                        // The arch is ringed with dressed stone, and so is each rib of the vault
                        state = Pierre.course();
                    }
                    else if (faceX || faceZ)
                    {
                        state = y <= g + 1 || rel == 1 || rel == 9 ? Pierre.course() : Pierre.face(seed, x, y, z, y - g);
                    }
                    else
                    {
                        state = Pierre.core();
                    }
                    c.set(x, y, z, state);
                }
                // The passage floor
                if (carved(x, g + 1, g, 0))
                {
                    c.set(x, g, z, Math.abs(x) == 5 || Math.floorMod(z, 4) == 0 && Math.abs(x) % 2 == 0 ? Pierre.course() : Palettes.PAVE.get());
                }
                // Free air over the walk
                for (int y = f + 1; y <= f + 3; y++)
                {
                    c.set(x, y, z, AIR);
                }
            }
        }
        parapets(c, r, f, seed);
        passageDressing(c, r);
        machicolation(c, f);
    }

    private static void parapets(final Canvas c, final Rempart r, final int f, final long seed)
    {
        for (int x = X0; x <= X1; x++)
        {
            // Back: toward the city
            c.set(x, f + 1, Z0, Pierre.face(seed, x, f + 1, Z0, 14));
            c.set(x, f + 2, Z0, Math.floorMod(x, 2) == 0 ? Pierre.MERLON.facing(Direction.NORTH) : AIR);
        }
        for (int z = Z0 + 8; z <= Z1; z++)
        {
            c.set(X0, f + 1, z, Pierre.face(seed, X0, f + 1, z, 14));
            c.set(X0, f + 2, z, Math.floorMod(z, 2) == 0 ? Pierre.MERLON.facing(Direction.WEST) : AIR);
            c.set(X1, f + 1, z, Pierre.face(seed, X1, f + 1, z, 14));
            c.set(X1, f + 2, z, Math.floorMod(z, 2) == 0 ? Pierre.MERLON.facing(Direction.EAST) : AIR);
        }
        // Lanterns on the back parapet
        for (int x = -16; x <= 16; x += 8)
        {
            if (Math.abs(x) > 6)
            {
                c.set(x, f + 3, Z0, Blocks.LANTERN.defaultBlockState());
            }
        }
    }

    /** Lanterns and a raised portcullis in the vault; murder holes in the crown. */
    private static void passageDressing(final Canvas c, final Rempart r)
    {
        final int g = r.ground.applyAsInt(0, 150);
        for (final int z : new int[] {Z1 - 2, Z0 + 4})
        {
            for (int x = -5; x <= 5; x++)
            {
                int top = g;
                for (int y = g + 1; y < g + 12; y++)
                {
                    if (carved(x, y, g, 0))
                    {
                        top = y;
                    }
                }
                for (int y = top - 2; y <= top; y++)
                {
                    if (y > g + 4 || Math.abs(x) <= 5)
                    {
                        if (y == top - 2 && Math.floorMod(x, 2) != 0)
                        {
                            continue;
                        }
                        c.set(x, y, z, Blocks.IRON_BARS.defaultBlockState());
                    }
                }
            }
        }
        for (int z = Z0 + 3; z <= Z1 - 3; z += 4)
        {
            if (z != Z1 - 2 && z != Z0 + 4)
            {
                Brush.hangingLantern(c, 0, g + 9, z);
                c.set(0, g + 10, z, Pierre.course());
            }
        }
        // Murder holes
        for (int z = 149; z <= 151; z++)
        {
            c.set(0, g + 10, z, Blocks.IRON_BARS.defaultBlockState());
        }
    }

    /** The front of the gatehouse overhangs on corbels, with holes under the parapet. */
    private static void machicolation(final Canvas c, final int f)
    {
        final long seed = 77;
        for (int x = -6; x <= 6; x++)
        {
            c.set(x, f - 1, Z1 + 1, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                                       .setValue(BlockStateProperties.HALF, Half.TOP));
            c.set(x, f, Z1 + 1, Math.floorMod(x, 3) == 0 ? Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)
                                   : Pierre.face(seed, x, f, Z1 + 1, 14));
            c.set(x, f + 1, Z1 + 1, Pierre.face(seed, x, f + 1, Z1 + 1, 14));
            c.set(x, f + 2, Z1 + 1, Math.floorMod(x, 2) == 0 ? Pierre.MERLON.facing(Direction.SOUTH) : AIR);
        }
        for (final int x : new int[] {-6, 6})
        {
            c.set(x, f, Z1 + 1, Pierre.face(seed, x, f, Z1 + 1, 14));
        }
    }

    /** The arms of the Empire: a red shield with a gold edge and crown, set in the front over the arch. */
    private static void blason(final Canvas c, final int f)
    {
        final int[] widths = {7, 7, 7, 7, 7, 5, 5, 3, 1};
        final int top = f - 1;
        final BlockState red = Blocks.RED_TERRACOTTA.defaultBlockState();
        final BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        final BlockState dark = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        for (int row = 0; row < widths.length; row++)
        {
            final int half = widths[row] / 2;
            final int y = top - row;
            for (int x = -half - 1; x <= half + 1; x++)
            {
                final boolean frame = Math.abs(x) == half + 1 && row > 0 || Math.abs(x) <= half && (row == 0 || row == widths.length - 1 || widths[Math.min(row + 1, widths.length - 1)] < widths[row]
                                                                                                                                       && Math.abs(x) >= widths[row + 1] / 2);
                if (Math.abs(x) > half)
                {
                    if (frame)
                    {
                        c.set(x, y, Z1, dark);
                    }
                    continue;
                }
                BlockState state = red;
                if (row == 0 || Math.abs(x) == half || row == widths.length - 1)
                {
                    state = gold;
                }
                // The crown: three points over a band, in the upper half of the shield
                if (row == 2 && (x == -2 || x == 0 || x == 2))
                {
                    state = gold;
                }
                if (row == 3 && Math.abs(x) <= 2)
                {
                    state = gold;
                }
                if (row == 5 && x == 0)
                {
                    state = Blocks.AMETHYST_BLOCK.defaultBlockState();
                }
                c.set(x, y, Z1, state);
            }
        }
        // Banners on both sides, hanging from the machicolated front
        for (final int x : new int[] {-8, 8})
        {
            c.set(x, f - 3, Z1 + 1, Pierre.BANNIERE.facing(Direction.SOUTH));
            c.set(x, f - 4, Z1 + 1, Pierre.BANNIERE.facing(Direction.SOUTH));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Barbican: the walled causeway over the river

    /** Arch spans over the river: {first z, last z}; the rest of the causeway stands on the bank, and the front gate on its own pier. */
    private static final int[][] SPANS = {{216, 225}, {230, 237}};

    private static int span(final int z)
    {
        for (int i = 0; i < SPANS.length; i++)
        {
            if (z >= SPANS[i][0] && z <= SPANS[i][1])
            {
                return i;
            }
        }
        return -1;
    }

    private static void causeway(final Canvas c, final Rempart r)
    {
        final long seed = 909;
        for (int z = DECK_Z0; z <= DECK_Z1; z++)
        {
            for (int x = -11; x <= 11; x++)
            {
                final int g = r.ground.applyAsInt(x, z);
                final int sp = span(z);
                final boolean edge = Math.abs(x) == 11;
                final boolean river = g < 64 && z >= 212;
                // Body under the deck
                for (int y = g - 3; y <= DECK - 1; y++)
                {
                    if (sp >= 0 && river)
                    {
                        final double zc = (SPANS[sp][0] + SPANS[sp][1]) / 2.0;
                        final double rad = (SPANS[sp][1] - SPANS[sp][0] + 1) / 2.0;
                        final double spring = 68 - rad;
                        if (y < spring && y < DECK - 1 || (z - zc) * (z - zc) + (y - spring) * (y - spring) <= rad * rad && y > spring - 1)
                        {
                            // Under the spring line the water runs free; inside the arch circle too
                            if (y <= spring || (z - zc) * (z - zc) + (y - spring) * (y - spring) <= rad * rad)
                            {
                                continue;
                            }
                        }
                    }
                    final int rel = DECK - y;
                    c.set(x, y, z, edge || river && Math.abs(x) >= 10 ? (y <= g + 1 ? Pierre.socle() : Pierre.face(seed, x, y, z, y - g)) : Pierre.core());
                }
                // Deck, paved, with a centre line of dressed stone
                c.set(x, DECK, z, Math.abs(x) <= 8 ? (x == 0 && Math.floorMod(z, 4) < 2 ? Pierre.course() : Palettes.PAVE.get()) : Pierre.face(seed, x, DECK, z, 1));
                if (Math.abs(x) >= 9)
                {
                    sideWall(c, x, z, seed);
                }
                else
                {
                    for (int y = DECK + 1; y <= DECK + 6; y++)
                    {
                        c.set(x, y, z, AIR);
                    }
                    // Flower tubs and benches along the walls: the avenue is also somewhere to sit
                    final int cell = Math.floorMod(z, 12);
                    if (Math.abs(x) == 8 && z > 172 && z < 236)
                    {
                        if (cell == 3)
                        {
                            c.set(x, DECK + 1, z, Palettes.HAIE.get());
                            c.set(x, DECK + 2, z, Brush.flower(seed, x, DECK + 2, z));
                        }
                        else if (cell == 8)
                        {
                            c.set(x, DECK + 1, z, BANC.facing(x > 0 ? Direction.WEST : Direction.EAST));
                        }
                    }
                }
            }
        }
        // Flights up to the wall top at the start of the causeway, on both sides
        for (final int side : new int[] {-1, 1})
        {
            final int x = side * 8;
            final Mat stairs = Mat.of(Blocks.STONE_BRICK_STAIRS);
            Brush.flight(c, x, 168, DECK, DECK + 4, Direction.NORTH, stairs);
            for (int z = 163; z <= 167; z++)
            {
                c.set(side * 9, DECK + 5, z, AIR);
            }
            for (int z = 164; z <= 171; z++)
            {
                c.set(x + side, DECK + 1, z, Pierre.face(1, x + side, DECK + 1, z, 2));
            }
            for (int z = 164; z <= 171; z++)
            {
                c.set(x + side, DECK + 1, z, z <= 167 ? Pierre.face(1, x + side, DECK + 1, z, 2) : Pierre.face(1, x + side, DECK + 1, z, 2));
            }
        }
        // Small round towers on the causeway walls, with conical roofs
        for (final int z : new int[] {182, 204})
        {
            for (final int side : new int[] {-1, 1})
            {
                final Round t = new Round("barbacane_" + z + (side < 0 ? "o" : "e"), Kind.JONCTION, side * 11, z, 4, DECK + 4, Direction.EAST);
                Tour.draw(c, r, t);
            }
        }
    }

    private static void sideWall(final Canvas c, final int x, final int z, final long seed)
    {
        final boolean outer = Math.abs(x) == 11;
        final boolean innerEdge = Math.abs(x) == 9;
        final Direction out = x > 0 ? Direction.EAST : Direction.WEST;
        for (int y = DECK + 1; y <= DECK + 4; y++)
        {
            c.set(x, y, z, outer || innerEdge ? Pierre.face(seed, x, y, z, y - DECK + 6) : Pierre.core());
        }
        if (outer)
        {
            c.set(x, DECK + 5, z, Pierre.face(seed, x, DECK + 5, z, 12));
            c.set(x, DECK + 6, z, Math.floorMod(z, 2) == 0 ? Pierre.MERLON.facing(out) : AIR);
        }
        else if (innerEdge)
        {
            c.set(x, DECK + 5, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
            final int cell = Math.floorMod(z, 8);
            c.set(x, DECK + 6, z, cell == 0 ? Blocks.STONE_BRICK_WALL.defaultBlockState() : cell == 4 ? Brush.pottedFlower(seed, x, DECK + 6, z) : AIR);
            c.set(x, DECK + 7, z, cell == 0 ? Blocks.LANTERN.defaultBlockState() : AIR);
            if (cell == 2)
            {
                c.set(x, DECK + 3, z, Pierre.BANNIERE.facing(out.getOpposite()));
                c.set(x - out.getStepX() * 0, DECK + 3, z, Pierre.BANNIERE.facing(out.getOpposite()));
            }
        }
        else
        {
            c.set(x, DECK + 4, z, Math.floorMod(z, 6) == 0 ? Pierre.course() : Palettes.PAVE.get());
            c.set(x, DECK + 5, z, AIR);
        }
        // Where the stairs come up, the low wall is open
        if (innerEdge && z >= 163 && z <= 167)
        {
            c.set(x, DECK + 5, z, AIR);
            c.set(x, DECK + 6, z, AIR);
            c.set(x, DECK + 7, z, AIR);
        }
    }

    /** The front gate on its own pier: a block with a passage, a portcullis and a corner turret each side. */
    private static void frontGate(final Canvas c, final Rempart r)
    {
        final long seed = 321;
        final int z0 = 238;
        final int z1 = DECK_Z1;
        final int top = DECK + 9;
        for (int z = z0; z <= z1; z++)
        {
            for (int x = -11; x <= 11; x++)
            {
                final int g = r.ground.applyAsInt(x, z);
                final boolean face = Math.abs(x) == 11 || z == z0 || z == z1;
                for (int y = g - 3; y <= top; y++)
                {
                    final boolean passage = Math.abs(x) <= 4 && y > DECK && y <= DECK + 6 + (Math.abs(x) <= 2 ? 1 : 0) - (Math.abs(x) == 4 ? 1 : 0);
                    if (passage)
                    {
                        c.set(x, y, z, AIR);
                        continue;
                    }
                    final boolean ring = Math.abs(x) <= 5 && y > DECK && y <= DECK + 7 + (Math.abs(x) <= 2 ? 1 : 0) - (Math.abs(x) >= 4 ? 1 : 0)
                                           && (z == z0 || z == z1);
                    c.set(x, y, z, y == top ? Palettes.PAVE.get() : ring ? Pierre.course() : face ? Pierre.face(seed, x, y, z, y - g) : Pierre.core());
                }
                for (int y = DECK + 1; y <= DECK + 12; y++)
                {
                    if (y > top)
                    {
                        c.set(x, y, z, AIR);
                    }
                }
                if (y(x, z, z0, z1))
                {
                    c.set(x, top + 1, z, Pierre.face(seed, x, top + 1, z, 12));
                    final Direction out = z == z1 ? Direction.SOUTH : z == z0 ? Direction.NORTH : x > 0 ? Direction.EAST : Direction.WEST;
                    c.set(x, top + 2, z, Math.floorMod(x + z, 2) == 0 ? Pierre.MERLON.facing(out) : AIR);
                }
                // The deck keeps going under the passage
                if (Math.abs(x) <= 4)
                {
                    c.set(x, DECK, z, Palettes.PAVE.get());
                }
            }
        }
        // Portcullis, raised, in the front arch
        for (int x = -4; x <= 4; x++)
        {
            final int ytop = DECK + 6 + (Math.abs(x) <= 2 ? 1 : 0) - (Math.abs(x) == 4 ? 1 : 0);
            for (int y = ytop - 2; y <= ytop; y++)
            {
                if (y == ytop - 2 && Math.floorMod(x, 2) != 0)
                {
                    continue;
                }
                c.set(x, y, z1 - 1, Blocks.IRON_BARS.defaultBlockState());
            }
        }
        Brush.hangingLantern(c, 0, DECK + 7, (z0 + z1) / 2);
        // Banners and a corner turret each side
        for (final int side : new int[] {-1, 1})
        {
            c.set(side * 7, DECK + 6, z0 - 1, Pierre.BANNIERE.facing(Direction.NORTH));
            c.set(side * 7, DECK + 7, z0 - 1, Pierre.BANNIERE.facing(Direction.NORTH));
            final Round t = new Round("avant_porte" + side, Kind.JONCTION, side * 10, z1 - 6, 3, top + 1, Direction.SOUTH);
            Tour.draw(c, r, t);
        }
    }

    /** Whether the block is on the rim of the front gate. */
    private static boolean y(final int x, final int z, final int z0, final int z1)
    {
        return Math.abs(x) == 11 || z == z0 || z == z1;
    }
}
