package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.kit.KitBlockEntities;
import fr.kodistan.interregne.cite.kit.KitFacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * A city clock whose hands follow the game time: {@code horloge_clocher} (hands only, set at the centre of the giant dial
 * {@code cadran_clocher} of the bell tower) and {@code horloge_lanternon} (dial of 4 blocks and hands, on the auction
 * house's lantern). Drawn by GeckoLib ({@code client/cite/HorlogeRenderer}); its front looks toward {@code facing}.
 */
public class HorlogeBlock extends KitFacingBlock implements EntityBlock
{
    public static final String CLOCHER = "horloge_clocher";
    public static final String LANTERNON = "horloge_lanternon";

    /** A plate against the wall (block facing north: wall to the south). */
    private static final List<double[]> BOX = List.of(new double[] {0, 0, 14, 16, 16, 16});

    private final boolean lanternon;

    public HorlogeBlock(final Properties properties, final boolean lanternon)
    {
        super(properties, BOX);
        this.lanternon = lanternon;
    }

    public boolean lanternon()
    {
        return lanternon;
    }

    @Override
    protected RenderShape getRenderShape(final BlockState state)
    {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state)
    {
        return new HorlogeBlockEntity(lanternon ? KitBlockEntities.HORLOGE_LANTERNON.get() : KitBlockEntities.HORLOGE_CLOCHER.get(), pos, state);
    }
}
