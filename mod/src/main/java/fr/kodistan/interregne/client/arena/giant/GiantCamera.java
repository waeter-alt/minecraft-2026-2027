package fr.kodistan.interregne.client.arena.giant;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.giant.GiantAnimatable;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Third person while the local player is a giant (docs/oneshot/arenes-geant-conception.md, 4.1): a giant seen from its
 * own eyes would only show its fists. First person is put back to the back view, even after F5; the view from before
 * comes back at the Rage's end, only if it was changed here. Shoulder Surfing already works in the back view: left as
 * it is.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class GiantCamera
{
    /** The view to give back at the end, null when this class changed nothing. */
    @Nullable
    private static CameraType before;

    private GiantCamera()
    {
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null)
        {
            return;
        }
        if (GiantAnimatable.isGiant(mc.player))
        {
            if (mc.options.getCameraType() == CameraType.FIRST_PERSON)
            {
                if (before == null)
                {
                    before = CameraType.FIRST_PERSON;
                }
                set(mc, CameraType.THIRD_PERSON_BACK);
            }
        }
        else
        {
            giveBack(mc);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        giveBack(Minecraft.getInstance());
    }

    private static void giveBack(final Minecraft mc)
    {
        if (before != null)
        {
            final CameraType view = before;
            before = null;
            set(mc, view);
        }
    }

    private static void set(final Minecraft mc, final CameraType view)
    {
        if (mc.options.getCameraType() == view)
        {
            return;
        }
        final boolean wasFirst = mc.options.getCameraType().isFirstPerson();
        mc.options.setCameraType(view);
        if (wasFirst != view.isFirstPerson())
        {
            // As vanilla's F5 does when it crosses first person
            mc.levelRenderer.needsUpdate();
        }
    }
}
