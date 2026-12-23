package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.kit.KitFacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import java.util.List;

/**
 * A bulb of the casino sign ({@code ampoule_casino}): its socket is the block model, its globe is drawn lit or dark by the
 * renderer from the game time ({@link Ampoules}). The phase is a blockstate property because the city canvases only place
 * block states; the generator alternates it along the frame. Its light stays at 10: the blinking never relights the world.
 */
public class AmpouleBlock extends KitFacingBlock implements EntityBlock
{
    public static final String ID = "ampoule_casino";
    public static final BooleanProperty PHASE = BooleanProperty.create("phase");

    /** Socket against the wall (block facing north: wall to the south). */
    private static final List<double[]> BOX = List.of(new double[] {5, 5, 10, 11, 11, 16});

    public AmpouleBlock(final Properties properties)
    {
        super(properties, BOX);
        registerDefaultState(defaultBlockState().setValue(PHASE, false));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder)
    {
        super.createBlockStateDefinition(builder);
        builder.add(PHASE);
    }

    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state)
    {
        return new AmpouleBlockEntity(pos, state);
    }
}
