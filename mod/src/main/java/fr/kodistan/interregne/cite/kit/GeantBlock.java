package fr.kodistan.interregne.cite.kit;

import fr.kodistan.interregne.cite.build.Geant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * One tile of a giant piece ({@link Geant}): the blockstate of {@code part} draws that tile's model, turned by
 * {@code facing}. One block per piece; the part property is shared by all (0..63) because a property sized per piece
 * would be read before the subclass fields exist. Parts past the piece's last tile point to an empty model.
 * <p>
 * Breaking one cell breaks the whole piece, through {@link #playerWillDestroy} only: {@code onRemove} also runs when
 * the city generator rewrites the world, and would empty freshly placed pieces.
 */
public class GeantBlock extends Block
{
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, Geant.MAX_TUILES - 1);

    private final String piece;

    public GeantBlock(final Properties properties, final String piece)
    {
        super(properties);
        this.piece = piece;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, 0));
    }

    /**
     * The id of the piece in geants.json, which is also this block's id.
     */
    public String piece()
    {
        return piece;
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(FACING, PART);
    }

    @Override
    public BlockState playerWillDestroy(final Level level, final BlockPos pos, final BlockState state, final Player player)
    {
        if (!level.isClientSide)
        {
            Geant.casser(level, pos, state);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected boolean propagatesSkylightDown(final BlockState state, final BlockGetter level, final BlockPos pos)
    {
        return true;
    }

    @Override
    protected float getShadeBrightness(final BlockState state, final BlockGetter level, final BlockPos pos)
    {
        // a full collision box would darken the ambient occlusion of the neighbouring tiles' faces
        return 1.0F;
    }

    @Override
    protected BlockState rotate(final BlockState state, final Rotation rotation)
    {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
}
