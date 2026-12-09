package fr.kodistan.interregne.cite.build;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;

/**
 * A building's own frame: it is drawn facing south (its door on the +z side, x from its left to its right as seen from
 * the street), then turned toward its street and moved onto its plot. Y is never changed: it stays absolute.
 *
 * @param rotation turns south toward the plan direction the entrance faces.
 */
public record Frame(int ox, int oz, Rotation rotation)
{
    public static final Frame IDENTITY = new Frame(0, 0, Rotation.NONE);

    /**
     * The rotation that turns a building drawn facing south so that it faces this way.
     */
    public static Rotation facing(final Direction entrance)
    {
        return switch (entrance)
        {
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    /**
     * The frame that lays a width × depth building facing {@code entrance} exactly over the cells x0..x1, z0..z1 (both
     * included) of its parent; width runs along the entrance side.
     */
    public static Frame onto(final int x0, final int z0, final int width, final int depth, final Direction entrance)
    {
        final Rotation rotation = facing(entrance);
        final int ax = rx(rotation, 0, 0);
        final int az = rz(rotation, 0, 0);
        final int bx = rx(rotation, width - 1, depth - 1);
        final int bz = rz(rotation, width - 1, depth - 1);
        return new Frame(x0 - Math.min(ax, bx), z0 - Math.min(az, bz), rotation);
    }

    /**
     * Width × depth of a box of this size once laid facing {@code entrance}: swapped for east and west.
     */
    public static int[] footprint(final int width, final int depth, final Direction entrance)
    {
        return entrance.getAxis() == Direction.Axis.X ? new int[] {depth, width} : new int[] {width, depth};
    }

    private static int rx(final Rotation rotation, final int x, final int z)
    {
        return switch (rotation)
        {
            case CLOCKWISE_90 -> -z;
            case CLOCKWISE_180 -> -x;
            case COUNTERCLOCKWISE_90 -> z;
            default -> x;
        };
    }

    private static int rz(final Rotation rotation, final int x, final int z)
    {
        return switch (rotation)
        {
            case CLOCKWISE_90 -> x;
            case CLOCKWISE_180 -> -z;
            case COUNTERCLOCKWISE_90 -> -x;
            default -> z;
        };
    }

    public int x(final int x, final int z)
    {
        return ox + rx(rotation, x, z);
    }

    public int z(final int x, final int z)
    {
        return oz + rz(rotation, x, z);
    }

    /**
     * A local direction as the parent sees it.
     */
    public Direction toParent(final Direction local)
    {
        return local.getAxis().isVertical() ? local : rotation.rotate(local);
    }

    /**
     * The frame of a child drawn in this one: child coordinates → this frame's parent.
     */
    public Frame then(final Frame child)
    {
        return new Frame(x(child.ox, child.oz), z(child.ox, child.oz), rotation.getRotated(child.rotation));
    }
}
