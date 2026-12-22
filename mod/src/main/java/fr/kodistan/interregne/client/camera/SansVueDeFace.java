package fr.kodistan.interregne.client.camera;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Rule of the whole mod: the change-view key only toggles first person and third person from behind, the vanilla
 * front view is gone. Vanilla handles the key inside the client tick, before any frame is drawn, so putting the view
 * one step further at the end of the tick means the front view is never rendered.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class SansVueDeFace
{
    private SansVueDeFace()
    {
    }

    /** The view to keep: the front view is skipped to the next one in the vanilla cycle (first person). */
    public static CameraType corriger(final CameraType type)
    {
        return type == CameraType.THIRD_PERSON_FRONT ? type.cycle() : type;
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        final CameraType type = mc.options.getCameraType();
        final CameraType corrige = corriger(type);
        if (corrige != type)
        {
            mc.options.setCameraType(corrige);
            // What vanilla does when the key crosses between first and third person: the spectator shader of the
            // entity being watched (creeper, spider…) only shows in first person.
            mc.gameRenderer.checkEntityPostEffect(corrige.isFirstPerson() ? mc.getCameraEntity() : null);
            mc.levelRenderer.needsUpdate();
        }
    }
}
