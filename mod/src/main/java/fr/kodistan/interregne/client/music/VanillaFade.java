package fr.kodistan.interregne.client.music;

import fr.kodistan.interregne.mixin.client.SoundEngineAccessor;
import fr.kodistan.interregne.mixin.client.SoundManagerAccessor;
import fr.kodistan.interregne.music.Passage;
import fr.kodistan.interregne.music.Voice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * Fades Minecraft's own music away when a zone takes over, as long as the zone's track fades in, instead of cutting it.
 */
final class VanillaFade
{
    @Nullable
    private SoundInstance fading;
    private Voice voice = new Voice(false);

    /**
     * One tick of the fade.
     *
     * @return false once this music is silent (or not playing): it can be stopped
     */
    boolean tick(@Nullable final SoundInstance playing, final Passage passage)
    {
        final Minecraft mc = Minecraft.getInstance();
        final ChannelAccess.ChannelHandle channel = playing == null ? null
          : ((SoundEngineAccessor) ((SoundManagerAccessor) mc.getSoundManager()).interregne$moteur()).interregne$canaux().get(playing);
        if (channel == null)
        {
            fading = null;
            return false;
        }
        if (mc.isPaused())
        {
            return true;
        }
        if (fading != playing)
        {
            fading = playing;
            voice = new Voice(false);
            voice.fadeIn(1, passage.croise());
            voice.tick();
            voice.fadeOut(passage.entree(), passage.croise());
        }
        voice.tick();
        if (voice.gone())
        {
            fading = null;
            return false;
        }
        final float volume = Mth.clamp(playing.getVolume() * mc.options.getSoundSourceVolume(playing.getSource()), 0F, 1F) * voice.volume();
        channel.execute(c -> c.setVolume(volume));
        return true;
    }

    /**
     * Its level now, 0 when no music of Minecraft's is fading.
     */
    float volume()
    {
        return fading == null ? 0F : voice.volume();
    }
}
