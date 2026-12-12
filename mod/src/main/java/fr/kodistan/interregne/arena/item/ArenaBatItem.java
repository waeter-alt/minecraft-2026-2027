package fr.kodistan.interregne.arena.item;

import fr.kodistan.interregne.arena.ArenaBat;
import fr.kodistan.interregne.arena.BatKnockback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.function.Predicate;

/**
 * The baseball bat (mod/docs/mode-pvp.md, 5.5): a left click pushes back, held right click charges it like a bow, the
 * release (or a left click while charging, BatClientParts) swings. Everything
 * else (who carries it, its 30 s, the hit) is {@link ArenaBat}'s, in the session: the stack itself holds nothing, so
 * making a new one never loses the timer.
 */
public class ArenaBatItem extends Item
{
    /** Long enough never to end on its own: the swing is the release. */
    private static final int USE_TICKS = 72_000;

    /** The client says when a stack glows (full charge); false on a server, where nothing is drawn. */
    private static volatile Predicate<ItemStack> foil = stack -> false;

    public ArenaBatItem(final Properties properties)
    {
        super(properties);
    }

    public static void setFoil(final Predicate<ItemStack> predicate)
    {
        foil = predicate;
    }

    @Override
    public UseAnim getUseAnimation(final ItemStack stack)
    {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity entity)
    {
        return USE_TICKS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(final Level level, final Player player, final InteractionHand hand)
    {
        final ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND)
        {
            return InteractionResultHolder.pass(stack);
        }
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer server)
        {
            ArenaBat.onChargeStart(server);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void releaseUsing(final ItemStack stack, final Level level, final LivingEntity entity, final int timeLeft)
    {
        if (!level.isClientSide() && entity instanceof ServerPlayer player)
        {
            ArenaBat.swing(player, BatKnockback.charge(getUseDuration(stack, entity) - timeLeft));
        }
    }

    /** A plain left click that lands pushes the victim back plainly (ArenaBat#tap). */
    @Override
    public boolean hurtEnemy(final ItemStack stack, final LivingEntity target, final LivingEntity attacker)
    {
        if (!attacker.level().isClientSide())
        {
            ArenaBat.tap(attacker, target);
        }
        return true;
    }

    @Override
    public boolean isFoil(final ItemStack stack)
    {
        return foil.test(stack) || super.isFoil(stack);
    }
}
