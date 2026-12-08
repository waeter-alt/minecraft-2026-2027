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
        drawAll(cv, r, t);
    }

    private static void drawAll(final Canvas c, final Rempart r, final Round t)
    {
        final int rad = t.r();
        final boolean big = t.kind() == Kind.COIN || t.kind() == Kind.BASTION;
        final int th = big ? 3 : 2;
        final int height = switch (t.kind())
        {
            case COIN -> 8;
            case BASTION -> 8;
            case JONCTION -> 6;
            case PORTE -> 7;
            default -> 5;
        };
        final int f = t.floor();
        final int deck = f + height;
        final boolean terrace = big || (t.kind() == Kind.FLANC && Math.floorMod(Math.abs(t.x() * 7 + t.z() * 3), 3) == 2);
        final Roof roof = roofOf(t);
        final long seed = t.x() * 131L + t.z();

        final int reach = rad + 3;
        for (int dx = -reach; dx <= reach; dx++)
        {
            for (int dz = -reach; dz <= reach; dz++)
            {
                final double rd = Math.hypot(dx, dz);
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
                    shell(c, r, t, x, z, dx, dz, rd, g, f, deck, th, ang, terrace, seed);
                }
                else
                {
                    ring(c, t, x, z, dx, dz, rd, g, f, deck, ang, terrace, seed);
                }
            }
        }
        if (terrace && big)
        {
            garden(c, t, deck, seed);
            c.marker(fr.kodistan.interregne.cite.build.Marker.animal(t.x() + 3, deck + 1, t.z() + 3, "minecraft:cat", "mur_chat_tour_" + t.id()));
            keep(c, r, t, deck, seed);
        }
        else if (terrace)
        {
            // An open lookout: a brazier on the deck and a flag
            c.set(t.x(), deck + 1, t.z(), Blocks.CAMPFIRE.defaultBlockState());
            c.set(t.x(), deck + 2, t.z(), AIR);
            c.marker(fr.kodistan.interregne.cite.build.Marker.animal(t.x() + 1, deck + 1, t.z() + 1, "minecraft:cat", "mur_chat_tour_" + t.id()));
        }
        else
        {
            final int peak = Brush.cone(c, t.x(), t.z(), rad, deck + 1, 1.5, roof);
            cap(c, t.x(), t.z(), rad, deck + 1, peak, roof);
            c.set(t.x(), peak, t.z(), Pierre.GIROUETTE.get());
        }
        interior(c, t, f, deck, th);
        banners(c, t, f, rad);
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
      final int f, final int deck, final int th, final int ang, final boolean terrace, final long seed)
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
            if (wall)
            {
                state = deck - y == 1 && skin ? Pierre.cordon() : Pierre.face(seed, x, y, z, y - g);
                if (!terrace && skin && y >= deck - 3 && y < deck - 1)
                {
                    // Half-timbered upper storey: cream plaster in a dark frame, a lead-glass window between the posts
                    state = Math.floorMod(ang, 3) == 0 || y == deck - 3 ? Palettes.COLOMBAGE.get()
                              : y == deck - 2 && Math.floorMod(ang, 6) == 4 ? Palettes.VITRE.get() : Palettes.CREPI_CREME.get();
                }
                else if (terrace && skin && y - f == 4 && Math.floorMod(ang, 5) == 2)
                {
                    state = Palettes.VITRE.get();
                }
                final boolean slitLevel = y - f == 2 || y - f == 3 || (t.kind() == Kind.COIN && (y - f == 5 || y - f == 6));
                if (slitLevel && Math.floorMod(ang, 3) == 0 && rd > rad - th + 0.4 && Math.floorMod(y - f, 4) != 0)
                {
                    // An arrow slit: the outer block only, the rest of the shell stays as the back of the niche
                    state = skin ? AIR : state;
                }
                if (lane && y - f <= 3)
                {
                    state = AIR;
                }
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
    private static void ring(final Canvas c, final Round t, final int x, final int z, final int dx, final int dz, final double rd, final int g, final int f,
      final int deck, final int ang, final boolean terrace, final long seed)
    {
        final int rad = t.r();
        final Direction in = toward(dx, dz);
        final Direction out = in.getOpposite();
        final boolean first = rd <= rad + 1.4;
        // Batter: two steps on the foot
        final int top = first ? g + 2 : g;
        for (int y = g - 3; y <= top; y++)
        {
            c.set(x, y, z, y <= g + 1 ? Pierre.course() : Pierre.face(seed, x, y, z, y - g));
        }
        c.set(x, top + 1, z, stairs(in, false));
        final boolean pilaster = first && ((t.kind() == Kind.COIN || t.kind() == Kind.BASTION) ? Math.floorMod(ang, 7) < 2 : Math.floorMod(ang, 9) < 1);
        if (!pilaster && first && !t.kind().equals(Kind.PORTE))
        {
            vines(c, in, x, z, g, deck, ang, seed);
        }
        if (pilaster)
        {
            // Pilasters up the drum, capped under the corbels
            for (int y = g + 3; y <= deck - 4; y++)
            {
                c.set(x, y, z, Pierre.face(seed, x, y, z, y - g));
            }
            c.set(x, deck - 3, z, stairs(in, false));
        }
        if (terrace && first)
        {
            // Corbels under the deck, deck, parapet
            c.set(x, deck - 1, z, stairs(in, true));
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
        final int from = deck - 4 - (int) (Brush.noise(seed + 11, cell, 0, 1) * 9);
        final int len = 6 + (int) (Brush.noise(seed + 13, ang, 0, 0) * 12);
        for (int y = from; y > from - len && y > g + 3; y--)
        {
            if (c.isAir(x, y, z) && !c.isAir(x + in.getStepX(), y, z + in.getStepZ()))
            {
                c.set(x, y, z, Pierre.vine(in));
            }
        }
    }

    /** Whether this block is the way a wall walk takes through the shell. */
    private static boolean inLane(final Rempart r, final Round t, final int x, final int z)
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

    private static void interior(final Canvas c, final Round t, final int f, final int deck, final int th)
    {
        final int rad = t.r();
        final int inner = rad - th;
        // Lantern from the ceiling
        Brush.hangingLantern(c, t.x(), deck - 1, t.z());
        c.set(t.x(), deck - 2, t.z(), AIR);
        if (inner < 3)
        {
            return;
        }
        // Everything stands on the countryside side of the room, away from the way the wall walk takes through it
        final Direction o = t.out();
        final Direction across = o.getClockWise();
        final int ox = t.x() + o.getStepX() * (inner - 1);
        final int oz = t.z() + o.getStepZ() * (inner - 1);
        for (int y = f + 1; y <= deck; y++)
        {
            c.set(ox, y, oz, Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, o.getOpposite()));
        }
        if (inner >= 4)
        {
            for (final int side : new int[] {-2, 2})
            {
                c.set(ox + across.getStepX() * side, f + 1, oz + across.getStepZ() * side, Blocks.BARREL.defaultBlockState());
            }
            c.set(ox + across.getStepX() * 2, f + 2, oz + across.getStepZ() * 2, Blocks.BARREL.defaultBlockState());
            c.set(ox - across.getStepX() * 3, f + 1, oz - across.getStepZ() * 3, BANC.facing(o.getOpposite()));
        }
    }

    private static void banners(final Canvas c, final Round t, final int f, final int rad)
    {
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            final int x = t.x() + d.getStepX() * (rad + 1);
            final int z = t.z() + d.getStepZ() * (rad + 1);
            c.set(x, f + 5, z, Pierre.BANNIERE.facing(d));
            if (t.kind() == Kind.COIN || t.kind() == Kind.BASTION)
            {
                c.set(x, f + 4, z, Pierre.BANNIERE.facing(d));
            }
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
        Brush.door(c, t.x(), deck + 2, t.z() + rt, Direction.SOUTH, Palettes.PORTE_SOMBRE, false);
        c.set(t.x(), deck + 4, t.z() + rt, Palettes.VITRE.get());
        final Roof roof = roofOf(t);
        final int peak = Brush.cone(c, t.x(), t.z(), rt, deck + high + 1, 1.7, roof);
        cap(c, t.x(), t.z(), rt, deck + high + 1, peak, roof);
        c.set(t.x(), peak, t.z(), Pierre.GIROUETTE.get());
        c.set(t.x(), deck + high, t.z(), Palettes.PLANCHER.get());
    }
}
