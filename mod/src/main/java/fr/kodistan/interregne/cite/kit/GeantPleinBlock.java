package fr.kodistan.interregne.cite.kit;

import fr.kodistan.interregne.cite.build.Geant;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The filler of giant pieces ({@code geant_plein}): invisible, solid, letting light through, without item or loot. Every
 * cell of a piece that is not a tile anchor holds one, so the piece is solid all through.
 */
public class GeantPleinBlock extends Block
{
    public static final String ID = "geant_plein";

    public GeantPleinBlock(final Properties properties)
    {
        super(properties);
    }

    @Override
    protected RenderShape getRenderShape(final BlockState state)
    {
        return RenderShape.INVISIBLE;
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
        return 1.0F;
    }
}
