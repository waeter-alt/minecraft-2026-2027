package fr.kodistan.interregne.cite.entrepots;

import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.region.Crates;
import fr.kodistan.interregne.region.MarketBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * The clerk of the Entrepôts de la Couronne: talking to him opens the counter beside him, the same window as a click on it.
 */
public final class CommisEntrepots implements ShopBehaviour
{
    public static final String VENDOR = "commis_entrepots";
    /** How far from the clerk his counter is looked for. */
    public static final int REACH = 12;

    @Override
    public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
    {
        final BlockPos counter = counterNear(player.serverLevel(), vendor.blockPosition());
        if (counter == null)
        {
            player.sendSystemMessage(Component.literal("Le commis : « Le comptoir est fermé pour l'inventaire, repassez plus tard. »").withStyle(ChatFormatting.GOLD));
            return true;
        }
        MarketBlock.open(player, counter);
        return true;
    }

    /**
     * The nearest {@code comptoir_entrepots} within {@link #REACH} blocks across and 4 up or down, or null.
     */
    @Nullable
    public static BlockPos counterNear(final ServerLevel level, final BlockPos at)
    {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (final BlockPos pos : BlockPos.betweenClosed(at.offset(-REACH, -4, -REACH), at.offset(REACH, 4, REACH)))
        {
            if (level.getBlockState(pos).is(Crates.COMPTOIR.get()))
            {
                final double d = pos.distSqr(at);
                if (d < bestDistance)
                {
                    bestDistance = d;
                    best = pos.immutable();
                }
            }
        }
        return best;
    }
}
