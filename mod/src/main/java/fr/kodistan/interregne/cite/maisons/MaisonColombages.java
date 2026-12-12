package fr.kodistan.interregne.cite.maisons;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Random;

/**
 * A timber-framed town house (n° 29) filling its lot, 10 × 12 to 16 × 18: a stone ground floor, one to three timber
 * storeys, often jettied over the street, a red roof most of the time (slate or brown otherwise), shutters, flower
 * boxes, sometimes a balcony; a chimney that smokes, stairs and lanterns inside. Everything follows from the lot's size
 * and seed, so the same lot always gets the same house.
 * <p>
 * Lot frame: x along the street, z from the back (0) to the street (depth - 1). The roof's eaves stay one block inside
 * the lot on every side; the front yard, at the street's level at the door, gives the door its level way out.
 */
public final class MaisonColombages implements CiteStructure
{
    public static final String ID    = "maison_colombages";
    public static final int    MIN_W = 10;
    public static final int    MAX_W = 16;
    public static final int    MIN_D = 12;
    public static final int    MAX_D = 18;

    private static final int OVER = 1;

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("etroite", 10, 12, 11), new Sample("moyenne", 12, 14, 22), new Sample("large", 16, 18, 33), new Sample("haute", 11, 16, 44),
          new Sample("carree", 14, 14, 55), new Sample("profonde", 13, 18, 66), new Sample("basse", 16, 12, 77), new Sample("balcon", 14, 17, 88));
    }

    @Override
    public void build(final Site site)
    {
        build(site, false);
    }

    /**
     * The same house on a lot the logical plan declares: its door in the middle of the front, at the level of the street in
     * front of the lot, and an opening in the low yard fence in line with it, on the lot's edge (the entrance the plan
     * declares; no gate).
     */
    public void buildOnLot(final Site site)
    {
        build(site, true);
    }

    private void build(final Site site, final boolean declared)
    {
        if (site.width() > MAX_W || site.depth() > MAX_D)
        {
            // A plot bigger than a house: the biggest house, on the street, in the middle
            final int w = Math.min(MAX_W, site.width());
            final int d = Math.min(MAX_D, site.depth());
            build(site.lot((site.width() - w) / 2, site.depth() - d, w, d, Direction.SOUTH, site.seed(), "maison"), declared);
            return;
        }
        final Random r = site.random();
        final Canvas c = site.canvas();
        final int width = site.width();
        final int depth = site.depth();

        final float tall = r.nextFloat();
        final int storeys = tall < 0.25f ? 2 : tall < 0.75f ? 3 : 4;
        final boolean jetty = r.nextFloat() < (storeys >= 3 ? 0.75f : 0.35f);
        final int j = jetty ? 1 : 0;
        final boolean balcony = storeys >= 3 && depth >= 14 && r.nextFloat() < 0.45f;
        // The ridge runs the long way, so a narrow deep house shows its gable to the street, as in old town streets
        final RoofKind kind = r.nextFloat() < 0.15f ? RoofKind.CROUPE : depth >= width - 1 ? RoofKind.PIGNON_Z : RoofKind.PIGNON_X;
        final Palette p = Palettes.COLOMBAGES.withRoof(pick(r, Palettes.TOITS_MAISONS)).withPlaster(pick(r, Palettes.CREPIS)).withShutter(pick(r, Palettes.VOLETS))
          .withTimber(r.nextFloat() < 0.8f ? Palettes.COLOMBAGE : Palettes.COLOMBAGE_BRUN).withDoor(r.nextBoolean() ? Palettes.PORTE : Palettes.PORTE_SOMBRE);
        final Timber pattern = Timber.values()[r.nextInt(Timber.values().length)];
        final boolean shutters = r.nextFloat() < 0.55f;
        final float flowerChance = r.nextFloat() < 0.7f ? 0.6f : 0.15f;
        final long seed = site.seed();

        // Walls' box: the eaves and the jetty stay inside the lot, the balcony takes one more block of yard
        final int x0 = OVER;
        final int x1 = width - 1 - OVER;
        final int zb = OVER + j;
        final int zf = depth - 1 - OVER - j - (balcony ? 1 : 0);
        final int shift = r.nextInt(3) - 1;
        final int doorX = declared ? (x0 + x1) / 2 : Math.max(x0 + 2, Math.min(x1 - 2, (x0 + x1) / 2 + shift));
        final int yg = site.ground(doorX, declared ? depth : depth - 1);

        final int[] floorY = new int[storeys + 1];
        floorY[0] = yg;
        for (int i = 0; i < storeys; i++)
        {
            floorY[i + 1] = floorY[i] + (i == 0 && r.nextFloat() < 0.4f ? 5 : 4);
        }
        final int yTop = floorY[storeys];

        // Foundations down to the ground, and the front yard at the street's level
        for (int x = 0; x < width; x++)
        {
            for (int z = 0; z < depth; z++)
            {
                final boolean house = x >= x0 && x <= x1 && z >= zb && z <= zf;
                final boolean yard = z > zf;
                if (!house && !yard)
                {
                    continue;
                }
                final int g = site.ground(x, z);
                for (int y = Math.min(g, yg - 1); y < yg; y++)
                {
                    c.set(x, y, z, Brush.noise(seed, x, y, z) < 0.25 ? p.baseAlt().get() : p.base().get());
                }
                if (yard)
                {
                    final double n = Brush.noise(seed + 7, x, yg, z);
                    c.set(x, yg, z, n < 0.45 ? Palettes.PAVE.get() : n < 0.7 ? Blocks.DIRT_PATH.defaultBlockState() : n < 0.85 ? Blocks.ANDESITE.defaultBlockState()
                      : Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                    c.clear(x, yg + 1, z, x, yg + 3, z);
                }
            }
        }

        // Ground floor: stone
        c.fill(x0, yg, zb, x1, yg, zf, p.base().get());
        Brush.stoneWall(c, x0, zf, x1, zf, yg + 1, floorY[1] - 1, p, seed);
        Brush.stoneWall(c, x0, zb, x1, zb, yg + 1, floorY[1] - 1, p, seed);
        Brush.stoneWall(c, x0, zb, x0, zf, yg + 1, floorY[1] - 1, p, seed);
        Brush.stoneWall(c, x1, zb, x1, zf, yg + 1, floorY[1] - 1, p, seed);
        c.fill(x0 + 1, yg, zb + 1, x1 - 1, yg, zf - 1, p.floor().get());
        c.clear(x0 + 1, yg + 1, zb + 1, x1 - 1, floorY[1] - 1, zf - 1);

        // Timber storeys, the first one jettied front and back
        for (int i = 1; i < storeys; i++)
        {
            final int y0 = floorY[i];
            final int y1 = floorY[i + 1];
            final int b = zb - j;
            final int f = zf + j;
            Brush.timberWall(c, x0, f, x1, f, y0, y1, pattern, p);
            Brush.timberWall(c, x0, b, x1, b, y0, y1, pattern, p);
            Brush.timberWall(c, x0, b, x0, f, y0, y1, pattern, p);
            Brush.timberWall(c, x1, b, x1, f, y0, y1, pattern, p);
            c.fill(x0 + 1, y0, b + 1, x1 - 1, y0, f - 1, p.floor().get());
            c.clear(x0 + 1, y0 + 1, b + 1, x1 - 1, y1 - 1, f - 1);
        }
        c.fill(x0 + 1, yTop, zb - j + 1, x1 - 1, yTop, zf + j - 1, p.floor().get());
        if (jetty)
        {
            final Mat brackets = Mat.of(Blocks.DARK_OAK_STAIRS);
            for (final int post : Brush.posts(x1 - x0 + 1))
            {
                Brush.corbel(c, x0 + post, floorY[1] - 1, zf, Direction.SOUTH, brackets);
                Brush.corbel(c, x0 + post, floorY[1] - 1, zb, Direction.NORTH, brackets);
            }
        }

        // Openings
        Brush.door(c, doorX, yg + 1, zf, Direction.SOUTH, p.door(), r.nextBoolean());
        groundWindows(c, x0, x1, zf, yg, doorX, Direction.SOUTH, p, shutters, flowerChance, seed);
        groundWindows(c, x0, x1, zb, yg, Integer.MIN_VALUE, Direction.NORTH, p, shutters, 0, seed);
        final int balconyStorey = balcony ? 1 + r.nextInt(storeys - 1) : -1;
        for (int i = 1; i < storeys; i++)
        {
            final int y = floorY[i] + 1;
            final int f = zf + j;
            final int b = zb - j;
            final int centre = i == balconyStorey ? (x0 + x1) / 2 : Integer.MIN_VALUE;
            bayWindows(c, x0, x1, f, y, Direction.SOUTH, p, shutters, flowerChance, seed + i, centre);
            bayWindows(c, x0, x1, b, y, Direction.NORTH, p, shutters, flowerChance / 2, seed + i * 3, Integer.MIN_VALUE);
            sideWindows(c, x0, b, f, y, Direction.WEST, p, shutters, seed + i * 5);
            sideWindows(c, x1, b, f, y, Direction.EAST, p, shutters, seed + i * 7);
            if (i == balconyStorey)
            {
                Brush.door(c, centre, y, f, Direction.SOUTH, p.door(), false);
                Brush.balcony(c, centre - 1, floorY[i], f, 3, Direction.SOUTH, p, seed);
            }
        }

        // Porch: a small roof over the door, a lantern, flowers
        for (int x = doorX - 1; x <= doorX + 1; x++)
        {
            c.setIfAir(x, yg + 3, zf + 1, p.roof().slab().slab(false));
        }
        if (doorX + 2 < x1)
        {
            Brush.wallLantern(c, doorX + 2, yg + 2, zf, Direction.SOUTH, p);
        }
        else
        {
            Brush.wallLantern(c, doorX - 2, yg + 2, zf, Direction.SOUTH, p);
        }
        // On a lot whose yard is a single row, the doorstep is the fence's opening: flowers and barrel there would close it
        final boolean doorstep = !declared || zf + 1 < depth - 1;
        final boolean barrel = r.nextBoolean();
        if (doorstep)
        {
            c.setIfAir(doorX - 1, yg + 1, zf + 1, Brush.pottedFlower(seed, doorX - 1, yg, zf));
            c.setIfAir(doorX + 1, yg + 1, zf + 1, barrel ? Blocks.BARREL.defaultBlockState() : Brush.pottedFlower(seed + 1, doorX + 1, yg, zf));
        }

        // Roof, its gables timbered like the walls
        final int slopeHalf = (kind == RoofKind.PIGNON_X ? zf - zb + 2 * j + 1 : x1 - x0 + 1) / 2 + OVER;
        // A steep hip roof leaves its ridge cap detached from the courses below it: hips stay at one block per block
        final boolean steep = slopeHalf <= 6 && r.nextBoolean();
        final int pitch = steep && kind != RoofKind.CROUPE ? 2 : 1;
        Brush.roof(c, x0, zb - j, x1, zf + j, yTop, kind, OVER, pitch, p.roof(), p.plaster());
        gables(c, kind, x0, x1, zb - j, zf + j, yTop, p);

        interior(c, r, x0, x1, zb, zf, j, floorY, p);

        if (declared)
        {
            yardFence(site, c, doorX, yg);
        }

        // Chimney through the roof, smoking
        final int cx = x0 + 1;
        final int cz = zf - 1;
        int roofTop = yTop + 40;
        while (roofTop > yTop && c.isAir(cx, roofTop, cz))
        {
            roofTop--;
        }
        Brush.chimney(c, cx, cz, yTop + 1, Math.max(roofTop + 1, yTop + 3), p);
    }

    /**
     * A low fence along the lot's front row, open in line with the door: no gate, no posts, a gap three blocks wide where
     * the yard meets the street, so the house's own door is the only door on the way in (Duncan, 2026-12-08: no door in
     * front of the real door). The yard is already paved and cleared at the street's level.
     */
    private static void yardFence(final Site site, final Canvas c, final int doorX, final int yg)
    {
        final int z = site.depth() - 1;
        final BlockState fence = Palettes.RAMBARDE.get();
        for (int x = 0; x < site.width(); x++)
        {
            if (Math.abs(x - doorX) > 1 && site.inside(x, z) && c.isAir(x, yg + 1, z) && !c.isAir(x, yg, z))
            {
                c.set(x, yg + 1, z, fence);
            }
        }
    }

    private static <T> T pick(final Random r, final List<T> list)
    {
        return list.get(r.nextInt(list.size()));
    }

    /**
     * Stone ground floor: a window in each bay that holds no door.
     */
    private static void groundWindows(final Canvas c, final int x0, final int x1, final int z, final int yg, final int doorX, final Direction out, final Palette p,
      final boolean shutters, final float flowers, final long seed)
    {
        final int[] posts = Brush.posts(x1 - x0 + 1);
        for (int b = 0; b + 1 < posts.length; b++)
        {
            final int a = x0 + posts[b] + 1;
            final int e = x0 + posts[b + 1] - 1;
            if (e < a || (doorX >= a - 1 && doorX <= e + 1))
            {
                continue;
            }
            final int w = Math.min(2, e - a + 1);
            final int start = a + (e - a + 1 - w) / 2;
            Brush.window(c, start, yg + 2, z, w, 2, out, p, shutters, Brush.noise(seed, start, yg, z) < flowers);
        }
    }

    /**
     * Timber storey: a window in each bay, a door left free for the balcony at {@code skip}.
     */
    private static void bayWindows(final Canvas c, final int x0, final int x1, final int z, final int y, final Direction out, final Palette p,
      final boolean shutters, final float flowers, final long seed, final int skip)
    {
        final int[] posts = Brush.posts(x1 - x0 + 1);
        for (int b = 0; b + 1 < posts.length; b++)
        {
            final int a = x0 + posts[b] + 1;
            final int e = x0 + posts[b + 1] - 1;
            if (e < a || (skip >= a - 1 && skip <= e + 1))
            {
                continue;
            }
            // A two-block bay keeps plaster beside a single window; wider bays take a double one
            final int w = e - a + 1 >= 3 ? 2 : 1;
            final int start = a + (e - a + 1 - w) / 2;
            Brush.window(c, start, y, z, w, 2, out, p, shutters, Brush.noise(seed, start, y, z) < flowers);
        }
    }

    /**
     * Side walls: one window in every other bay.
     */
    private static void sideWindows(final Canvas c, final int x, final int z0, final int z1, final int y, final Direction out, final Palette p, final boolean shutters,
      final long seed)
    {
        final int[] posts = Brush.posts(z1 - z0 + 1);
        for (int b = 0; b + 1 < posts.length; b++)
        {
            final int a = z0 + posts[b] + 1;
            final int e = z0 + posts[b + 1] - 1;
            if (e < a || b % 2 == (seed & 1))
            {
                continue;
            }
            Brush.window(c, x, y, a + (e - a) / 2, 1, 2, out, p, shutters, false);
        }
    }

    /**
     * Gable ends: posts and a collar beam over the plaster the roof left, and a small window near the top.
     */
    private static void gables(final Canvas c, final RoofKind kind, final int x0, final int x1, final int zb, final int zf, final int yTop, final Palette p)
    {
        if (kind == RoofKind.CROUPE)
        {
            return;
        }
        final boolean front = kind == RoofKind.PIGNON_Z;
        final int[] posts = Brush.posts(front ? x1 - x0 + 1 : zf - zb + 1);
        final int[][] planes = front ? new int[][] {{zf, 1}, {zb, -1}} : new int[][] {{x0, -1}, {x1, 1}};
        for (final int[] plane : planes)
        {
            final Direction out = front ? (plane[1] > 0 ? Direction.SOUTH : Direction.NORTH) : (plane[1] > 0 ? Direction.EAST : Direction.WEST);
            final int start = front ? x0 : zb;
            final int count = front ? x1 - x0 + 1 : zf - zb + 1;
            for (int u = 0; u < count; u++)
            {
                final int x = front ? start + u : plane[0];
                final int z = front ? plane[0] : start + u;
                for (int y = yTop + 1; y < yTop + 30; y++)
                {
                    final BlockState s = c.get(x, y, z);
                    if (!s.is(p.plaster().get().getBlock()))
                    {
                        break;
                    }
                    if (isPost(posts, u))
                    {
                        c.set(x, y, z, p.timber().axis(Direction.Axis.Y));
                    }
                    else if (y == yTop + 3)
                    {
                        c.set(x, y, z, p.timber().axis(front ? Direction.Axis.X : Direction.Axis.Z));
                    }
                }
            }
            // A small window under the ridge, when the gable is tall enough there
            final int mid = start + count / 2;
            final int wx = front ? mid : plane[0];
            final int wz = front ? plane[0] : mid;
            if (c.get(wx, yTop + 2, wz).is(p.plaster().get().getBlock()) && c.get(wx, yTop + 4, wz).is(p.plaster().get().getBlock()))
            {
                c.set(wx, yTop + 2, wz, p.window().get());
                c.set(wx, yTop + 4, wz, p.window().get());
                c.set(wx, yTop + 3, wz, p.window().get());
            }
            else if (c.get(wx, yTop + 2, wz).is(p.plaster().get().getBlock()))
            {
                c.set(wx, yTop + 2, wz, p.window().get());
            }
        }
    }

    private static boolean isPost(final int[] posts, final int u)
    {
        for (final int post : posts)
        {
            if (post == u)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Stairs between floors (alternating rows and directions so a landing never sits over a hole), a lantern on every
     * floor and in the attic, a little furniture.
     */
    private static void interior(final Canvas c, final Random r, final int x0, final int x1, final int zb, final int zf, final int j, final int[] floorY,
      final Palette p)
    {
        final int storeys = floorY.length - 1;
        final Mat stairs = Mat.of(Blocks.SPRUCE_STAIRS);
        for (int i = 0; i + 1 < storeys; i++)
        {
            final boolean even = i % 2 == 0;
            final int z = zb + 1 + (even ? 0 : 1);
            final int steps = floorY[i + 1] - floorY[i];
            if (x1 - x0 - 2 < steps + 1)
            {
                break;
            }
            Brush.flight(c, even ? x0 + 1 : x1 - 1, z, floorY[i], floorY[i + 1], even ? Direction.EAST : Direction.WEST, stairs);
        }
        final int midX = (x0 + x1) / 2;
        final int midZ = (zb + zf) / 2 + 1;
        for (int i = 0; i < storeys; i++)
        {
            final int ceiling = floorY[i + 1] - 1;
            if (c.isAir(midX, ceiling, midZ) && !c.isAir(midX, ceiling + 1, midZ))
            {
                Brush.hangingLantern(c, midX, ceiling, midZ);
            }
        }
        final BlockState lantern = Palettes.LANTERNE.get();
        c.setIfAir(midX, floorY[storeys] + 1, midZ, lantern.hasProperty(LanternBlock.HANGING) ? lantern.setValue(LanternBlock.HANGING, false) : lantern);

        // Ground floor: barrels in a corner, a table with two chairs
        final int y = floorY[0] + 1;
        c.setIfAir(x1 - 1, y, zf - 1, Blocks.BARREL.defaultBlockState());
        c.setIfAir(x1 - 1, y + 1, zf - 1, Blocks.BARREL.defaultBlockState());
        c.setIfAir(x1 - 2, y, zf - 1, Blocks.CRAFTING_TABLE.defaultBlockState());
        final int tz = zf - 2;
        if (c.isAir(midX, y, tz) && c.isAir(midX - 1, y, tz) && c.isAir(midX + 1, y, tz))
        {
            c.set(midX, y, tz, Blocks.SPRUCE_FENCE.defaultBlockState());
            c.set(midX, y + 1, tz, Blocks.SPRUCE_PRESSURE_PLATE.defaultBlockState());
            c.set(midX - 1, y, tz, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
            c.set(midX + 1, y, tz, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        }
        // Upper floors: a bookcase and a chest against the front wall
        for (int i = 1; i < storeys; i++)
        {
            final int fy = floorY[i] + 1;
            c.setIfAir(x1 - 1, fy, zf + j - 1, Blocks.BOOKSHELF.defaultBlockState());
            if (r.nextBoolean())
            {
                c.setIfAir(x1 - 2, fy, zf + j - 1, Blocks.BARREL.defaultBlockState());
            }
        }
    }
}
