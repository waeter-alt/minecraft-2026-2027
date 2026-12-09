package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.decor.Mats;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.function.IntPredicate;

/**
 * Walls, windows and furniture shared by the centre buildings (bank, auction house, tavern, casino). Everything draws on a
 * canvas in the building's own frame, Y absolute.
 */
final class Detail
{
    // Kit blocks with a plain vanilla stand-in for the checks' pictures (the kit's blocks are not registered outside the game)
    static final Mat ENSEIGNE_PIECE = Mat.kit("enseigne_piece", Blocks.OAK_WALL_SIGN);
    static final Mat ENSEIGNE_CHOPE = Mat.kit("enseigne_chope", Blocks.OAK_WALL_SIGN);
    static final Mat ENSEIGNE_DE    = Mat.kit("enseigne_de", Blocks.OAK_WALL_SIGN);
    static final Mat ENSEIGNE_SAC   = Mat.kit("enseigne_sac", Blocks.OAK_WALL_SIGN);
    static final Mat CIBLE          = Mat.kit("cible_tir", Blocks.TARGET);
    static final Mat ETAL           = Mat.kit("etal_marche", Blocks.CRAFTING_TABLE);
    static final Mat BANNIERE       = Mat.kit("banniere_imperiale", Blocks.RED_WALL_BANNER);
    static final Mat BORNE          = Mat.kit("borne", Blocks.STONE_BRICK_WALL);
    static final Mat BANC           = Mat.kit("banc", Blocks.SPRUCE_STAIRS);
    static final Mat LAMPADAIRE     = Mat.kit("lanterne_rue", Blocks.LANTERN);
    static final Mat TONNEAU_COUCHE = Mat.kit("tonneau_couche", Blocks.BARREL);
    static final Mat GEMME          = Mat.kit("gemme_geante", Blocks.AMETHYST_BLOCK);
    static final Mat GIROUETTE      = Mat.kit("girouette", Blocks.LIGHTNING_ROD);
    static final Mat AUVENT_ROUGE   = Mat.kit("auvent_raye_rouge", Blocks.RED_WOOL);
    static final Mat AUVENT_BLEU    = Mat.kit("auvent_raye_bleu", Blocks.BLUE_WOOL);
    static final Mat AUVENT_VERT    = Mat.kit("auvent_raye_vert", Blocks.GREEN_WOOL);
    static final Mat CAISSE_POMMES  = Mat.kit("caisse_marchandises_pommes", Blocks.BARREL);
    static final Mat MANNEQUIN      = Mat.kit("mannequin_armure", Blocks.GRINDSTONE);
    static final Mat PAVE_B         = Mat.kit("pave_cite_b", Blocks.COBBLESTONE);
    static final Mat PAVE_PLACE     = Mat.kit("pave_place", Blocks.STONE_BRICKS);
    static final Mat FONTAINE_BEC   = Mat.kit("fontaine_bec", Blocks.STONE_BRICK_STAIRS);
    // B2b (conception §3, §6, §7): the materials of the rebuilt centre, the big wall banner, the particle source and the clock
    /** The imperial banner widened to 2 × 3 blocks, anchored on its middle cell: one block of room above, below and to each side. */
    static final Mat BANNIERE_GRANDE   = Mat.kit("banniere_imperiale_grande", Blocks.RED_WALL_BANNER);
    /** The cloth imperial banner, 5 wide; its block and the 9 rows under it (the last only a quarter covered) are its cells. */
    static final Mat BANNIERE_TISSU    = Mats.BANNIERE_TISSU;
    static final int TISSU_RANGS       = 10;
    static final Mat MARBRE            = Mat.kit("marbre", Blocks.QUARTZ_BLOCK);
    static final Mat COLONNE_FUT       = Mat.kit("colonne_fut", Blocks.QUARTZ_PILLAR);
    static final Mat COLONNE_CHAPITEAU = Mat.kit("colonne_chapiteau", Blocks.CHISELED_QUARTZ_BLOCK);
    static final Palette.Roof DALLE_COUVERTURE = new Palette.Roof(Mat.kit("dalle_couverture_escalier", Blocks.STONE_STAIRS),
      Mat.kit("dalle_couverture_dalle", Blocks.SMOOTH_STONE_SLAB), Mat.kit("dalle_couverture", Blocks.SMOOTH_STONE));
    static final Mat CREPI_BLEU_NUIT   = Mat.kit("crepi_bleu_nuit", Blocks.BLUE_TERRACOTTA);
    static final Mat POUTRE_LAITON     = Mat.kit("poutre_laiton", Blocks.STRIPPED_ACACIA_LOG);
    static final Mat CADRE_DORE        = Mat.kit("cadre_dore", Blocks.GOLD_BLOCK);
    static final Mat HORLOGE_LANTERNON = Mat.kit("horloge_lanternon", Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA);
    /** Invisible particle source ({@code foyer_effets}); a lit campfire stands in while the kit is missing. */
    static final Mat FOYER             = Mat.kit("foyer_effets", Blocks.CAMPFIRE);

    private Detail()
    {
    }

    /** The particle source set to one effect (the stand-in campfire as it is). */
    static BlockState foyer(final fr.kodistan.interregne.cite.kit.FoyerBlock.Effet effet)
    {
        final BlockState s = FOYER.get();
        return s.hasProperty(fr.kodistan.interregne.cite.kit.FoyerBlock.EFFET) ? s.setValue(fr.kodistan.interregne.cite.kit.FoyerBlock.EFFET, effet) : s;
    }

    static BlockState state(final Block b)
    {
        return b.defaultBlockState();
    }

    /**
     * A kit sign, banner or awning fixed to a wall that faces {@code out}: it stands on the first free cell outside the wall.
     */
    static void accroche(final Canvas c, final int x, final int y, final int z, final Direction out, final Mat m)
    {
        c.setIfAir(x + out.getStepX(), y, z + out.getStepZ(), m.facing(out));
    }

    /**
     * The imperial banner at the scale of a hall's wall (Duncan's point 21): the cloth one, 5 wide, its block hung on the cell
     * in front of the wall at {@code (x, z)} (the wall's own coordinates, like {@link #accroche}) and its cloth falling 8¼
     * blocks under it. Its block goes as low as it can between {@code yLow} and {@code yHigh}, so that the cloth reads from
     * eye level, wherever the 5 × 10 cells it covers are air with wall behind each of them. Else the big 2 × 3 one centred on
     * {@code yGrande} if it has room, else nothing: false then.
     */
    static boolean banniereMurale(final Canvas c, final int x, final int z, final Direction out, final int yLow, final int yHigh, final int yGrande)
    {
        final int fx = x + out.getStepX();
        final int fz = z + out.getStepZ();
        for (int top = yLow; top <= yHigh; top++)
        {
            if (placePourTissu(c, fx, top, fz, out))
            {
                c.set(fx, top, fz, BANNIERE_TISSU.facing(out));
                return true;
            }
        }
        return Mats.grandeBanniere(c, fx, yGrande, fz, out);
    }

    /** The cells the cloth banner hung at {@code (x, top, z)} covers are all air, each with a full block of wall behind it. */
    static boolean placePourTissu(final Canvas c, final int x, final int top, final int z, final Direction out)
    {
        final Direction side = out.getClockWise();
        for (int dy = -TISSU_RANGS + 1; dy <= 0; dy++)
        {
            for (int dl = -2; dl <= 2; dl++)
            {
                final int cx = x + dl * side.getStepX();
                final int cz = z + dl * side.getStepZ();
                if (!c.isAir(cx, top + dy, cz) || !c.get(cx - out.getStepX(), top + dy, cz - out.getStepZ()).canOcclude())
                {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Foundation, floor and walls of a building box: stone ground floor up to {@code floorY[1] - 1}, timber storeys above,
     * a floor at each level, interior cleared. Wings that share a wall are built one after the other, the later one
     * keeping the shared wall.
     */
    static void coque(final Canvas c, final int x0, final int z0, final int x1, final int z1, final int[] floorY, final Palette p, final Timber pattern,
      final long seed, final boolean stoneGround, final java.util.function.IntBinaryOperator groundAt)
    {
        final int yg = floorY[0];
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                for (int y = Math.min(groundAt.applyAsInt(x, z), yg - 1); y < yg; y++)
                {
                    c.set(x, y, z, Brush.noise(seed, x, y, z) < 0.25 ? p.baseAlt().get() : p.base().get());
                }
            }
        }
        c.fill(x0, yg, z0, x1, yg, z1, p.base().get());
        final int storeys = floorY.length - 1;
        if (stoneGround)
        {
            Brush.stoneWall(c, x0, z1, x1, z1, yg + 1, floorY[1] - 1, p, seed);
            Brush.stoneWall(c, x0, z0, x1, z0, yg + 1, floorY[1] - 1, p, seed);
            Brush.stoneWall(c, x0, z0, x0, z1, yg + 1, floorY[1] - 1, p, seed);
            Brush.stoneWall(c, x1, z0, x1, z1, yg + 1, floorY[1] - 1, p, seed);
        }
        else
        {
            Brush.timberWall(c, x0, z1, x1, z1, yg, floorY[1] - 1, pattern, p);
            Brush.timberWall(c, x0, z0, x1, z0, yg, floorY[1] - 1, pattern, p);
            Brush.timberWall(c, x0, z0, x0, z1, yg, floorY[1] - 1, pattern, p);
            Brush.timberWall(c, x1, z0, x1, z1, yg, floorY[1] - 1, pattern, p);
        }
        c.fill(x0 + 1, yg, z0 + 1, x1 - 1, yg, z1 - 1, p.floor().get());
        c.clear(x0 + 1, yg + 1, z0 + 1, x1 - 1, floorY[1] - 1, z1 - 1);
        for (int i = 1; i < storeys; i++)
        {
            final int y0 = floorY[i];
            final int y1 = floorY[i + 1];
            Brush.timberWall(c, x0, z1, x1, z1, y0, y1, pattern, p);
            Brush.timberWall(c, x0, z0, x1, z0, y0, y1, pattern, p);
            Brush.timberWall(c, x0, z0, x0, z1, y0, y1, pattern, p);
            Brush.timberWall(c, x1, z0, x1, z1, y0, y1, pattern, p);
            c.fill(x0 + 1, y0, z0 + 1, x1 - 1, y0, z1 - 1, p.floor().get());
            c.clear(x0 + 1, y0 + 1, z0 + 1, x1 - 1, y1 - 1, z1 - 1);
        }
        c.fill(x0 + 1, floorY[storeys], z0 + 1, x1 - 1, floorY[storeys], z1 - 1, p.floor().get());
    }

    /**
     * Windows along a wall from (xa, za) to (xb, zb) facing {@code out}, one in each bay between the timber posts,
     * {@code w} wide and {@code h} high with their sill at {@code y}. {@code skip} gets the offset along the wall of each block
     * a window would cover; true leaves the bay plain.
     */
    static void baies(final Canvas c, final int xa, final int za, final int xb, final int zb, final Direction out, final int y, final int w, final int h, final Palette p,
      final boolean shutters, final double flowers, final long seed, final IntPredicate skip)
    {
        final boolean alongX = out.getAxis() == Direction.Axis.Z;
        final int n = Math.max(xb - xa, zb - za) + 1;
        final int[] posts = Brush.posts(n);
        for (int b = 0; b + 1 < posts.length; b++)
        {
            final int a = posts[b] + 1;
            final int e = posts[b + 1] - 1;
            if (e < a)
            {
                continue;
            }
            final int ww = Math.min(w, e - a + 1);
            final int start = a + (e - a + 1 - ww) / 2;
            boolean blocked = false;
            for (int u = start - 1; u <= start + ww; u++)
            {
                blocked |= skip.test(u);
            }
            if (blocked)
            {
                continue;
            }
            final int x = alongX ? xa + start : xa;
            final int z = alongX ? za : za + start;
            Brush.window(c, x, y, z, ww, h, out, p, shutters, Brush.noise(seed, x, y, z) < flowers);
        }
    }

    static final IntPredicate NONE = u -> false;

    /**
     * A round tower of outer radius {@code r} centred on the block (cx, cz): stone up to the first floor, plaster above, a
     * timber beam at each floor, a floor and a ceiling disc, four windows per storey. It overwrites what is there inside
     * its circle, so a tower on the corner of a hall opens into it.
     */
    static void tourRonde(final Canvas c, final int cx, final int cz, final double r, final int[] floorY, final Palette p, final long seed,
      final java.util.function.IntBinaryOperator groundAt)
    {
        final int n = (int) Math.ceil(r);
        final int yg = floorY[0];
        final int top = floorY[floorY.length - 1];
        for (int x = cx - n; x <= cx + n; x++)
        {
            for (int z = cz - n; z <= cz + n; z++)
            {
                final double dist = Math.hypot(x - cx, z - cz);
                if (dist > r)
                {
                    continue;
                }
                for (int y = Math.min(groundAt.applyAsInt(x, z), yg - 1); y < yg; y++)
                {
                    c.set(x, y, z, p.base().get());
                }
                final boolean wall = dist > r - 1.35;
                if (!wall)
                {
                    c.clear(x, yg + 1, z, x, top, z);
                    for (int i = 0; i < floorY.length; i++)
                    {
                        c.set(x, floorY[i], z, p.floor().get());
                    }
                    continue;
                }
                for (int yy = yg; yy <= top; yy++)
                {
                    final int y = yy;
                    final boolean beam = y == top || java.util.Arrays.stream(floorY).anyMatch(f -> f == y);
                    final boolean post = Math.abs(Math.atan2(z - cz, x - cx) * 4 / Math.PI - Math.round(Math.atan2(z - cz, x - cx) * 4 / Math.PI)) < 0.17;
                    if (y == yg)
                    {
                        c.set(x, y, z, p.base().get());
                    }
                    else if (y < floorY[1])
                    {
                        c.set(x, y, z, Brush.noise(seed, x, y, z) < 0.22 ? p.baseAlt().get() : p.base().get());
                    }
                    else if (beam)
                    {
                        c.set(x, y, z, p.timber().axis(Direction.Axis.Y));
                    }
                    else
                    {
                        c.set(x, y, z, post ? p.timber().axis(Direction.Axis.Y) : p.plaster().get());
                    }
                }
            }
        }
        for (int i = 0; i + 1 < floorY.length; i++)
        {
            for (int k = 0; k < 4; k++)
            {
                final double a = k * Math.PI / 2 + Math.PI / 4 * (i % 2);
                final int wx = cx + (int) Math.round((r - 0.6) * Math.cos(a));
                final int wz = cz + (int) Math.round((r - 0.6) * Math.sin(a));
                final int wy = floorY[i] + (i == 0 ? 3 : 1);
                if (c.get(wx, wy, wz).isAir() || c.get(wx, wy + 1, wz).isAir())
                {
                    continue;
                }
                c.set(wx, wy, wz, p.window().get());
                c.set(wx, wy + 1, wz, p.window().get());
            }
        }
    }

    /**
     * Where the terrain beyond the front of the plot lies lower than the plot, the last rows of the yard step down to it, one
     * block per row, so a visitor can walk out of the plot (the plateau's edge is a drop of several blocks in places).
     * Draw it before the yard's furniture. Returns how many rows it took (0 on level ground).
     */
    static int descente(final Canvas c, final Site site, final int yg, final long seed)
    {
        final int w = site.width();
        final int d = site.depth();
        int max = 0;
        for (int x = 0; x < w; x++)
        {
            final int gOut = site.ground(x, d);
            final int rows = yg - (gOut + 1);
            max = Math.max(max, rows);
            for (int k = 0; k < rows; k++)
            {
                final int z = d - 1 - k;
                final int s = gOut + 1 + k;
                if (s >= yg)
                {
                    break;
                }
                c.clear(x, s + 1, z, x, yg + 1, z);
                c.set(x, s, z, Brush.noise(seed, x, s, z) < 0.5 ? Palettes.PAVE.get() : PAVE_B.get());
            }
        }
        return max;
    }

    /**
     * Skip predicate for {@link #baies}: true where the cell outside the wall (from (xa, za), {@code u} blocks along it, facing
     * {@code out}) lies in another box of the building, so no window opens onto the inside of a neighbouring wing.
     */
    static IntPredicate masque(final java.util.List<int[]> boxes, final int[] self, final int xa, final int za, final Direction out)
    {
        final int[] a = Brush.alongOf(out);
        return u -> {
            final int cx = xa + a[0] * u + out.getStepX();
            final int cz = za + a[1] * u + out.getStepZ();
            for (final int[] o : boxes)
            {
                if (o != self && cx >= o[0] - 1 && cx <= o[2] + 1 && cz >= o[1] - 1 && cz <= o[3] + 1)
                {
                    return true;
                }
            }
            return false;
        };
    }

    /**
     * Windows on the four faces of one box of a building, with the same row of windows at each of the given sills.
     */
    static void baiesAutour(final java.util.List<int[]> boxes, final int[] b, final Canvas c, final int[] sills, final int[] heights, final int w, final Palette p,
      final boolean shutters, final double flowers, final long seed, final IntPredicate extraSkip, final Direction extraOut)
    {
        for (final Direction out : Direction.Plane.HORIZONTAL)
        {
            final int xa = out == Direction.EAST ? b[2] : b[0];
            final int xb = out.getAxis() == Direction.Axis.Z ? b[2] : xa;
            final int za = out == Direction.SOUTH ? b[3] : b[1];
            final int zb = out.getAxis() == Direction.Axis.Z ? za : b[3];
            final IntPredicate base = masque(boxes, b, xa, za, out);
            final IntPredicate skip = out == extraOut ? u -> base.test(u) || extraSkip.test(u) : base;
            for (int i = 0; i < sills.length; i++)
            {
                baies(c, xa, za, xb, zb, out, sills[i], w, heights[i], p, shutters, flowers, seed + i, skip);
            }
        }
    }

    /**
     * A table of {@code len} blocks along {@code dir} (low slabs on posts), with a candle at each end.
     */
    static void table(final Canvas c, final int x, final int y, final int z, final int len, final Direction dir, final boolean candles)
    {
        for (int i = 0; i < len; i++)
        {
            final int tx = x + dir.getStepX() * i;
            final int tz = z + dir.getStepZ() * i;
            c.set(tx, y, tz, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
            if (candles && (i == 0 || i == len - 1) && len > 1)
            {
                c.set(tx, y + 1, tz, candle(1 + (i % 2) + 1));
            }
        }
    }

    static BlockState candle(final int count)
    {
        return Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, Math.max(1, Math.min(4, count))).setValue(CandleBlock.LIT, true);
    }

    /**
     * A seat at (x, y, z) whose sitter looks toward {@code look}: the kit bench, so a right click sits the player down
     * (the auction hall's bidders, the bank's and the tavern's tables). A vanilla stair here could not be sat on.
     */
    static void chaise(final Canvas c, final int x, final int y, final int z, final Direction look)
    {
        c.set(x, y, z, BANC.facing(look));
    }

    /**
     * A stool: a spruce trapdoor on its side would be odd, a half-block on a post is clearer.
     */
    static void tabouret(final Canvas c, final int x, final int y, final int z)
    {
        c.set(x, y, z, Blocks.SPRUCE_SLAB.defaultBlockState());
    }

    /**
     * A bed whose foot is at (x, z) and whose head is one block toward {@code head}.
     */
    static void lit(final Canvas c, final int x, final int y, final int z, final Direction head, final Block bed)
    {
        final BlockState foot = bed.defaultBlockState().setValue(BedBlock.FACING, head).setValue(BedBlock.PART, BedPart.FOOT);
        c.set(x, y, z, foot);
        c.set(x + head.getStepX(), y, z + head.getStepZ(), foot.setValue(BedBlock.PART, BedPart.HEAD));
    }

    /**
     * A chandelier hanging from the ceiling block at (x, yCeil, z): a chain, a cross of fences, candles.
     */
    static void lustre(final Canvas c, final int x, final int yCeil, final int z, final int drop)
    {
        for (int i = 1; i <= drop; i++)
        {
            c.set(x, yCeil - i, z, Blocks.CHAIN.defaultBlockState());
        }
        final int y = yCeil - drop - 1;
        c.set(x, y, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
        c.set(x, y + 1, z, candle(4));
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            c.set(x + d.getStepX(), y, z + d.getStepZ(), Blocks.DARK_OAK_FENCE.defaultBlockState());
            c.set(x + d.getStepX(), y + 1, z + d.getStepZ(), candle(3));
        }
    }

    /**
     * A lantern standing on a post of fence: the street lamp of a courtyard, three blocks high.
     */
    static void lampadaire(final Canvas c, final int x, final int y, final int z)
    {
        final BlockState lamp = LAMPADAIRE.get();
        if (!lamp.is(Blocks.LANTERN))
        {
            c.set(x, y, z, lamp);
            return;
        }
        c.set(x, y, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
        c.set(x, y + 1, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
        c.set(x, y + 2, z, lamp.hasProperty(LanternBlock.HANGING) ? lamp.setValue(LanternBlock.HANGING, false) : lamp);
    }

    static void lanterneSuspendue(final Canvas c, final int x, final int yCeil, final int z, final int drop)
    {
        for (int i = 1; i < drop; i++)
        {
            c.set(x, yCeil - i, z, Blocks.CHAIN.defaultBlockState());
        }
        Brush.hangingLantern(c, x, yCeil - drop, z);
    }

    /**
     * A bookcase against a wall: {@code h} blocks of shelves.
     */
    static void bibliotheque(final Canvas c, final int x, final int y, final int z, final int h)
    {
        for (int i = 0; i < h; i++)
        {
            c.setIfAir(x, y + i, z, Blocks.BOOKSHELF.defaultBlockState());
        }
    }

    static void tapis(final Canvas c, final int x0, final int z0, final int x1, final int z1, final int y, final Block carpet)
    {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
        {
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
            {
                c.setIfAir(x, y, z, carpet.defaultBlockState());
            }
        }
    }

    /**
     * A flowerbed of a block's size: a hedge with flowers on top, or soil with flowers.
     */
    static void parterre(final Canvas c, final int x0, final int z0, final int x1, final int z1, final int y, final long seed)
    {
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                final boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
                if (edge && (x0 != x1 || z0 != z1))
                {
                    c.set(x, y, z, Palettes.HAIE.get());
                }
                else
                {
                    c.set(x, y - 1, z, Blocks.GRASS_BLOCK.defaultBlockState());
                    c.set(x, y, z, Brush.flower(seed, x, y, z));
                }
            }
        }
    }

    /**
     * A tub with a small tree or bush: a barrel-like planter holding leaves, for a doorstep.
     */
    static void arbuste(final Canvas c, final int x, final int y, final int z)
    {
        c.set(x, y, z, Blocks.DARK_OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.HALF, Half.BOTTOM));
        c.set(x, y, z, Blocks.COMPOSTER.defaultBlockState());
        c.set(x, y + 1, z, Palettes.HAIE.get());
        c.set(x, y + 2, z, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
    }

    static BlockState chainY()
    {
        return Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.Y);
    }

    /**
     * Ivy on a wall that faces {@code out}, along (xa, za) to (xb, zb), from y0 up to y1: strands hanging from the top, patchy,
     * only where the wall is there and the cell outside it is free.
     */
    static void lierre(final Canvas c, final int xa, final int za, final int xb, final int zb, final Direction out, final int y0, final int y1, final long seed,
      final double density)
    {
        final int[] a = Brush.alongOf(out);
        final int n = Math.max(xb - xa, zb - za) + 1;
        final net.minecraft.world.level.block.state.properties.BooleanProperty face = net.minecraft.world.level.block.VineBlock.getPropertyForFace(out.getOpposite());
        for (int u = 0; u < n; u++)
        {
            final int x = xa + a[0] * u;
            final int z = za + a[1] * u;
            if (Brush.noise(seed, x, y1, z) > density)
            {
                continue;
            }
            final int len = 2 + (int) (Brush.noise(seed + 1, x, y0, z) * (y1 - y0));
            for (int y = y1; y > y1 - len && y >= y0; y--)
            {
                if (!c.isAir(x, y, z) && c.isAir(x + out.getStepX(), y, z + out.getStepZ()))
                {
                    c.set(x + out.getStepX(), y, z + out.getStepZ(), Blocks.VINE.defaultBlockState().setValue(face, true));
                }
            }
        }
    }

    /**
     * A small broadleaf tree: trunk of {@code h} logs, a rounded crown of persistent leaves.
     */
    static void arbre(final Canvas c, final int x, final int y, final int z, final int h, final Block log, final Block leaves)
    {
        for (int i = 0; i < h; i++)
        {
            c.set(x, y + i, z, log.defaultBlockState());
        }
        for (int dx = -2; dx <= 2; dx++)
        {
            for (int dz = -2; dz <= 2; dz++)
            {
                for (int dy = h - 2; dy <= h + 1; dy++)
                {
                    final double r = Math.hypot(dx, dz) + Math.abs(dy - (h - 0.5)) * 0.9;
                    if (r < 2.7 && !(dx == 0 && dz == 0 && dy < h))
                    {
                        c.setIfAir(x + dx, y + dy, z + dz, leaves.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
                    }
                }
            }
        }
    }

    /**
     * A basin with a rim of stone brick and water at ground level, and a pillar with a bowl in the middle when it is wide enough.
     */
    static void bassin(final Canvas c, final int x0, final int z0, final int w, final int d, final int yg)
    {
        for (int x = x0; x < x0 + w; x++)
        {
            for (int z = z0; z < z0 + d; z++)
            {
                final boolean rim = x == x0 || x == x0 + w - 1 || z == z0 || z == z0 + d - 1;
                if (rim)
                {
                    c.set(x, yg, z, Blocks.STONE_BRICKS.defaultBlockState());
                    c.set(x, yg + 1, z, Blocks.STONE_BRICK_SLAB.defaultBlockState());
                }
                else
                {
                    c.set(x, yg, z, Blocks.WATER.defaultBlockState());
                }
            }
        }
        if (w >= 5 && d >= 5)
        {
            final int cx = x0 + w / 2;
            final int cz = z0 + d / 2;
            c.set(cx, yg, cz, Blocks.STONE_BRICKS.defaultBlockState());
            c.set(cx, yg + 1, cz, Blocks.STONE_BRICK_WALL.defaultBlockState());
            c.set(cx, yg + 2, cz, Blocks.STONE_BRICK_WALL.defaultBlockState());
            c.set(cx, yg + 3, cz, Blocks.STONE_BRICK_SLAB.defaultBlockState());
            for (final Direction dir : Direction.Plane.HORIZONTAL)
            {
                c.set(cx + dir.getStepX(), yg + 3, cz + dir.getStepZ(), Blocks.STONE_BRICK_SLAB.defaultBlockState());
            }
        }
    }

    /**
     * A pergola of {@code w} by {@code d} blocks on four to six posts, a roof of slabs and flowering leaves, a lantern hanging inside,
     * a bench against the back row: a pretty corner for a garden, nothing to do there but sit.
     */
    static void tonnelle(final Canvas c, final int x0, final int z0, final int w, final int d, final int yg, final long seed)
    {
        for (int x = x0; x < x0 + w; x++)
        {
            for (int z = z0; z < z0 + d; z++)
            {
                final boolean post = (x == x0 || x == x0 + w - 1) && (z == z0 || z == z0 + d - 1);
                if (post)
                {
                    for (int y = 1; y <= 3; y++)
                    {
                        c.set(x, yg + y, z, Blocks.DARK_OAK_LOG.defaultBlockState());
                    }
                }
                c.set(x, yg + 4, z, (x + z) % 2 == 0 ? Blocks.DARK_OAK_SLAB.defaultBlockState()
                                      : Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
                c.set(x, yg, z, (x + z) % 3 == 0 ? Palettes.PAVE.get() : PAVE_B.get());
            }
        }
        Brush.hangingLantern(c, x0 + w / 2, yg + 3, z0 + d / 2);
        for (int x = x0 + 1; x < x0 + w - 1; x++)
        {
            c.set(x, yg + 1, z0 + d - 2, BANC.facing(Direction.NORTH));
        }
        c.set(x0 + 1, yg + 1, z0 + 1, Brush.pottedFlower(seed, x0, yg, z0));
    }
}
