package fr.kodistan.interregne.arena.block;

import com.mojang.serialization.MapCodec;
import fr.kodistan.interregne.arena.ArenaTraps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A trap console (mod/docs/arenes-gameplay.md, 4.4 and 5, item 8): a lever on a desk. A right click fires the trap the
 * open arena's file ties to this position ({@code gimmick.pieges[].consoles}); the light says whether it can be fired
 * ({@link #READY}: green) or is recharging (red), set by {@link ArenaTraps}. The block itself holds nothing: a console
 * that no trap names does nothing. Unbreakable, like the rest of the arena. Its model is a provisional one, to be made in
 * Blockbench; the light's colour is a tint ({@code TrapClientParts}).
 */
public final class ArenaConsoleBlock extends HorizontalDirectionalBlock
{
    public static final MapCodec<ArenaConsoleBlock> CODEC = simpleCodec(ArenaConsoleBlock::new);
    public static final BooleanProperty READY = BooleanProperty.create("pret");

    private static final VoxelShape SHAPE = Shapes.or(box(2, 0, 2, 14, 9, 14), box(1, 9, 1, 15, 11, 15));

    public ArenaConsoleBlock(final Properties properties)
    {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(READY, true));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec()
    {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(FACING, READY);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context)
    {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
    {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hit)
    {
        if (level.isClientSide())
        {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer server))
        {
            return InteractionResult.PASS;
        }
        // Out of a game (a builder in creative) the console is a plain block
        return ArenaTraps.pull(server, pos) == ArenaTraps.Pull.NOT_PLAYING ? InteractionResult.PASS : InteractionResult.CONSUME;
    }
}
