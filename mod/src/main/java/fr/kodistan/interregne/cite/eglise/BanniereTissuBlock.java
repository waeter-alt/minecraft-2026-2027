package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.kit.KitFacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * The cloth imperial banner ({@code banniere_imperiale_tissu}), about 5 blocks wide and 9 high, hung from its block by the
 * top, back to the wall, front toward {@code facing}; it waves a little (GeckoLib, {@code client/cite/BanniereTissuRenderer}).
 * The cloth has no collision: only its rod, the block itself, can be targeted.
 */
public class BanniereTissuBlock extends KitFacingBlock implements EntityBlock
{
    public static final String ID = "banniere_imperiale_tissu";

    private static final List<double[]> BOX = List.of(new double[] {0, 12, 12, 16, 16, 16});

    public BanniereTissuBlock(final Properties properties)
    {
        super(properties, BOX);
    }

    @Override
    protected RenderShape getRenderShape(final BlockState state)
    {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getCollisionShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
    {
        return Shapes.empty();
    }

    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state)
    {
        return new BanniereTissuBlockEntity(pos, state);
    }
}
