package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Brush;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Small furniture, drawn on whatever floor is under it: tables, chairs, beds, shelves, carpets. All of it is decoration:
 * nothing here holds items or needs a block entity beyond what vanilla blocks bring.
 */
final class Meubles
{
    private Meubles()
    {
    }

    /** A block turned toward {@code d} when it can be (stairs, lecterns, furnaces, beds, banners). */
    static BlockState turned(final Block block, final Direction d)
    {
        final BlockState s = block.defaultBlockState();
        return s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? s.setValue(BlockStateProperties.HORIZONTAL_FACING, d) : s;
    }

    static void put(final PalaisBuild b, final int x, final int y, final int z, final Block block, final Direction d)
    {
        b.c.set(x, y, z, turned(block, d));
    }

    static void carpets(final PalaisBuild b, final int x0, final int z0, final int x1, final int z1, final int y, final Block carpet)
    {
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                b.c.setIfAir(x, y, z, carpet.defaultBlockState());
            }
        }
    }

    /** A table a block high (planks), with a cloth on top, on the floor whose top is at y - 1. */
    static void table(final PalaisBuild b, final int x0, final int z0, final int x1, final int z1, final int y, final Block cloth)
    {
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                b.c.set(x, y, z, Pen.PLANKS.get());
                if (cloth != null)
                {
                    b.c.set(x, y + 1, z, cloth.defaultBlockState());
                }
            }
        }
    }

    /** A chair: stairs whose back is turned away from what it faces. */
    static void chair(final PalaisBuild b, final int x, final int y, final int z, final Direction faces)
    {
        b.c.set(x, y, z, Pen.PLANKS_S.stairs(faces.getOpposite(), false));
    }

    static void candle(final PalaisBuild b, final int x, final int y, final int z, final Block candle, final int count)
    {
        BlockState s = candle.defaultBlockState();
        s = s.setValue(CandleBlock.LIT, true).setValue(CandleBlock.CANDLES, count);
        b.c.set(x, y, z, s);
    }

    static void bookshelves(final PalaisBuild b, final int x0, final int z0, final int x1, final int z1, final int y0, final int y1)
    {
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                for (int y = y0; y <= y1; y++)
                {
                    b.c.set(x, y, z, Blocks.BOOKSHELF.defaultBlockState());
                }
            }
        }
    }

    /** A bed whose head is at (x, z) and foot one block back (away from {@code head}). */
    static void bed(final PalaisBuild b, final int x, final int y, final int z, final Direction head, final Block bed)
    {
        b.c.set(x, y, z, Pen.bed(bed, head, true));
        b.c.set(x - head.getStepX(), y, z - head.getStepZ(), Pen.bed(bed, head, false));
    }

    /** A hanging red banner (vanilla: it hangs two blocks) against a wall, facing away from it. */
    static void banner(final PalaisBuild b, final int x, final int y, final int z, final Direction out)
    {
        b.c.set(x, y, z, turned(Blocks.RED_WALL_BANNER, out));
    }

    /** The big imperial banner against a wall, else (no room for it) the {@link #banner} it replaces. */
    static void grandeBanniere(final PalaisBuild b, final int x, final int y, final int z, final Direction out)
    {
        if (!b.p.grandeBanniere(x, y, z, out))
        {
            banner(b, x, y, z, out);
        }
    }

    /** The big imperial banner against a wall, else (no room for it) the small kit banner, {@link #emblem}. */
    static void grandEmblem(final PalaisBuild b, final int x, final int y, final int z, final Direction out)
    {
        if (!b.p.grandeBanniere(x, y, z, out))
        {
            emblem(b, x, y, z, out);
        }
    }

    /** The kit's imperial banner, one block, against a wall. */
    static void emblem(final PalaisBuild b, final int x, final int y, final int z, final Direction out)
    {
        b.c.set(x, y, z, Pen.BANNIERE.facing(out));
    }

    /** A stone pedestal with something on it. */
    static void pedestal(final PalaisBuild b, final int x, final int y, final int z, final BlockState on)
    {
        b.c.set(x, y, z, Pen.QUARTZ.get());
        b.c.set(x, y + 1, z, on);
    }

    static double smooth(final long seed, final double x, final double z)
    {
        // Two octaves of value noise on a lattice, for the coastlines of the map table
        return 0.65 * lattice(seed, x / 3.0, z / 3.0) + 0.35 * lattice(seed + 7, x / 1.5, z / 1.5);
    }

    private static double lattice(final long seed, final double x, final double z)
    {
        final int xi = (int) Math.floor(x);
        final int zi = (int) Math.floor(z);
        final double fx = x - xi;
        final double fz = z - zi;
        final double sx = fx * fx * (3 - 2 * fx);
        final double sz = fz * fz * (3 - 2 * fz);
        final double a = Brush.noise(seed, xi, 0, zi);
        final double c = Brush.noise(seed, xi + 1, 0, zi);
        final double d = Brush.noise(seed, xi, 0, zi + 1);
        final double e = Brush.noise(seed, xi + 1, 0, zi + 1);
        return (a * (1 - sx) + c * sx) * (1 - sz) + (d * (1 - sx) + e * sx) * sz;
    }
}
