package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.arena.ArenaPickupParts;
import fr.kodistan.interregne.client.arena.PedestalRenderer;
import fr.kodistan.interregne.network.ArenaShakePayload;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the pedestals and bonuses (T8, T9): the pedestal renderer, and the camera shake of a raging player's
 * heavy steps (mod/docs/mode-pvp.md, 5.4), scaled by the vanilla accessibility option "Screen Effect Scale" (0: none).
 */
public final class PickupClientParts
{
    private static float strength;
    private static long startedAt;
    private static int ticks;

    private PickupClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
          event -> event.registerBlockEntityRenderer(ArenaPickupParts.PEDESTAL_ENTITY.get(), PedestalRenderer::new));
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, PickupClientParts::onCamera);
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> ticks = 0);
    }

    /** A raging player's heavy step nearby. */
    public static void onShake(final ArenaShakePayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || payload.ticks() <= 0)
        {
            return;
        }
        final float scale = mc.options.screenEffectScale().get().floatValue();
        final float added = payload.intensity() * scale;
        if (added <= 0)
        {
            return;
        }
        // A step during the last one's fade: the stronger of the two, from now
        strength = Math.max(added, current(mc.level.getGameTime(), 0));
        startedAt = mc.level.getGameTime();
        ticks = payload.ticks();
    }

    private static float current(final long time, final double partialTick)
    {
        if (ticks <= 0)
        {
            return 0;
        }
        final double age = time - startedAt + partialTick;
        return age >= ticks ? 0 : (float) (strength * (1 - age / ticks));
    }

    private static void onCamera(final ViewportEvent.ComputeCameraAngles event)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (ticks <= 0 || mc.level == null)
        {
            return;
        }
        final double age = mc.level.getGameTime() - startedAt + event.getPartialTick();
        final float amount = current(mc.level.getGameTime(), event.getPartialTick());
        if (amount <= 0)
        {
            ticks = 0;
            return;
        }
        final float wave = (float) Math.sin(age * 2.6);
        event.setPitch(event.getPitch() + amount * wave);
        event.setRoll(event.getRoll() + amount * 0.6F * (float) Math.cos(age * 3.1));
    }
}
