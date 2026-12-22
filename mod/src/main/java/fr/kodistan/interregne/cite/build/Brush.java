package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.Palette.Roof;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Building primitives, in whatever frame the canvas is (a building draws in its own, facing south). Walls run along x or
 * z between two columns, both included; Y is absolute.
 */
public final class Brush
{
    public enum Timber
    {
        /** Posts and a middle rail. */
        POTEAUX,
        /** A St Andrew's cross in each bay. */
        CROIX,
        /** One brace per bay, leaning alternately. */
        CHEVRONS
    }

    public enum RoofKind
    {
        /** Two slopes, ridge along x (gable ends on the west and east sides). */
        PIGNON_X,
        /** Two slopes, ridge along z (gable ends front and back: a house with its gable on the street). */
        PIGNON_Z,
        /** Four slopes. */
        CROUPE
    }

    private Brush()
    {
    }

    /**
     * Deterministic value in [0, 1) for a block and a seed, for sprinkling variants.
     */
    public static double noise(final long seed, final int x, final int y, final int z)
    {
        return CiteTerrain.hash((int) (x * 73 + y * 151 + seed), (int) (z * 97 - y * 31 + (seed >>> 32)));
    }

    /**
     * The unit step along a wall from (x0, z0) to (x1, z1): +x or +z (or the reverse).
     */
    private static int[] step(final int x0, final int z0, final int x1, final int z1)
    {
        if (x0 != x1 && z0 != z1)
        {
            throw new IllegalArgumentException("A wall runs along x or z: " + x0 + "," + z0 + " → " + x1 + "," + z1);
        }
        return new int[] {Integer.signum(x1 - x0), Integer.signum(z1 - z0)};
    }

    private static int length(final int x0, final int z0, final int x1, final int z1)
    {
        return Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0)) + 1;
    }

    /**
     * A plain wall.
     */
    public static void wall(final Canvas c, final int x0, final int z0, final int x1, final int z1, final int y0, final int y1, final BlockState state)
    {
        c.fill(x0, y0, z0, x1, y1, z1, state);
    }

    /**
     * A stone wall sprinkled with a second stone (moss, cracks) and with dressed corners.
     */
    public static void stoneWall(final Canvas c, final int x0, final int z0, final int x1, final int z1, final int y0, final int y1, final Palette p, final long seed)
    {
        final int[] d = step(x0, z0, x1, z1);
        final int n = length(x0, z0, x1, z1);
        for (int i = 0; i < n; i++)
        {
            final int x = x0 + d[0] * i;
            final int z = z0 + d[1] * i;
            final boolean corner = i == 0 || i == n - 1;
            for (int y = y0; y <= y1; y++)
            {
                final BlockState s = corner && (y - y0) % 2 == 0 ? p.trim().get() : noise(seed, x, y, z) < 0.22 ? p.baseAlt().get() : p.base().get();
                c.set(x, y, z, s);
            }
        }
    }

    /**
     * A timber-framed wall: a sill beam at y0, a top plate at y1, posts at both ends and every three or four blocks,
     * braces after the pattern, plaster between. Windows and doors are cut in afterwards.
     */
    public static void timberWall(final Canvas c, final int x0, final int z0, final int x1, final int z1, final int y0, final int y1, final Timber pattern,
      final Palette p)
    {
        final int[] d = step(x0, z0, x1, z1);
        final int n = length(x0, z0, x1, z1);
        final Direction.Axis along = d[0] != 0 ? Direction.Axis.X : Direction.Axis.Z;
        final int[] posts = posts(n);
        final int h = y1 - y0;
        for (int i = 0; i < n; i++)
        {
            final int x = x0 + d[0] * i;
            final int z = z0 + d[1] * i;
            final int bay = bayOf(posts, i);
            final boolean post = isPost(posts, i);
            for (int y = y0; y <= y1; y++)
            {
                final int v = y - y0;
                final BlockState s;
                if (v == 0 || v == h)
                {
                    s = p.timber().axis(along);
                }
                else if (post)
                {
                    s = p.timber().axis(Direction.Axis.Y);
                }
                else if (brace(pattern, posts, bay, i, v, h))
                {
                    s = p.timber().axis(Direction.Axis.Y);
                }
                else
                {
                    s = p.plaster().get();
                }
                c.set(x, y, z, s);
            }
        }
    }

    /**
     * Post positions along a wall of n blocks: both ends, and bays of three to four blocks between.
     */
    public static int[] posts(final int n)
    {
        final int bays = Math.max(1, Math.round((n - 1) / 3.5f));
        final int[] posts = new int[bays + 1];
        for (int b = 0; b <= bays; b++)
        {
            posts[b] = Math.round(b * (n - 1) / (float) bays);
        }
        return posts;
    }

    private static boolean isPost(final int[] posts, final int i)
    {
        for (final int p : posts)
        {
            if (p == i)
            {
                return true;
            }
        }
        return false;
    }

    private static int bayOf(final int[] posts, final int i)
    {
        for (int b = 0; b + 1 < posts.length; b++)
        {
            if (i < posts[b + 1])
            {
                return b;
            }
        }
        return posts.length - 2;
    }

    private static boolean brace(final Timber pattern, final int[] posts, final int bay, final int i, final int v, final int h)
    {
        final int width = posts[bay + 1] - posts[bay] - 1;
        final int height = h - 1;
        if (width < 2 || height < 2)
        {
            return false;
        }
        final int u = i - posts[bay] - 1;
        final int rising = (int) Math.round(u * (height - 1) / (double) (width - 1)) + 1;
        final int falling = height - rising + 1;
        return switch (pattern)
        {
            case POTEAUX -> v == (h + 1) / 2;
            case CROIX -> v == rising || v == falling;
            case CHEVRONS -> v == (bay % 2 == 0 ? rising : falling);
        };
    }

    /**
     * Glazing w blocks wide and h high whose bottom-left cell (lowest x or z) is (x, y, z), in a wall facing {@code out};
     * with shutters on both sides and, below, a sill or a flower box.
     */
    public static void window(final Canvas c, final int x, final int y, final int z, final int w, final int h, final Direction out, final Palette p,
      final boolean shutters, final boolean flowers)
    {
        final int[] a = alongOf(out);
        for (int i = 0; i < w; i++)
        {
            for (int j = 0; j < h; j++)
            {
                c.set(x + a[0] * i, y + j, z + a[1] * i, p.window().get());
            }
            final int ox = x + a[0] * i + out.getStepX();
            final int oz = z + a[1] * i + out.getStepZ();
            if (flowers)
            {
                final BlockState planter = Palettes.JARDINIERE.get();
                c.set(ox, y - 1, oz, planter.hasProperty(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)
                                       ? planter.setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, out) : planter);
            }
            else
            {
                // A ledge under the glazing: a closed trapdoor in the top half of the block
                c.setIfAir(ox, y - 1, oz, Mat.of(Blocks.SPRUCE_TRAPDOOR).trapdoor(out, false, true));
            }
        }
        if (noise(x * 31L + z, x, y, z) < 0.6)
        {
            // A lamp over the glazing, hung from a beam: the window glows warm at night
            wallLantern(c, x + a[0] * (w / 2), y + h, z + a[1] * (w / 2), out, p);
        }
        if (shutters)
        {
            for (int j = 0; j < h; j++)
            {
                c.setIfAir(x - a[0] + out.getStepX(), y + j, z - a[1] + out.getStepZ(), p.shutter().trapdoor(out, true, false));
                c.setIfAir(x + a[0] * w + out.getStepX(), y + j, z + a[1] * w + out.getStepZ(), p.shutter().trapdoor(out, true, false));
            }
        }
    }

    /**
     * The positive direction along a wall facing {@code out}: +x for a north or south wall, +z for an east or west one.
     */
    public static int[] alongOf(final Direction out)
    {
        return out.getAxis() == Direction.Axis.Z ? new int[] {1, 0} : new int[] {0, 1};
    }

    /**
     * A door in a wall facing {@code out}, its sill at y.
     */
    public static void door(final Canvas c, final int x, final int y, final int z, final Direction out, final Mat door, final boolean rightHinge)
    {
        final BlockState base = door.facing(out.getOpposite());
        if (!(base.getBlock() instanceof DoorBlock))
        {
            c.clear(x, y, z, x, y + 1, z);
            return;
        }
        final BlockState lower = base.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER).setValue(DoorBlock.HINGE, rightHinge ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT)
          .setValue(DoorBlock.OPEN, false);
        c.set(x, y, z, lower);
        c.set(x, y + 1, z, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    /**
     * Two door leaves side by side in a wall facing {@code out}, the first at (x, y, z), the second one block further
     * along the wall ({@link #alongOf}): their hinges on the outer edges of the pair, as a player's double door, so the
     * pair opens from the middle. A hinge is on the right of the door's facing (out's opposite) when RIGHT.
     */
    public static void doubleDoor(final Canvas c, final int x, final int y, final int z, final Direction out, final Mat door)
    {
        final int[] a = alongOf(out);
        final Direction plus = Direction.fromDelta(a[0], 0, a[1]);
        final boolean secondRight = out.getOpposite().getClockWise() == plus;
        door(c, x, y, z, out, door, !secondRight);
        door(c, x + a[0], y, z + a[1], out, door, secondRight);
    }

    /**
     * A lantern hanging from a short beam that sticks out of the wall at (x, y + 1, z), outside a wall facing
     * {@code out}.
     */
    public static void wallLantern(final Canvas c, final int x, final int y, final int z, final Direction out, final Palette p)
    {
        final int ox = x + out.getStepX();
        final int oz = z + out.getStepZ();
        c.setIfAir(ox, y + 1, oz, p.timber().axis(out.getAxis()));
        c.setIfAir(ox, y, oz, hanging());
    }

    private static BlockState hanging()
    {
        final BlockState l = Palettes.LANTERNE_SUSPENDUE.get();
        return l.hasProperty(LanternBlock.HANGING) ? l.setValue(LanternBlock.HANGING, true) : l;
    }

    /**
     * A lantern hanging under a ceiling block at (x, y + 1, z).
     */
    public static void hangingLantern(final Canvas c, final int x, final int y, final int z)
    {
        c.set(x, y, z, hanging());
    }

    /**
     * A straight flight climbing toward {@code climb} from the floor at yFrom to the floor at yTo, its first step on
     * (x, z); the floor above is opened and the headroom cleared. Returns the cells of the flight.
     */
    public static void flight(final Canvas c, final int x, final int z, final int yFrom, final int yTo, final Direction climb, final Mat stairs)
    {
        final int steps = yTo - yFrom;
        for (int i = 0; i < steps; i++)
        {
            final int sx = x + climb.getStepX() * i;
            final int sz = z + climb.getStepZ() * i;
            final int sy = yFrom + 1 + i;
            c.set(sx, sy, sz, stairs.stairs(climb, false));
            for (int k = 1; k <= 3 && sy + k <= yTo + 2; k++)
            {
                c.set(sx, sy + k, sz, Blocks.AIR.defaultBlockState());
            }
        }
        // Each step rests on an upside-down one, so the flight is a solid run and not steps hanging corner to corner
        for (int i = 1; i < steps; i++)
        {
            c.set(x + climb.getStepX() * i, yFrom + i, z + climb.getStepZ() * i, stairs.stairs(climb.getOpposite(), true));
        }
    }

    /**
     * A chimney stack from y0 to y1 with a smoking hearth on top.
     */
    public static void chimney(final Canvas c, final int x, final int z, final int y0, final int y1, final Palette p)
    {
        c.fill(x, y0, z, x, y1, z, p.chimney().get());
        c.set(x, y1 + 1, z, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true).setValue(CampfireBlock.SIGNAL_FIRE, false));
    }

    /**
     * Brackets under an overhang: upside-down stairs at y against a wall facing {@code out}, at the given cells of the
     * wall (one block out from it).
     */
    public static void corbel(final Canvas c, final int x, final int y, final int z, final Direction out, final Mat stairs)
    {
        c.setIfAir(x + out.getStepX(), y, z + out.getStepZ(), stairs.stairs(out.getOpposite(), true));
    }

    /**
     * A balcony on the cells x…x+w-1 (or z…) of a wall facing {@code out}, its deck at the floor y: boards, corbels
     * below, railing with flower boxes.
     */
    public static void balcony(final Canvas c, final int x, final int y, final int z, final int w, final Direction out, final Palette p, final long seed)
    {
        final int[] a = alongOf(out);
        for (int i = 0; i < w; i++)
        {
            final int bx = x + a[0] * i + out.getStepX();
            final int bz = z + a[1] * i + out.getStepZ();
            c.set(bx, y, bz, p.floor().get());
            if (i == 0 || i == w - 1 || i % 2 == 0)
            {
                c.setIfAir(bx, y - 1, bz, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, out.getOpposite())
                  .setValue(net.minecraft.world.level.block.StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
            }
            final int rx = bx + out.getStepX();
            final int rz = bz + out.getStepZ();
            c.set(rx, y, rz, p.floor().get());
            c.set(rx, y + 1, rz, noise(seed, rx, y, rz) < 0.45 ? Palettes.JARDINIERE.get() : p.fence().get());
        }
        // Side rails
        for (final int end : new int[] {-1, w})
        {
            final int sx = x + a[0] * end + out.getStepX();
            final int sz = z + a[1] * end + out.getStepZ();
            c.set(sx, y, sz, p.floor().get());
            c.set(sx, y + 1, sz, p.fence().get());
            c.set(sx + out.getStepX(), y, sz + out.getStepZ(), p.floor().get());
            c.set(sx + out.getStepX(), y + 1, sz + out.getStepZ(), p.fence().get());
        }
    }

    /**
     * A flower in a pot, picked by the seed.
     */
    public static BlockState pottedFlower(final long seed, final int x, final int y, final int z)
    {
        final List<BlockState> pots = List.of(Blocks.POTTED_RED_TULIP.defaultBlockState(), Blocks.POTTED_POPPY.defaultBlockState(),
          Blocks.POTTED_ALLIUM.defaultBlockState(), Blocks.POTTED_AZURE_BLUET.defaultBlockState(), Blocks.POTTED_ORANGE_TULIP.defaultBlockState(),
          Blocks.POTTED_CORNFLOWER.defaultBlockState(), Blocks.POTTED_FLOWERING_AZALEA.defaultBlockState(), Blocks.POTTED_PINK_TULIP.defaultBlockState());
        return pots.get((int) (noise(seed, x, y, z) * pots.size()));
    }

    /**
     * A flower that grows on grass, picked by the seed.
     */
    public static BlockState flower(final long seed, final int x, final int y, final int z)
    {
        final List<BlockState> flowers = List.of(Blocks.POPPY.defaultBlockState(), Blocks.DANDELION.defaultBlockState(), Blocks.OXEYE_DAISY.defaultBlockState(),
          Blocks.CORNFLOWER.defaultBlockState(), Blocks.ALLIUM.defaultBlockState(), Blocks.AZURE_BLUET.defaultBlockState(), Blocks.RED_TULIP.defaultBlockState(),
          Blocks.LILY_OF_THE_VALLEY.defaultBlockState(), Blocks.PINK_TULIP.defaultBlockState());
        return flowers.get((int) (noise(seed, x, y, z) * flowers.size()));
    }

    /**
     * A roof over the walls' outer box x0…x1, z0…z1, overhanging by {@code over}: its lowest course sits at yBase on the
     * overhang and it climbs {@code pitch} blocks per block inward. Every surface stair climbs toward the ridge by
     * construction and is reported with {@link Canvas#roof}, every full block under it with {@link Canvas#roofFill}. With
     * {@code gable} the gable ends of a two-slope roof are walled up to just under the roof, and the rive in front of
     * them is a single course. Returns the top Y.
     */
    public static int roof(final Canvas c, final int x0, final int z0, final int x1, final int z1, final int yBase, final RoofKind kind, final int over,
      final int pitch, final Roof m, @Nullable final Mat gable)
    {
        final int ax = x0 - over;
        final int bx = x1 + over;
        final int az = z0 - over;
        final int bz = z1 + over;
        final int nx = bx - ax + 1;
        final int nz = bz - az + 1;
        final int[][] top = new int[nx][nz];
        int max = yBase;
        for (int i = 0; i < nx; i++)
        {
            for (int k = 0; k < nz; k++)
            {
                final int dx = Math.min(i, nx - 1 - i);
                final int dz = Math.min(k, nz - 1 - k);
                final int d = switch (kind)
                {
                    case PIGNON_X -> dz;
                    case PIGNON_Z -> dx;
                    case CROUPE -> Math.min(dx, dz);
                };
                top[i][k] = yBase + d * pitch;
                max = Math.max(max, top[i][k]);
            }
        }
        final boolean gables = gable != null && kind != RoofKind.CROUPE;
        for (int i = 0; i < nx; i++)
        {
            for (int k = 0; k < nz; k++)
            {
                final int t = top[i][k];
                int lowest = Integer.MAX_VALUE;
                for (final Direction d : Direction.Plane.HORIZONTAL)
                {
                    final int ni = i + d.getStepX();
                    final int nk = k + d.getStepZ();
                    final boolean out = ni < 0 || nk < 0 || ni >= nx || nk >= nz;
                    // Past a gable end that gets its plaster wall there is no lower course to reach: filling down to
                    // the eave walled the gable up in tiles, a block in front of its plaster. Without one, the tiles close it
                    lowest = Math.min(lowest, !out ? top[ni][nk] : !gables || downSlope(kind, d) ? yBase - 1 : t);
                }
                final int x = ax + i;
                final int z = az + k;
                // The plane of a gable end is plaster up to the roof, laid below, but keeps its riser: on a steep roof
                // that riser shows on the slope, and in plaster it was a square in the tiles. Its lower neighbour is
                // the next course along the slope, never the eave, so the gable stays plaster under it
                final boolean plane = gables && gableEnd(kind, i, k, nx, nz, over);
                // Fill down to the lower neighbour so a steep roof shows no hole
                for (int y = Math.max(yBase, lowest + 1); y < t; y++)
                {
                    c.set(x, y, z, m.full().get());
                    c.roofFill(x, y, z);
                }
                final Direction up = climb(kind, i, k, nx, nz);
                if (up != null)
                {
                    c.set(x, t, z, m.stairs().stairs(up, false));
                    c.roof(x, t, z);
                    if (!plane)
                    {
                        underside(c, x, t - 1, z, yBase, up, m);
                    }
                }
                else
                {
                    // The ridge of an odd-width roof: a half-block cap
                    if (!plane)
                    {
                        c.set(x, t - 1, z, m.full().get());
                        c.roofFill(x, t - 1, z);
                    }
                    c.set(x, t, z, m.slab().slab(false));
                }
            }
        }
        if (gables)
        {
            for (int i = over; i < nx - over; i++)
            {
                for (int k = over; k < nz - over; k++)
                {
                    if (!gableEnd(kind, i, k, nx, nz, over))
                    {
                        continue;
                    }
                    for (int y = yBase; y < top[i][k]; y++)
                    {
                        c.setIfAir(ax + i, y, az + k, gable.get());
                    }
                }
            }
        }
        return max;
    }

    /**
     * Whether a step toward {@code d} goes down the slope: off the eave there, off a gable end otherwise.
     */
    private static boolean downSlope(final RoofKind kind, final Direction d)
    {
        return switch (kind)
        {
            case PIGNON_X -> d.getAxis() == Direction.Axis.Z;
            case PIGNON_Z -> d.getAxis() == Direction.Axis.X;
            case CROUPE -> true;
        };
    }

    /**
     * Whether column (i, k) of a roof overhanging by {@code over} stands on the plane of a gable end wall.
     */
    private static boolean gableEnd(final RoofKind kind, final int i, final int k, final int nx, final int nz, final int over)
    {
        if (i < over || k < over || i > nx - 1 - over || k > nz - 1 - over)
        {
            return false;
        }
        return switch (kind)
        {
            case PIGNON_Z -> k == over || k == nz - 1 - over;
            case PIGNON_X -> i == over || i == nx - 1 - over;
            case CROUPE -> false;
        };
    }

    /**
     * Under each course, an upside-down stair: the roof is two blocks thick, its courses hold together face to face
     * and the ceiling seen from the attic slopes instead of showing a staircase of edges.
     */
    private static void underside(final Canvas c, final int x, final int y, final int z, final int yBase, final Direction up, final Roof m)
    {
        if (y >= yBase && c.isAir(x, y, z))
        {
            c.set(x, y, z, m.stairs().stairs(up.getOpposite(), true));
        }
    }

    /**
     * Which way a roof column climbs: toward the middle, along the axis whose eave is nearest; null on the ridge of an
     * odd-width roof. On a hip line both axes tie and x is taken: the corner stair it makes is shaped by {@link ShapeFix}.
     */
    @Nullable
    private static Direction climb(final RoofKind kind, final int i, final int k, final int nx, final int nz)
    {
        final int dx = Math.min(i, nx - 1 - i);
        final int dz = Math.min(k, nz - 1 - k);
        final boolean alongX = switch (kind)
        {
            case PIGNON_Z -> true;
            case PIGNON_X -> false;
            case CROUPE -> dx < dz || (dx == dz && !(nx % 2 == 1 && i == nx / 2));
        };
        if (alongX)
        {
            if (nx % 2 == 1 && i == nx / 2)
            {
                return null;
            }
            return i < nx / 2 ? Direction.EAST : Direction.WEST;
        }
        if (nz % 2 == 1 && k == nz / 2)
        {
            return null;
        }
        return k < nz / 2 ? Direction.SOUTH : Direction.NORTH;
    }

    /**
     * A conical roof over a round tower of radius r centred on (cx, cz), overhanging by one block, climbing
     * {@code pitch} blocks per block inward, with a spire. Returns the top Y.
     */
    public static int cone(final Canvas c, final int cx, final int cz, final double r, final int yBase, final double pitch, final Roof m)
    {
        final double rr = r + 1;
        final int n = (int) Math.ceil(rr);
        final int size = 2 * n + 1;
        final int[][] top = new int[size][size];
        int max = yBase;
        for (int i = 0; i < size; i++)
        {
            for (int k = 0; k < size; k++)
            {
                final double d = Math.hypot(i - n, k - n);
                top[i][k] = d > rr ? Integer.MIN_VALUE : yBase + (int) Math.floor((rr - d) * pitch);
                max = Math.max(max, top[i][k]);
            }
        }
        for (int i = 0; i < size; i++)
        {
            for (int k = 0; k < size; k++)
            {
                final int t = top[i][k];
                if (t == Integer.MIN_VALUE)
                {
                    continue;
                }
                int lowest = Integer.MAX_VALUE;
                for (final Direction d : Direction.Plane.HORIZONTAL)
                {
                    final int ni = i + d.getStepX();
                    final int nk = k + d.getStepZ();
                    lowest = Math.min(lowest, ni < 0 || nk < 0 || ni >= size || nk >= size || top[ni][nk] == Integer.MIN_VALUE ? yBase - 1 : top[ni][nk]);
                }
                final int x = cx + i - n;
                final int z = cz + k - n;
                for (int y = Math.max(yBase, lowest + 1); y < t; y++)
                {
                    c.set(x, y, z, m.full().get());
                    c.roofFill(x, y, z);
                }
                if (i == n && k == n)
                {
                    c.set(x, t, z, m.full().get());
                    c.set(x, t + 1, z, Blocks.LIGHTNING_ROD.defaultBlockState());
                    max = Math.max(max, t + 1);
                    continue;
                }
                // Toward the centre, along the axis that leads there most directly
                final int ddx = n - i;
                final int ddz = n - k;
                final Direction up = Math.abs(ddx) >= Math.abs(ddz) ? (ddx > 0 ? Direction.EAST : Direction.WEST) : (ddz > 0 ? Direction.SOUTH : Direction.NORTH);
                final int ni = i + up.getStepX();
                final int nk = k + up.getStepZ();
                if (top[ni][nk] >= t)
                {
                    c.set(x, t, z, m.stairs().stairs(up, false));
                    c.roof(x, t, z);
                    underside(c, x, t - 1, z, yBase, up, m);
                }
                else
                {
                    c.set(x, t, z, m.full().get());
                }
            }
        }
        return max;
    }
}
