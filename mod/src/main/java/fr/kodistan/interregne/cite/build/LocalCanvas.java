package fr.kodistan.interregne.cite.build;

import net.minecraft.world.level.block.state.BlockState;

/**
 * A building's frame over the plan canvas: positions, block facings (stairs, doors, logs…) and markers are turned with
 * it.
 */
public final class LocalCanvas implements Canvas
{
    private final Canvas plan;
    private final Frame frame;

    public LocalCanvas(final Canvas plan, final Frame frame)
    {
        this.plan = plan;
        this.frame = frame;
    }

    public Frame frame()
    {
        return frame;
    }

    @Override
    public BlockState get(final int x, final int y, final int z)
    {
        // Reading back turns the stored block the other way, so a structure sees what it drew
        return plan.get(frame.x(x, z), y, frame.z(x, z)).rotate(frame.rotation().getRotated(frame.rotation()).getRotated(frame.rotation()));
    }

    @Override
    public void set(final int x, final int y, final int z, final BlockState state)
    {
        plan.set(frame.x(x, z), y, frame.z(x, z), state.rotate(frame.rotation()));
    }

    @Override
    public void marker(final Marker marker)
    {
        plan.marker(marker.moved(frame.x(marker.x(), marker.z()), marker.y(), frame.z(marker.x(), marker.z()), frame.rotation()));
    }

    @Override
    public void roof(final int x, final int y, final int z)
    {
        plan.roof(frame.x(x, z), y, frame.z(x, z));
    }
}
