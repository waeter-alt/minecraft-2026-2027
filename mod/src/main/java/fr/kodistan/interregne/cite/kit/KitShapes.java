package fr.kodistan.interregne.cite.kit;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Hitboxes of kit blocks: boxes are authored for a block facing north and turned like the blockstate turns the model.
 */
public final class KitShapes
{
    private KitShapes()
    {
    }

    /**
     * Turns a box (x1, y1, z1, x2, y2, z2 in 0..16) by quarter turns clockwise seen from above, the same turn as a
     * blockstate {@code "y": 90 * quarterTurns}.
     */
    public static double[] rotateBox(final double[] box, final int quarterTurns)
    {
        double x1 = box[0];
        double z1 = box[2];
        double x2 = box[3];
        double z2 = box[5];
        for (int i = 0; i < Math.floorMod(quarterTurns, 4); i++)
        {
            final double nx1 = 16 - z2;
            final double nx2 = 16 - z1;
            final double nz1 = x1;
            final double nz2 = x2;
            x1 = nx1;
            x2 = nx2;
            z1 = nz1;
            z2 = nz2;
        }
        return new double[] {x1, box[1], z1, x2, box[4], z2};
    }

    public static VoxelShape union(final List<double[]> boxes, final int quarterTurns)
    {
        VoxelShape shape = Shapes.empty();
        for (final double[] b : boxes)
        {
            final double[] r = rotateBox(b, quarterTurns);
            shape = Shapes.or(shape, Shapes.box(r[0] / 16, r[1] / 16, r[2] / 16, r[3] / 16, r[4] / 16, r[5] / 16));
        }
        return shape.optimize();
    }

    public static Map<Direction, VoxelShape> byFacing(final List<double[]> boxes)
    {
        final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
        shapes.put(Direction.NORTH, union(boxes, 0));
        shapes.put(Direction.EAST, union(boxes, 1));
        shapes.put(Direction.SOUTH, union(boxes, 2));
        shapes.put(Direction.WEST, union(boxes, 3));
        return shapes;
    }
}
