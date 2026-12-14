package fr.kodistan.interregne.client.music;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.ArrierePlan;
import fr.kodistan.interregne.music.Fade;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * One track played for a zone (the city's theme, a colony's track). It is played by the sound engine in the MUSIC
 * category, so the player's "Musique" slider governs it like any other music, and it carries its own fades because
 * Minecraft's music manager cuts a track dead.
 */
final class ZoneMusicInstance extends AbstractTickableSoundInstance
{
    private static final Set<ResourceLocation> REHEARSED = new HashSet<>();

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
     * A looped track with loop points (the arenas') plays its intro once and then loops in time, instead of starting the
     * whole file over. Without points, or on another file than theirs, the engine's own stream as before.
     */
    @Override
    public CompletableFuture<AudioStream> getStream(final SoundBufferLibrary buffers, final Sound sound, final boolean loop)
    {
        if (!loop)
        {
            return buffers.getStream(sound.getPath(), false);
        }
        final ResourceProvider resources = Minecraft.getInstance().getResourceManager();
        return CompletableFuture.supplyAsync(() -> LoopedAudioStream.open(resources, event.getPath(), sound.getPath()), Util.nonCriticalIoPool())
            .thenCompose(looped -> looped == null ? buffers.getStream(sound.getPath(), true) : CompletableFuture.completedFuture(looped));
    }

    @Override
    public WeighedSoundEvents resolve(final SoundManager manager)
    {
        final WeighedSoundEvents events = super.resolve(manager);
        if (ArrierePlan.ACTIF && looping && events != null && Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER) <= 0F
              && REHEARSED.add(event))
        {
            rehearse(getSound().getPath());
        }
        return events;
    }

    /**
     * A hidden test client is muted, and the engine then drops every sound before asking for its stream: ask for it here
     * and read past the loop seam, so the log of an automated run still shows what a player would hear.
     */
    private void rehearse(final ResourceLocation file)
    {
        final ResourceProvider resources = Minecraft.getInstance().getResourceManager();
        Util.nonCriticalIoPool().execute(() ->
        {
            try (LoopedAudioStream looped = LoopedAudioStream.open(resources, event.getPath(), file))
            {
                while (looped != null && looped.loops() == 0)
                {
                    looped.read(1 << 18);
                }
            }
            catch (final IOException e)
            {
                InterregneMod.LOGGER.warn("Client de test muet : « {} » illisible", event.getPath(), e);
            }
        });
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
