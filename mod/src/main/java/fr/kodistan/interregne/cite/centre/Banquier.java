package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.economy.BankCounterBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The banker of the Imperial Bank: right-click opens the player's account, as the wickets do. He serves from the nearest wicket
 * (a {@code guichet_imperial} block within a few blocks of him), so the account window obeys the wicket's own distance and
 * ownership rules; with no wicket near, he is just a vendor.
 */
public final class Banquier implements ShopBehaviour
{
    public static final String VENDOR = "banquier";

    /**
     * How far from the banker a wicket may stand.
     */
    private static final int REACH = 6;

    @Override
    public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
    {
        // Nearest to the player, not the banker: the bank only honours actions within 8 blocks of the wicket.
        final BlockPos wicket = counterNear(vendor.level(), player.blockPosition());
        if (wicket == null || player.distanceToSqr(wicket.getCenter()) > 7 * 7)
        {
            return false;
        }
        BankCounterBlock.sendAccount(player, wicket);
        return true;
    }

    /**
     * The wicket nearest to a position, or null when there is none within reach.
     */
    @Nullable
    public static BlockPos counterNear(final Level level, final BlockPos from)
    {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (final BlockPos p : BlockPos.betweenClosed(from.offset(-REACH, -2, -REACH), from.offset(REACH, 2, REACH)))
        {
            if (level.getBlockState(p).getBlock() instanceof BankCounterBlock)
            {
                final double d = p.distSqr(from);
                if (d < bestDistance)
                {
                    bestDistance = d;
                    best = p.immutable();
                }
            }
        }
        return best;
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration
    {
        private Registration()
        {
        }

        @SubscribeEvent
        public static void onCommonSetup(final FMLCommonSetupEvent event)
        {
            event.enqueueWork(() -> ShopBehaviour.register(VENDOR, new Banquier()));
        }
    }
}
