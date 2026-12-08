package fr.kodistan.interregne.cite.boutiques;

import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.economy.BankCounterBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * The banker has no shop: speaking to him opens the player's account at the nearest counter of the Imperial Bank
 * (the same window and the same server checks as the counter itself, distance included).
 */
final class Banquier implements ShopBehaviour
{
    /** How far from the banker his counter may stand. */
    static final int RANGE = 4;

    @Override
    public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
    {
        final BlockPos counter = counterNear(vendor);
        if (counter == null)
        {
            player.sendSystemMessage(Component.literal("Le banquier : « Mon guichet est fermé pour l'instant. »").withStyle(ChatFormatting.GRAY));
            return true;
        }
        BankCounterBlock.sendAccount(player, counter);
        return true;
    }

    @Nullable
    static BlockPos counterNear(final ShopkeeperEntity vendor)
    {
        final BlockPos center = vendor.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (final BlockPos pos : BlockPos.betweenClosed(center.offset(-RANGE, -2, -RANGE), center.offset(RANGE, 2, RANGE)))
        {
            if (vendor.level().getBlockState(pos).getBlock() instanceof BankCounterBlock && pos.distSqr(center) < bestDistance)
            {
                bestDistance = pos.distSqr(center);
                best = pos.immutable();
            }
        }
        return best;
    }
}
