package fr.kodistan.interregne.ecurie;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * A mount moves by its own size and ignores its rider's head: under a ledge or a low ceiling it lands in the block. In the
 * saddle that neither hurts nor blackens the screen. A stable's horse caught in a wall is moved out of it instead of being hurt.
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
        else if (event.getSource().is(DamageTypes.IN_WALL) && event.getEntity().level() instanceof ServerLevel level && Montures.de(event.getEntity()) != null)
        {
            event.setCanceled(true);
            degager(level, event.getEntity());
        }
    }

    /** A building set where the horse was waiting (the town hall, founded from the saddle) walled it in: out to the nearest open ground. */
    public static void degager(final ServerLevel level, final LivingEntity horse)
    {
        for (int rayon = 0; rayon <= 24; rayon++)
        {
            for (final BlockPos pas : BlockPos.betweenClosed(-rayon, 0, -rayon, rayon, 0, rayon))
            {
                if (Math.max(Math.abs(pas.getX()), Math.abs(pas.getZ())) != rayon || !level.hasChunkAt(horse.blockPosition().offset(pas)))
                {
                    continue;
                }
                final BlockPos sol = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, horse.blockPosition().offset(pas));
                // Beside the building, not on its roof
                if (Math.abs(sol.getY() - horse.getY()) <= 4 && level.getFluidState(sol.below()).isEmpty()
                      && level.noCollision(horse, horse.getDimensions(horse.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(sol))))
                {
                    horse.teleportTo(sol.getX() + 0.5D, sol.getY(), sol.getZ() + 0.5D);
                    horse.fallDistance = 0;
                    return;
                }
            }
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
