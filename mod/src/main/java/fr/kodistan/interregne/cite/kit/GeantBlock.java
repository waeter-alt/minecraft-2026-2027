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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One tile of a giant piece ({@link Geant}): the blockstate of {@code part} draws that tile's model, turned by
 * {@code facing}. One block per piece; the part property is shared by all (0..63) because a property sized per piece
 * would be read before the subclass fields exist. Parts past the piece's last tile point to an empty model.
 * <p>
 * Its shape is the box of its tile's cubes within the anchor cell ({@link Geant#boite}): none when the anchor is
 * empty, so the tile of a hollow piece leaves no invisible solid cube in the void.
 * <p>
 * Breaking one cell breaks the whole piece, through {@link #playerWillDestroy} only: {@code onRemove} also runs when
 * the city generator rewrites the world, and would empty freshly placed pieces.
 */
public class GeantBlock extends Block
{
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, Geant.MAX_TUILES - 1);

    private final String piece;
    private final VoxelShape[] formes = new VoxelShape[Geant.MAX_TUILES * 4];

    public GeantBlock(final Properties properties, final String piece)
    {
        super(properties);
        this.piece = piece;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, 0));
        final Geant.Piece p = Geant.piece(piece);
        for (int part = 0; part < Geant.MAX_TUILES; part++)
        {
            final int[] b = part < p.tuiles() ? Geant.boite(p, part) : null;
            for (final Direction out : Direction.Plane.HORIZONTAL)
            {
                formes[part * 4 + Geant.quarterTurns(out)] = forme(b, out);
            }
        }
    }

    /**
     * A box in pixels of the model frame (facing north), turned like the blockstate toward {@code out}.
     */
    public static VoxelShape forme(final int[] b, final Direction out)
    {
        if (b == null)
        {
            return Shapes.empty();
        }
        double x0 = b[0];
        double x1 = b[3];
        double z0 = b[2];
        double z1 = b[5];
        for (int i = 0; i < Geant.quarterTurns(out); i++)
        {
            // a quarter turn clockwise seen from above, as Geant.offset: (x, z) -> (16 - z, x)
            final double nx0 = 16 - z1;
            final double nx1 = 16 - z0;
            z0 = x0;
            z1 = x1;
            x0 = nx0;
            x1 = nx1;
        }
        return Shapes.box(x0 / 16, b[1] / 16.0, z0 / 16, x1 / 16, b[4] / 16.0, z1 / 16);
    }

    private VoxelShape forme(final BlockState state)
    {
        return formes[state.getValue(PART) * 4 + Geant.quarterTurns(state.getValue(FACING))];
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
    {
        return forme(state);
    }

    @Override
    protected VoxelShape getCollisionShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context)
    {
        return forme(state);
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
        // a full tile box would darken the ambient occlusion of the neighbouring tiles' faces
        return 1.0F;
    }

    @Override
    protected BlockState rotate(final BlockState state, final Rotation rotation)
    {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
}
