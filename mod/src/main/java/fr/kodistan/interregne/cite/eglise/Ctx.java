package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;

/**
 * What the parts of the church share while they are drawn: the canvas, the floor level and a few shorthands. Heights are
 * given as {@code h} above the nave floor (h = 0 is the floor block, a player stands at h = 1), absolute only here.
 */
final class Ctx
{
    // The axis of the building is the column 13: everything is drawn symmetric around it
    static final int AXIS = 13;
    static final int W    = 27;
    static final int D    = 44;

    static final Mat STONE_STAIRS = Mat.of(Blocks.STONE_BRICK_STAIRS);
    static final Mat STONE_SLAB   = Mat.of(Blocks.STONE_BRICK_SLAB);
    static final Mat STONE_WALL   = Mat.of(Blocks.STONE_BRICK_WALL);
    static final Mat CHISELED     = Mat.of(Blocks.CHISELED_STONE_BRICKS);
    static final Mat CRACKED      = Mat.of(Blocks.CRACKED_STONE_BRICKS);
    static final Mat DARK_BEAM    = Mat.of(Blocks.DARK_OAK_LOG);
    static final Mat PLANKS       = Mat.of(Blocks.DARK_OAK_PLANKS);
    static final Mat AIR          = Mat.of(Blocks.AIR);

    final Canvas c;
    final Site   site;
    final int    g;
    final long   seed;
    final Random rnd;

    Ctx(final Site site)
    {
        this.site = site;
        this.c = site.canvas();
        this.g = site.y();
        this.seed = site.seed();
        this.rnd = site.random();
    }

    int y(final int h)
    {
        return g + h;
    }

    BlockState stone(final int x, final int h, final int z)
    {
        return Gothique.stone(seed, x, y(h), z);
    }

    /**
     * A box of stone in the wall mix, heights as h, both corners included.
     */
    void stoneBox(final int x0, final int h0, final int z0, final int x1, final int h1, final int z1)
    {
        for (int x = x0; x <= x1; x++)
        {
            for (int h = h0; h <= h1; h++)
            {
                for (int z = z0; z <= z1; z++)
                {
                    c.set(x, y(h), z, stone(x, h, z));
                }
            }
        }
    }

    void box(final int x0, final int h0, final int z0, final int x1, final int h1, final int z1, final BlockState s)
    {
        c.fill(x0, y(h0), z0, x1, y(h1), z1, s);
    }

    void air(final int x0, final int h0, final int z0, final int x1, final int h1, final int z1)
    {
        c.clear(x0, y(h0), z0, x1, y(h1), z1);
    }

    void set(final int x, final int h, final int z, final BlockState s)
    {
        c.set(x, y(h), z, s);
    }

    void setIfAir(final int x, final int h, final int z, final BlockState s)
    {
        c.setIfAir(x, y(h), z, s);
    }

    /**
     * A lantern hanging at (x, h, z) from a chain of {@code chain} blocks above it.
     */
    void chandelier(final int x, final int hTop, final int z, final int chain)
    {
        for (int i = 1; i <= chain; i++)
        {
            set(x, hTop - i, z, Blocks.CHAIN.defaultBlockState());
        }
        Brush.hangingLantern(c, x, y(hTop - chain - 1), z);
    }
}
