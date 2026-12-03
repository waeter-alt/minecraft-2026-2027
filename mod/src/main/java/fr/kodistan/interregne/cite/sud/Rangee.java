package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CitePlan;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;

import java.util.List;
import java.util.Random;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * A street frontage: narrow shop-houses side by side, sharing their party walls, each with its own height, roof, plaster
 * and shopfront. Gables to the street alternate with eaves to the street, the first storey juts over the pavement, the
 * houses step back and forth by a block so the line is never ruled, and every second house has a stall in its yard. A
 * three-block lane with a covered gallery over it cuts the row every two houses.
 * <p>
 * Plot frame: along the street x, the street at z = depth - 1. Wants 12 × 11 at least.
 */
public final class Rangee implements CiteStructure
{
    public static final String ID = "sud_rangee";

    private static final int MIN_W = 6;
    private static final int LANE  = 3;

    private static final String[] SIGNS = {"enseigne_fiole", "enseigne_epee", "enseigne_sac", "enseigne_gemme", "enseigne_fer_a_cheval"};

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("rangee", 30, 13, 5), new Sample("courte", 14, 12, 9));
    }

    @Override
    public void build(final Site site)
    {
        final int width = site.width();
        final int depth = site.depth();
        final Canvas c = site.canvas();
        final Random r = site.random();

        final List<CiteCirculation.Lot> lots = lots(site);
        if (!lots.isEmpty())
        {
            // The logical plan's shops: one per declared lot, its door in the middle of the lot's front, on the edge
            int idx = 0;
            for (final CiteCirculation.Lot lot : lots)
            {
                final int[] span = span(site, lot);
                house(site, span[0], span[1], idx++, r.nextLong(), true);
            }
            return;
        }

        int x = 0;
        int idx = 0;
        while (x < width)
        {
            final int remaining = width - x;
            if (remaining < MIN_W)
            {
                garden(site, x, width - 1, idx);
                break;
            }
            int w = 7 + r.nextInt(3);
            if (remaining - w < MIN_W)
            {
                w = remaining <= 11 ? remaining : remaining - MIN_W;
            }
            house(site, x, x + w - 1, idx, r.nextLong(), false);
            x += w;
            // A lane after every second house, when two more houses still fit behind it
            if (idx % 2 == 1 && width - x >= LANE + 2 * MIN_W)
            {
                lane(site, x, x + LANE - 1, idx);
                x += LANE;
            }
            idx++;
        }
        // Street lamps on the pavement every other boundary
        for (int lx = 0; lx < width; lx += 11)
        {
            if (site.inside(lx, depth - 1))
            {
                Bati.streetLamp(c, lx, site.ground(lx, depth - 1) + 1, depth - 1);
            }
        }
    }

    private static List<CiteCirculation.Lot> lots(final Site site)
    {
        final CitePlan plan = site.plan();
        return plan == null || plan.circulation == null || site.element() == null ? List.of() : plan.circulation.lotsOf(site.element().id());
    }

    /** The columns x0, x1 of the row (its own frame) a declared lot covers along the street. */
    private static int[] span(final Site site, final CiteCirculation.Lot lot)
    {
        int x0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        for (int x = 0; x < site.width(); x++)
        {
            if (lot.shape().containsBlock(site.planX(x, site.depth() - 1), site.planZ(x, site.depth() - 1)))
            {
                x0 = Math.min(x0, x);
                x1 = Math.max(x1, x);
            }
        }
        if (x0 > x1)
        {
            throw new IllegalStateException("lot " + lot.id() + " is not on the front of " + site.key());
        }
        return new int[] {x0, x1};
    }

    /**
     * One shop-house on the columns x0…x1. {@code onLot}: on a lot the logical plan declares, its door in the middle, at the
     * street's level, and the lot's gate on the plot's edge in line with it.
     */
    private void house(final Site site, final int x0, final int x1, final int idx, final long houseSeed, final boolean onLot)
    {
        final Canvas c = site.canvas();
        final int depth = site.depth();
        final Random r = new Random(houseSeed);
        final int w = x1 - x0 + 1;

        final boolean shop = idx % 2 == 1 || r.nextFloat() < 0.4f;
        final int storeys = idx % 3 == 1 ? 3 : 2 + (r.nextFloat() < 0.35f ? 1 : 0);
        final boolean jetty = r.nextFloat() < 0.75f;
        final int j = jetty ? 1 : 0;
        // The houses step back and forth: one block, two blocks
        final int yardF = 1 + (idx % 2);
        final int zf = depth - 2 - yardF;
        final int hd = Math.min(zf - 1, 9 + idx % 3);
        final int zb = zf - hd + 1;
        final int f = zf + j;
        final boolean gableOnStreet = idx % 2 == 0;
        final RoofKind kind = gableOnStreet ? RoofKind.PIGNON_Z : (r.nextFloat() < 0.2f ? RoofKind.CROUPE : RoofKind.PIGNON_X);
        final Palette p = Palettes.COLOMBAGES.withRoof(Palettes.TOITS_MAISONS.get((idx * 3 + r.nextInt(2)) % Palettes.TOITS_MAISONS.size()))
          .withPlaster(Palettes.CREPIS.get((idx * 2 + r.nextInt(2)) % Palettes.CREPIS.size())).withShutter(Palettes.VOLETS.get((idx + r.nextInt(3)) % Palettes.VOLETS.size()))
          .withTimber(r.nextFloat() < 0.75f ? Palettes.COLOMBAGE : Palettes.COLOMBAGE_BRUN).withDoor(idx % 2 == 0 ? Palettes.PORTE : Palettes.PORTE_SOMBRE);
        final Timber pattern = Timber.values()[(idx + r.nextInt(2)) % Timber.values().length];
        final long seed = site.seed() + idx * 977L;
        // On a declared lot the door opens at the level of the street in front of the lot
        final int yg = site.ground((x0 + x1) / 2, onLot ? depth : zf + 1);

        final int[] floorY = new int[storeys + 1];
        for (int i = 0; i <= storeys; i++)
        {
            floorY[i] = yg + 4 * i;
        }
        final int yTop = floorY[storeys];

        // Foundations, the paved yard in front, the garden behind
        for (int x = x0; x <= x1; x++)
        {
            for (int z = zb; z <= zf; z++)
            {
                for (int y = Math.min(site.ground(x, z), yg - 1); y < yg; y++)
                {
                    c.set(x, y, z, Brush.noise(seed, x, y, z) < 0.25 ? p.baseAlt().get() : p.base().get());
                }
            }
            Bati.yard(c, x, zf + 1, x, depth - 1, yg, seed);
        }
        Bati.ramp(c, site, x0, x1, yg, seed);

        // Ground floor in stone, the upper storeys in timber, the first one jettied over the street
        c.fill(x0, yg, zb, x1, yg, zf, p.base().get());
        Brush.stoneWall(c, x0, zf, x1, zf, yg + 1, floorY[1] - 1, p, seed);
        Brush.stoneWall(c, x0, zb, x1, zb, yg + 1, floorY[1] - 1, p, seed);
        Brush.stoneWall(c, x0, zb, x0, zf, yg + 1, floorY[1] - 1, p, seed);
        Brush.stoneWall(c, x1, zb, x1, zf, yg + 1, floorY[1] - 1, p, seed);
        c.fill(x0 + 1, yg, zb + 1, x1 - 1, yg, zf - 1, p.floor().get());
        c.clear(x0 + 1, yg + 1, zb + 1, x1 - 1, floorY[1] - 1, zf - 1);
        for (int i = 1; i < storeys; i++)
        {
            final int y0 = floorY[i];
            final int y1 = floorY[i + 1];
            Brush.timberWall(c, x0, f, x1, f, y0, y1, pattern, p);
            Brush.timberWall(c, x0, zb, x1, zb, y0, y1, pattern, p);
            Brush.timberWall(c, x0, zb, x0, f, y0, y1, pattern, p);
            Brush.timberWall(c, x1, zb, x1, f, y0, y1, pattern, p);
            c.fill(x0 + 1, y0, zb + 1, x1 - 1, y0, f - 1, p.floor().get());
            c.clear(x0 + 1, y0 + 1, zb + 1, x1 - 1, y1 - 1, f - 1);
        }
        c.fill(x0 + 1, yTop, zb + 1, x1 - 1, yTop, f - 1, p.floor().get());
        if (jetty)
        {
            final Mat brackets = Mat.of(Blocks.DARK_OAK_STAIRS);
            for (final int post : Brush.posts(w))
            {
                Brush.corbel(c, x0 + post, floorY[1] - 1, zf, Direction.SOUTH, brackets);
            }
        }

        // Shopfront: the door on one side, a wide window with a ledge on the other, a lantern, a sign
        final int doorX = onLot ? (x0 + x1) / 2 : idx % 2 == 0 ? x0 + 1 : x1 - 1;
        Brush.door(c, doorX, yg + 1, zf, Direction.SOUTH, p.door(), idx % 2 == 0);
        if (onLot)
        {
            // A narrow window either side of the door in the middle
            Brush.window(c, x0 + 1, yg + 2, zf, doorX - x0 - 1, 2, Direction.SOUTH, p, false, shop);
            Brush.window(c, doorX + 1, yg + 2, zf, x1 - doorX - 1, 2, Direction.SOUTH, p, false, shop);
        }
        else
        {
            final int a = idx % 2 == 0 ? x0 + 3 : x0 + 1;
            final int b = idx % 2 == 0 ? x1 - 1 : x1 - 3;
            final int ww = Math.min(3, b - a + 1);
            if (ww > 0)
            {
                Brush.window(c, a + (b - a + 1 - ww) / 2, yg + 2, zf, ww, 2, Direction.SOUTH, p, true, shop);
            }
        }
        final int lampX = idx % 2 == 0 ? doorX + 1 : doorX - 1;
        Brush.wallLantern(c, lampX, yg + 3, zf, Direction.SOUTH, p);
        Bati.sign(c, doorX, yg + 4, f + 1, Direction.SOUTH, SIGNS[(idx + r.nextInt(2)) % SIGNS.length], Blocks.SPRUCE_WALL_SIGN);
        for (int x = doorX - 1; x <= doorX + 1; x++)
        {
            if (x >= x0 && x <= x1)
            {
                c.setIfAir(x, yg + 3, zf + 1, p.roof().slab().slab(false));
            }
        }
        final int potX = idx % 2 == 0 ? doorX - 1 : doorX + 1;
        c.setIfAir(potX, yg + 1, zf + 1, Brush.pottedFlower(seed, potX, yg, zf));

        // Upper storeys: a window in each bay, at the back too, a balcony with a door on the first one when the yard is deep
        final boolean balcony = yardF == 2 && w >= 8 && storeys >= 2 && r.nextFloat() < 0.6f;
        final int centre = (x0 + x1) / 2;
        final boolean shutters = idx % 3 != 1;
        for (int i = 1; i < storeys; i++)
        {
            final int y = floorY[i] + 1;
            bayWindows(c, x0, x1, f, y, Direction.SOUTH, p, shutters, 0.55f, seed + i, balcony && i == 1 ? centre : Integer.MIN_VALUE);
            bayWindows(c, x0, x1, zb, y, Direction.NORTH, p, shutters, 0.2f, seed + i * 3, Integer.MIN_VALUE);
            if (balcony && i == 1)
            {
                Brush.door(c, centre, y, f, Direction.SOUTH, p.door(), false);
                Brush.balcony(c, centre - 1, floorY[1], f, 3, Direction.SOUTH, p, seed);
            }
        }

        // Roof, its front gable timbered; over the party walls it stays within the lot
        Brush.roof(c, x0, zb, x1, f, yTop + 1, kind, 0, w <= 7 && kind == RoofKind.PIGNON_Z ? 2 : 1, p.roof(), p.plaster());
        if (kind == RoofKind.PIGNON_Z)
        {
            gable(c, x0, x1, f, yTop + 1, p);
            gable(c, x0, x1, zb, yTop + 1, p);
        }
        int roofTop = yTop + 40;
        final int cx = x0 + 1;
        final int cz = zb + 2;
        while (roofTop > yTop && c.isAir(cx, roofTop, cz))
        {
            roofTop--;
        }
        Brush.chimney(c, cx, cz, yTop + 1, Math.max(roofTop + 1, yTop + 3), p);

        interior(c, x0, x1, zb, f, floorY, storeys, shop, p, seed);
        if (onLot)
        {
            // The lot's gate on its edge, in line with the door: the stall would stand in the way, the yard keeps its pots
            Portail.gate(site, c, doorX, 1, yg, p.door(), p.timber().axis(Direction.Axis.Y), Bati.PAVE_A.get(), st(Blocks.SPRUCE_FENCE));
        }
        else
        {
            yard(site, x0, x1, zf, yg, idx, shop, seed);
        }
        backGarden(site, x0, x1, zb, seed);
    }

    /** Ground-floor shop (counter, barrels, a hanging lantern) and a ladder up through the floors; a bed and a table above. */
    private void interior(final Canvas c, final int x0, final int x1, final int zb, final int f, final int[] floorY, final int storeys, final boolean shop,
      final Palette p, final long seed)
    {
        final int ladderX = x1 - 1;
        final int ladderZ = zb + 2;
        for (int i = 1; i < storeys; i++)
        {
            c.clear(ladderX, floorY[i], ladderZ, ladderX, floorY[i], ladderZ);
        }
        for (int y = floorY[0] + 1; y < floorY[storeys]; y++)
        {
            c.set(ladderX, y, ladderZ, st(Blocks.LADDER).setValue(LadderBlock.FACING, Direction.WEST));
        }
        final int yg = floorY[0];
        final int mid = (x0 + x1) / 2;
        Brush.hangingLantern(c, mid, floorY[1] - 1, (zb + f) / 2);
        if (shop)
        {
            for (int x = x0 + 1; x <= x1 - 2; x++)
            {
                c.setIfAir(x, yg + 1, f - 3, Bati.slab(Blocks.SPRUCE_SLAB, false));
            }
            c.setIfAir(x0 + 1, yg + 1, zb + 1, st(Blocks.BARREL));
            c.setIfAir(x0 + 2, yg + 1, zb + 1, st(Blocks.BARREL));
            c.setIfAir(x0 + 1, yg + 2, zb + 1, Brush.pottedFlower(seed, x0, yg, zb));
        }
        else
        {
            Bati.table(c, mid, yg + 1, (zb + f) / 2 + 1);
            Bati.chair(c, mid - 1, yg + 1, (zb + f) / 2 + 1, Direction.EAST);
            c.setIfAir(x0 + 1, yg + 1, zb + 1, st(Blocks.CRAFTING_TABLE));
        }
        for (int i = 1; i < storeys; i++)
        {
            final int y = floorY[i] + 1;
            c.setIfAir(x0 + 1, y, zb + 1, st(Blocks.BOOKSHELF));
            c.setIfAir(x0 + 1, y + 1, zb + 1, st(Blocks.BOOKSHELF));
            c.setIfAir(x0 + 1, y, zb + 2, Bati.slab(Blocks.SPRUCE_SLAB, false));
            Bati.table(c, mid, y, (zb + f) / 2);
            Brush.hangingLantern(c, mid + 1, floorY[i + 1] - 1, (zb + f) / 2 + 1);
        }
    }

    /** The paved yard: planters, crates, and for a shop a stall on the pavement with something on it. */
    private void yard(final Site site, final int x0, final int x1, final int zf, final int yg, final int idx, final boolean shop, final long seed)
    {
        final Canvas c = site.canvas();
        final int depth = site.depth();
        final int z = depth - 2;
        final int ledgeSide = idx % 2 == 0 ? x1 : x0;
        c.setIfAir(ledgeSide, yg + 1, zf + 1, st(Blocks.BARREL));
        c.setIfAir(ledgeSide, yg + 2, zf + 1, Brush.pottedFlower(seed + 4, ledgeSide, yg, zf));
        if (shop && zf + 2 <= depth - 2)
        {
            final int sx = idx % 2 == 0 ? x0 + 3 : x0 + 1;
            for (int x = sx; x < sx + 3 && x <= x1; x++)
            {
                c.setIfAir(x, yg + 1, z, Bati.slab(Blocks.SPRUCE_SLAB, false));
                c.setIfAir(x, yg + 2, z, Brush.noise(seed, x, yg, z) < 0.5 ? Brush.pottedFlower(seed, x, yg, z) : st(Blocks.MELON));
            }
            c.setIfAir(sx, yg + 1, z + 1 <= depth - 1 ? z + 1 : z, st(Blocks.BARREL));
            // Posts and a striped awning over the stall
            for (final int px : new int[] {sx, Math.min(sx + 2, x1)})
            {
                c.setIfAir(px, yg + 1, z - 1 > zf ? z - 1 : z, Palettes.RAMBARDE.get());
            }
            if (z - 1 > zf)
            {
                for (final int px : new int[] {sx, Math.min(sx + 2, x1)})
                {
                    c.setIfAir(px, yg + 2, z - 1, Palettes.RAMBARDE.get());
                    c.setIfAir(px, yg + 3, z - 1, Palettes.RAMBARDE.get());
                }
                for (int x = sx; x <= Math.min(sx + 2, x1); x++)
                {
                    c.setIfAir(x, yg + 4, z - 1, ((x - sx) % 2 == 0 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL).defaultBlockState());
                    c.setIfAir(x, yg + 4, z, ((x - sx) % 2 == 0 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL).defaultBlockState());
                }
            }
        }
    }

    /** A bit of garden behind the house: a flower patch or two, a fence, a bush. */
    private void backGarden(final Site site, final int x0, final int x1, final int zb, final long seed)
    {
        final Canvas c = site.canvas();
        for (int z = 0; z < zb; z++)
        {
            for (int x = x0; x <= x1; x++)
            {
                if (!site.inside(x, z))
                {
                    continue;
                }
                final double n = Brush.noise(seed + 11, x, 0, z);
                final int g = site.ground(x, z);
                if (n < 0.35)
                {
                    Bati.flowerPatch(c, x, g, z, seed);
                }
                else if (n > 0.93)
                {
                    c.set(x, g + 1, z, Palettes.HAIE.get());
                }
            }
        }
    }

    /** What is left of the row when no house fits: a small green with flowers, a bench, a lamp. */
    private void garden(final Site site, final int x0, final int x1, final int idx)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed() + idx * 313L;
        for (int x = x0; x <= x1; x++)
        {
            for (int z = 0; z < site.depth(); z++)
            {
                if (!site.inside(x, z))
                {
                    continue;
                }
                final int g = site.ground(x, z);
                if (z >= site.depth() - 2)
                {
                    c.set(x, g, z, Palettes.PAVE.get());
                }
                else
                {
                    Bati.flowerPatch(c, x, g, z, seed);
                }
            }
        }
        final int bx = (x0 + x1) / 2;
        final int bz = site.depth() - 3;
        if (site.inside(bx, bz))
        {
            c.set(bx, site.ground(bx, bz) + 1, bz, Bati.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH, false));
        }
    }

    /**
     * A lane between two houses: paved with a gutter, flower pots and barrels along the walls, a covered gallery bridging
     * the walls at the height of the first floor on two timber posts that reach the ground, a lantern under it.
     */
    static void lane(final Site site, final int x0, final int x1, final int idx)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed() + idx * 59L;
        final int zFront = site.depth() - 1;
        final int mid = (x0 + x1) / 2;
        for (int z = 0; z <= zFront; z++)
        {
            final int g = site.ground(mid, z);
            for (int x = x0; x <= x1; x++)
            {
                c.set(x, g, z, x == mid ? st(Blocks.STONE_BRICK_SLAB) : Brush.noise(seed, x, g, z) < 0.5 ? Bati.PAVE_A.get() : Bati.PAVE_B.get());
                c.clear(x, g + 1, z, x, g + 4, z);
            }
        }
        for (int z = 1; z < zFront - 1; z += 3)
        {
            final int g = site.ground(mid, z);
            c.set(x0, g + 1, z, Brush.noise(seed, x0, g, z) < 0.5 ? st(Blocks.BARREL) : Brush.pottedFlower(seed, x0, g, z));
            c.set(x1, g + 1, z + 1, Brush.pottedFlower(seed + 1, x1, g, z + 1));
        }
        final int zg = Math.max(3, zFront / 2 - 1);
        final int y0 = site.ground(mid, zg) + 5;
        for (int z = zg; z <= zg + 1; z++)
        {
            for (int x = x0; x <= x1; x++)
            {
                final boolean post = x == x0 || x == x1;
                c.set(x, y0, z, Palettes.PLANCHER.get());
                c.set(x, y0 + 1, z, post ? Palettes.COLOMBAGE.axis(Direction.Axis.Y) : Palettes.CREPI_CREME.get());
                c.set(x, y0 + 2, z, post ? Palettes.COLOMBAGE.axis(Direction.Axis.Y) : z == zg ? Palettes.VITRE.get() : Palettes.CREPI_CREME.get());
                c.set(x, y0 + 3, z, Palettes.COLOMBAGE.axis(Direction.Axis.X));
            }
            for (final int x : new int[] {x0, x1})
            {
                for (int y = site.ground(x, z) + 1; y < y0; y++)
                {
                    c.set(x, y, z, Palettes.COLOMBAGE.axis(Direction.Axis.Y));
                }
            }
        }
        Brush.roof(c, x0, zg, x1, zg + 1, y0 + 4, RoofKind.PIGNON_Z, 0, 1, Palettes.TUILE_SOMBRE, Palettes.CREPI_CREME);
        c.set(mid, y0 - 1, zg, Bati.lantern(Blocks.LANTERN, true));
        c.set(mid, y0 - 1, zg + 1, Bati.lantern(Blocks.LANTERN, true));
        if (zg + 3 < zFront - 1)
        {
            site.animal(x0, site.ground(x0, zg + 3) + 1, zg + 3, "minecraft:cat", "chat-de-ruelle");
        }
    }

    private static void gable(final Canvas c, final int x0, final int x1, final int z, final int yBase, final Palette p)
    {
        final Block plaster = p.plaster().get().getBlock();
        final int mid = (x0 + x1) / 2;
        for (int x = x0; x <= x1; x++)
        {
            for (int y = yBase; y < yBase + 12; y++)
            {
                if (!c.get(x, y, z).is(plaster))
                {
                    break;
                }
                if (x == x0 || x == x1)
                {
                    c.set(x, y, z, p.timber().axis(Direction.Axis.Y));
                }
                else if (y == yBase + 1)
                {
                    c.set(x, y, z, p.timber().axis(Direction.Axis.X));
                }
            }
        }
        if (c.get(mid, yBase + 2, z).is(plaster) || c.get(mid, yBase + 2, z).is(p.timber().get().getBlock()))
        {
            c.set(mid, yBase + 2, z, p.window().get());
        }
    }

    private static void bayWindows(final Canvas c, final int x0, final int x1, final int z, final int y, final Direction out, final Palette p,
      final boolean shutters, final float flowers, final long seed, final int skip)
    {
        final int[] posts = Brush.posts(x1 - x0 + 1);
        for (int bay = 0; bay + 1 < posts.length; bay++)
        {
            final int a = x0 + posts[bay] + 1;
            final int e = x0 + posts[bay + 1] - 1;
            if (e < a || (skip >= a - 1 && skip <= e + 1))
            {
                continue;
            }
            final int ww = e - a + 1 >= 3 ? 2 : 1;
            final int start = a + (e - a + 1 - ww) / 2;
            Brush.window(c, start, y, z, ww, 2, out, p, shutters, Brush.noise(seed, start, y, z) < flowers);
        }
    }
}
