package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette.Roof;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.murailles.Rempart.Cote;
import fr.kodistan.interregne.cite.murailles.Rempart.Kind;
import fr.kodistan.interregne.cite.murailles.Rempart.Round;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * A round tower of the ramparts. The shell is stone, hollow inside from the floor of its main room (level with the wall
 * walk that reaches it) up to a deck; the deck is either a crenellated terrace on a ring of corbels, with a roofed
 * turret on the big towers, or a conical tiled roof on the small ones. Banners hang on the four sides.
 */
public final class Tour
{
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final Mat        BANC = Mat.kit("banc", Blocks.OAK_STAIRS);

    private Tour()
    {
    }

    public static void draw(final Canvas c, final Rempart r, final Round t)
    {
        draw(c, r, t, null);
    }

    /** Draws the tower on the blocks {@code keep} accepts (null: all), for a tower close to the edge of its plot. */
    public static void draw(final Canvas c, final Rempart r, final Round t, final java.util.function.BiPredicate<Integer, Integer> keep0)
    {
        final Canvas c0 = c;
        final Canvas cv = keep0 == null ? c0 : new Canvas()
        {
            @Override
            public BlockState get(final int x, final int y, final int z)
            {
                return c0.get(x, y, z);
            }

            @Override
            public void set(final int x, final int y, final int z, final BlockState state)
            {
                if (keep0.test(x, z))
                {
                    c0.set(x, y, z, state);
                }
            }

            @Override
            public void marker(final fr.kodistan.interregne.cite.build.Marker marker)
            {
                c0.marker(marker);
            }

            @Override
            public void roof(final int x, final int y, final int z)
            {
                if (keep0.test(x, z))
                {
                    c0.roof(x, y, z);
                }
            }
        };
        drawAll(cv, r, t, false);
    }

    /**
     * A tower with a prow ("tour à bec", conception cite-b2a §3.2): round toward the city, two straight faces meeting in a
     * point toward the countryside, the point on the drum's own radius so the tower keeps its footprint. Its conical roof sits
     * on the round part and overhangs the prow's faces on a ring of corbels.
     */
    static void drawProw(final Canvas c, final Rempart r, final Round t)
    {
        drawAll(c, r, t, true);
    }

    /**
     * The distance that shapes a tower's plan: the plain distance to its centre, or, on the countryside half of a tower with a
     * prow, the sum of the distances along and across its outward direction, whose level lines are the two faces of the prow.
     */
    static double shapeDist(final Round t, final int dx, final int dz, final boolean prow)
    {
        final double round = Math.hypot(dx, dz);
        if (!prow)
        {
            return round;
        }
        final int along = dx * t.out().getStepX() + dz * t.out().getStepZ();
        if (along <= 0)
        {
            return round;
        }
        final int across = Math.abs(dx * t.out().getStepZ() - dz * t.out().getStepX());
        return along + across;
    }

    /**
     * How much taller the towers are than they were before B2a, measured from the ground at their foot to their deck
     * (conception cite-b2a §2.2). The other reading, doubling only what stands above the wall walk, is a change of
     * {@link #deck} alone.
     */
    public static final double ECHELLE_HAUTEUR = 2.0;

    /** Height of the deck above the floor of the main room before B2a. */
    private static int baseHeight(final Kind kind)
    {
        return switch (kind)
        {
            case COIN -> 8;
            case BASTION -> 8;
            case JONCTION -> 6;
            case PORTE -> 7;
            default -> 5;
        };
    }

    /** The lowest ground under the drum of the tower. */
    static int foot(final Rempart r, final Round t)
    {
        int g = Integer.MAX_VALUE;
        final int rad = t.r();
        for (int dx = -rad; dx <= rad; dx++)
        {
            for (int dz = -rad; dz <= rad; dz++)
            {
                if (Math.hypot(dx, dz) <= rad + 0.4)
                {
                    g = Math.min(g, r.ground.applyAsInt(t.x() + dx, t.z() + dz));
                }
            }
        }
        return g;
    }

    /**
     * The level of the tower's deck (its terrace, or the floor under its roof). A tower that stands on the rim of a bigger one
     * (a junction on a corner tower) rises at least four blocks over the bigger one's terrace, so the terrace never runs
     * through its roof.
     */
    public static int deck(final Round t, final Rempart r)
    {
        int deck = ownDeck(t, r);
        for (final Round o : r.rounds)
        {
            if (o != t && o.r() > t.r() && o.contains(t.x(), t.z(), 0.4))
            {
                deck = Math.max(deck, ownDeck(o, r) + 4);
            }
        }
        return deck;
    }

    private static int ownDeck(final Round t, final Rempart r)
    {
        final int g = foot(r, t);
        final int h0 = t.floor() + baseHeight(t.kind()) - g;
        return g + (int) Math.round(ECHELLE_HAUTEUR * h0);
    }

    /**
     * The floors between the main room and the deck: the first one four blocks over the room, so the wall walk keeps its
     * headroom through the tower, then one every 7 or 8 blocks (never more than 7 on a flank tower, whose ladders have at most
     * 8 rungs a flight). The deck itself is not in the list.
     */
    static int[] floors(final Round t, final int f, final int deck)
    {
        final int first = f + 4;
        final int span = deck - first;
        if (span < 4)
        {
            return new int[] {first};
        }
        final int n = t.kind() == Kind.FLANC ? (int) Math.ceil(span / 7.0) : Math.max(1, (int) Math.round(span / 7.5));
        final int[] out = new int[n];
        for (int i = 0; i < n; i++)
        {
            out[i] = first + (int) Math.round((double) i * span / n);
        }
        return out;
    }

    /** The highest floor at or under y, or the room's floor. */
    private static int storeyFloor(final int[] floors, final int f, final int y)
    {
        int p = f;
        for (final int fl : floors)
        {
            if (fl <= y)
            {
                p = fl;
            }
        }
        return p;
    }

    private static boolean isFloor(final int[] floors, final int y)
    {
        for (final int fl : floors)
        {
            if (fl == y)
            {
                return true;
            }
        }
        return false;
    }

    /** Whether the tower ends in an open terrace (a garden with its turret, or a lookout) rather than under a cone. */
    public static boolean terrace(final Round t)
    {
        final boolean big = t.kind() == Kind.COIN || t.kind() == Kind.BASTION;
        return big || (t.kind() == Kind.FLANC && Math.floorMod(Math.abs(t.x() * 7 + t.z() * 3), 3) == 2);
    }

    private static void drawAll(final Canvas c, final Rempart r, final Round t, final boolean prow)
    {
        final int rad = t.r();
        final boolean big = t.kind() == Kind.COIN || t.kind() == Kind.BASTION;
        final int th = big ? 3 : 2;
        final int f = t.floor();
        final int deck = deck(t, r);
        final int[] floors = floors(t, f, deck);
        final int foot = foot(r, t);
        final boolean terrace = terrace(t);
        final Roof roof = roofOf(t);
        final long seed = t.x() * 131L + t.z();

        final int reach = rad + 3;
        for (int dx = -reach; dx <= reach; dx++)
        {
            for (int dz = -reach; dz <= reach; dz++)
            {
                final double rd = shapeDist(t, dx, dz, prow);
                if (rd > rad + 2.5)
                {
                    continue;
                }
                final int x = t.x() + dx;
                final int z = t.z() + dz;
                final int g = r.ground.applyAsInt(x, z);
                final int ang = angle(dx, dz, rad);
                if (rd <= rad + 0.4)
                {
                    shell(c, r, t, x, z, dx, dz, rd, g, f, deck, floors, th, ang, terrace, seed);
                }
                else
                {
                    ring(c, r, t, x, z, dx, dz, rd, g, f, deck, ang, terrace, seed);
                }
            }
        }
        if (terrace && big)
        {
            // Its cat and the lamp posts that leave no dark cell come once every tower is drawn: Terrasses
            garden(c, t, deck, seed);
            keep(c, r, t, deck, seed);
        }
        else if (terrace)
        {
            // An open lookout: a brazier on the deck and a flag
            c.set(t.x(), deck + 1, t.z(), Blocks.CAMPFIRE.defaultBlockState());
            c.set(t.x(), deck + 2, t.z(), AIR);
        }
        else
        {
            // A taller drum under the same cone would look squat: the spire steepens with the tower
            final double pitch = deck - foot > 30 ? 2.0 : 1.5;
            // Over a prow the cone keeps to the drum's radius, so its eave never runs past the point
            final int coneR = prow ? rad - 1 : rad;
            if (prow)
            {
                prowCorbels(c, t, deck, coneR);
            }
            final int peak = Brush.cone(c, t.x(), t.z(), coneR, deck + 1, pitch, roof);
            if (pitch > 1.5)
            {
                underlay(c, t.x(), t.z(), coneR, deck + 1, peak, roof);
            }
            cap(c, t.x(), t.z(), coneR, deck + 1, peak, roof);
            c.set(t.x(), peak, t.z(), Pierre.GIROUETTE.get());
        }
        // In a prow tower the room narrows toward the point: what is put in it stays inside its walls
        final double room = rad - th + 0.4;
        final Canvas inside = !prow ? c : new Canvas()
        {
            @Override
            public BlockState get(final int x, final int y, final int z)
            {
                return c.get(x, y, z);
            }

            @Override
            public void set(final int x, final int y, final int z, final BlockState state)
            {
                if (shapeDist(t, x - t.x(), z - t.z(), true) <= room)
                {
                    c.set(x, y, z, state);
                }
            }

            @Override
            public void marker(final fr.kodistan.interregne.cite.build.Marker marker)
            {
                c.marker(marker);
            }
        };
        interior(inside, r, t, f, deck, floors, th, terrace && big ? deck + 1 : deck);
        banners(c, t, deck, rad);
    }

    /** Under the eave of a prow tower's cone, where it overhangs the faces of the prow: upturned stairs that carry the cornice. */
    private static void prowCorbels(final Canvas c, final Round t, final int deck, final int coneR)
    {
        final int rad = t.r();
        final int n = coneR + 1;
        for (int dx = -n; dx <= n; dx++)
        {
            for (int dz = -n; dz <= n; dz++)
            {
                if (Math.hypot(dx, dz) <= coneR + 1.0 && shapeDist(t, dx, dz, true) > rad + 1.4 && c.isAir(t.x() + dx, deck - 1, t.z() + dz))
                {
                    c.set(t.x() + dx, deck - 1, t.z() + dz, stairs(toward(dx, dz), true));
                }
            }
        }
    }

    /** A flower bed on the grass at the foot of a wall: a hedge, a few flowers, the odd tall grass; nothing in the water or on paving. */
    static void strip(final Canvas c, final int x, final int z, final int g, final long seed, final double density)
    {
        if (g < 64 || !c.isAir(x, g + 1, z))
        {
            return;
        }
        final double n = Brush.noise(seed + 21, x, 0, z);
        if (n < density * 0.35)
        {
            c.set(x, g + 1, z, Palettes.HAIE.get());
            if (Brush.noise(seed + 22, x, 1, z) < 0.6)
            {
                c.set(x, g + 2, z, Brush.flower(seed, x, g + 2, z));
            }
        }
        else if (n < density)
        {
            c.set(x, g + 1, z, Brush.flower(seed, x, g + 1, z));
        }
    }

    private static Roof roofOf(final Round t)
    {
        final int h = Math.floorMod(t.x() * 5 + t.z() * 3, 7);
        return switch (t.kind())
        {
            case BASTION -> Palettes.ARDOISE;
            case FLANC -> h < 2 ? Palettes.TUILE_BRUNE : h < 5 ? Palettes.TUILE_ROUGE : Palettes.ARDOISE;
            default -> Palettes.TUILE_ROUGE;
        };
    }

    /**
     * On a steep cone each course of tiles stands two blocks over the one outside it, and the two would only touch at an
     * edge: one more block of roof under every column ties each course to the next.
     */
    private static void underlay(final Canvas c, final int cx, final int cz, final double r, final int yBase, final int peak, final Roof roof)
    {
        final int n = (int) Math.ceil(r + 1);
        for (int dx = -n; dx <= n; dx++)
        {
            for (int dz = -n; dz <= n; dz++)
            {
                if (Math.hypot(dx, dz) > r + 1 || dx == 0 && dz == 0)
                {
                    continue;
                }
                for (int y = yBase + 1; y <= peak; y++)
                {
                    final net.minecraft.world.level.block.Block b = c.get(cx + dx, y, cz + dz).getBlock();
                    if (b == roof.full().get().getBlock() || b == roof.stairs().get().getBlock())
                    {
                        if (c.isAir(cx + dx, y - 1, cz + dz))
                        {
                            c.set(cx + dx, y - 1, cz + dz, roof.full().get());
                            c.roofFill(cx + dx, y - 1, cz + dz);
                        }
                        break;
                    }
                }
            }
        }
    }

    /** A stone cornice that carries a roof's overhang, and a solid column from the spire down, so the roof is one piece with its tower. */
    static void cap(final Canvas c, final int cx, final int cz, final double r, final int yBase, final int peak, final Roof roof)
    {
        final int n = (int) Math.ceil(r + 1);
        for (int dx = -n; dx <= n; dx++)
        {
            for (int dz = -n; dz <= n; dz++)
            {
                if (Math.hypot(dx, dz) <= r + 1.0 && c.isAir(cx + dx, yBase - 1, cz + dz))
                {
                    c.set(cx + dx, yBase - 1, cz + dz, Pierre.course());
                }
            }
        }
        for (int y = peak - 1; y >= yBase; y--)
        {
            if (c.isAir(cx, y, cz))
            {
                c.set(cx, y, cz, roof.full().get());
            }
        }
    }

    private static int angle(final int dx, final int dz, final int rad)
    {
        final double a = Math.atan2(dz, dx) + Math.PI;
        return (int) Math.floor(a * Math.max(rad, 3) / 1.4);
    }

    private static Direction toward(final int dx, final int dz)
    {
        return Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.WEST : Direction.EAST) : (dz > 0 ? Direction.NORTH : Direction.SOUTH);
    }

    private static BlockState stairs(final Direction facing, final boolean top)
    {
        BlockState s = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        if (top)
        {
            s = s.setValue(BlockStateProperties.HALF, Half.TOP);
        }
        return s;
    }

    private static void shell(final Canvas c, final Rempart r, final Round t, final int x, final int z, final int dx, final int dz, final double rd, final int g,
      final int f, final int deck, final int[] floors, final int th, final int ang, final boolean terrace, final long seed)
    {
        final int rad = t.r();
        final boolean wall = rd > rad - th + 0.4;
        final boolean skin = rd > rad - 0.6;
        final boolean lane = wall && inLane(r, t, x, z);
        for (int y = g - 3; y <= f; y++)
        {
            BlockState state;
            if (!wall)
            {
                state = y == f ? Palettes.PLANCHER.get() : Pierre.core();
            }
            else if (y <= g + 1)
            {
                state = Pierre.socle();
            }
            else if (f - y == 1 || (skin && Math.floorMod(y - g, 8) == 5))
            {
                // Cream cordons divide the drum into storeys
                state = Pierre.cordon();
            }
            else if (skin && y > g + 6 && Math.floorMod(ang, 4) == 0 && Math.floorMod(y - g, 8) >= 2 && Math.floorMod(y - g, 8) <= 3)
            {
                // Arrow loops: the outer block only, the shell behind stays as the back of the niche
                state = AIR;
            }
            else
            {
                state = Pierre.face(seed, x, y, z, y - g);
            }
            c.set(x, y, z, state);
        }
        // Body of the shell up to the deck
        for (int y = f + 1; y <= deck - 1; y++)
        {
            BlockState state = AIR;
            // Height in the storey, from the floor under it
            final int rel = y - storeyFloor(floors, f, y);
            if (wall)
            {
                // A cream cordon outside at every floor, so the drum reads in storeys
                state = (deck - y == 1 || isFloor(floors, y)) && skin ? Pierre.cordon() : Pierre.face(seed, x, y, z, y - g);
                if (!terrace && skin && y >= deck - 3 && y < deck - 1)
                {
                    // Half-timbered upper storey: cream plaster in a dark frame, a lead-glass window between the posts
                    state = Math.floorMod(ang, 3) == 0 || y == deck - 3 ? Palettes.COLOMBAGE.get()
                              : y == deck - 2 && Math.floorMod(ang, 6) == 4 ? Palettes.VITRE.get() : Palettes.CREPI_CREME.get();
                }
                else if (skin && rel == 4 && y > f + 4 && Math.floorMod(ang, 5) == 2)
                {
                    // A window in each storey over the first
                    state = Palettes.VITRE.get();
                }
                else if ((rel == 2 || rel == 3) && Math.floorMod(ang, 3) == 0 && skin)
                {
                    // An arrow slit in each storey: the outer block only, the rest of the shell stays as the back of the niche
                    state = AIR;
                }
                if (lane && y - f <= 3)
                {
                    state = AIR;
                }
            }
            else if (isFloor(floors, y))
            {
                state = Palettes.PLANCHER.get();
            }
            c.set(x, y, z, state);
        }
        // The deck
        final boolean deckCell = true;
        if (terrace)
        {
            c.set(x, deck, z, rd > rad - 1 ? Pierre.course() : deckBlock(x, z));
            if (wall && rd > rad + 0.4 - 1.0 && deck > f)
            {
                // The inner side of the rim is the parapet's back: nothing more here, the parapet is on the corbel ring
            }
        }
        else
        {
            c.set(x, deck, z, wall ? Pierre.course() : Palettes.PLANCHER.get());
        }
        if (!deckCell)
        {
            return;
        }
    }

    private static BlockState deckBlock(final int x, final int z)
    {
        return Math.floorMod(x + z, 7) == 0 ? Pierre.course() : Palettes.PAVE.get();
    }

    /** Foot and corbel ring around the shell: batter below, overhanging parapet above. */
    private static void ring(final Canvas c, final Rempart r, final Round t, final int x, final int z, final int dx, final int dz, final double rd, final int g, final int f,
      final int deck, final int ang, final boolean terrace, final long seed)
    {
        final int rad = t.r();
        final Direction in = toward(dx, dz);
        final Direction out = in.getOpposite();
        final boolean first = rd <= rad + 1.4;
        // Batter: two steps on the foot, a higher talus on the countryside side only (nothing more toward the city, and never
        // past r + 2.5, the reach C11 reads)
        final boolean walk = inLane(r, t, x, z);
        final boolean country = dx * t.out().getStepX() + dz * t.out().getStepZ() > 0 && !walk;
        // Where the wall walk comes in, the foot never rises over the walk's floor
        final int top = Math.min(first ? (country ? g + 4 : g + 2) : (country ? g + 2 : g), walk ? f - 1 : Integer.MAX_VALUE);
        for (int y = g - 3; y <= top; y++)
        {
            c.set(x, y, z, y <= g + 1 ? Pierre.course() : Pierre.face(seed, x, y, z, y - g));
        }
        c.set(x, top + 1, z, stairs(in, false));
        // No pilaster where the wall walk comes into the tower: it would bar the way
        final boolean pilaster = first && ((t.kind() == Kind.COIN || t.kind() == Kind.BASTION) ? Math.floorMod(ang, 7) < 2 : Math.floorMod(ang, 9) < 1)
                                   && !walk;
        if (!pilaster && first && !t.kind().equals(Kind.PORTE))
        {
            vines(c, in, x, z, g, deck, ang, seed);
        }
        if (pilaster)
        {
            // Pilasters up the drum, capped under the corbels
            for (int y = top + 1; y <= deck - 4; y++)
            {
                c.set(x, y, z, Pierre.face(seed, x, y, z, y - g));
            }
            c.set(x, deck - 3, z, stairs(in, false));
        }
        if (first)
        {
            // A ring of corbels under the deck: a console every other block, the gap between two of them is the machicolation
            if (Math.floorMod(ang, 2) == 0)
            {
                c.set(x, deck - 2, z, stairs(in, true));
                c.set(x, deck - 1, z, Pierre.course());
            }
            else
            {
                c.set(x, deck - 1, z, stairs(in, true));
            }
        }
        if (terrace && first)
        {
            // Deck, parapet
            c.set(x, deck, z, Pierre.face(seed, x, deck, z, 14));
            c.set(x, deck + 1, z, Pierre.face(seed, x, deck + 1, z, 14));
            c.set(x, deck + 2, z, Math.floorMod(ang, 2) == 0 ? Pierre.MERLON.facing(out) : AIR);
        }
    }

    /** Ivy in patches climbing the drum from the ground, a few blocks wide. */
    private static void vines(final Canvas c, final Direction in, final int x, final int z, final int g, final int deck, final int ang, final long seed)
    {
        final int cell = Math.floorDiv(ang, 4);
        if (Brush.noise(seed + 9, cell, 0, 0) > 0.5)
        {
            return;
        }
        // Scaled on the drum, so the ivy of a tall tower still reaches down toward its foot
        final int drum = Math.max(10, deck - g);
        final int from = deck - 4 - (int) (Brush.noise(seed + 11, cell, 0, 1) * drum * 0.4);
        final int len = 6 + (int) (Brush.noise(seed + 13, ang, 0, 0) * drum * 0.5);
        for (int y = from; y > from - len && y > g + 3; y--)
        {
            if (c.isAir(x, y, z) && !c.isAir(x + in.getStepX(), y, z + in.getStepZ()))
            {
                c.set(x, y, z, Pierre.vine(in));
            }
        }
    }

    /** Whether this block is the way a wall walk takes through the shell. */
    static boolean inLane(final Rempart r, final Round t, final int x, final int z)
    {
        for (final Cote w : r.cotes)
        {
            final double half = w.thickness / 2.0 - 1;
            final double d = w.d(x + 0.5, z + 0.5);
            final double s = w.s(x + 0.5, z + 0.5);
            if (Math.abs(d) <= half && s >= -t.r() - 2 && s <= w.seg.length + t.r() + 2)
            {
                final double[] a = w.seg.a;
                final double[] b = w.seg.b;
                final double dist = fr.kodistan.interregne.cite.CitePlan.Geo.distToSegment(t.x(), t.z(), a, b);
                if (dist <= t.r() + 1)
                {
                    return true;
                }
            }
        }
        return false;
    }

    /** The ring of cells round the newel of a spiral stair, in climbing order: each is beside the one before. */
    static final int[][] VIS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

    /** Whether the tower climbs by a spiral stair round a newel (else by flights of ladder, one per storey). */
    static boolean spiral(final Round t, final int th)
    {
        return t.kind() != Kind.FLANC && t.r() - th >= 4;
    }

    /** Whether a block of the tower may be filled without standing in the way of the wall walk through its room. */
    private static boolean offLane(final Rempart r, final Round t, final int f, final int x, final int y, final int z)
    {
        return y > f + 3 || y <= f || !inLane(r, t, x, z);
    }

    private static void ladder(final Canvas c, final Round t, final Direction q, final int inner, final int y0, final int y1)
    {
        final int x = t.x() + q.getStepX() * inner;
        final int z = t.z() + q.getStepZ() * inner;
        for (int y = y0; y <= y1; y++)
        {
            c.set(x, y, z, Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, q.getOpposite()));
        }
    }

    /**
     * The inside: a ladder from the main room up through the first floor, on the countryside side, then a spiral stair round
     * a newel up to the deck (or, in a flank tower, a flight of ladder a storey, each on another quarter of the wall). Every
     * storey has its lantern and a little furniture; nothing stands in the way of the wall walk through the main room.
     */
    private static void interior(final Canvas c, final Rempart r, final Round t, final int f, final int deck, final int[] floors, final int th, final int top)
    {
        final int rad = t.r();
        final int inner = rad - th;
        if (inner < 3)
        {
            Brush.hangingLantern(c, t.x(), deck - 1, t.z());
            return;
        }
        final Direction o = t.out();
        final Direction across = o.getClockWise();
        final int p0 = floors[0];
        // Main room: the ladder up through the first floor, on the countryside side unless the wall walk passes there, and what
        // the watch keeps there
        Direction up = o;
        for (final Direction q : new Direction[] {o, o.getClockWise(), o.getCounterClockWise(), o.getOpposite()})
        {
            if (!inLane(r, t, t.x() + q.getStepX() * inner, t.z() + q.getStepZ() * inner))
            {
                up = q;
                break;
            }
        }
        ladder(c, t, up, inner, f + 1, p0 + 1);
        final int ox = t.x() + o.getStepX() * (inner - 1);
        final int oz = t.z() + o.getStepZ() * (inner - 1);
        if (inner >= 4)
        {
            for (final int side : new int[] {-2, 2})
            {
                put(c, r, t, f, ox + across.getStepX() * side, f + 1, oz + across.getStepZ() * side, Blocks.BARREL.defaultBlockState());
            }
            put(c, r, t, f, ox + across.getStepX() * 2, f + 2, oz + across.getStepZ() * 2, Blocks.BARREL.defaultBlockState());
            put(c, r, t, f, ox - across.getStepX() * 3, f + 1, oz - across.getStepZ() * 3, BANC.facing(o.getOpposite()));
        }
        for (final int[] d : new int[][] {{inner - 1, 1}, {inner - 1, -1}, {2, 2}, {2, -2}})
        {
            final int x = t.x() + o.getStepX() * d[0] + across.getStepX() * d[1];
            final int z = t.z() + o.getStepZ() * d[0] + across.getStepZ() * d[1];
            if (offLane(r, t, f, x, p0 - 1, z))
            {
                Brush.hangingLantern(c, x, p0 - 1, z);
                break;
            }
        }
        lanternGrid(c, r, t, f, inner, p0 - 1);
        // The storeys above: a lantern under the ceiling, a barrel and a bench on the countryside side
        for (int i = 0; i < floors.length; i++)
        {
            final int floor = floors[i];
            final int ceiling = i + 1 < floors.length ? floors[i + 1] : deck;
            final int lx = t.x() + (o.getStepX() + across.getStepX()) * 2;
            final int lz = t.z() + (o.getStepZ() + across.getStepZ()) * 2;
            if (ceiling - floor >= 4)
            {
                Brush.hangingLantern(c, lx, ceiling - 1, lz);
                lanternGrid(c, r, t, f, inner, ceiling - 1);
            }
            final int bx = t.x() + (o.getStepX() - across.getStepX()) * 2;
            final int bz = t.z() + (o.getStepZ() - across.getStepZ()) * 2;
            c.set(bx, floor + 1, bz, Blocks.BARREL.defaultBlockState());
            if (inner >= 5)
            {
                c.set(t.x() + o.getStepX() * (inner - 1) + across.getStepX() * 2, floor + 1, t.z() + o.getStepZ() * (inner - 1) + across.getStepZ() * 2,
                  BANC.facing(o.getOpposite()));
            }
        }
        if (spiral(t, th))
        {
            vis(c, t, p0 + 1, top);
            return;
        }
        // Flank tower: a flight of ladder a storey, each on the next quarter of the wall, so no flight is longer than 8 rungs
        final Direction[] quarters = {up.getClockWise(), up.getOpposite(), up.getCounterClockWise(), up};
        for (int i = 0; i < floors.length; i++)
        {
            final int from = floors[i] + 1;
            final int to = i + 1 < floors.length ? floors[i + 1] + 1 : deck;
            ladder(c, t, quarters[i % quarters.length], inner, from, to);
        }
    }

    /**
     * A spiral stair round a newel in the middle of the tower, one step an eighth of a turn, from the first floor up to the
     * floor at {@code top}: the floors it crosses are open round the newel, and each storey is reached from the step that is
     * level with its floor.
     */
    private static void vis(final Canvas c, final Round t, final int from, final int top)
    {
        for (int y = from; y <= top; y++)
        {
            c.set(t.x(), y, t.z(), Pierre.course());
            final int step = Math.floorMod(y - from, VIS.length);
            for (int i = 0; i < VIS.length; i++)
            {
                final int x = t.x() + VIS[i][0];
                final int z = t.z() + VIS[i][1];
                if (i == step)
                {
                    final int[] prev = VIS[Math.floorMod(i - 1, VIS.length)];
                    final Direction climb = Direction.fromDelta(VIS[i][0] - prev[0], 0, VIS[i][1] - prev[1]);
                    c.set(x, y, z, stairs(climb, false));
                    if (VIS[i][0] != 0 && VIS[i][1] != 0 && y > from)
                    {
                        // A corner step touches the newel only by an edge: an upturned stair under it ties it to the step before
                        c.set(x, y - 1, z, stairs(climb, true));
                    }
                }
                else
                {
                    c.set(x, y, z, AIR);
                }
            }
        }
        // A lantern under every fourth step, on the straight ones: the stair is lit all the way up, where the storeys' own
        // lanterns hang too far from the newel. Nobody walks there: the step over it is the only way through that cell.
        for (int y = from + 1; y <= top; y++)
        {
            final int step = Math.floorMod(y - from, VIS.length);
            if (step % 4 == 0 && c.isAir(t.x() + VIS[step][0], y - 1, t.z() + VIS[step][1]))
            {
                Brush.hangingLantern(c, t.x() + VIS[step][0], y - 1, t.z() + VIS[step][1]);
            }
        }
    }

    /**
     * Lanterns hung under a ceiling on a grid of 6 across the room, off the newel's ring and the wall walk: a corner tower's
     * room is nearly 40 blocks across, far too wide for its one lantern, and a floor left at light 0 lets monsters appear.
     */
    private static void lanternGrid(final Canvas c, final Rempart r, final Round t, final int f, final int inner, final int y)
    {
        final int n = inner / 6 * 6;
        for (int dx = -n; dx <= n; dx += 6)
        {
            for (int dz = -n; dz <= n; dz += 6)
            {
                final int x = t.x() + dx;
                final int z = t.z() + dz;
                if (Math.max(Math.abs(dx), Math.abs(dz)) > 1 && Math.hypot(dx, dz) <= inner - 0.6 && c.isAir(x, y, z) && !c.isAir(x, y + 1, z)
                    && offLane(r, t, f, x, y, z))
                {
                    Brush.hangingLantern(c, x, y, z);
                }
            }
        }
    }

    /** Sets a block of the main room unless it stands in the way of the wall walk. */
    private static void put(final Canvas c, final Rempart r, final Round t, final int f, final int x, final int y, final int z, final BlockState s)
    {
        if (offLane(r, t, f, x, y, z))
        {
            c.set(x, y, z, s);
        }
    }

    /** A medium cloth banner on each of the four sides, in the upper third of the drum. */
    private static void banners(final Canvas c, final Round t, final int deck, final int rad)
    {
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            final int x = t.x() + d.getStepX() * (rad + 1);
            final int z = t.z() + d.getStepZ() * (rad + 1);
            final int y = deck - 6;
            for (int dy = 0; dy < Pierre.BANNIERE_RANGS; dy++)
            {
                // Never in front of an arrow slit: the banner hangs on the stone
                if (c.isAir(x - d.getStepX(), y - dy, z - d.getStepZ()))
                {
                    c.set(x - d.getStepX(), y - dy, z - d.getStepZ(), Pierre.course());
                }
            }
            Pierre.banniere(c, x, y, z, d);
        }
    }

    /** Flower beds and benches on the big terraces: a corner that is only pretty. */
    private static void garden(final Canvas c, final Round t, final int deck, final long seed)
    {
        final int rad = t.r();
        final int[] rings = {rad - 6, rad - 10};
        for (final int rr : rings)
        {
            if (rr < 5)
            {
                continue;
            }
            final int n = (int) (2 * Math.PI * rr / 3.2);
            for (int i = 0; i < n; i++)
            {
                final double a = 2 * Math.PI * i / n;
                final int x = t.x() + (int) Math.round(Math.cos(a) * rr);
                final int z = t.z() + (int) Math.round(Math.sin(a) * rr);
                if (i % 5 == 4)
                {
                    c.set(x, deck + 1, z, BANC.facing(toward(x - t.x(), z - t.z()).getOpposite()));
                }
                else if (i % 5 == 1)
                {
                    c.set(x, deck + 1, z, Palettes.HAIE.get());
                    c.set(x, deck + 2, z, Brush.flower(seed, x, deck + 2, z));
                }
                else if (i % 5 == 2)
                {
                    c.set(x, deck + 1, z, Brush.flower(seed, x, deck + 1, z));
                }
            }
        }
        // Lamp posts
        for (final int[] p : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
        {
            final int x = t.x() + p[0] * (rad - 3);
            final int z = t.z() + p[1] * (rad - 3);
            c.set(x, deck + 1, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
            c.set(x, deck + 2, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
            c.set(x, deck + 3, z, Blocks.LANTERN.defaultBlockState());
        }
    }

    /** The roofed turret in the middle of a big terrace. */
    private static void keep(final Canvas c, final Rempart r, final Round t, final int deck, final long seed)
    {
        final int rt = t.kind() == Kind.COIN ? 8 : 5;
        final int high = 7;
        for (int dx = -rt - 1; dx <= rt + 1; dx++)
        {
            for (int dz = -rt - 1; dz <= rt + 1; dz++)
            {
                final double rd = Math.hypot(dx, dz);
                if (rd > rt + 0.4)
                {
                    continue;
                }
                final int x = t.x() + dx;
                final int z = t.z() + dz;
                final boolean wall = rd > rt - 1.6;
                for (int y = deck + 1; y <= deck + high; y++)
                {
                    BlockState state = AIR;
                    if (wall)
                    {
                        state = y == deck + 1 ? Pierre.course() : Pierre.face(seed + 5, x, y, z, 12);
                        final boolean cardinal = (dx == 0 || dz == 0) && rd > rt - 0.6;
                        if (cardinal && (y == deck + 3 || y == deck + 4) && !(dz == rt && y == deck + 3))
                        {
                            state = Palettes.VITRE.get();
                        }
                        // Dormer-like timber band under the roof
                        if (y == deck + high)
                        {
                            state = Palettes.COLOMBAGE.get();
                        }
                    }
                    c.set(x, y, z, state);
                }
                c.set(x, deck + 1, z, wall ? Pierre.course() : Palettes.PLANCHER.get());
            }
        }
        // Four lamp posts inside, off the line from the door to the stair: the turret is where the spiral stair comes out
        final int d = rt >= 8 ? 4 : 2;
        for (final int[] p : new int[][] {{d, d}, {d, -d}, {-d, d}, {-d, -d}})
        {
            c.set(t.x() + p[0], deck + 2, t.z() + p[1], Blocks.STONE_BRICK_WALL.defaultBlockState());
            c.set(t.x() + p[0], deck + 3, t.z() + p[1], Blocks.LANTERN.defaultBlockState());
        }
        Brush.door(c, t.x(), deck + 2, t.z() + rt, Direction.SOUTH, Palettes.PORTE_SOMBRE, false);
        c.set(t.x(), deck + 4, t.z() + rt, Palettes.VITRE.get());
        final Roof roof = roofOf(t);
        final int peak = Brush.cone(c, t.x(), t.z(), rt, deck + high + 1, 1.7, roof);
        cap(c, t.x(), t.z(), rt, deck + high + 1, peak, roof);
        c.set(t.x(), peak, t.z(), Pierre.GIROUETTE.get());
        c.set(t.x(), deck + high, t.z(), Palettes.PLANCHER.get());
    }
}
