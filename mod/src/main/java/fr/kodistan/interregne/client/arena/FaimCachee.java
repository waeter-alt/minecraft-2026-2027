package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** No food bar in an arena, nor what AppleSkin draws over it: there is no hunger there. */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class FaimCachee
{
    private static final String APPLESKIN = "appleskin";

    private FaimCachee()
    {
    }

    static boolean hunger(final ResourceLocation layer)
    {
        return VanillaGuiLayers.FOOD_LEVEL.equals(layer) || APPLESKIN.equals(layer.getNamespace());
    }

    @SubscribeEvent
    public static void onLayer(final RenderGuiLayerEvent.Pre event)
    {
        if (hunger(event.getName()) && ClientArena.inArena())
        {
            event.setCanceled(true);
        }
    }
}
