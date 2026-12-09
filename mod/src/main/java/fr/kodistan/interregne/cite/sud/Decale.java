package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Marker;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A building drawn for a plot of another size, moved by (dx, dz) onto its own: what falls outside the plot is dropped up
 * to {@code keepFrom} - 1 (a yard, a pot, a step would land on the street), and kept from {@code keepFrom} up (a sign, an
 * eave over the street, higher than a head). Used when the logical plan turns a building so that its old frame no longer
 * fits, while it keeps its look until B2 redraws it.
 */
final class Decale implements Canvas
{
    private final Canvas inner;
    private final int    dx;
    private final int    dz;
    private final int    width;
    private final int    depth;
    private final int    keepFrom;

    Decale(final Canvas inner, final int dx, final int dz, final int width, final int depth, final int keepFrom)
    {
        this.inner = inner;
        this.dx = dx;
        this.dz = dz;
        this.width = width;
        this.depth = depth;
        this.keepFrom = keepFrom;
    }

    private boolean dropped(final int x, final int y, final int z)
    {
        final int px = x + dx;
        final int pz = z + dz;
        return (px < 0 || pz < 0 || px >= width || pz >= depth) && y < keepFrom;
    }

    @Override
    public BlockState get(final int x, final int y, final int z)
    {
        return dropped(x, y, z) ? Blocks.AIR.defaultBlockState() : inner.get(x + dx, y, z + dz);
    }

    @Override
    public void set(final int x, final int y, final int z, final BlockState state)
    {
        if (!dropped(x, y, z))
        {
            inner.set(x + dx, y, z + dz, state);
        }
    }

    @Override
    public void marker(final Marker m)
    {
        inner.marker(new Marker(m.kind(), m.x() + dx, m.y(), m.z() + dz, m.facing(), m.id(), m.key()));
    }

    @Override
    public void roof(final int x, final int y, final int z)
    {
        inner.roof(x + dx, y, z + dz);
    }

    @Override
    public void roofFill(final int x, final int y, final int z)
    {
        inner.roofFill(x + dx, y, z + dz);
    }
}
