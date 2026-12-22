package fr.kodistan.interregne.client.music;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.floats.FloatConsumer;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.nio.ShortBuffer;

/**
 * A track played as an intro once, then {@code [loopStart, loopEnd)} for ever. The last {@code crossfade} frames of the
 * loop are mixed at constant power with the frames that lead into loopStart, so the jump lands on a signal already
 * there. The points are chosen and checked by {@code mod/tools/boucles_musique.py}, which renders the seam the same way.
 * <p>
 * The samples are decoded as they are first needed, never further than loopEnd, and kept: every later turn of the loop
 * comes from memory.
 */
final class LoopedPcm
{
    /**
     * The loop of one track in {@code music_loops.json}, in frames of the file whose {@code sha256} it names.
     */
    record Points(String sha256, int sampleRate, int frames, int loopStart, int loopEnd, int crossfade, double bpm, int bars)
    {
        @Nullable
        static Points read(final Reader json, final String track)
        {
            final JsonObject all = JsonParser.parseReader(json).getAsJsonObject();
            final JsonElement entry = all.get(track);
            return entry == null ? null : new Gson().fromJson(entry, Points.class);
        }
    }

    /**
     * Where the samples come from: hands the next few to the consumer, interleaved, and false once there are none left.
     * The shape of {@code JOrbisAudioStream::readChunk}.
     */
    @FunctionalInterface
    interface Source
    {
        boolean readChunk(FloatConsumer out) throws IOException;
    }

    private final Source source;
    private final int channels;
    private final int loopStart;
    private final int loopEnd;
    private final int crossfade;
    private final short[] pcm;
    private int decoded;
    private int position;
    private int loops;
    @Nullable
    private short[] seam;

    LoopedPcm(final Source source, final int channels, final int loopStart, final int loopEnd, final int crossfade)
    {
        if (channels < 1 || crossfade < 0 || loopStart < crossfade || loopEnd <= loopStart || loopEnd - loopStart < crossfade)
        {
            throw new IllegalArgumentException("Points de boucle impossibles : " + loopStart + " → " + loopEnd + ", fondu " + crossfade);
        }
        this.source = source;
        this.channels = channels;
        this.loopStart = loopStart;
        this.loopEnd = loopEnd;
        this.crossfade = crossfade;
        this.pcm = new short[loopEnd * channels];
    }

    /**
     * Fills the buffer with whole frames; the track never ends.
     */
    void read(final ShortBuffer out) throws IOException
    {
        final int fadeFrom = loopEnd - crossfade;
        while (out.remaining() >= channels)
        {
            final int room = out.remaining() / channels;
            if (position < fadeFrom)
            {
                final int frames = Math.min(room, fadeFrom - position);
                decode((position + frames) * channels);
                out.put(pcm, position * channels, frames * channels);
                position += frames;
            }
            else
            {
                final int frames = Math.min(room, loopEnd - position);
                out.put(seam(), (position - fadeFrom) * channels, frames * channels);
                position += frames;
            }
            if (position == loopEnd)
            {
                position = loopStart;
                loops++;
            }
        }
    }

    /**
     * Goes to the place a listener has reached after this many frames, intro and turns of the loop included, and decodes up to
     * there. Counts as no turn of its own.
     */
    void seek(final long frames) throws IOException
    {
        position = (int) (frames < loopEnd ? frames : loopStart + (frames - loopStart) % (loopEnd - loopStart));
        decode(position * channels);
    }

    /**
     * How many times the track went back to loopStart.
     */
    int loops()
    {
        return loops;
    }

    private short[] seam() throws IOException
    {
        if (seam == null)
        {
            decode(loopEnd * channels);
            seam = new short[crossfade * channels];
            for (int frame = 0; frame < crossfade; frame++)
            {
                final double angle = (frame + 1D) / (crossfade + 1D) * Math.PI / 2;
                for (int channel = 0; channel < channels; channel++)
                {
                    final double leaving = pcm[(loopEnd - crossfade + frame) * channels + channel] * Math.cos(angle);
                    final double coming = pcm[(loopStart - crossfade + frame) * channels + channel] * Math.sin(angle);
                    seam[frame * channels + channel] = (short) Mth.clamp((int) Math.round(leaving + coming), Short.MIN_VALUE, Short.MAX_VALUE);
                }
            }
        }
        return seam;
    }

    private void decode(final int samples) throws IOException
    {
        final FloatConsumer keep = value ->
        {
            if (decoded < pcm.length)
            {
                // Same conversion as Minecraft's own decoding (ChunkedSampleByteBuf)
                pcm[decoded++] = (short) Mth.clamp((int) (value * 32767.5F - 0.5F), Short.MIN_VALUE, Short.MAX_VALUE);
            }
        };
        while (decoded < samples)
        {
            if (!source.readChunk(keep))
            {
                throw new IOException("Le fichier finit avant la fin de boucle (" + decoded / channels + " échantillons sur " + loopEnd + ")");
            }
        }
    }
}
