package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.cite.build.Auvent;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.List;

/**
 * The Auction House (n° 9, concept 2): a deep market hall open on the square. A solid back wall and side walls of midnight
 * blue plaster, a front wide open between four timber pillars under a brass beam, a great slate roof with two slopes whose
 * gable faces the square, its framing bare under the eaves. In the open gable, under the ridge and over the arch, hangs the
 * giant purse full of gold, held by chains from the ridge; a small clock lantern stands on the ridge.
 * <p>
 * The way in is the whole open front (no door: {@link #entreeOuverte()}), the auctioneer's counter in view from the square.
 * Inside: the podium of the sales at the back, benches for the bidders, stalls and mannequins showing the lots, lanterns
 * hung from the tie beams. Outside: stalls under striped awnings in the front yard, a loading yard behind.
 * <p>
 * Frame: facing south, the hall's axis on the plot's declared entrance.
 */
public final class HotelDesVentes implements CiteStructure
{
    public static final String ID = "hotel_des_ventes";

    private static final String BOURSE = "bourse_geante";
    /** Height of the pillars: the arch is open from the floor to the beam on top of them. */
    private static final int PILIER = 7;
    private static final String[] COULEURS = {"rouge", "bleu", "vert"};

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("34x31", 34, 31, 21), new Sample("31x30", 31, 30, 22));
    }

    @Override
    public boolean entreeOuverte()
    {
        return true;
    }

    @Override
    public Baie baie()
    {
        return new Baie(7, PILIER);
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final int w = site.width();
        final int d = site.depth();
        final int yg = site.y();
        final long seed = site.seed();
        final int dm = site.porteDeclaree() ? site.porteDeclareeX() : w / 2;
        final Palette p = Palettes.COLOMBAGES.withPlaster(Detail.CREPI_BLEU_NUIT).withRoof(Palettes.ARDOISE).withShutter(Palettes.VOLET_BLEU);

        final int half = Math.min(13, Math.min(dm - 2, w - 3 - dm));
        final int x0 = dm - half;
        final int x1 = dm + half;
        final int zb = 3;
        final int zf = d - 9;
        final int yBeam = yg + PILIER + 1;
        final int yBase = yBeam + 1;

        final int ramp = cour(c, site, w, d, yg, dm, zb, zf, seed);
        halle(c, x0, x1, zb, zf, dm, yg, yBeam, p, seed);
        final int ridge = toit(c, x0, x1, zb, zf, dm, yBase, half, p);
        pignonArriere(c, x0, x1, zb, dm, yg, yBase, half, p);

        // The sign: the giant purse hung under the ridge in the open gable, over the arch, three chains to the ridge
        final int top = ridge - 5;
        Geant.put(c, BOURSE, dm, top, zf - 2, Direction.SOUTH);
        for (int x = dm - 1; x <= dm + 1; x++)
        {
            for (int y = top + 1; y <= ridge - 2; y++)
            {
                c.setIfAir(x, y, zf - 2, Blocks.CHAIN.defaultBlockState());
            }
        }
        lanternon(c, dm, zf, ridge);
        // The name sign on the brass beam over the arch (x dm-5…dm+4: the piece's anchor is right of its middle), the
        // emblem beside it at dm+6, one empty column between them, the beam behind it; above the beam the gable is open
        Geant.put(c, "enseigne_hotel_ventes", dm - 1, yBeam, zf + 1, Direction.SOUTH);
        Devanture.put(c, dm + 6, yBase, zf + 1, Direction.SOUTH, "hotel_des_ventes");

        interieur(c, site, x0, x1, zb, zf, dm, yg, yBase, seed);
        arriere(c, site, w, zb, yg, dm, seed);
        etals(c, w, d, zf, dm, yg, ramp, seed);
    }

    /**
     * Ground: grass behind the hall, paving everywhere else; the steps down to a lower street; bollards on the front edge,
     * lamps and benches on the yard, a hedge along the sides. Returns the rows the steps take.
     */
    private static int cour(final Canvas c, final Site site, final int w, final int d, final int yg, final int dm, final int zb, final int zf, final long seed)
    {
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                for (int y = Math.min(site.ground(x, z), yg - 1); y < yg; y++)
                {
                    c.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
                final double n = Brush.noise(seed + 3, x, yg, z);
                final boolean paved = z >= zb;
                c.set(x, yg, z, paved ? (n < 0.5 ? Palettes.PAVE.get() : n < 0.8 ? Detail.PAVE_B.get() : Detail.PAVE_PLACE.get()) : Blocks.GRASS_BLOCK.defaultBlockState());
                c.clear(x, yg + 1, z, x, yg + 5, z);
                if (!paved && n < 0.2)
                {
                    c.set(x, yg + 1, z, Brush.flower(seed, x, yg, z));
                }
            }
        }
        final int ramp = Detail.descente(c, site, yg, seed);
        if (ramp == 0)
        {
            for (int x = 0; x < w; x += 5)
            {
                if (Math.abs(x - dm) > 4)
                {
                    c.set(x, yg + 1, d - 1, Detail.BORNE.get());
                }
            }
        }
        for (final int lx : new int[] {dm - 7, dm + 7})
        {
            Detail.lampadaire(c, lx, yg + 1, zf + 2);
        }
        for (int z = 1; z < zf; z++)
        {
            c.set(0, yg + 1, z, Palettes.HAIE.get());
            c.set(w - 1, yg + 1, z, Palettes.HAIE.get());
        }
        return ramp;
    }

    /**
     * The hall's walls: a solid back wall and side walls of midnight blue plaster on a stone footing, with windows on the
     * sides; on the front, four timber pillars under a brass beam, the arch open between them; tie beams across the hall.
     */
    private static void halle(final Canvas c, final int x0, final int x1, final int zb, final int zf, final int dm, final int yg, final int yBeam,
      final Palette p, final long seed)
    {
        c.fill(x0, yg, zb, x1, yg, zf, Palettes.PIERRE.get());
        for (int z = zb; z < zf; z++)
        {
            for (final int x : new int[] {x0, x1})
            {
                c.set(x, yg + 1, z, Palettes.PIERRE.get());
                for (int y = yg + 2; y <= yBeam + 1; y++)
                {
                    c.set(x, y, z, Detail.CREPI_BLEU_NUIT.get());
                }
            }
        }
        for (int x = x0; x <= x1; x++)
        {
            c.set(x, yg + 1, zb, Palettes.PIERRE.get());
            for (int y = yg + 2; y <= yBeam; y++)
            {
                c.set(x, y, zb, Detail.CREPI_BLEU_NUIT.get());
            }
        }
        for (int z = zb + 3; z < zf - 3; z += 5)
        {
            Brush.window(c, x0, yg + 3, z, 2, 3, Direction.WEST, p, true, false);
            Brush.window(c, x1, yg + 3, z, 2, 3, Direction.EAST, p, true, false);
        }
        // The open front: pillars, the brass beam on them, the tie beam over it
        for (final int x : new int[] {x0, dm - 4, dm + 4, x1})
        {
            c.set(x, yg, zf, Palettes.PIERRE.get());
            for (int y = yg + 1; y < yBeam; y++)
            {
                c.set(x, y, zf, Palettes.COLOMBAGE.axis(Direction.Axis.Y));
            }
        }
        for (int x = x0; x <= x1; x++)
        {
            c.set(x, yBeam, zf, Detail.POUTRE_LAITON.axis(Direction.Axis.X));
            c.set(x, yBeam + 1, zf, Detail.POUTRE_LAITON.axis(Direction.Axis.X));
        }
        // Brackets under the beam at each inner pillar
        for (final int x : new int[] {dm - 4, dm + 4})
        {
            c.set(x - 1, yBeam - 1, zf, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST)
              .setValue(StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
            c.set(x + 1, yBeam - 1, zf, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST)
              .setValue(StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
        }
        // Tie beams across the hall, lanterns hung from them
        for (int z = zf - 5; z > zb + 1; z -= 5)
        {
            for (int x = x0 + 1; x < x1; x++)
            {
                c.set(x, yBeam + 1, z, Detail.POUTRE_LAITON.axis(Direction.Axis.X));
            }
            for (final int lx : new int[] {dm - 7, dm, dm + 7})
            {
                Brush.hangingLantern(c, lx, yBeam, z);
            }
        }
        for (final int lx : new int[] {dm - 7, dm + 7})
        {
            Brush.hangingLantern(c, lx, yBeam - 1, zf);
        }
    }

    /**
     * The great slate roof, two slopes from the side walls to a ridge on the hall's axis, its gables front and back: a
     * stair per course climbing toward the ridge, a slab cap on the ridge. The back gable is walled up to the roof; the
     * front one stays open over the arch, only its rafters bare under the slates. Returns the ridge's height.
     */
    private static int toit(final Canvas c, final int x0, final int x1, final int zb, final int zf, final int dm, final int yBase, final int half,
      final Palette p)
    {
        final Palette.Roof roof = Palettes.ARDOISE;
        for (int x = x0 - 1; x <= x1 + 1; x++)
        {
            final int t = yBase + half + 1 - Math.abs(x - dm);
            for (int z = zb - 1; z <= zf + 1; z++)
            {
                if (x == dm)
                {
                    c.set(x, t - 1, z, roof.full().get());
                    c.set(x, t, z, roof.slab().slab(false));
                }
                else
                {
                    c.set(x, t, z, roof.stairs().stairs(x < dm ? Direction.EAST : Direction.WEST, false));
                    c.roof(x, t, z);
                }
            }
            // The front rafters, bare under the slates; the back gable walled up to the roof, under the ridge block too
            // (left open there, the gable showed a slit of sky all the way down its axis)
            if (x != dm)
            {
                c.set(x, t - 1, zf, Palettes.COLOMBAGE.get());
            }
            for (int y = x < x0 || x > x1 ? t - 1 : yBase; y < (x == dm ? t - 1 : t); y++)
            {
                c.set(x, y, zb, Detail.CREPI_BLEU_NUIT.get());
            }
        }
        return yBase + half + 1;
    }

    /**
     * The back wall and its gable, seen from the loading yard and the gardens: a timber frame over the midnight blue
     * plaster (posts and a rail on the storey, posts and a collar beam in the gable), windows with shutters on the storey, a
     * round window under the ridge and the hoist beam of the loading yard, its crate hanging on a chain. Without it the
     * back was one flat blue face 27 wide and 23 high.
     */
    private static void pignonArriere(final Canvas c, final int x0, final int x1, final int zb, final int dm, final int yg, final int yBase,
      final int half, final Palette hall)
    {
        // Dark timber: the kit's colombage is pale, and over the blue it turned the whole back cream
        final Palette p = hall.withTimber(Mat.of(Blocks.STRIPPED_DARK_OAK_LOG));
        Brush.timberWall(c, x0, zb, x1, zb, yg + 2, yBase, Brush.Timber.POTEAUX, p);
        final int[] posts = Brush.posts(x1 - x0 + 1);
        for (int b = 1; b + 1 < posts.length; b += 2)
        {
            final int from = x0 + posts[b] + 1;
            final int inner = posts[b + 1] - posts[b] - 1;
            if (inner >= 2)
            {
                Brush.window(c, from + (inner - 2) / 2, yg + 4, zb, 2, 3, Direction.NORTH, p, true, false);
            }
        }
        final int collar = yBase + 5;
        final int yc = yBase + 8;
        final boolean oculus = half >= 11;
        for (int x = x0; x <= x1; x++)
        {
            final int t = yBase + half + 1 - Math.abs(x - dm);
            final int top = x == dm ? t - 2 : t - 1;
            final int off = Math.abs(x - dm);
            for (int y = yBase + 1; y <= top; y++)
            {
                final boolean post = off % 6 == 0 && (x != dm || !oculus || y < yc - 2 || y > yc + 2);
                if (post)
                {
                    c.set(x, y, zb, p.timber().axis(Direction.Axis.Y));
                }
                else if (y == collar)
                {
                    c.set(x, y, zb, p.timber().axis(Direction.Axis.X));
                }
            }
        }
        if (oculus)
        {
            // A round window: a cross of glass in a ring of timber
            for (int i = -2; i <= 2; i++)
            {
                for (int j = -2; j <= 2; j++)
                {
                    final int r = Math.abs(i) + Math.abs(j);
                    if (r <= 1 || (Math.abs(i) == 1 && Math.abs(j) == 1))
                    {
                        c.set(dm + i, yc + j, zb, r <= 1 ? p.window().get() : p.timber().get());
                    }
                    else if (r == 2)
                    {
                        c.set(dm + i, yc + j, zb, p.timber().get());
                    }
                }
            }
        }
        // The hoist of the loading yard: a beam out of the gable, a bracket under it, a crate on a chain
        final int yh = yBase + half - 2;
        c.set(dm, yh, zb - 1, p.timber().axis(Direction.Axis.Z));
        c.set(dm, yh, zb - 2, p.timber().axis(Direction.Axis.Z));
        c.set(dm, yh - 1, zb - 1, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH)
          .setValue(StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
        final int crate = yg + 6;
        for (int y = yh - 1; y > crate; y--)
        {
            c.setIfAir(dm, y, zb - 2, Blocks.CHAIN.defaultBlockState());
        }
        c.setIfAir(dm, crate, zb - 2, Detail.CAISSE_POMMES.get());
    }

    /**
     * The clock lantern on the ridge, behind the front gable: a small box of midnight blue plaster under a slate cap, the
     * clock on its front.
     */
    private static void lanternon(final Canvas c, final int dm, final int zf, final int ridge)
    {
        c.fill(dm - 1, ridge, zf - 3, dm + 1, ridge + 2, zf - 1, Detail.CREPI_BLEU_NUIT.get());
        for (int x = dm - 1; x <= dm + 1; x++)
        {
            for (int z = zf - 3; z <= zf - 1; z++)
            {
                c.set(x, ridge + 3, z, Palettes.ARDOISE.slab().slab(false));
            }
        }
        c.set(dm, ridge + 4, zf - 2, Detail.GIROUETTE.get());
        c.set(dm, ridge + 1, zf, Detail.HORLOGE_LANTERNON.facing(Direction.SOUTH));
    }

    private static void interieur(final Canvas c, final Site site, final int x0, final int x1, final int zb, final int zf, final int mid, final int yg,
      final int yBase, final long seed)
    {
        for (int x = x0 + 1; x <= x1 - 1; x++)
        {
            for (int z = zb + 1; z <= zf - 1; z++)
            {
                c.set(x, yg, z, (x + z) % 4 == 0 ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : Palettes.PLANCHER.get());
            }
        }
        // Podium at the back: two steps up, a lectern, the auctioneer's anvil
        final int py = yg + 1;
        c.fill(mid - 4, py, zb + 1, mid + 4, py, zb + 3, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        for (int x = mid - 4; x <= mid + 4; x++)
        {
            c.set(x, py, zb + 4, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        }
        c.set(mid - 1, py + 1, zb + 3, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH));
        c.set(mid, py + 1, zb + 3, Blocks.ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, Direction.NORTH));
        // The reception counter just inside the arch, in view from the square: the Empire buys and sells there
        for (int x = mid - 9; x <= mid - 4; x++)
        {
            c.set(x, yg + 1, zf - 3, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE));
            Detail.tabouret(c, x, yg + 1, zf - 2);
        }
        c.set(mid - 9, yg + 2, zf - 3, Detail.candle(3));
        c.set(mid - 4, yg + 2, zf - 3, Brush.pottedFlower(seed, mid, yg, zf));
        c.set(mid - 6, yg + 2, zf - 3, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH));
        c.set(mid - 7, yg + 2, zf - 3, Blocks.GRINDSTONE.defaultBlockState());
        site.vendor(mid - 6, yg + 1, zf - 4, Direction.SOUTH, "commissaire_priseur");
        Spots.figurant(site, mid - 3, yg + 1, zb + 10, Direction.NORTH, "bourgeois", "enchere-1");
        Spots.figurant(site, mid + 2, yg + 1, zb + 12, Direction.NORTH, "passante", "enchere-2");
        Spots.figurant(site, mid - 3, yg + 1, zb + 14, Direction.NORTH, "courtisan", "enchere-3");
        Spots.figurant(site, mid + 2, yg + 1, zb + 8, Direction.NORTH, "passant", "enchere-4");
        Spots.figurant(site, mid + 6, yg + 1, zf - 2, Direction.SOUTH, "garde_imperial", "porte");
        // The purse sign on the back wall over the podium, between two cloth imperial banners (5 wide, 9 high, hung by
        // their rod) at the scale of the wall (Duncan's point 21: the 2 × 3 ones read as small on a wall 27 wide); placed
        // only where its 5 × 10 cells are free, else the 2 × 3 one
        for (final int bx : new int[] {mid - 7, mid + 7})
        {
            Detail.banniereMurale(c, bx, zb, Direction.SOUTH, yg + 11, yg + 13, yg + 5);
        }
        Detail.accroche(c, mid, yg + 5, zb, Direction.SOUTH, Detail.ENSEIGNE_SAC);
        Detail.tapis(c, mid - 1, zb + 5, mid + 1, zf - 1, yg + 1, Blocks.RED_CARPET);
        // Benches facing the podium
        for (int z = zb + 7; z <= zf - 7; z += 2)
        {
            for (int x = mid - 8; x <= mid + 8; x++)
            {
                if (x >= mid - 2 && x <= mid + 2)
                {
                    continue;
                }
                Detail.chaise(c, x, yg + 1, z, Direction.NORTH);
            }
        }
        // Side walls: stalls of lots, mannequins, crates
        for (int z = zb + 2; z <= zf - 4; z += 3)
        {
            c.set(x0 + 1, yg + 1, z, Detail.ETAL.facing(Direction.EAST));
            c.set(x0 + 1, yg + 1, z + 1, Detail.ETAL.facing(Direction.EAST));
            c.set(x0 + 1, yg + 2, z, Brush.pottedFlower(seed, x0, yg, z));
            c.set(x1 - 1, yg + 1, z, Detail.MANNEQUIN.facing(Direction.WEST));
            c.set(x1 - 1, yg + 1, z + 1, Detail.CAISSE_POMMES.get());
        }
    }

    /**
     * Stalls in the front yard, two each side of the way in: a counter, four posts, a striped awning (sloped on each side,
     * flat in the middle), a crate and a lantern.
     */
    private static void etals(final Canvas c, final int w, final int d, final int zf, final int dm, final int yg, final int ramp, final long seed)
    {
        final int z0 = zf + 3;
        if (z0 + 2 > d - 2 - ramp)
        {
            return;
        }
        int index = 0;
        for (int x = dm - 9; x >= 1; x -= 6)
        {
            etal(c, x, z0, yg, COULEURS[index++ % COULEURS.length], seed);
        }
        for (int x = dm + 6; x + 3 <= w - 2; x += 6)
        {
            etal(c, x, z0, yg, COULEURS[index++ % COULEURS.length], seed);
        }
    }

    private static void etal(final Canvas c, final int x, final int z, final int yg, final String couleur, final long seed)
    {
        for (final int px : new int[] {x, x + 3})
        {
            for (final int pz : new int[] {z, z + 2})
            {
                for (int y = 1; y <= 3; y++)
                {
                    c.set(px, yg + y, pz, Palettes.RAMBARDE.get());
                }
            }
        }
        Auvent.etal(c, x, z, x + 3, z + 2, yg + 4, Direction.Axis.X, couleur);
        for (int ax = x + 1; ax <= x + 2; ax++)
        {
            c.set(ax, yg + 1, z + 1, Detail.ETAL.facing(Direction.SOUTH));
        }
        c.set(x + 1, yg + 1, z, Brush.noise(seed, x, yg, z) < 0.5 ? Detail.CAISSE_POMMES.get() : Blocks.BARREL.defaultBlockState());
        c.set(x + 2, yg + 2, z + 1, Brush.pottedFlower(seed, x, yg, z));
        Brush.hangingLantern(c, x + 1, yg + 3, z + 1);
    }

    /**
     * Back yard: a loading bay with barrels and crates, a hay cart where there is room.
     */
    private static void arriere(final Canvas c, final Site site, final int w, final int zb, final int yg, final int mid, final long seed)
    {
        for (int x = 4; x < w - 4; x += 3)
        {
            if (Brush.noise(seed, x, yg, 1) < 0.6)
            {
                c.set(x, yg + 1, 1, Blocks.BARREL.defaultBlockState());
                if (Brush.noise(seed, x, yg, 2) < 0.5)
                {
                    c.set(x, yg + 2, 1, Detail.CAISSE_POMMES.get());
                }
            }
        }
        final int cx = mid - 6;
        site.animal(cx + 6, yg + 1, 1, "minecraft:chicken", "poule-0");
        site.animal(cx + 7, yg + 1, 1, "minecraft:chicken", "poule-1");
    }
}
