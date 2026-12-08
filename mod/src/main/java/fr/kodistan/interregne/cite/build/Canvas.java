package fr.kodistan.interregne.cite.build;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Where a structure draws. Coordinates are those of the canvas: plan coordinates (x east, z south, Y absolute for a
 * river at Y62) for the city, or a building's own frame when it is handed a {@link LocalCanvas}.
 */
public interface Canvas
{
    /**
     * What is there: AIR where nothing was drawn.
     */
    BlockState get(int x, int y, int z);

    void set(int x, int y, int z, BlockState state);

    /**
     * Something the "pnj" layer brings to life here (a vendor, a counter, an animal).
     */
    void marker(Marker marker);

    /**
     * Notes that this block is the surface of a roof, so the checks verify it climbs toward the ridge.
     */
    default void roof(final int x, final int y, final int z)
    {
    }

    /**
     * Notes that this full block fills a roof under its surface (a steep course, a ridge cap), so the checks can measure
     * its rives. It goes through {@link #roof}: every canvas that forwards roofs forwards it, and
     * {@link MemoryCanvas#isRoofFill} tells it from a surface by its shape.
     */
    default void roofFill(final int x, final int y, final int z)
    {
        roof(x, y, z);
    }

    default boolean isAir(final int x, final int y, final int z)
    {
        return get(x, y, z).isAir();
    }

    /**
     * Fills the box between the two corners, both included, in any order.
     */
    default void fill(final int x0, final int y0, final int z0, final int x1, final int y1, final int z1, final BlockState state)
    {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
        {
            for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++)
            {
                for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
                {
                    set(x, y, z, state);
                }
            }
        }
    }

    default void clear(final int x0, final int y0, final int z0, final int x1, final int y1, final int z1)
    {
        fill(x0, y0, z0, x1, y1, z1, Blocks.AIR.defaultBlockState());
    }

    /**
     * Sets the block only where there is air (decoration that must not eat a wall).
     */
    default void setIfAir(final int x, final int y, final int z, final BlockState state)
    {
        if (isAir(x, y, z))
        {
            set(x, y, z, state);
        }
    }
}
