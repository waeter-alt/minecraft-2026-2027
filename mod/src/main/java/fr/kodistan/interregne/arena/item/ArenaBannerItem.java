package fr.kodistan.interregne.arena.item;

import fr.kodistan.interregne.arena.ArenaReinforcements;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The reinforcement banner (mod/docs/mode-pvp.md, 5.6), a rare item of the golden pedestal and the airdrops: used on a
 * block it is planted there, used in the air at the player's feet. Planting is the server's call
 * ({@link ArenaReinforcements#plant}); the item goes only when it worked.
 */
public class ArenaBannerItem extends Item
{
    public ArenaBannerItem(final Properties properties)
    {
        super(properties);
    }

    @Override
    public InteractionResult useOn(final UseOnContext context)
    {
        final BlockPos above = context.getClickedPos().relative(context.getClickedFace());
        if (context.getPlayer() == null)
        {
            return InteractionResult.PASS;
        }
        return plant(context.getPlayer(), context.getItemInHand(), Vec3.atBottomCenterOf(above))
          ? InteractionResult.sidedSuccess(context.getLevel().isClientSide) : InteractionResult.FAIL;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand)
    {
        final ItemStack stack = player.getItemInHand(hand);
        return plant(player, stack, player.position()) ? InteractionResultHolder.sidedSuccess(stack, level.isClientSide)
          : InteractionResultHolder.fail(stack);
    }

    private static boolean plant(final Player player, final ItemStack stack, final Vec3 at)
    {
        if (!(player instanceof ServerPlayer server))
        {
            return true;
        }
        final Component refusal = ArenaReinforcements.plant(server, at);
        if (refusal != null)
        {
            server.displayClientMessage(refusal, true);
            return false;
        }
        stack.shrink(1);
        return true;
    }
}
