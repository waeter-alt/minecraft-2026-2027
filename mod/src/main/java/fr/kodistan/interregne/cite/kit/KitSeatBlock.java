package fr.kodistan.interregne.cite.kit;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

/**
 * A kit block a player sits on with a right click (the benches, {@code "assise"} in the kit catalogue). Sneaking stands
 * the player up, as for any mount; sneaking while clicking leaves the bench alone, so blocks can still be placed against it.
 */
public class KitSeatBlock extends KitFacingBlock
{
    public KitSeatBlock(final Properties properties, final List<double[]> boxes)
    {
        super(properties, boxes);
    }

    @Override
    protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hit)
    {
        if (player.isShiftKeyDown() || player.isPassenger() || !level.getEntitiesOfClass(Siege.class, new AABB(pos)).isEmpty())
        {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide)
        {
            final Siege seat = Siege.on(level, pos);
            level.addFreshEntity(seat);
            if (!player.startRiding(seat))
            {
                seat.discard();
                return InteractionResult.PASS;
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
