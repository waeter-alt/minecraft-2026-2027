package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;

import java.util.List;

/**
 * The Imperial Bank (n° 8, concept 1): a caricatural Roman temple, white and austere. A podium three blocks high with steps
 * across the whole front, six round columns ten blocks high in a portico before a blind cella of marble, a thick
 * entablature with gilded fillets, and a low pediment (five blocks high) whose centre carries the giant gold coin, the
 * bank's sign. No window on the front, no chimney, no awning.
 * <p>
 * The only door is a great bronze door (5 × 7) at the back of the portico, at the top of the steps: its fixed leaves
 * ({@code vantail_bronze}) fill the bay, a wicket of two leaves opens at its foot (conception B2b §7.1). Inside, one tall
 * hall: the row of wickets with the banker behind, benches for the waiting clients, and behind a grille the vault with its
 * gold.
 * <p>
 * Frame: facing south; the plot's front row is the bottom step.
 */
public final class Banque implements CiteStructure
{
    public static final String ID = "banque";

    private static final String VANTAIL = "vantail_bronze";
    private static final String PIECE   = "piece_or_geante";
    /** Height of the columns (shaft and capital), of the bay, of the pediment at its centre. */
    private static final int COLONNE = 10;
    private static final int BAIE_H  = 7;
    private static final int FRONTON = 5;

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("28x26", 28, 26, 8), new Sample("32x28", 32, 28, 9));
    }

    @Override
    public Baie baie()
    {
        return new Baie(5, BAIE_H);
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final int w = site.width();
        final int d = site.depth();
        final int yg = site.y();
        final long seed = site.seed();

        // Everything is symmetric about the plot's middle; the wicket's two leaves sit on either side of it
        final double cm = (w - 1) / 2.0;
        final int ax = (w - 1) / 2;
        final int[] declared = site.porteBatiment();
        final int zD = declared != null ? declared[1] : d - 5;
        if (declared != null && Math.abs(declared[0] - ax) > 1 && Math.abs(declared[0] - ax - 1) > 1)
        {
            InterregneMod.LOGGER.warn("Cité : porte de la banque déclarée en x {} loin du milieu de la façade ({})", declared[0], ax);
        }

        // The podium stands three blocks over the street in front, the steps climb to it from the plot's edge. One step per
        // block of rise, the last one flush with the podium's top, so nobody has to jump onto it; and no higher than the
        // rows between the plot's edge and the columns, which stand at least one row before the door, can climb.
        final int gOut = site.ground(ax, d);
        final int yf = Math.min(Math.min(gOut + 4, Math.max(yg + 1, gOut + 3)), gOut + Math.max(1, d - 2 - zD));
        final int steps = Math.max(0, yf - gOut);
        final int zCol = d - 1 - steps;
        final int sill = yf + 1;
        final int xa = 1;
        final int xb = w - 2;
        final int zBack = 2;

        ground(c, site, w, d, yg, xa, xb, zBack, zCol, seed);
        podium(c, site, xa, xb, zBack, zCol, d, yg, yf, gOut, steps);

        // The cella: blind marble walls, the hall inside
        final int x0 = (int) Math.floor(cm - 10.5);
        final int x1 = (int) Math.ceil(cm + 10.5);
        final int zb = zBack + 1;
        c.fill(x0, yf + 1, zb, x1, yf + COLONNE, zD, Detail.MARBRE.get());
        c.clear(x0 + 1, yf + 1, zb + 1, x1 - 1, yf + COLONNE, zD - 1);
        for (int x = x0; x <= x1; x++)
        {
            for (final int z : new int[] {zb, zD})
            {
                // A plinth and a cornice of dressed stone round the cella
                c.set(x, yf + 1, z, Palettes.PIERRE.get());
            }
        }

        // Six columns on the podium's edge, the portico between them and the cella
        final double[] spans = {3.5, cm - xa - 1 >= 11 ? (3.5 + cm - xa - 1) / 2 : 7.5, cm - xa - 1};
        for (final double k : spans)
        {
            for (final int x : new int[] {(int) Math.floor(cm - k), (int) Math.ceil(cm + k)})
            {
                for (int y = yf + 1; y < yf + COLONNE; y++)
                {
                    c.set(x, y, zCol, Detail.COLONNE_FUT.facing(Direction.SOUTH));
                }
                c.set(x, yf + COLONNE, zCol, Detail.COLONNE_CHAPITEAU.facing(Direction.SOUTH));
            }
        }

        // Entablature over the cella and the portico, gilded fillets on its front and sides
        final int zFront = Math.min(d - 2, zCol + 1);
        final int yE = yf + COLONNE + 1;
        c.fill(xa, yE, zBack, xb, yE + 1, zFront, Detail.MARBRE.get());
        for (int x = xa; x <= xb; x++)
        {
            c.set(x, yE + 1, zFront, Detail.CADRE_DORE.axis(Direction.Axis.X));
        }
        for (int z = zBack; z <= zFront; z++)
        {
            c.set(xa, yE + 1, z, Detail.CADRE_DORE.axis(Direction.Axis.Z));
            c.set(xb, yE + 1, z, Detail.CADRE_DORE.axis(Direction.Axis.Z));
        }
        couverture(c, xa, xb, zBack, zFront, yE + 2, cm);

        // The sign: the giant gold coin in the middle of the pediment, its foot on the gilded fillet
        Geant.put(c, PIECE, ax, yE + 1, zFront + 1, Direction.SOUTH);

        // The great bronze door at the back of the portico: fixed leaves in the bay, a wicket of two leaves at its foot
        c.clear(ax - 2, sill, zD, ax + 2, sill + BAIE_H - 1, zD);
        Geant.put(c, VANTAIL, ax, sill, zD, Direction.SOUTH);
        Brush.doubleDoor(c, ax, sill, zD, Direction.SOUTH, Palettes.PORTE_SOMBRE);
        Devanture.put(c, ax, sill + BAIE_H, zD + 1, Direction.SOUTH, "banque");
        // Two lanterns hung from the entablature light the door at night
        for (final int lx : new int[] {ax - 4, ax + 5})
        {
            // Not over a capital, when the columns stand right against the door's wall
            if (c.isAir(lx, yE - 1, zD + 1))
            {
                Brush.hangingLantern(c, lx, yE - 1, zD + 1);
            }
        }

        hall(c, site, x0, x1, zb, zD, ax, yf, seed);
    }

    /**
     * The plot round the podium: grass and a low hedge at the back and the sides, paving on the front row's corners.
     */
    private static void ground(final Canvas c, final Site site, final int w, final int d, final int yg, final int xa, final int xb, final int zBack,
      final int zCol, final long seed)
    {
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                for (int y = Math.min(site.ground(x, z), yg - 1); y < yg; y++)
                {
                    c.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
                c.set(x, yg, z, Blocks.GRASS_BLOCK.defaultBlockState());
                c.clear(x, yg + 1, z, x, yg + 4, z);
            }
        }
        for (int x = 0; x < w; x++)
        {
            if (x < xa || x > xb)
            {
                continue;
            }
            c.set(x, yg + 1, 0, Palettes.HAIE.get());
        }
        for (int z = 0; z < zCol; z++)
        {
            c.set(0, yg + 1, z, Palettes.HAIE.get());
            c.set(w - 1, yg + 1, z, Palettes.HAIE.get());
        }
        for (int z = zCol; z < d; z++)
        {
            for (final int x : new int[] {0, w - 1})
            {
                c.set(x, yg, z, Palettes.PAVE.get());
            }
        }
    }

    /**
     * The podium: stone sides, a marble top at {@code yf}; the steps across the whole front, from the street's level at the
     * plot's edge up to the top.
     */
    private static void podium(final Canvas c, final Site site, final int xa, final int xb, final int zBack, final int zCol, final int d, final int yg,
      final int yf, final int gOut, final int steps)
    {
        for (int x = xa; x <= xb; x++)
        {
            for (int z = zBack; z <= zCol; z++)
            {
                for (int y = Math.min(site.ground(x, z), yg - 1); y < yf; y++)
                {
                    c.set(x, y, z, (x == xa || x == xb || z == zBack || z == zCol) && y > yg - 1 ? Palettes.PIERRE.get() : Palettes.PIERRE_USEE.get());
                }
                c.set(x, yf, z, (x + z) % 2 == 0 ? Detail.MARBRE.get() : Palettes.PIERRE.get());
                c.clear(x, yf + 1, z, x, yf + 3, z);
            }
            for (int k = 0; k < steps; k++)
            {
                final int z = d - 1 - k;
                final int top = gOut + 1 + k;
                for (int y = Math.min(site.ground(x, z), top - 1); y < top; y++)
                {
                    c.set(x, y, z, Palettes.PIERRE.get());
                }
                c.set(x, top, z, Detail.DALLE_COUVERTURE.stairs().stairs(Direction.NORTH, false));
                c.clear(x, top + 1, z, x, yf + 3, z);
            }
        }
    }

    /**
     * The nearly flat roof of stone slabs: two slopes from the eaves (west and east) to a ridge over the middle, five blocks
     * high at the centre, so that its front is the triangular pediment. Each step of a slope is a stair climbing toward the
     * ridge; the mass under it is solid.
     */
    private static void couverture(final Canvas c, final int xa, final int xb, final int z0, final int z1, final int yBase, final double cm)
    {
        final double half = cm - xa;
        for (int x = xa; x <= xb; x++)
        {
            final int h = hauteur(x, cm, half);
            final boolean west = x < cm;
            final int lower = x == xa || x == xb ? 0 : hauteur(west ? x - 1 : x + 1, cm, half);
            // The ridge's own columns (the middle pair on an even width) are capped flat, not sloped toward each other
            final boolean ridge = west ? x + 1 > cm : x - 1 < cm;
            for (int z = z0; z <= z1; z++)
            {
                for (int y = yBase; y < yBase + h - 1; y++)
                {
                    c.set(x, y, z, Detail.DALLE_COUVERTURE.full().get());
                }
                final int t = yBase + h - 1;
                if (lower < h && !ridge)
                {
                    c.set(x, t, z, Detail.DALLE_COUVERTURE.stairs().stairs(west ? Direction.EAST : Direction.WEST, false));
                    c.roof(x, t, z);
                }
                else
                {
                    c.set(x, t, z, Detail.DALLE_COUVERTURE.full().get());
                }
            }
        }
    }

    /** Height of the roof's column x: {@link #FRONTON} at the middle, one at the eaves. */
    private static int hauteur(final int x, final double cm, final double half)
    {
        final double dist = Math.abs(x - cm);
        return 1 + (int) Math.floor((FRONTON - 1 + 0.999) * Math.max(0, half - dist) / Math.max(1, half - 0.5));
    }

    /**
     * The hall: a floor of marble and stone, the row of wickets with the banker behind the middle one, benches for the
     * waiting clients, a red carpet from the door, chandeliers from the high ceiling, the big banners on the front wall; at
     * the back, behind a grille and its iron door, the vault with its gold.
     */
    private static void hall(final Canvas c, final Site site, final int x0, final int x1, final int zb, final int zD, final int ax, final int yf, final long seed)
    {
        final int yg = yf;
        final int ceil = yf + COLONNE + 1;
        for (int x = x0 + 1; x <= x1 - 1; x++)
        {
            for (int z = zb + 1; z <= zD - 1; z++)
            {
                c.set(x, yg, z, (x + z) % 2 == 0 ? Detail.MARBRE.get() : Palettes.PIERRE.get());
            }
        }
        // The vault at the back, behind a grille with its iron door
        final int zG = zb + 5;
        coffreFort(c, x0, x1, zb, zG, ax, yg, seed);
        for (int x = x0 + 1; x <= x1 - 1; x++)
        {
            for (int y = yg + 1; y <= yg + 4; y++)
            {
                c.set(x, y, zG, Blocks.IRON_BARS.defaultBlockState());
            }
            c.set(x, yg + 5, zG, Detail.MARBRE.get());
        }
        c.fill(x0 + 1, yg + 6, zG, x1 - 1, ceil - 1, zG, Detail.MARBRE.get());
        c.clear(ax, yg + 1, zG, ax, yg + 2, zG);
        Brush.door(c, ax, yg + 1, zG, Direction.SOUTH, Mat.of(Blocks.IRON_DOOR), false);

        // Row of wickets: posts, grilles, an open counter in each cell; the banker stands behind the middle one
        final int cells = Math.max(3, (x1 - x0 - 8) / 4);
        final int xs = ax - 2 * cells + 1;
        final int zc = zG + 4;
        for (int i = 0; i <= cells; i++)
        {
            final int px = xs + 4 * i;
            for (int y = yg + 1; y <= yg + 5; y++)
            {
                c.set(px, y, zc, Detail.POUTRE_LAITON.axis(Direction.Axis.Y));
            }
            if (i < cells)
            {
                for (int y = yg + 1; y <= yg + 4; y++)
                {
                    c.set(px + 1, y, zc, Blocks.IRON_BARS.defaultBlockState());
                    c.set(px + 3, y, zc, Blocks.IRON_BARS.defaultBlockState());
                }
                c.set(px + 2, yg + 4, zc, Blocks.IRON_BARS.defaultBlockState());
                c.set(px + 2, yg + 5, zc, Detail.MARBRE.get());
                site.counter(px + 2, yg + 1, zc, Direction.SOUTH, "interregne:guichet_imperial");
                c.set(px + 1, yg + 1, zc - 1, Blocks.DARK_OAK_SLAB.defaultBlockState());
                c.set(px + 3, yg + 1, zc - 1, Blocks.DARK_OAK_SLAB.defaultBlockState());
                Detail.chaise(c, px + 2, yg + 1, zc - 2, Direction.SOUTH);
            }
        }
        for (int x = xs; x <= xs + 4 * cells; x++)
        {
            c.setIfAir(x, yg + 5, zc, Detail.MARBRE.get());
        }
        final int bankerCell = cells / 2;
        site.vendor(xs + 4 * bankerCell + 2, yg + 1, zc - 1, Direction.SOUTH, "banquier");
        c.set(xs + 4 * bankerCell + 2, yg + 1, zc - 2, Blocks.AIR.defaultBlockState());
        for (int i = 0; i < cells; i++)
        {
            if (i != bankerCell)
            {
                Spots.figurant(site, xs + 4 * i + 2, yg + 1, zc + 3, Direction.NORTH, i % 2 == 0 ? "bourgeois" : "passante", "guichet" + i);
            }
        }
        Spots.figurant(site, x1 - 3, yg + 1, zG + 2, Direction.NORTH, "garde_imperial", "coffre");
        // Ledgers along the walls between the grille and the wickets
        for (int z = zG + 1; z < zc; z++)
        {
            Detail.bibliotheque(c, x0 + 1, yg + 1, z, 3);
            Detail.bibliotheque(c, x1 - 1, yg + 1, z, 3);
        }
        // A red carpet from the door to the wickets, benches either side facing them
        // (stopping short of the door: a carpet right behind it would leave no room to stand)
        Detail.tapis(c, ax, zc + 1, ax + 1, zD - 2, yg + 1, Blocks.RED_CARPET);
        for (int bz = zc + 4; bz < zD - 2; bz += 2)
        {
            for (final int bx : new int[] {ax - 6, ax - 5, ax - 4, ax + 5, ax + 6, ax + 7})
            {
                if (bx > x0 + 1 && bx < x1 - 1)
                {
                    c.set(bx, yg + 1, bz, Detail.BANC.facing(Direction.NORTH));
                }
            }
        }
        for (final int px : new int[] {x0 + 1, x1 - 1})
        {
            c.setIfAir(px, yg + 1, zD - 1, Blocks.POTTED_FLOWERING_AZALEA.defaultBlockState());
        }
        // Chandeliers from the high ceiling, lanterns over the wickets
        for (final int lx : new int[] {ax - 5, ax + 6})
        {
            Detail.lustre(c, lx, ceil, (zc + zD) / 2, 4);
        }
        Detail.lustre(c, ax, ceil, zc + 2, 3);
        for (int i = 0; i < cells; i++)
        {
            Brush.hangingLantern(c, xs + 4 * i + 2, yg + 4, zc + 1);
            c.set(xs + 4 * i + 2, yg + 5, zc + 1, Detail.MARBRE.get());
        }
        // The imperial banners in cloth on the inner face of the front wall, either side of the door, from under the ceiling
        // (Duncan's point 21: the 2 × 3 ones read as small on a wall eleven high)
        for (final int bx : new int[] {x0 + 5, x1 - 5})
        {
            Detail.banniereMurale(c, bx, zD, Direction.NORTH, yg + 10, ceil - 1, yg + 6);
        }
    }

    /**
     * The vault: a floor of dark stone, tidy stacks of gold and chests, a lantern.
     */
    private static void coffreFort(final Canvas c, final int x0, final int x1, final int zb, final int zG, final int ax, final int yg, final long seed)
    {
        for (int x = x0 + 1; x <= x1 - 1; x++)
        {
            for (int z = zb + 1; z < zG; z++)
            {
                c.set(x, yg, z, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
            }
        }
        for (int x = ax - 4; x <= ax + 5; x++)
        {
            final int h = 1 + (int) (Brush.noise(seed, x, yg, zb) * 3);
            for (int y = 1; y <= h; y++)
            {
                c.set(x, yg + y, zb + 1, Blocks.GOLD_BLOCK.defaultBlockState());
            }
            if (x % 2 == 0)
            {
                c.set(x, yg + 1, zb + 2, Blocks.GOLD_BLOCK.defaultBlockState());
                c.setIfAir(x, yg + 2, zb + 2, Blocks.RAW_GOLD_BLOCK.defaultBlockState());
            }
        }
        c.set(x0 + 1, yg + 1, zb + 2, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST));
        c.set(x0 + 1, yg + 1, zb + 3, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST));
        c.set(x1 - 1, yg + 1, zb + 2, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.WEST));
        c.set(x1 - 1, yg + 1, zb + 3, Blocks.BARREL.defaultBlockState());
        // A low ceiling over the vault, solid up to the hall's ceiling (no dark closed void over it), lanterns under it
        c.fill(x0 + 1, yg + 6, zb + 1, x1 - 1, yg + COLONNE, zG - 1, Detail.MARBRE.get());
        Brush.hangingLantern(c, ax, yg + 5, zb + 3);
        Brush.hangingLantern(c, x0 + 3, yg + 5, zb + 3);
        Brush.hangingLantern(c, x1 - 3, yg + 5, zb + 3);
    }
}
