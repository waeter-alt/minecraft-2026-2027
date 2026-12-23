package fr.kodistan.interregne.cite.eglise;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The shimmering surface inside a portal frame of the hall. Which portal it is rides on the block state
 * ({@link #PORTAIL}, the place in {@link PortalDefs}), so a building can place it without any data; it has no
 * collision, a click or a step into it uses the portal ({@link PortalService}).
 */
public class PortalBlock extends Block
{
    public static final IntegerProperty                PORTAIL = IntegerProperty.create("portail", 0, PortalDefs.COUNT - 1);
    public static final EnumProperty<Direction.Axis> AXIS    = BlockStateProperties.HORIZONTAL_AXIS;

    private static final VoxelShape ALONG_X = Block.box(0, 0, 7, 16, 16, 9);
    private static final VoxelShape ALONG_Z = Block.box(7, 0, 0, 9, 16, 16);

    public PortalBlock(final Properties properties)
    {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PORTAIL, 0).setValue(AXIS, Direction.Axis.X));
    }

    /**
     * The state for a portal of the hall in a frame whose opening runs along {@code axis}.
     */
    public BlockState of(final int portal, final Direction.Axis axis)
    {
        return defaultBlockState().setValue(PORTAIL, portal).setValue(AXIS, axis);
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(PORTAIL, AXIS);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context)
    {
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
    {
        return state.getValue(AXIS) == Direction.Axis.X ? ALONG_X : ALONG_Z;
    }

    @Override
    protected VoxelShape getCollisionShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
    {
        return Shapes.empty();
    }

    @Override
    protected BlockState rotate(final BlockState state, final Rotation rotation)
    {
        return switch (rotation)
        {
            case COUNTERCLOCKWISE_90, CLOCKWISE_90 -> state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
            default -> state;
        };
    }

    @Override
    protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hit)
    {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer)
        {
            final PortalDefs.Def def = PortalDefs.byIndex(state.getValue(PORTAIL));
            if (def != null)
            {
                serverPlayer.displayClientMessage(Component.literal(PortalService.use(serverPlayer, def, true, pos).message()), false);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * A player on foot, or the rider of a horse or a boat stepping in: a passenger never touches the block itself, so
     * the mount carries them in (the entry gets them off it).
     */
    @Override
    protected void entityInside(final BlockState state, final Level level, final BlockPos pos, final Entity entity)
    {
        if (level.isClientSide)
        {
            return;
        }
        final ServerPlayer player = entity instanceof ServerPlayer p ? p : entity.getControllingPassenger() instanceof ServerPlayer p ? p : null;
        if (player != null)
        {
            final PortalDefs.Def def = PortalDefs.byIndex(state.getValue(PORTAIL));
            if (def != null)
            {
                PortalService.walkedIn(player, def, pos);
            }
        }
    }
}
