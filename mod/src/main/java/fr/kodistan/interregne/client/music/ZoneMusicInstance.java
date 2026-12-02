package fr.kodistan.interregne.client.music;

import fr.kodistan.interregne.music.Fade;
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
    private float level = Fade.FLOOR;
    private boolean fadingOut;
    private int age;

    /**
     * @param loop true for the city's theme, which plays until the player leaves
     */
    ZoneMusicInstance(final ResourceLocation event, final boolean loop)
    {
        super(SoundEvent.createVariableRangeEvent(event), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
        this.event = event;
        this.looping = loop;
        this.delay = 0;
        // Music, not a sound in the world: heard the same everywhere, wherever the player stands
        this.attenuation = SoundInstance.Attenuation.NONE;
        this.relative = true;
        this.volume = level;
    }

    @Override
    public void tick()
    {
        age++;
        level = Fade.step(level, fadingOut);
        volume = Math.max(level, Fade.FLOOR);
        if (fadingOut && level <= 0F)
        {
            stop();
        }
    }

    /**
     * Lets the track fade away, then stops it.
     */
    void fadeOut()
    {
        fadingOut = true;
    }

    /**
     * Stops it at once (leaving the world).
     */
    void cut()
    {
        stop();
    }

    ResourceLocation event()
    {
        return event;
    }

    float level()
    {
        return level;
    }

    boolean isFadingOut()
    {
        return fadingOut;
    }

    /**
     * Ticks since it was created: the sound engine needs a moment before it reports the track as playing.
     */
    int age()
    {
        return age;
    }
}
