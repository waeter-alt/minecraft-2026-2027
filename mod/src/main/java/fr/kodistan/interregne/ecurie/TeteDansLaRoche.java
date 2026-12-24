package fr.kodistan.interregne.ecurie;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * A mount moves by its own size and ignores its rider's head: under a ledge or a low ceiling it lands in the block. In the
 * saddle that neither hurts nor blackens the screen.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class TeteDansLaRoche
{
    private TeteDansLaRoche()
    {
    }

    @SubscribeEvent
    public static void onIncomingDamage(final LivingIncomingDamageEvent event)
    {
        if (event.getEntity() instanceof Player player && player.isPassenger() && event.getSource().is(DamageTypes.IN_WALL))
        {
            event.setCanceled(true);
        }
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Ecran
    {
        private Ecran()
        {
        }

        @SubscribeEvent
        public static void onOverlay(final RenderBlockScreenEffectEvent event)
        {
            if (event.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.BLOCK && event.getPlayer().isPassenger())
            {
                event.setCanceled(true);
            }
        }
    }
}
