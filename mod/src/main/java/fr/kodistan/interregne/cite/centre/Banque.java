package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import fr.kodistan.interregne.cite.centre.Toiture.Aile;
import fr.kodistan.interregne.cite.sud.Portail;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * The Imperial Bank (n° 8): a wealthy manor with white plaster and dark timbers over a stone ground floor, a slate roof of
 * crossing gables with dormers, a pavilion with a balcony over the door. Inside, a double-height hall with a gallery,
 * chandeliers and a row of wickets (the {@code guichet_imperial} blocks, placed by the "pnj" layer) with the banker
 * behind; through a grille in the back wall, the vault with its piles of gold. Office floors above.
 * <p>
 * Frame: facing south, the main hall in the middle, a cross wing at each end of the front and a pavilion between, the
 * vault wing behind.
 */
public final class Banque implements CiteStructure
{
    public static final String ID = "banque";

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("28x26", 28, 26, 8), new Sample("32x28", 32, 28, 9));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final int w = site.width();
        final int d = site.depth();
        final int yg = site.y();
        final long seed = site.seed();
        final int mid = w / 2;
        final Palette p = Palettes.PIERRE_NOBLE.withShutter(Palettes.VOLET_BLEU);

        final int x0 = 2;
        final int x1 = w - 3;
        final int zf = d - 8;
        final int zb = zf - 11;
        final int cwFront = zf + 4;
        final int pvFront = zf + 3;
        final int cw = 6;
        final int[] floorY = {yg, yg + 6, yg + 10, yg + 14};
        final int yTop = floorY[3];
        final int[] vaultFloor = {yg, yg + 6, yg + 10};

        // Yard first: everything that is not a wing is paved or planted; the wings overwrite their own columns
        cour(c, site, w, d, yg, x0, x1, zb, zf, cwFront, seed);

        // The wings
        final int vx0 = 7;
        final int vx1 = w - 8;
        Detail.coque(c, vx0, 2, vx1, zb, vaultFloor, p, Timber.CROIX, seed + 1, true, site::ground);
        Detail.coque(c, x0, zb, x1, zf, floorY, p, Timber.CROIX, seed, true, site::ground);
        Detail.coque(c, x0, zf, x0 + cw - 1, cwFront, floorY, p, Timber.CHEVRONS, seed + 2, true, site::ground);
        Detail.coque(c, x1 - cw + 1, zf, x1, cwFront, floorY, p, Timber.CHEVRONS, seed + 3, true, site::ground);
        final int px0 = mid - 4;
        final int px1 = mid + 3;
        final int[] pvFloor = {yg, yg + 6, yg + 10};
        Detail.coque(c, px0, zf, px1, pvFront, pvFloor, p, Timber.POTEAUX, seed + 4, true, site::ground);

        // Roof
        final List<Aile> main = new ArrayList<>();
        main.add(new Aile(x0, zb, x1, zf, RoofKind.PIGNON_X, yTop, 1, 1));
        final Aile westGable = new Aile(x0, zf, x0 + cw - 1, cwFront, RoofKind.PIGNON_Z, yTop, 1, 2);
        final Aile eastGable = new Aile(x1 - cw + 1, zf, x1, cwFront, RoofKind.PIGNON_Z, yTop, 1, 2);
        final Aile pavilion = new Aile(px0, zf, px1, pvFront, RoofKind.PIGNON_Z, yg + 10, 1, 2);
        final Aile vault = new Aile(vx0, 2, vx1, zb, RoofKind.CROUPE, yg + 10, 1, 1);
        main.add(westGable);
        main.add(eastGable);
        main.add(pavilion);
        main.add(vault);
        final List<Aile> roofs = new ArrayList<>(main);
        final int[] dormers = {x0 + 4, mid - 1, x1 - 4};
        for (final int dx : dormers)
        {
            final int hm = Toiture.hauteur(main, dx, zb - 1);
            roofs.add(Toiture.lucarneAile(dx, zb - 1, Direction.NORTH, hm, 1));
        }
        final Toiture.Result roof = Toiture.build(c, roofs, p.roof(), p.plaster());
        for (final int dx : dormers)
        {
            Toiture.lucarneMurs(c, main, dx, zb - 1, Direction.NORTH, p);
        }
        Toiture.pignon(c, westGable, Direction.SOUTH, p);
        Toiture.pignon(c, eastGable, Direction.SOUTH, p);
        Toiture.pignon(c, pavilion, Direction.SOUTH, p);
        Toiture.pignon(c, roofs.get(0), Direction.WEST, p);
        Toiture.pignon(c, roofs.get(0), Direction.EAST, p);

        // Openings
        final List<int[]> boxes = List.of(new int[] {x0, zb, x1, zf}, new int[] {x0, zf, x0 + cw - 1, cwFront}, new int[] {x1 - cw + 1, zf, x1, cwFront},
          new int[] {px0, zf, px1, pvFront}, new int[] {vx0, 2, vx1, zb});
        fenetres(c, boxes, floorY, yg, p, seed);
        portes(c, mid, px0, px1, yg, pvFront, floorY, p, seed);

        // Inside
        hall(c, site, x0, x1, zb, zf, mid, floorY, p, seed);
        coffreFort(c, vx0, vx1, zb, mid, yg, seed);
        etages(c, x0, x1, zb, zf, cw, floorY, mid, vx1 - 1, seed);
        passages(c, x0, x1, zf, cw, mid, px0, px1, yg, floorY, p);

        // Ivy on the stone of the sides and the back, and on the vault
        site.animal(w - 5, yg + 1, 7, "minecraft:cat", "chat-0");
        Detail.lierre(c, x0, zb, x0, zf, Direction.WEST, yg + 1, yg + 5, seed, 0.55);
        Detail.lierre(c, x1, zb, x1, zf, Direction.EAST, yg + 1, yg + 5, seed + 1, 0.55);
        Detail.lierre(c, vx0, 2, vx0, zb, Direction.WEST, yg + 1, yg + 8, seed + 2, 0.7);
        Detail.lierre(c, vx1, 2, vx1, zb, Direction.EAST, yg + 1, yg + 8, seed + 3, 0.7);
        Detail.lierre(c, vx0, 2, vx1, 2, Direction.NORTH, yg + 1, yg + 8, seed + 4, 0.6);

        // Roof details: chimneys, weather vane
        for (final int cx : new int[] {x0 + 2, x1 - 2})
        {
            final int top = roof.surface(cx, zb + 2);
            Brush.chimney(c, cx, zb + 2, yTop + 1, top + 2, p);
        }
        final int ridge = roof.surface(mid, (zb + zf) / 2);
        c.setIfAir(mid, ridge + 1, (zb + zf) / 2, Detail.GIROUETTE.get());

        // The plot's gate on its edge, where the logical plan declares the door (the bank stands back behind its forecourt).
        // No fence: the forecourt stays open until B2
        if (Portail.declared(site))
        {
            Portail.gate(site, c, Portail.declaredX(site), 2, yg, p.door(), p.trim().get(), Detail.PAVE_PLACE.get(), null);
        }
    }

    /**
     * Paving of the forecourt and the side yards, flowerbeds, lamps and bollards, trees and hedges behind.
     */
    private static void cour(final Canvas c, final Site site, final int w, final int d, final int yg, final int x0, final int x1, final int zb, final int zf,
      final int cwFront, final long seed)
    {
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                final int g = site.ground(x, z);
                for (int y = Math.min(g, yg - 1); y < yg; y++)
                {
                    c.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
                final boolean front = z > cwFront - 1;
                final double n = Brush.noise(seed + 5, x, yg, z);
                if (front)
                {
                    c.set(x, yg, z, ((x + z) % 2 == 0 && n < 0.8) ? Detail.PAVE_PLACE.get() : n < 0.5 ? Palettes.PAVE.get() : Detail.PAVE_B.get());
                }
                else
                {
                    c.set(x, yg, z, Blocks.GRASS_BLOCK.defaultBlockState());
                }
                c.clear(x, yg + 1, z, x, yg + 4, z);
            }
        }
        // A band of dark stone around the forecourt and the front of the building
        for (int x = 0; x < w; x++)
        {
            c.set(x, yg, d - 1, Blocks.POLISHED_ANDESITE.defaultBlockState());
        }
        // Flowerbeds and hedges beside the wings, front side
        final int gapW0 = x0 + 6;
        final int gapW1 = w / 2 - 5;
        final int gapE0 = w / 2 + 4;
        final int gapE1 = x1 - 6;
        for (final int[] gap : new int[][] {{gapW0, gapW1}, {gapE0, gapE1}})
        {
            if (gap[1] >= gap[0])
            {
                Detail.parterre(c, gap[0], site.depth() - 8 + 1, gap[1], site.depth() - 8 + 3, yg + 1, seed + gap[0]);
            }
        }
        // Side yards and back yard: grass with flowers and hedges
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < cwFront; z++)
            {
                final boolean wingColumn = x >= x0 && x <= x1 && z >= zb;
                final boolean vaultColumn = x >= 7 && x <= w - 8 && z >= 2 && z <= zb;
                if (wingColumn || vaultColumn)
                {
                    continue;
                }
                final double n = Brush.noise(seed + 9, x, yg, z);
                if (n < 0.18)
                {
                    c.set(x, yg + 1, z, Brush.flower(seed, x, yg, z));
                }
                else if (n < 0.24)
                {
                    c.set(x, yg + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
                }
            }
        }
        for (int x = 1; x < w - 1; x += 1)
        {
            if (x < 7 || x > w - 8)
            {
                continue;
            }
            c.set(x, yg + 1, 0, Palettes.HAIE.get());
            if (x % 3 == 0)
            {
                c.set(x, yg + 2, 0, Palettes.HAIE.get());
            }
        }
        for (int z = 0; z < zb + 4; z++)
        {
            c.set(0, yg + 1, z, Palettes.HAIE.get());
            c.set(w - 1, yg + 1, z, Palettes.HAIE.get());
        }
        // East yard: a pergola with a bench; west yard: a small pond with a pillar, reeds of flowers round it
        Detail.tonnelle(c, w - 7, 2, 5, 4, yg, seed);
        Detail.bassin(c, 1, 2, 5, 5, yg);
        Detail.arbre(c, 3, yg + 1, 9, 4, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES);
        // Lamps and bollards along the forecourt edge
        for (int x = 1; x < w; x += 4)
        {
            if (Math.abs(x - w / 2 + 0.5) < 4)
            {
                continue;
            }
            c.set(x, yg + 1, d - 1, Detail.BORNE.get());
        }
        for (final int lx : new int[] {w / 2 - 6, w / 2 + 5})
        {
            Detail.lampadaire(c, lx, yg + 1, d - 2);
        }
    }

    private static void fenetres(final Canvas c, final List<int[]> boxes, final int[] floorY, final int yg, final Palette p, final long seed)
    {
        int index = 0;
        for (final int[] b : boxes)
        {
            final boolean vault = index == boxes.size() - 1;
            final int storeys = vault ? 2 : 3;
            final int[] x = {b[0], b[2]};
            final int[] z = {b[1], b[3]};
            for (final Direction out : Direction.Plane.HORIZONTAL)
            {
                final int xa = out.getAxis() == Direction.Axis.Z ? x[0] : (out == Direction.EAST ? x[1] : x[0]);
                final int xb = out.getAxis() == Direction.Axis.Z ? x[1] : xa;
                final int za = out.getAxis() == Direction.Axis.Z ? (out == Direction.SOUTH ? z[1] : z[0]) : z[0];
                final int zb = out.getAxis() == Direction.Axis.Z ? za : z[1];
                final boolean pavilionFront = index == 3 && out == Direction.SOUTH;
                final java.util.function.IntPredicate hidden = u -> {
                    final int[] a = Brush.alongOf(out);
                    final int cx = xa + a[0] * u + out.getStepX();
                    final int cz = za + a[1] * u + out.getStepZ();
                    if (pavilionFront)
                    {
                        // The door, its columns and the balcony own this wall
                        return true;
                    }
                    for (final int[] o : boxes)
                    {
                        if (o != b && cx >= o[0] - 1 && cx <= o[2] + 1 && cz >= o[1] - 1 && cz <= o[3] + 1)
                        {
                            return true;
                        }
                    }
                    return false;
                };
                // Ground storey: tall windows (none on the vault: a vault has slits)
                if (!vault)
                {
                    Detail.baies(c, xa, za, xb, zb, out, yg + 2, 2, 3, p, true, 0.0, seed, hidden);
                }
                else
                {
                    Detail.baies(c, xa, za, xb, zb, out, yg + 4, 1, 1, p, false, 0.0, seed, hidden);
                }
                for (int i = 1; i < storeys; i++)
                {
                    Detail.baies(c, xa, za, xb, zb, out, floorY[i] + 1, vault ? 1 : 2, 2, p, !vault, vault ? 0 : 0.5, seed + i, hidden);
                }
            }
            index++;
        }
    }

    /**
     * The double door of the pavilion with its columns, balcony, banners, sign and lanterns.
     */
    private static void portes(final Canvas c, final int mid, final int px0, final int px1, final int yg, final int zp, final int[] floorY, final Palette p, final long seed)
    {
        final Direction out = Direction.SOUTH;
        c.clear(mid - 1, yg + 1, zp, mid, yg + 3, zp);
        Brush.door(c, mid - 1, yg + 1, zp, out, p.door(), false);
        Brush.door(c, mid, yg + 1, zp, out, p.door(), true);
        // Stone arch over the double door
        for (int x = mid - 2; x <= mid + 1; x++)
        {
            c.set(x, yg + 3, zp, p.trim().get());
        }
        c.set(mid - 2, yg + 1, zp, p.trim().get());
        c.set(mid - 2, yg + 2, zp, p.trim().get());
        c.set(mid + 1, yg + 1, zp, p.trim().get());
        c.set(mid + 1, yg + 2, zp, p.trim().get());
        // Columns on both sides, with lanterns
        for (final int cx : new int[] {mid - 3, mid + 2})
        {
            for (int y = yg + 1; y <= yg + 5; y++)
            {
                c.set(cx, y, zp + 1, y == yg + 1 || y == yg + 5 ? p.trim().get() : p.base().get());
            }
            Brush.hangingLantern(c, cx, yg + 4, zp + 2);
            c.set(cx, yg + 5, zp + 2, Blocks.DARK_OAK_FENCE.defaultBlockState());
            c.set(cx, yg + 6, zp + 1, Blocks.STONE_BRICK_SLAB.defaultBlockState());
        }
        // Porch roof slab ties the columns to the wall, a sign beneath the balcony
        for (int x = mid - 3; x <= mid + 2; x++)
        {
            c.setIfAir(x, yg + 6, zp + 1, p.roof().slab().slab(false));
        }
        Devanture.put(c, mid - 1, yg + 3, zp + out.getStepZ(), out, "banque");
        // Banners
        Detail.accroche(c, px0 + 1, yg + 3, zp, out, Detail.BANNIERE);
        Detail.accroche(c, px1 - 1, yg + 3, zp, out, Detail.BANNIERE);
        // Balcony of the first floor, over the porch roof, and the door that leads to it
        final int by = floorY[1];
        Brush.door(c, mid - 1, by + 1, zp, out, p.door(), false);
        Brush.door(c, mid, by + 1, zp, out, p.door(), true);
        Brush.balcony(c, mid - 2, by, zp, 4, out, p, seed);
        for (int x = mid - 2; x <= mid + 1; x++)
        {
            c.set(x, by - 1, zp + 1, x == mid - 2 || x == mid + 1 ? p.trim().get() : Blocks.STONE_BRICK_STAIRS.defaultBlockState()
                                                                                       .setValue(net.minecraft.world.level.block.StairBlock.FACING, Direction.NORTH)
                                                                                       .setValue(net.minecraft.world.level.block.StairBlock.HALF,
                                                                                         net.minecraft.world.level.block.state.properties.Half.TOP));
        }
        Brush.wallLantern(c, px0 + 1, by + 1, zp, out, p);
        Brush.wallLantern(c, px1 - 1, by + 1, zp, out, p);
    }

    private static void passages(final Canvas c, final int x0, final int x1, final int zf, final int cw, final int mid, final int px0, final int px1, final int yg,
      final int[] floorY, final Palette p)
    {
        // Arches from the hall into the cross wings and the pavilion
        for (final int[] r : new int[][] {{x0 + 1, x0 + cw - 2}, {x1 - cw + 2, x1 - 1}, {mid - 2, mid + 1}})
        {
            for (int x = r[0] + 1; x <= r[1] - 1; x++)
            {
                c.clear(x, yg + 1, zf, x, yg + 4, zf);
                c.set(x, yg + 5, zf, p.timber().axis(Direction.Axis.X));
            }
        }
    }

    /**
     * The hall: floor of two stones, a void in the middle of the first floor with a gallery around it, a stair, the row of
     * wickets and the banker, shelves and tapestries on the back wall, chandeliers.
     */
    private static void hall(final Canvas c, final Site site, final int x0, final int x1, final int zb, final int zf, final int mid, final int[] floorY, final Palette p,
      final long seed)
    {
        final int yg = floorY[0];
        // Checkered floor
        for (int x = x0 + 1; x <= x1 - 1; x++)
        {
            for (int z = zb + 1; z <= zf - 1; z++)
            {
                c.set(x, yg, z, (x + z) % 2 == 0 ? Blocks.QUARTZ_BLOCK.defaultBlockState() : Blocks.POLISHED_ANDESITE.defaultBlockState());
            }
        }
        // Void in the first-floor floor, with a rail round it
        final int vx0 = x0 + 6;
        final int vx1 = x1 - 6;
        final int vz0 = zb + 3;
        final int vz1 = zf - 3;
        c.clear(vx0, floorY[1], vz0, vx1, floorY[1], vz1);
        for (int x = vx0 - 1; x <= vx1 + 1; x++)
        {
            for (int z = vz0 - 1; z <= vz1 + 1; z++)
            {
                if (x < vx0 || x > vx1 || z < vz0 || z > vz1)
                {
                    final boolean edge = x == vx0 - 1 || x == vx1 + 1 || z == vz0 - 1 || z == vz1 + 1;
                    final boolean flight = x == x0 + 1 && z >= zb + 2 && z <= zb + 8;
                    if (edge && !flight && x > x0 && x < x1 && z > zb && z < zf)
                    {
                        c.set(x, floorY[1] + 1, z, p.fence().get());
                    }
                }
            }
        }
        // Chandeliers from the ceiling of the hall
        for (final int lx : new int[] {mid - 4, mid + 3})
        {
            Detail.lustre(c, lx, floorY[2], (vz0 + vz1) / 2, 4);
        }
        Detail.lustre(c, mid - 1, floorY[2], (vz0 + vz1) / 2 - 2, 3);
        // Stairs up to the gallery (west wall) and up to the top floor (east wall)
        final Mat stairs = Mat.of(Blocks.DARK_OAK_STAIRS);
        Brush.flight(c, x0 + 1, zb + 2, floorY[0], floorY[1], Direction.SOUTH, stairs);
        Brush.flight(c, x1 - 1, zf - 2, floorY[1], floorY[2], Direction.NORTH, stairs);
        // Row of wickets: posts, grilles, an open counter in each cell; the banker stands behind the middle one
        final int cells = Math.max(2, (x1 - x0 - 8) / 4);
        final int xs = mid - 2 * cells;
        final int zc = zb + 4;
        for (int i = 0; i <= cells; i++)
        {
            final int px = xs + 4 * i;
            for (int y = yg + 1; y <= yg + 5; y++)
            {
                c.set(px, y, zc, p.timber().axis(Direction.Axis.Y));
            }
            if (i < cells)
            {
                for (int y = yg + 1; y <= yg + 4; y++)
                {
                    c.set(px + 1, y, zc, Blocks.IRON_BARS.defaultBlockState());
                    c.set(px + 3, y, zc, Blocks.IRON_BARS.defaultBlockState());
                }
                c.set(px + 2, yg + 4, zc, Blocks.IRON_BARS.defaultBlockState());
                c.set(px + 2, yg + 5, zc, Blocks.DARK_OAK_PLANKS.defaultBlockState());
                Brush.hangingLantern(c, px + 2, yg + 4, zc + 1);
                c.set(px + 2, yg + 5, zc + 1, Blocks.DARK_OAK_TRAPDOOR.defaultBlockState());
                site.counter(px + 2, yg + 1, zc, Direction.SOUTH, "interregne:guichet_imperial");
                // Desk behind the wicket, with a candle and a chair
                c.set(px + 1, yg + 1, zc - 1, Blocks.DARK_OAK_SLAB.defaultBlockState());
                c.set(px + 3, yg + 1, zc - 1, Blocks.DARK_OAK_SLAB.defaultBlockState());
                Detail.chaise(c, px + 2, yg + 1, zc - 2, Direction.SOUTH);
            }
        }
        for (int x = xs; x <= xs + 4 * cells; x++)
        {
            c.setIfAir(x, yg + 5, zc, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        }
        final int bankerCell = cells / 2;
        site.vendor(xs + 4 * bankerCell + 2, yg + 1, zc - 1, Direction.SOUTH, "banquier");
        c.set(xs + 4 * bankerCell + 2, yg + 1, zc - 2, Blocks.AIR.defaultBlockState());
        // Clients in front of the wickets, and a guard by the vault
        for (int i = 0; i < cells; i++)
        {
            if (i != bankerCell)
            {
                Spots.figurant(site, xs + 4 * i + 2, yg + 1, zc + 3, Direction.NORTH, i % 2 == 0 ? "bourgeois" : "passante", "guichet" + i);
            }
        }
        Spots.figurant(site, mid + 5, yg + 1, zc + 3, Direction.NORTH, "garde_imperial", "coffre");
        // Back wall: shelves of ledgers, banners, the grille onto the vault
        for (int x = x0 + 2; x <= x1 - 2; x++)
        {
            if (Math.abs(x - mid + 0.5) <= 3.5)
            {
                continue;
            }
            if (x > xs - 1 + 4 * cells + 2 || x < xs - 1)
            {
                continue;
            }
            Detail.bibliotheque(c, x, yg + 1, zb + 1, 3);
            if (x % 3 == 0)
            {
                Brush.hangingLantern(c, x, yg + 5, zb + 1);
            }
        }
        // Grille onto the vault, with its iron door at the centre
        for (int x = mid - 3; x <= mid + 2; x++)
        {
            for (int y = yg + 1; y <= yg + 4; y++)
            {
                c.set(x, y, zb, Blocks.IRON_BARS.defaultBlockState());
                c.clear(x, y, zb + 1, x, y, zb + 1);
            }
            c.set(x, yg + 5, zb, p.trim().get());
        }
        c.set(mid - 1, yg + 1, zb, Blocks.AIR.defaultBlockState());
        Brush.door(c, mid - 1, yg + 1, zb, Direction.SOUTH, Mat.of(Blocks.IRON_DOOR), false);
        c.set(mid - 1, yg + 3, zb, Blocks.IRON_BARS.defaultBlockState());
        c.set(mid, yg + 1, zb, Blocks.IRON_BARS.defaultBlockState());
        // Hangings and a red carpet from the door to the wickets
        Detail.tapis(c, mid - 1, zc + 1, mid, zf - 1, yg + 1, Blocks.RED_CARPET);
        for (final int bx : new int[] {x0 + 6, x1 - 6})
        {
            Detail.accroche(c, bx, yg + 3, zf, Direction.NORTH, Detail.BANNIERE);
        }
        // Waiting benches facing the wickets, a pot of azalea in each corner
        for (final int bz : new int[] {zf - 4, zf - 6})
        {
            for (final int bx : new int[] {mid - 7, mid - 6, mid - 5, mid + 4, mid + 5, mid + 6})
            {
                Detail.chaise(c, bx, yg + 1, bz, Direction.NORTH);
            }
        }
        for (final int px : new int[] {x0 + 1, x1 - 1})
        {
            c.setIfAir(px, yg + 1, zb + 1, Blocks.POTTED_FLOWERING_AZALEA.defaultBlockState());
        }
        // Benches along the front, plants by the door
        for (final int bx : new int[] {x0 + 3, x1 - 3})
        {
            c.setIfAir(bx, yg + 1, zf - 1, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, Direction.NORTH));
            c.setIfAir(bx, yg + 2, zf - 1, Brush.pottedFlower(seed, bx, yg, zf));
        }
    }

    /**
     * The vault behind the grille: a floor of dark stone, tidy piles of gold and chests, a lantern; the upper storey keeps archives.
     */
    private static void coffreFort(final Canvas c, final int vx0, final int vx1, final int zb, final int mid, final int yg, final long seed)
    {
        for (int x = vx0 + 1; x <= vx1 - 1; x++)
        {
            for (int z = 3; z <= zb - 1; z++)
            {
                c.set(x, yg, z, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
            }
        }
        // The row at the back: stacks of gold blocks, three high, then ingots' block alternation
        for (int x = mid - 4; x <= mid + 3; x++)
        {
            final int h = 1 + (int) (Brush.noise(seed, x, yg, 3) * 3);
            for (int y = 1; y <= h; y++)
            {
                c.set(x, yg + y, 3, Blocks.GOLD_BLOCK.defaultBlockState());
            }
            if (x % 2 == 0)
            {
                c.set(x, yg + 1, 4, Blocks.GOLD_BLOCK.defaultBlockState());
                c.setIfAir(x, yg + 2, 4, Blocks.RAW_GOLD_BLOCK.defaultBlockState());
            }
        }
        c.set(vx0 + 1, yg + 1, 4, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.EAST));
        c.set(vx0 + 1, yg + 1, 5, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.EAST));
        c.set(vx1 - 1, yg + 1, 4, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.WEST));
        c.set(vx1 - 1, yg + 1, 5, Blocks.BARREL.defaultBlockState());
        c.set(vx1 - 1, yg + 2, 5, Blocks.GOLD_BLOCK.defaultBlockState());
        Brush.hangingLantern(c, mid, yg + 5, 4);
        c.set(mid, yg + 6, 4, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
        for (final int lx : new int[] {mid - 3, mid + 2})
        {
            c.setIfAir(lx, yg + 1, zb - 1, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
        }
        c.clear(mid - 3, yg + 5, 3, mid + 2, yg + 5, 3);
        c.fill(vx0 + 1, yg + 6, 3, vx1 - 1, yg + 6, zb - 1, Blocks.DARK_OAK_PLANKS.defaultBlockState());
    }

    /**
     * Furniture of the upper floors: offices on the first, a council room on the top one.
     */
    private static void etages(final Canvas c, final int x0, final int x1, final int zb, final int zf, final int cw, final int[] floorY, final int mid, final int vaultEnd,
      final long seed)
    {
        // First floor, gallery sides: desks and shelves against the outer walls
        final int y1 = floorY[1] + 1;
        for (int x = x0 + 2; x <= x1 - 2; x += 3)
        {
            if (x > x0 + 5 && x < x1 - 5)
            {
                continue;
            }
            Detail.table(c, x, y1, zb + 2, 2, Direction.EAST, true);
            Detail.chaise(c, x, y1, zb + 1, Direction.SOUTH);
        }
        for (int z = zb + 2; z < zf - 2; z += 2)
        {
            Detail.bibliotheque(c, x1 - 1, y1, z, 2);
        }
        Detail.tapis(c, x0 + 3, zf - 2, x1 - 3, zf - 2, y1, Blocks.BLUE_CARPET);
        // Top floor: the council table
        final int y2 = floorY[2] + 1;
        final int len = (x1 - x0) / 2;
        Detail.table(c, mid - len / 2, y2, (zb + zf) / 2, len, Direction.EAST, true);
        for (int i = 0; i < len; i += 2)
        {
            Detail.chaise(c, mid - len / 2 + i, y2, (zb + zf) / 2 - 1, Direction.SOUTH);
            Detail.chaise(c, mid - len / 2 + i, y2, (zb + zf) / 2 + 1, Direction.NORTH);
        }
        Detail.tapis(c, mid - len / 2 - 1, (zb + zf) / 2 - 2, mid + len / 2, (zb + zf) / 2 + 2, y2, Blocks.RED_CARPET);
        for (int z = zb + 1; z < zf; z += 3)
        {
            Detail.bibliotheque(c, x0 + 1, y2, z, 3);
            Detail.bibliotheque(c, x1 - 1, y2, z, 3);
        }
        Detail.lustre(c, mid, floorY[3], (zb + zf) / 2, 3);
        // The cross wings: a bed, a desk, a bookcase and a lantern on each floor, the pavilion a little sitting room, the vault wing the archives
        for (int i = 1; i <= 2; i++)
        {
            final int y = floorY[i] + 1;
            for (final boolean west : new boolean[] {true, false})
            {
                final int xa = west ? x0 + 1 : x1 - 1;
                final int step = west ? 1 : -1;
                Detail.lit(c, xa + step, y, zf + 3, Direction.NORTH, i == 1 ? Blocks.BLUE_BED : Blocks.RED_BED);
                Detail.bibliotheque(c, xa + 4 * step, y, zf + 1, 2);
                Detail.table(c, xa + 2 * step, y, zf + 1, 1, Direction.EAST, true);
                Detail.chaise(c, xa + 3 * step, y, zf + 1, west ? Direction.WEST : Direction.EAST);
                Brush.hangingLantern(c, xa + 2 * step, floorY[i + 1] - 1, zf + 2);
            }
            // The pavilion's sitting room, leaving the balcony doors free
            if (i == 1)
            {
                Detail.tapis(c, mid - 2, zf + 1, mid + 1, zf + 3, y, Blocks.RED_CARPET);
                c.setIfAir(mid - 3, y, zf + 1, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, Direction.EAST));
                c.setIfAir(mid - 3, y, zf + 2, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, Direction.EAST));
                c.setIfAir(mid + 2, y, zf + 1, Blocks.POTTED_FLOWERING_AZALEA.defaultBlockState());
                Brush.hangingLantern(c, mid, floorY[2] - 1, zf + 2);
            }
        }
        // The archives over the vault, reached from the gallery by an arch in the back wall
        final int ay = floorY[1] + 1;
        for (int x = 8; x <= vaultEnd; x += 2)
        {
            Detail.bibliotheque(c, x, ay, 3, 3);
            Detail.bibliotheque(c, x, ay, zb - 1, 3);
        }
        Detail.table(c, mid - 2, ay, 5, 4, Direction.EAST, true);
        Detail.chaise(c, mid - 1, ay, 4, Direction.SOUTH);
        Detail.chaise(c, mid + 1, ay, 6, Direction.NORTH);
        c.clear(mid - 1, floorY[1] + 1, zb, mid, floorY[1] + 3, zb);
        for (int x = mid - 1; x <= mid; x++)
        {
            c.set(x, floorY[1] + 4, zb, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        }
        Brush.hangingLantern(c, mid, floorY[2] - 1, 5);
    }
}
