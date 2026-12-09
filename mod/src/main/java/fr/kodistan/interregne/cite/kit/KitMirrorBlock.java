package fr.kodistan.interregne.cite.kit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The diagonal half-timber wall: a full cube whose beam goes one way or the other ({@code miroir}). Placed by hand
 * the beam follows the player's axis; an empty hand flips it.
 */
public class KitMirrorBlock extends Block
{
    public static final BooleanProperty MIROIR = BooleanProperty.create("miroir");

    public KitMirrorBlock(final Properties properties)
    {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(MIROIR, false));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(MIROIR);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context)
    {
        return defaultBlockState().setValue(MIROIR, context.getHorizontalDirection().getAxis() == Direction.Axis.X);
    }

    @Override
    protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hit)
    {
        if (!player.getMainHandItem().isEmpty())
        {
            return InteractionResult.PASS;
        }
        level.setBlock(pos, state.cycle(MIROIR), Block.UPDATE_ALL);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
