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
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The main gate of the city, plan item 31: a gatehouse with two prowed towers on the enclosure, and between them a central
 * body in three planes (battered plinth, pointed arch with a raised portcullis, bretèche and guard room with the arms of the
 * Empire); then the barbican, a walled causeway that advances over the river on arches, ending in a small gate with a
 * drawbridge (the bridge itself is {@link PontLevis}). Drawn in plan coordinates, symmetric about x = 0.
 */
public final class PorteSud implements CiteStructure
{
    private static final BlockState AIR  = Blocks.AIR.defaultBlockState();
    private static final Mat        BANC = Mat.kit("banc", Blocks.OAK_STAIRS);
    private static final Mat        BORNE = Mat.kit("borne", Blocks.STONE_BRICK_WALL);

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
    /** The paved approach before the gate, on the causeway: z 160 to this. */
    static final int ABORDS_Z1 = 170;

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
        guardRoom(c, r);
        towers(c, r);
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

    /**
     * The arch of the passage and its vault, a pointed arch: the two sides are arcs of circles whose centres stand
     * {@link #ARC} blocks apart on the springing line, so they meet in a point over the axis.
     */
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
        final double ax = Math.abs(x) + ARC;
        final double rr = 5.5 + ARC + extra;
        return ax * ax + (y - spring) * (y - spring) <= rr * rr;
    }

    private static final double ARC = 4;

    /** Front face of the central body, between the prows of the two towers, three blocks behind their points. */
    static final int FACE = 156;
    /** Behind the line of the towers' centres the gatehouse is one block from side to side; in front, only its central body. */
    private static final int BACK = 153;
    /** North wall of the guard room over the passage. */
    private static final int ROOM_Z0 = 145;

    /** Level of the floor of the passage: one level all through, so the way in has no step. */
    static int passageFloor(final Rempart r)
    {
        return r.ground.applyAsInt(0, 150);
    }

    /** Whether the cell is in the gatehouse's body (towers apart): the whole box behind the towers' centres, the central body in front. */
    static boolean inBody(final int x, final int z)
    {
        return x >= X0 && x <= X1 && z >= Z0 && (z <= BACK || Math.abs(x) <= 9 && z <= FACE);
    }

    /** Whether the cell is in the drum of one of the two gate towers, prows included. */
    static boolean inTower(final Rempart r, final int x, final int z)
    {
        for (final Round t : r.rounds(Kind.PORTE))
        {
            if (Tour.shapeDist(t, x - t.x(), z - t.z(), true) <= t.r() + 0.4)
            {
                return true;
            }
        }
        return false;
    }

    private static boolean inRoom(final int x, final int z)
    {
        return Math.abs(x) <= 6 && z >= ROOM_Z0 && z <= FACE;
    }

    /** Whether the wall walk that crosses the gatehouse goes through this cell. */
    private static boolean lane(final Rempart r, final int x, final int z)
    {
        for (final Round t : r.rounds(Kind.PORTE))
        {
            if (Tour.inLane(r, t, x, z))
            {
                return true;
            }
        }
        return false;
    }

    private interface Keep
    {
        boolean test(int x, int y, int z);
    }

    private static Canvas clip(final Canvas c, final Keep keep)
    {
        return new Canvas()
        {
            @Override
            public BlockState get(final int x, final int y, final int z)
            {
                return c.get(x, y, z);
            }

            @Override
            public void set(final int x, final int y, final int z, final BlockState state)
            {
                if (keep.test(x, y, z))
                {
                    c.set(x, y, z, state);
                }
            }

            @Override
            public void marker(final fr.kodistan.interregne.cite.build.Marker marker)
            {
                c.marker(marker);
            }

            @Override
            public void roof(final int x, final int y, final int z)
            {
                if (keep.test(x, y, z))
                {
                    c.roof(x, y, z);
                }
            }
        };
    }

    /**
     * The two towers of the gate, with a prow toward the countryside whose point stays in the gatehouse's box (z 159 at
     * most). Nothing of theirs comes into the passage, except the corbels under their roofs, high over it.
     */
    static void towers(final Canvas c, final Rempart r)
    {
        for (final Round t : r.rounds(Kind.PORTE))
        {
            final int deck = Tour.deck(t, r);
            Tour.drawProw(clip(c, (x, y, z) -> x >= X0 && x <= X1 && z <= Z1 && (Math.abs(x) > 5 || y >= deck - 2)), r, t);
        }
    }

    private static BlockState passagePaving(final int x, final int z)
    {
        return Math.abs(x) == 5 || Math.floorMod(z, 4) == 0 && Math.abs(x) % 2 == 0 ? Pierre.course() : Palettes.PAVE.get();
    }

    private static BlockState stairs(final Direction facing, final boolean top)
    {
        return Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing).setValue(BlockStateProperties.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    /**
     * The gatehouse after Carcassonne's Porte Narbonnaise (conception cite-b2a §3.2): the two towers stand forward, the central
     * body behind them in three planes (a battered plinth, the face with the pointed arch, the bretèche and the guard room over
     * it); toward the city the back of {@link Revers}, with the two flights up to the wall walk inside it.
     */
    private static void gatehouse(final Canvas c, final Rempart r)
    {
        final int f = r.gateFloor;
        final int gp = passageFloor(r);
        final long seed = 4242;
        for (int x = X0; x <= X1; x++)
        {
            for (int z = Z0; z <= Z1; z++)
            {
                final int g = r.ground.applyAsInt(x, z);
                if (!inBody(x, z))
                {
                    // Between the prows the passage runs on under the open sky; round them, the ground
                    if (Math.abs(x) <= 11)
                    {
                        for (int y = g - 2; y < gp; y++)
                        {
                            c.set(x, y, z, Pierre.core());
                        }
                        c.set(x, gp, z, Math.abs(x) <= 5 ? passagePaving(x, z) : Palettes.PAVE.get());
                    }
                    for (int y = (Math.abs(x) <= 11 ? gp : g) + 1; y <= f + 16; y++)
                    {
                        c.set(x, y, z, AIR);
                    }
                    continue;
                }
                final boolean face = !inBody(x - 1, z) || !inBody(x + 1, z) || !inBody(x, z - 1) || !inBody(x, z + 1);
                final boolean archFace = z == Z0 || z == FACE;
                for (int y = Math.min(g, gp) - 3; y <= f; y++)
                {
                    final int rel = f - y;
                    final BlockState state;
                    if (carved(x, y, gp, 0))
                    {
                        state = AIR;
                    }
                    else if (y == f)
                    {
                        state = Math.floorMod(x + z, 6) == 0 ? Pierre.course() : Palettes.PAVE.get();
                    }
                    else if (carved(x, y, gp, 1.0) && (archFace || Math.floorMod(z - Z0, 6) == 0))
                    {
                        // The arch is ringed with voussoirs, and so is each rib of the vault
                        state = archFace ? voussoir(x, y, gp) : Pierre.course();
                    }
                    else if (face)
                    {
                        state = y <= g + 1 || rel == 1 || rel == 9 ? Pierre.course() : Pierre.face(seed, x, y, z, y - g);
                    }
                    else
                    {
                        state = Pierre.core();
                    }
                    c.set(x, y, z, state);
                }
                if (carved(x, gp + 1, gp, 0))
                {
                    c.set(x, gp, z, passagePaving(x, z));
                }
                // Free air over the walk
                for (int y = f + 1; y <= f + 3; y++)
                {
                    c.set(x, y, z, AIR);
                }
            }
        }
        plinth(c, r, gp);
        flights(c, r, gp);
        parapets(c, r, f, seed);
        passageDressing(c, r);
        breteche(c, gp);
        Revers.draw(c, r, gp);
    }

    /** A voussoir of the arch: dressed stone, an upturned stair where the curve steps, so the intrados reads as a curve. */
    private static BlockState voussoir(final int x, final int y, final int g)
    {
        if (x != 0 && carved(x, y - 1, g, 0) && carved(x - Integer.signum(x), y, g, 0))
        {
            return stairs(x < 0 ? Direction.WEST : Direction.EAST, true);
        }
        return Pierre.course();
    }

    /** The first plane of the central body: a plinth battered in two steps, on both sides of the passage. */
    private static void plinth(final Canvas c, final Rempart r, final int gp)
    {
        for (int x = -9; x <= 9; x++)
        {
            if (Math.abs(x) <= 5)
            {
                continue;
            }
            for (int k = 1; k <= 2; k++)
            {
                final int z = FACE + k;
                if (inTower(r, x, z))
                {
                    continue;
                }
                final int top = gp + 3 - k;
                for (int y = gp - 2; y < top; y++)
                {
                    c.set(x, y, z, Pierre.socle());
                }
                c.set(x, top, z, stairs(Direction.NORTH, false));
            }
        }
    }

    /**
     * The stairs of the back, toward the city: on each side of the arch a doorway on the street, a flight inside the wall
     * (lit by lanterns set in its back wall, so the back shows no diagonal slot), a landing against the side of the box that
     * opens on the city, a second flight back toward the arch up to the top of the gatehouse.
     */
    private static void flights(final Canvas c, final Rempart r, final int gp)
    {
        final int f = r.gateFloor;
        final Mat steps = Mat.of(Blocks.STONE_BRICK_STAIRS);
        for (final int s : new int[] {-1, 1})
        {
            final int gb = r.ground.applyAsInt(s * 7, Z0 - 1);
            final Direction out = s < 0 ? Direction.WEST : Direction.EAST;
            final int mid = gb + 11;
            for (int z = Z0; z <= Z0 + 2; z++)
            {
                c.set(s * 7, gb, z, Palettes.PAVE.get());
                for (int y = gb + 1; y <= gb + 3; y++)
                {
                    c.set(s * 7, y, z, AIR);
                }
            }
            for (int z = Z0 + 1; z <= Z0 + 2; z++)
            {
                Brush.flight(c, s * 8, z, gb, mid, out, steps);
            }
            // Two steps above the tread, in the back wall of the flight, clear of the second flight that climbs higher in it
            for (final int i : new int[] {2, 5, 8})
            {
                c.set(s * (8 + i), gb + 3 + i, Z0 + 3, Blocks.LANTERN.defaultBlockState());
            }
            final int edge = s < 0 ? X0 : X1;
            for (int x = s * 19; s < 0 ? x >= edge : x <= edge; x += s)
            {
                for (int z = Z0 + 1; z <= Z0 + 3; z++)
                {
                    c.set(x, mid, z, Palettes.PAVE.get());
                    for (int y = mid + 1; y <= mid + 3; y++)
                    {
                        c.set(x, y, z, AIR);
                    }
                }
                c.set(x, mid + 1, Z0, Blocks.STONE_BRICK_WALL.defaultBlockState());
                c.set(x, mid + 2, Z0, AIR);
                c.set(x, mid + 3, Z0, AIR);
            }
            Brush.hangingLantern(c, s * 19, mid + 3, Z0 + 2);
            Brush.flight(c, s * 18, Z0 + 3, mid, f, out.getOpposite(), steps);
        }
    }

    /**
     * A parapet on every edge of the gatehouse's top that drops into the void: the back, the sides beyond where the curtains
     * come in, the front of the box beside the towers and the central body round the guard room.
     */
    private static void parapets(final Canvas c, final Rempart r, final int f, final long seed)
    {
        for (int x = X0; x <= X1; x++)
        {
            for (int z = Z0; z <= Z1; z++)
            {
                if (!inBody(x, z) || inTower(r, x, z) || inRoom(x, z))
                {
                    continue;
                }
                Direction out = null;
                for (final Direction d : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST})
                {
                    final int nx = x + d.getStepX();
                    final int nz = z + d.getStepZ();
                    // The wall walks of the curtains come in through the sides of the box
                    final boolean joins = (nx < X0 || nx > X1) && z < Z0 + 8;
                    if (!joins && !inBody(nx, nz) && !inTower(r, nx, nz))
                    {
                        out = d;
                        break;
                    }
                }
                // The back's parapet stands out over machicolations instead (revers)
                if (out == null || out == Direction.NORTH && z == Z0)
                {
                    continue;
                }
                final int along = out.getAxis() == Direction.Axis.X ? z : x;
                c.set(x, f + 1, z, Pierre.face(seed, x, f + 1, z, 14));
                c.set(x, f + 2, z, Math.floorMod(along, 2) == 0 ? Pierre.MERLON.facing(out) : AIR);
            }
        }
    }

    /** Lanterns and a raised portcullis in the vault; murder holes in its crown. */
    private static void passageDressing(final Canvas c, final Rempart r)
    {
        final int g = passageFloor(r);
        final int[] tops = new int[11];
        for (int x = -5; x <= 5; x++)
        {
            int top = g;
            for (int y = g + 1; y < g + 16; y++)
            {
                if (carved(x, y, g, 0))
                {
                    top = y;
                }
            }
            tops[x + 5] = top;
        }
        for (final int z : new int[] {FACE - 1, Z0 + 4})
        {
            for (int x = -5; x <= 5; x++)
            {
                final int top = tops[x + 5];
                for (int y = top - 2; y <= top; y++)
                {
                    // Raised: its teeth never come down into the six blocks of headroom of the passage
                    if (y == top - 2 && Math.floorMod(x, 2) != 0 || y <= g + 6)
                    {
                        continue;
                    }
                    c.set(x, y, z, Blocks.IRON_BARS.defaultBlockState());
                }
            }
        }
        final int crown = tops[5];
        for (int z = Z0 + 3; z <= FACE - 3; z += 4)
        {
            if (z != FACE - 1 && z != Z0 + 4)
            {
                Brush.hangingLantern(c, 0, crown, z);
                c.set(0, crown + 1, z, Pierre.course());
            }
        }
        for (int z = 149; z <= 151; z++)
        {
            c.set(0, crown + 1, z, Blocks.IRON_BARS.defaultBlockState());
        }
    }

    /**
     * The third plane over the arch: a bretèche, a small box of stone on three corbels, with the gaps between the corbels open
     * under its front so the gate can be defended from above.
     */
    private static void breteche(final Canvas c, final int gp)
    {
        final long seed = 77;
        final int y0 = gp + 14;
        for (int x = -3; x <= 3; x++)
        {
            final boolean corbel = x == -3 || x == 0 || x == 3;
            for (int z = FACE + 1; z <= FACE + 2; z++)
            {
                final boolean front = z == FACE + 2;
                if (corbel)
                {
                    c.set(x, y0, z, stairs(Direction.NORTH, true));
                }
                else
                {
                    c.set(x, y0, z, front ? AIR : Pierre.course());
                }
                for (int y = y0 + 1; y <= y0 + 2; y++)
                {
                    c.set(x, y, z, front || Math.abs(x) == 3 ? Pierre.face(seed, x, y, z, 14) : Pierre.core());
                }
                c.set(x, y0 + 3, z, front ? stairs(Direction.NORTH, false) : Pierre.course());
            }
        }
        c.set(0, y0 + 2, FACE + 2, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
    }

    /**
     * The guard room on the gatehouse, between the two towers: it stands on the wall walk's floor, which goes on through it from
     * tower to tower, under a slate roof with its gables against the towers. Twin windows look over the city, the arms of the
     * Empire are on its front.
     */
    private static void guardRoom(final Canvas c, final Rempart r)
    {
        final int f = r.gateFloor;
        final long seed = 515;
        final int top = f + 7;
        for (int x = -6; x <= 6; x++)
        {
            for (int z = ROOM_Z0; z <= FACE; z++)
            {
                final boolean wall = Math.abs(x) == 6 || z == ROOM_Z0 || z == FACE;
                if (!wall)
                {
                    c.set(x, f, z, Palettes.PLANCHER.get());
                }
                for (int y = f + 1; y <= top; y++)
                {
                    BlockState state = AIR;
                    if (wall)
                    {
                        state = y == f + 1 || y == top ? Pierre.course() : Pierre.face(seed, x, y, z, 14);
                        if (y <= f + 3 && lane(r, x, z))
                        {
                            state = AIR;
                        }
                        else if (z == ROOM_Z0 && Math.abs(x) <= 1 && y <= f + 3)
                        {
                            // The doorway from the stairs of the back
                            state = AIR;
                        }
                        else if (z == ROOM_Z0 && (Math.abs(x) == 3 || Math.abs(x) == 5) && y >= f + 3 && y <= f + 5)
                        {
                            // Twin windows, a stone column between the two lights
                            state = Palettes.VITRE.get();
                        }
                        else if (z == FACE && Math.abs(x) == 5 && (y == f + 3 || y == f + 4))
                        {
                            state = AIR;
                        }
                    }
                    c.set(x, y, z, state);
                }
            }
        }
        // A tie beam across the room, lanterns hanging from it, benches along the front wall
        for (int x = -5; x <= 5; x++)
        {
            c.set(x, top, 150, Palettes.COLOMBAGE.get());
        }
        Brush.hangingLantern(c, -3, top - 1, 150);
        Brush.hangingLantern(c, 3, top - 1, 150);
        for (final int x : new int[] {-3, 3})
        {
            c.set(x, f + 1, FACE - 1, BANC.facing(Direction.NORTH));
        }
        Brush.roof(c, -6, ROOM_Z0, 6, FACE, top + 1, Brush.RoofKind.PIGNON_X, 1, 1, Palettes.ARDOISE, Palettes.PIERRE);
    }

    /** The arms of the Empire: a red shield with a gold edge and crown, on the front of the guard room over the bretèche. */
    private static void blason(final Canvas c, final int f)
    {
        final int[] widths = {7, 7, 7, 7, 7, 5, 5, 3, 1};
        final int top = f + 7;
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
                        c.set(x, y, FACE, dark);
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
                c.set(x, y, FACE, state);
            }
        }
        // Banners on both sides, hanging from the face of the central body
        for (final int x : new int[] {-8, 8})
        {
            c.set(x, f - 3, FACE + 1, Pierre.BANNIERE.facing(Direction.SOUTH));
            c.set(x, f - 4, FACE + 1, Pierre.BANNIERE.facing(Direction.SOUTH));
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
                // Deck, paved, with a centre line of dressed stone; before the gate, a carriageway between two gutters and two pavements
                final BlockState deck;
                if (Math.abs(x) > 8)
                {
                    deck = Pierre.face(seed, x, DECK, z, 1);
                }
                else if (z <= ABORDS_Z1)
                {
                    deck = Math.abs(x) <= 5 ? (Math.abs(x) == 5 || x == 0 && Math.floorMod(z, 4) < 2 ? Pierre.course() : Palettes.PAVE.get())
                             : Math.abs(x) == 6 ? Palettes.PIERRE_CHAINE.get() : Palettes.PIERRE.get();
                }
                else
                {
                    deck = x == 0 && Math.floorMod(z, 4) < 2 ? Pierre.course() : Palettes.PAVE.get();
                }
                c.set(x, DECK, z, deck);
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
        // Before the gate: two lamp bollards a side at the edge of the pavements, and benches against the walls
        for (final int side : new int[] {-1, 1})
        {
            c.set(side * 7, DECK + 1, DECK_Z0, BORNE.get());
            c.set(side * 7, DECK + 1, ABORDS_Z1, BORNE.get());
            for (int z = DECK_Z0 + 1; z <= DECK_Z0 + 2; z++)
            {
                c.set(side * 8, DECK + 1, z, BANC.facing(side > 0 ? Direction.WEST : Direction.EAST));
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
            crown(c, x, z, DECK + 4, out, seed);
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

    /**
     * The battlements of the causeway's walls, the same as on the curtains (conception cite-b2a §2.4): a merlon every other
     * block, one in three a block higher over a loophole, a coping slab in each embrasure, and a cordon of upturned stairs
     * along the outer face under the parapet.
     */
    private static void crown(final Canvas c, final int x, final int z, final int walk, final Direction out, final long seed)
    {
        c.set(x, walk + 1, z, Pierre.face(seed, x, walk + 1, z, 12));
        c.set(x, walk + 3, z, AIR);
        if (Math.floorMod(z, 2) == 0)
        {
            if (Math.floorMod(z, 6) == 0)
            {
                c.set(x, walk + 2, z, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                c.set(x, walk + 3, z, Pierre.MERLON.facing(out));
            }
            else
            {
                c.set(x, walk + 2, z, Pierre.MERLON.facing(out));
            }
        }
        else
        {
            c.set(x, walk + 2, z, Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM));
        }
        if (z < 238)
        {
            c.set(x + out.getStepX(), walk, z, stairs(out.getOpposite(), true));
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

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * The back of the gatehouse, what one sees leaving the city (Duncan's review of B2a: the 80 % back was one flat face
     * cut by two diagonal slots). In the strip of the gate's box before the back face (z 138 to 140): a porch that stands
     * out two blocks round the arch, with a stepped archivolt, a doorway each side for the stairs and the arms of the Empire
     * on a small gable over its crown; on the wings two cordons, buttresses stepped three times, a cross loop, benches and
     * planters at their foot; along the whole top a parapet out over machicolations, the porch's one block further out
     * than the wings'.
     */
    private static final class Revers
    {
        private static final int PORCH = 9;
        private static final int OUT_Z0 = Rempart.GATE[1];
        private static final long SEED = 6161;

        private static boolean inPorch(final int x, final int z)
        {
            return Math.abs(x) <= PORCH && z >= OUT_Z0 + 1 && z < Z0;
        }

        /** What stands up to the top of the gatehouse, seen from the crown: the box behind the towers' centres and the porch. */
        private static boolean top(final int x, final int z)
        {
            return inPorch(x, z) || inBody(x, z) && z <= BACK;
        }

        static void draw(final Canvas c, final Rempart r, final int gp)
        {
            final int f = r.gateFloor;
            approach(c, r, gp);
            porch(c, r, gp, f);
            wings(c, r, gp);
            crown(c, f);
            arms(c, f);
        }

        /** The paving from the end of the street into the porch, down to the passage's floor by half steps. */
        private static void approach(final Canvas c, final Rempart r, final int gp)
        {
            for (int x = -5; x <= 5; x++)
            {
                final int g = r.ground.applyAsInt(x, OUT_Z0);
                c.set(x, gp, OUT_Z0, passagePaving(x, OUT_Z0));
                if (g == gp + 1)
                {
                    c.set(x, gp + 1, OUT_Z0, Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM));
                }
                for (int y = gp + 2; y <= gp + 4; y++)
                {
                    c.set(x, y, OUT_Z0, AIR);
                }
            }
        }

        /** The opening of the arch in the porch: one block higher in its front plane, so the archivolt steps back. */
        private static boolean opening(final int x, final int y, final int z, final int gp)
        {
            return carved(x, y, gp, z == OUT_Z0 + 1 ? 1.0 : 0);
        }

        private static void porch(final Canvas c, final Rempart r, final int gp, final int f)
        {
            for (int x = -PORCH; x <= PORCH; x++)
            {
                for (int z = OUT_Z0 + 1; z < Z0; z++)
                {
                    final int g = r.ground.applyAsInt(x, z);
                    final int gb = r.ground.applyAsInt(Integer.signum(x) * 7, Z0 - 1);
                    final boolean front = z == OUT_Z0 + 1;
                    final boolean face = front || Math.abs(x) == PORCH;
                    final double ring = front ? 2.0 : 1.0;
                    for (int y = Math.min(g, gp) - 3; y <= f; y++)
                    {
                        final BlockState state;
                        if (opening(x, y, z, gp) || Math.abs(x) == 7 && y > gb && y <= gb + 3)
                        {
                            state = AIR;
                        }
                        else if (y == f)
                        {
                            state = Math.floorMod(x + z, 6) == 0 ? Pierre.course() : Palettes.PAVE.get();
                        }
                        else if (carved(x, y, gp, ring))
                        {
                            state = voussoir(x, y, gp, ring - 1.0);
                        }
                        else if (!face)
                        {
                            state = Pierre.core();
                        }
                        else if (y == gp + 10 && Math.abs(x) >= 6 || y == gp + 16)
                        {
                            state = Pierre.cordon();
                        }
                        else if (y <= g + 1 || Math.abs(x) == PORCH && Math.floorMod(y, 2) == 0 || front && Math.abs(x) == 6 && y <= gp + 4)
                        {
                            // Base course, quoins on the corners, dressed jambs under the springing
                            state = Pierre.course();
                        }
                        else
                        {
                            state = Pierre.face(SEED, x, y, z, y - g);
                        }
                        c.set(x, y, z, state);
                    }
                    if (Math.abs(x) <= 5)
                    {
                        c.set(x, gp, z, passagePaving(x, z));
                    }
                    else if (Math.abs(x) == 7)
                    {
                        c.set(x, gb, z, Palettes.PAVE.get());
                    }
                    for (int y = f + 1; y <= f + 3; y++)
                    {
                        c.set(x, y, z, AIR);
                    }
                }
            }
            for (final int s : new int[] {-1, 1})
            {
                final int gb = r.ground.applyAsInt(s * 7, Z0 - 1);
                // Over each doorway: a lintel, a lantern under a corbel, a loop
                c.set(s * 7, gb + 4, OUT_Z0 + 1, Pierre.course());
                c.set(s * 7, gb + 5, OUT_Z0, stairs(Direction.SOUTH, true));
                Brush.hangingLantern(c, s * 7, gb + 4, OUT_Z0);
                for (int y = gp + 7; y <= gp + 9; y++)
                {
                    c.set(s * 7, y, OUT_Z0 + 1, AIR);
                    c.set(s * 7, y, OUT_Z0 + 2, Pierre.socle());
                }
                // A battered foot on the corners of the porch, banners on its face
                for (final int x : new int[] {s * 8, s * 9})
                {
                    c.set(x, r.ground.applyAsInt(x, OUT_Z0) + 1, OUT_Z0, stairs(Direction.SOUTH, false));
                }
                c.set(s * 8, gp + 12, OUT_Z0, Pierre.BANNIERE.facing(Direction.NORTH));
                c.set(s * 8, gp + 11, OUT_Z0, Pierre.BANNIERE.facing(Direction.NORTH));
            }
            // A lantern under the crown of the archivolt
            int crown = gp;
            for (int y = gp + 1; y < gp + 16; y++)
            {
                if (opening(0, y, OUT_Z0 + 1, gp))
                {
                    crown = y;
                }
            }
            Brush.hangingLantern(c, 0, crown, OUT_Z0 + 1);
        }

        /** A voussoir round an opening carved with {@code extra}: an upturned stair where the curve steps. */
        private static BlockState voussoir(final int x, final int y, final int g, final double extra)
        {
            if (x != 0 && carved(x, y - 1, g, extra) && carved(x - Integer.signum(x), y, g, extra))
            {
                return stairs(x < 0 ? Direction.WEST : Direction.EAST, true);
            }
            return Pierre.course();
        }

        /**
         * The wings, from the porch to the corners: cordons at the porch's levels, two buttresses a side stepped back three
         * times, a cross loop between them over two benches and two planters, ivy at the foot.
         */
        private static void wings(final Canvas c, final Rempart r, final int gp)
        {
            for (final int s : new int[] {-1, 1})
            {
                final int edge = s < 0 ? X0 : X1;
                for (int x = s * (PORCH + 1); s < 0 ? x >= edge : x <= edge; x += s)
                {
                    for (final int y : new int[] {gp + 10, gp + 16})
                    {
                        if (!c.get(x, y, Z0).isAir())
                        {
                            c.set(x, y, Z0, Pierre.cordon());
                        }
                    }
                }
                for (final int x : new int[] {s * 11, s * 17})
                {
                    buttress(c, r, x, gp);
                }
                // Cross loop: a recess in the face, dark at the back, over the benches
                final int lx = s * 14;
                for (int y = gp + 12; y <= gp + 15; y++)
                {
                    loop(c, lx, y);
                }
                loop(c, lx - 1, gp + 14);
                loop(c, lx + 1, gp + 14);
                for (int x = s * 12; s < 0 ? x >= s * 16 : x <= s * 16; x += s)
                {
                    final int g = r.ground.applyAsInt(x, Z0 - 1);
                    if (Math.abs(x) == 12 || Math.abs(x) == 16)
                    {
                        c.set(x, g + 1, Z0 - 1, Palettes.HAIE.get());
                        c.set(x, g + 2, Z0 - 1, Brush.flower(SEED, x, g + 2, Z0 - 1));
                    }
                    else
                    {
                        c.set(x, g + 1, Z0 - 1, BANC.facing(Direction.NORTH));
                    }
                }
                for (final int x : new int[] {s * 10, s * 18, s * 19})
                {
                    final int g = r.ground.applyAsInt(x, Z0 - 1);
                    final int high = g + 3 + (int) (Brush.noise(SEED, x, g, Z0) * 5);
                    for (int y = g + 1; y <= high; y++)
                    {
                        if (c.get(x, y, Z0 - 1).isAir() && !c.get(x, y, Z0).isAir())
                        {
                            c.set(x, y, Z0 - 1, Pierre.vine(Direction.SOUTH));
                        }
                    }
                }
            }
        }

        private static void loop(final Canvas c, final int x, final int y)
        {
            c.set(x, y, Z0, AIR);
            if (!c.get(x, y, Z0 + 1).isAir())
            {
                c.set(x, y, Z0 + 1, Pierre.socle());
            }
        }

        /** A buttress against the back: three blocks deep at its foot, two, then one, each setback under a sloping stair. */
        private static void buttress(final Canvas c, final Rempart r, final int x, final int gp)
        {
            final int[] tops = {gp + 15, gp + 9, gp + 4};
            for (int k = 0; k < 3; k++)
            {
                final int z = Z0 - 1 - k;
                final int g = r.ground.applyAsInt(x, z);
                for (int y = g - 2; y <= tops[k]; y++)
                {
                    c.set(x, y, z, y <= g + 1 ? Pierre.course() : Pierre.face(SEED, x, y, z, y - g));
                }
                c.set(x, tops[k] + 1, z, stairs(Direction.SOUTH, false));
            }
        }

        /**
         * The parapet along the top of the back and round the porch, one block out over a row of corbels: two courses of
         * stone under every other block, open between them as machicolations, a merlon over each corbel.
         */
        private static void crown(final Canvas c, final int f)
        {
            for (int x = X0; x <= X1; x++)
            {
                for (int z = OUT_Z0; z < Z0; z++)
                {
                    if (top(x, z) || !near(x, z))
                    {
                        continue;
                    }
                    final Direction in = top(x, z + 1) ? Direction.SOUTH : top(x + 1, z) ? Direction.EAST : top(x - 1, z) ? Direction.WEST : null;
                    final boolean on = in == null || Math.floorMod(in == Direction.SOUTH ? x : z, 2) == 0;
                    c.set(x, f - 2, z, in == null ? Pierre.course() : on ? stairs(in, true) : AIR);
                    c.set(x, f - 1, z, on ? Pierre.course() : AIR);
                    c.set(x, f, z, Pierre.course());
                    c.set(x, f + 1, z, Pierre.face(SEED, x, f + 1, z, 14));
                    c.set(x, f + 2, z, on ? Pierre.MERLON.facing(in == null ? Direction.NORTH : in.getOpposite()) : AIR);
                    c.set(x, f + 3, z, AIR);
                }
            }
            for (final int x : new int[] {-14, -6, 6, 14})
            {
                c.set(x, f + 3, Math.abs(x) > PORCH ? Z0 - 1 : OUT_Z0, Blocks.LANTERN.defaultBlockState());
            }
        }

        private static boolean near(final int x, final int z)
        {
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    if (top(x + dx, z + dz))
                    {
                        return true;
                    }
                }
            }
            return false;
        }

        /** The arms of the Empire on a small gable over the porch's crown, the crown of the shield over its red field. */
        private static void arms(final Canvas c, final int f)
        {
            final BlockState red = Blocks.RED_TERRACOTTA.defaultBlockState();
            final BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
            final BlockState gem = Blocks.AMETHYST_BLOCK.defaultBlockState();
            final String[] rows = {"G.G.G", "GGGGG", "GRRRG", "GRARG", " GRG ", "  G  "};
            for (int row = 0; row < rows.length; row++)
            {
                final int y = f + 6 - row;
                for (int x = -2; x <= 2; x++)
                {
                    final char k = rows[row].charAt(x + 2);
                    final BlockState state = switch (k)
                    {
                        case 'G' -> gold;
                        case 'R' -> red;
                        case 'A' -> gem;
                        case '.' -> red;
                        default -> Pierre.face(SEED, x, y, OUT_Z0, 14);
                    };
                    c.set(x, y, OUT_Z0, state);
                    c.set(x, y, OUT_Z0 + 1, Pierre.face(SEED, x, y, OUT_Z0 + 1, 14));
                }
            }
            for (int z = OUT_Z0; z <= OUT_Z0 + 1; z++)
            {
                c.set(-2, f + 7, z, stairs(Direction.EAST, false));
                c.set(2, f + 7, z, stairs(Direction.WEST, false));
                for (int x = -1; x <= 1; x++)
                {
                    c.set(x, f + 7, z, Pierre.course());
                }
                c.set(-1, f + 8, z, stairs(Direction.EAST, false));
                c.set(1, f + 8, z, stairs(Direction.WEST, false));
                c.set(0, f + 8, z, Pierre.course());
            }
            c.set(0, f + 9, OUT_Z0, Pierre.GIROUETTE.get());
        }
    }
}
