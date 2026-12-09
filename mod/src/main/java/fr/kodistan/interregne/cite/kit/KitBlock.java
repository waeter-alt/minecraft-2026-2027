package fr.kodistan.interregne.cite.kit;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * A decorative kit block without orientation (lamp post, bollard, giant gem...): only its hitbox is custom.
 */
public class KitBlock extends Block
{
    private final VoxelShape shape;

    public KitBlock(final Properties properties, final List<double[]> boxes)
    {
        super(properties);
        this.shape = boxes.isEmpty() ? Shapes.block() : KitShapes.union(boxes, 0);
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
    {
        return shape;
    }
}
