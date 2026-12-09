package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette.Roof;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.decor.Mats;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.WallSide;

/**
 * What the palace, its stair and its gardens share: the materials of the imperial style and the few brushes none of the
 * city's common ones covers (balustrades that link up, round towers, chandeliers).
 */
final class Pen
{
    static final BlockState AIR = Blocks.AIR.defaultBlockState();

    // White plaster, grey stone and polished trim: the palace is light, the roofs are red
    static final Mat PLASTER   = Palettes.CREPI_BLANC;
    static final Mat STONE     = Palettes.PIERRE;
    static final Mat OLD       = Palettes.PIERRE_USEE;
    static final Mat TRIM      = Palettes.PIERRE_CHAINE;
    static final Mat QUARTZ    = Mat.of(Blocks.SMOOTH_QUARTZ);
    static final Mat QUARTZ_S  = Mat.of(Blocks.SMOOTH_QUARTZ_STAIRS);
    static final Mat QUARTZ_B  = Mat.of(Blocks.SMOOTH_QUARTZ_SLAB);
    static final Mat PILLAR    = Mat.of(Blocks.QUARTZ_PILLAR);
    static final Mat BRICK_S   = Mat.of(Blocks.STONE_BRICK_STAIRS);
    static final Mat BRICK_B   = Mat.of(Blocks.STONE_BRICK_SLAB);
    static final Mat PLANKS    = Mat.of(Blocks.DARK_OAK_PLANKS);
    static final Mat PLANKS_S  = Mat.of(Blocks.DARK_OAK_STAIRS);
    static final Mat PLANKS_B  = Mat.of(Blocks.DARK_OAK_SLAB);
    static final Mat LOG       = Mat.of(Blocks.DARK_OAK_LOG);
    static final Mat SPRUCE    = Mat.of(Blocks.SPRUCE_PLANKS);
    static final Mat GOLD      = Mat.of(Blocks.GOLD_BLOCK);
    static final Mat PAVE_PLACE = Mat.kit("pave_place", Blocks.POLISHED_ANDESITE);
    static final Mat PAVE_A    = Mat.kit("pave_cite_a", Blocks.COBBLESTONE);
    static final Mat PAVE_B    = Mat.kit("pave_cite_b", Blocks.STONE_BRICKS);
    static final Mat BANC      = Mat.kit("banc", Blocks.SPRUCE_STAIRS);
    static final Mat LAMPE     = Mat.kit("lanterne_rue", Blocks.LANTERN);
    static final Mat BANNIERE  = Mat.kit("banniere_imperiale", Blocks.RED_WALL_BANNER);
    static final Mat BANNIERE_TISSU = Mats.BANNIERE_TISSU;
    static final Mat GIROUETTE = Mat.kit("girouette", Blocks.LIGHTNING_ROD);
    static final Mat MANNEQUIN = Mat.kit("mannequin_armure", Blocks.IRON_BLOCK);
    static final Mat GEMME     = Mat.kit("gemme_geante", Blocks.AMETHYST_BLOCK);
    static final Mat LIVRE     = Mat.kit("livre_flottant", Blocks.ENCHANTING_TABLE);
    static final Mat TRONE     = Mat.kit("trone_imperial", Blocks.PURPUR_STAIRS);
    static final Mat HOARD     = Mat.kit("tresor_de_la_banque", Blocks.GOLD_BLOCK);
    static final Mat BORNE     = Mat.kit("borne", Blocks.STONE_BRICKS);
    static final Mat POT       = Mat.kit("pot_geant", Blocks.DECORATED_POT);

    final Canvas c;
    private final LongArrayList rails = new LongArrayList();

    Pen(final Canvas c)
    {
        this.c = c;
    }

    void box(final int x0, final int y0, final int z0, final int x1, final int y1, final int z1, final BlockState s)
    {
        c.fill(x0, y0, z0, x1, y1, z1, s);
    }

    void box(final int x0, final int y0, final int z0, final int x1, final int y1, final int z1, final Mat m)
    {
        c.fill(x0, y0, z0, x1, y1, z1, m.get());
    }

    void air(final int x0, final int y0, final int z0, final int x1, final int y1, final int z1)
    {
        c.fill(x0, y0, z0, x1, y1, z1, AIR);
    }

    void set(final int x, final int y, final int z, final BlockState s)
    {
        c.set(x, y, z, s);
    }

    void set(final int x, final int y, final int z, final Mat m)
    {
        c.set(x, y, z, m.get());
    }

    void setIfAir(final int x, final int y, final int z, final BlockState s)
    {
        c.setIfAir(x, y, z, s);
    }

    /** A spout toward {@code d}, without its basin where it pours into water (decor/Mats#bec). */
    void bec(final int x, final int y, final int z, final Direction d)
    {
        Mats.bec(c, x, y, z, d);
    }

    /** The big wall banner if there is room for it (decor/Mats#grandeBanniere); false when the caller must keep the small one. */
    boolean grandeBanniere(final int x, final int y, final int z, final Direction out)
    {
        return Mats.grandeBanniere(c, x, y, z, out);
    }

    /**
     * The cloth imperial banner, the one at the scale of the hall's walls (Duncan's point 21): its block on the free cell
     * {@code (x, top, z)} in front of a wall, back to it, its cloth 5 wide falling 8¼ blocks under it. The block goes as low
     * as it can between {@code yLow} and {@code yHigh}, wherever the 5 × 10 cells it covers are air, each with a full block of
     * wall behind it (the same rule as centre/Detail#placePourTissu); false, nothing drawn, when no height fits.
     */
    boolean banniereTissu(final int x, final int yLow, final int yHigh, final int z, final Direction out)
    {
        final Direction side = out.getClockWise();
        for (int top = yLow; top <= yHigh; top++)
        {
            boolean free = true;
            for (int dy = -9; dy <= 0 && free; dy++)
            {
                for (int dl = -2; dl <= 2 && free; dl++)
                {
                    final int cx = x + dl * side.getStepX();
                    final int cz = z + dl * side.getStepZ();
                    free = c.isAir(cx, top + dy, cz) && c.get(cx - out.getStepX(), top + dy, cz - out.getStepZ()).canOcclude();
                }
            }
            if (free)
            {
                c.set(x, top, z, BANNIERE_TISSU.facing(out));
                return true;
            }
        }
        return false;
    }

    boolean solid(final int x, final int y, final int z)
    {
        return !c.get(x, y, z).isAir();
    }

    /** A balustrade post: its links to the neighbours are resolved once everything is drawn, by {@link #finishRails}. */
    void rail(final int x, final int y, final int z)
    {
        c.set(x, y, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
        rails.add(BlockPos.asLong(x, y, z));
    }

    void rails(final int x0, final int z0, final int x1, final int z1, final int y)
    {
        final int dx = Integer.signum(x1 - x0);
        final int dz = Integer.signum(z1 - z0);
        final int n = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0));
        for (int i = 0; i <= n; i++)
        {
            rail(x0 + dx * i, y, z0 + dz * i);
        }
    }

    /** A standing lantern on top of a post, where a balustrade or a pier ends. */
    void lamp(final int x, final int y, final int z)
    {
        final BlockState l = Palettes.LANTERNE.get();
        c.set(x, y, z, l.hasProperty(LanternBlock.HANGING) ? l.setValue(LanternBlock.HANGING, false) : l);
    }

    void finishRails()
    {
        for (final long p : rails)
        {
            final int x = BlockPos.getX(p);
            final int y = BlockPos.getY(p);
            final int z = BlockPos.getZ(p);
            BlockState s = c.get(x, y, z);
            if (!(s.getBlock() instanceof WallBlock))
            {
                continue;
            }
            int links = 0;
            boolean n = false;
            boolean e = false;
            boolean so = false;
            boolean w = false;
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                final BlockState o = c.get(x + d.getStepX(), y, z + d.getStepZ());
                final boolean joins = o.getBlock() instanceof WallBlock || (!o.isAir() && !Block.isExceptionForConnection(o)
                                                                              && o.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, d.getOpposite()));
                if (!joins)
                {
                    continue;
                }
                links++;
                switch (d)
                {
                    case NORTH -> n = true;
                    case EAST -> e = true;
                    case SOUTH -> so = true;
                    default -> w = true;
                }
            }
            final boolean straight = links == 2 && ((n && so) || (e && w));
            final boolean up = !straight || !c.get(x, y + 1, z).isAir();
            s = s.setValue(WallBlock.NORTH_WALL, n ? WallSide.LOW : WallSide.NONE).setValue(WallBlock.EAST_WALL, e ? WallSide.LOW : WallSide.NONE)
                  .setValue(WallBlock.SOUTH_WALL, so ? WallSide.LOW : WallSide.NONE).setValue(WallBlock.WEST_WALL, w ? WallSide.LOW : WallSide.NONE)
                  .setValue(WallBlock.UP, up);
            c.set(x, y, z, s);
        }
    }

    /** Whether a column belongs to the disc of radius r around (cx, cz): the one test every tower and basin shares. */
    static boolean disc(final int cx, final int cz, final double r, final int x, final int z)
    {
        return Math.hypot(x - cx, z - cz) <= r;
    }

    /** A disc cell with a neighbour outside the disc: its outline. */
    static boolean outline(final int cx, final int cz, final double r, final int x, final int z)
    {
        if (!disc(cx, cz, r, x, z))
        {
            return false;
        }
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            if (!disc(cx, cz, r, x + d.getStepX(), z + d.getStepZ()))
            {
                return true;
            }
        }
        return false;
    }

    /** A chain hanging from the ceiling block at yCeiling down len blocks, ending in a lantern. */
    void chandelier(final int x, final int yCeiling, final int z, final int len)
    {
        for (int i = 1; i <= len; i++)
        {
            c.set(x, yCeiling - i, z, Blocks.CHAIN.defaultBlockState());
        }
        final BlockState l = Palettes.LANTERNE.get();
        c.set(x, yCeiling - len - 1, z, l.hasProperty(LanternBlock.HANGING) ? l.setValue(LanternBlock.HANGING, true) : l);
    }

    /**
     * A conical roof over a round tower of radius r centred on (cx, cz), overhanging by one block, climbing {@code pitch}
     * blocks per block inward. Like the common cone, but each column is filled down to the top of its lower neighbour
     * (not one above it), so a steep roof, where neighbours differ by two, stays one piece instead of floating in diagonal
     * steps. Returns the top Y (the apex is a full block, left for the caller to crown).
     */
    static int cone(final Canvas c, final int cx, final int cz, final double r, final int yBase, final double pitch, final Roof m)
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
                for (int y = Math.max(yBase, lowest); y < t; y++)
                {
                    c.set(x, y, z, m.full().get());
                }
                if (i == n && k == n)
                {
                    c.set(x, t, z, m.full().get());
                    continue;
                }
                final int ddx = n - i;
                final int ddz = n - k;
                final Direction up = Math.abs(ddx) >= Math.abs(ddz) ? (ddx > 0 ? Direction.EAST : Direction.WEST) : (ddz > 0 ? Direction.SOUTH : Direction.NORTH);
                if (top[i + up.getStepX()][k + up.getStepZ()] >= t)
                {
                    c.set(x, t, z, m.stairs().stairs(up, false));
                    c.roof(x, t, z);
                }
                else
                {
                    c.set(x, t, z, m.full().get());
                }
            }
        }
        return max;
    }

    static BlockState bed(final Block bed, final Direction head, final boolean headPart)
    {
        return bed.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, head).setValue(BlockStateProperties.BED_PART,
          headPart ? BedPart.HEAD : BedPart.FOOT);
    }
}
