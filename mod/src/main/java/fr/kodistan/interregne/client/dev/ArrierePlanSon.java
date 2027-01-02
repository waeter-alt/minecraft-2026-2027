package fr.kodistan.interregne.client.dev;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;

/**
 * Says once in the log that a hidden client is mute (OptionsArrierePlanMixin), as OpenAL itself sees it: the listener's
 * gain is the master volume the sound engine applied. The proof a check run leaves behind, read in run/client/logs.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ArrierePlanSon
{
    private static int ticks;

    private ArrierePlanSon()
    {
    }

    /** Each horn the sound engine is asked for, once per line: what a hidden client would have been heard playing. */
    @SubscribeEvent
    public static void onPlay(final net.neoforged.neoforge.client.event.sound.PlaySoundEvent event)
    {
        if (ArrierePlan.ACTIF && event.getSound() != null && event.getSound().getLocation().getPath().contains("horn"))
        {
            InterregneMod.LOGGER.info("[son] joué : {}", event.getSound().getLocation());
        }
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        // Forty ticks: well after the sound engine has loaded and set the listener's gain
        if (!ArrierePlan.ACTIF || ticks < 0 || ++ticks < 40)
        {
            return;
        }
        ticks = -1;
        final Minecraft mc = Minecraft.getInstance();
        final float stored = mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).get().floatValue();
        float gain = -1F;
        try
        {
            AL.getCapabilities();
            gain = AL10.alGetListenerf(AL10.AL_GAIN);
        }
        catch (final IllegalStateException noContext)
        {
            // No OpenAL device (no sound card): the client is mute anyway
        }
        InterregneMod.LOGGER.info("Client caché : son coupé (volume général effectif {}, gain OpenAL {}, options.txt garde {})",
            mc.options.getSoundSourceVolume(SoundSource.MASTER), gain, stored);
    }
}
