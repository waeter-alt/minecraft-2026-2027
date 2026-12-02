package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.kit.KitFacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

/**
 * A panel of the group board: a right-click opens the announcements, wherever the panel stands (they all show the same
 * list). Wall-mounted like the kit's signs: its back is against the wall, the front looks along {@code facing}.
 */
public class GroupBoardBlock extends KitFacingBlock
{
    public GroupBoardBlock(final Properties properties, final List<double[]> boxes)
    {
        super(properties, boxes);
    }

    @Override
    protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hit)
    {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer)
        {
            GroupBoardService.open(serverPlayer, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
