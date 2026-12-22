package fr.kodistan.interregne.arena.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A launchpad (mod/docs/arenes-gameplay.md, 3.3): a low slab with a glowing arrow, put by the arena's build. The block
 * alone does nothing: the arena file's entry for its position says where it throws ({@code ArenaLaunch}), so that a
 * pad without one is only a slab. Its arrow faces {@link #FACING}, which the build sets towards the landing.
 * Unbreakable, like the rest of the arena. Provisional model, to be made in Blockbench.
 */
public final class ArenaLaunchpadBlock extends HorizontalDirectionalBlock
{
    public static final MapCodec<ArenaLaunchpadBlock> CODEC = simpleCodec(ArenaLaunchpadBlock::new);

    /** The top of the slab, where the feet stand: 3 pixels. */
    public static final double HEIGHT = 3 / 16.0;

    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 3, 16);

    public ArenaLaunchpadBlock(final Properties properties)
    {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec()
    {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context)
    {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
    {
        return SHAPE;
    }

    /** A few sparks rising off the arrow: a pad is seen from afar, even out of the light. */
    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random)
    {
        if (random.nextInt(3) != 0)
        {
            return;
        }
        final Direction facing = state.getValue(FACING);
        final double along = random.nextDouble() * 0.6 - 0.3;
        level.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.5 + facing.getStepX() * along, pos.getY() + HEIGHT + 0.05,
          pos.getZ() + 0.5 + facing.getStepZ() * along, facing.getStepX() * 0.02, 0.06 + random.nextDouble() * 0.04, facing.getStepZ() * 0.02);
    }
}
