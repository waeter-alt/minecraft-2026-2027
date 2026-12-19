package fr.kodistan.interregne.client.hut.membres;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.Net;
import fr.kodistan.interregne.politics.membres.Abandon;
import fr.kodistan.interregne.politics.membres.AbandonPaquets;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;

/**
 * Client side of the abandoned town (lot 4 of tuto-suite): the list of abandoned towns, the town hall click stopped on
 * this side (the server, which gets the click anyway, answers with {@link VilleAbandonneeScreen}), the claim's answer.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class AbandonClient
{
    private AbandonClient()
    {
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Init
    {
        private Init()
        {
        }

        @SubscribeEvent
        public static void onSetup(final FMLClientSetupEvent event)
        {
            Net.onClient(AbandonPaquets.Liste.TYPE, p -> Abandon.vues(p.villes()));
            Net.onClient(AbandonPaquets.Ouvrir.TYPE, p -> Minecraft.getInstance().setScreen(new VilleAbandonneeScreen(p)));
            Net.onClient(AbandonPaquets.Reponse.TYPE, p -> {
                if (Minecraft.getInstance().screen instanceof final VilleAbandonneeScreen ecran)
                {
                    ecran.reponse(p);
                }
            });
        }
    }

    /** Neither MineColonies' town hall window nor its refusal: the server sends our screen. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onClic(final PlayerInteractEvent.RightClickBlock event)
    {
        if (!event.getLevel().isClientSide() || event.getLevel().getBlockState(event.getPos()).getBlock() != ModBlocks.blockHutTownHall)
        {
            return;
        }
        final IColony ville = IColonyManager.getInstance().getIColony(event.getLevel(), event.getPos());
        if (ville != null && Abandon.vue(ville.getID()))
        {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        Abandon.vues(List.of());
    }
}
