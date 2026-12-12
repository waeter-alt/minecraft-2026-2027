package fr.kodistan.interregne.client.music;

import fr.kodistan.interregne.music.Fade;
import fr.kodistan.interregne.music.Voice;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * One track played for a zone (the city's theme, a colony's track). It is played by the sound engine in the MUSIC
 * category, so the player's "Musique" slider governs it like any other music, and it carries its own fades because
 * Minecraft's music manager cuts a track dead.
 */
final class ZoneMusicInstance extends AbstractTickableSoundInstance
{
    private final ResourceLocation event;
    private final Voice voice;
    private int age;
    private int polls;

    /**
     * @param loop    true for the city's theme, which plays until the player leaves
     * @param waiting true while another track is still fading out: this one plays on in silence until it is gone
     */
    ZoneMusicInstance(final ResourceLocation event, final boolean loop, final boolean waiting)
    {
        super(SoundEvent.createVariableRangeEvent(event), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
        this.event = event;
        this.looping = loop;
        this.delay = 0;
        // Music, not a sound in the world: heard the same everywhere, wherever the player stands
        this.attenuation = SoundInstance.Attenuation.NONE;
        this.relative = true;
        this.voice = new Voice(waiting);
        // Never zero when handed to the engine, which skips a sound that starts silent; the first tick sets the real volume
        this.volume = Fade.FLOOR;
    }

    @Override
    public void tick()
    {
        age++;
        voice.tick();
        volume = voice.volume();
        if (voice.gone())
        {
            stop();
        }
    }

    /**
     * Lets the track fade away over this many ticks, then stops it.
     */
    void fadeOut(final int ticks)
    {
        voice.fadeOut(ticks);
    }

    Voice voice()
    {
        return voice;
    }

    /**
     * Stops it at once (leaving the world).
     */
    void cut()
    {
        stop();
    }

    /**
     * Counts ClientMusic's looks at this track, which go on even when the engine never plays it (Music slider at zero):
     * such a track never ticks, so its own age stays at zero.
     */
    int poll()
    {
        return ++polls;
    }

    ResourceLocation event()
    {
        return event;
    }

    float level()
    {
        return voice.level();
    }

    /**
     * The volume handed to the sound engine this tick, before the event's own volume and the sliders.
     */
    float rawVolume()
    {
        return volume;
    }

    boolean isFadingOut()
    {
        return voice.fadingOut();
    }

    boolean isHeld()
    {
        return voice.held();
    }

    /**
     * Ticks since it was created: the sound engine needs a moment before it reports the track as playing.
     */
    int age()
    {
        return age;
    }
}
