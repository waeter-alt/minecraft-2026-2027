package fr.kodistan.interregne.client.music;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.ArrierePlan;
import fr.kodistan.interregne.music.Fade;
import fr.kodistan.interregne.music.MusiqueDurees;
import fr.kodistan.interregne.music.Voice;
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

import javax.sound.sampled.AudioFormat;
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
    private final Voice voice;
    private final int startTicks;
    private int age;
    private int polls;
    /**
     * Ticks this track has been heard, from {@link #startTicks} on.
     */
    private int heard;
    private volatile boolean ready;

    /**
     * @param loop    true for the city's theme, which plays until the player leaves
     * @param waiting true while another track is still fading out: this one plays on in silence until it is gone
     * @param startTicks where a looped track is taken up again, in ticks of listening; 0 for its beginning
     */
    ZoneMusicInstance(final ResourceLocation event, final boolean loop, final boolean waiting, final int startTicks)
    {
        super(SoundEvent.createVariableRangeEvent(event), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
        this.event = event;
        this.looping = loop;
        this.delay = 0;
        // Music, not a sound in the world: heard the same everywhere, wherever the player stands
        this.attenuation = SoundInstance.Attenuation.NONE;
        this.relative = true;
        this.voice = new Voice(waiting);
        this.startTicks = startTicks;
        // Never zero when handed to the engine, which skips a sound that starts silent; the first tick sets the real volume
        this.volume = Fade.FLOOR;
    }

    @Override
    public void tick()
    {
        age++;
        if (ready)
        {
            heard++;
        }
        voice.tick();
        volume = voice.volume();
        if (voice.gone())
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
        return openStream(buffers, sound, loop).thenApply(stream ->
        {
            ready = true;
            return stream;
        });
    }

    private CompletableFuture<AudioStream> openStream(final SoundBufferLibrary buffers, final Sound sound, final boolean loop)
    {
        if (!loop)
        {
            return buffers.getStream(sound.getPath(), false);
        }
        final ResourceProvider resources = Minecraft.getInstance().getResourceManager();
        return CompletableFuture.supplyAsync(() -> LoopedAudioStream.open(resources, event.getPath(), sound.getPath()), Util.nonCriticalIoPool())
            .thenCompose(looped -> looped == null ? buffers.getStream(sound.getPath(), true) : CompletableFuture.completedFuture(looped))
            .thenApplyAsync(this::takeUp, Util.nonCriticalIoPool());
    }

    /**
     * Brings the stream to {@link #startTicks}, off the sound thread: the samples before it have to be decoded. A file looped
     * whole needs its length ({@link MusiqueDurees}) to fold the turns already heard; without it, it starts over.
     */
    private AudioStream takeUp(final AudioStream stream)
    {
        if (startTicks <= 0)
        {
            return stream;
        }
        try
        {
            if (stream instanceof final LoopedAudioStream looped)
            {
                looped.seek(startTicks);
                return stream;
            }
            final int length = MusiqueDurees.ticks(event.getPath().substring("music.".length()).replace('.', '/'));
            if (length > 0)
            {
                final AudioFormat format = stream.getFormat();
                long left = (long) (startTicks % length * (double) format.getFrameRate() / 20) * format.getFrameSize();
                while (left > 0)
                {
                    final int read = stream.read((int) Math.min(left, 1 << 18)).remaining();
                    if (read == 0)
                    {
                        break;
                    }
                    left -= read;
                }
            }
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("Musique « {} » : reprise impossible", event.getPath(), e);
        }
        return stream;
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
     * Lets the track fade away over this many ticks, then stops it.
     */
    void fadeOut(final int ticks)
    {
        voice.fadeOut(ticks);
    }

    /**
     * Whether its samples are there: until then it must stay silent, or it would come in half way up its fade.
     */
    boolean ready()
    {
        return ready;
    }

    /**
     * Where the listener is in it, in ticks of listening.
     */
    int position()
    {
        return startTicks + heard;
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
