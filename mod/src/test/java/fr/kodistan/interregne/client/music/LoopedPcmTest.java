package fr.kodistan.interregne.client.music;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
import java.nio.ShortBuffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The looped samples on both sides of the seam. The test signal is a ramp (the left sample of frame n is n, the right
 * one -n), so every sample read says which frame it comes from.
 */
class LoopedPcmTest
{
    private static final int FRAMES = 200;
    private static final int START = 50;
    private static final int END = 150;
    private static final int FADE = 8;

    /**
     * Hands the signal out a few samples at a time, like the Ogg decoder, and counts what it gave.
     */
    private static final class Chunks implements LoopedPcm.Source
    {
        private final short[] signal;
        private final int chunk;
        private int given;

        private Chunks(final short[] signal, final int chunk)
        {
            this.signal = signal;
            this.chunk = chunk;
        }

        @Override
        public boolean readChunk(final it.unimi.dsi.fastutil.floats.FloatConsumer out)
        {
            if (given >= signal.length)
            {
                return false;
            }
            for (int i = 0; i < chunk && given < signal.length; i++, given++)
            {
                // the value that LoopedPcm turns back into exactly this sample
                out.accept((signal[given] + 0.5F + Math.copySign(0.25F, signal[given] + 0.1F)) / 32767.5F);
            }
            return true;
        }
    }

    private static short[] ramp()
    {
        final short[] signal = new short[FRAMES * 2];
        for (int frame = 0; frame < FRAMES; frame++)
        {
            signal[2 * frame] = (short) frame;
            signal[2 * frame + 1] = (short) -frame;
        }
        return signal;
    }

    private static short[] read(final LoopedPcm pcm, final int frames, final int step) throws IOException
    {
        final ShortBuffer out = ShortBuffer.allocate(frames * 2);
        while (out.hasRemaining())
        {
            final ShortBuffer part = out.slice();
            part.limit(Math.min(step * 2, part.capacity()));
            pcm.read(part);
            out.position(out.position() + part.position());
        }
        return out.array();
    }

    private static int mixed(final int leaving, final int coming, final int i)
    {
        final double angle = (i + 1D) / (FADE + 1D) * Math.PI / 2;
        return (int) Math.round(leaving * Math.cos(angle) + coming * Math.sin(angle));
    }

    /**
     * The frame of the file, or of the seam, that the n-th frame heard should be, as the left sample.
     */
    private static int expected(final int n)
    {
        final int heard = n < END ? n : START + (n - END) % (END - START);
        final int into = heard - (END - FADE);
        return into < 0 ? heard : mixed(heard, START - FADE + into, into);
    }

    @Test
    void introOnceThenTheLoopForEver() throws IOException
    {
        final LoopedPcm pcm = new LoopedPcm(new Chunks(ramp(), 14), 2, START, END, FADE);
        final int frames = END + 3 * (END - START);
        final short[] out = read(pcm, frames, 37);
        for (int n = 0; n < frames; n++)
        {
            assertEquals(expected(n), out[2 * n], "gauche, échantillon " + n);
            assertEquals(-expected(n), out[2 * n + 1], 1, "droite, échantillon " + n);
        }
        assertEquals(4, pcm.loops());
    }

    @Test
    void bothSidesOfTheSeam() throws IOException
    {
        final short[] out = read(new LoopedPcm(new Chunks(ramp(), 1000), 2, START, END, FADE), END + 4, END + 4);
        // untouched up to the fade, mixed with what leads into loopStart, then exactly loopStart
        assertEquals(END - FADE - 1, out[2 * (END - FADE - 1)]);
        for (int i = 0; i < FADE; i++)
        {
            assertEquals(mixed(END - FADE + i, START - FADE + i, i), out[2 * (END - FADE + i)], "fondu " + i);
        }
        assertEquals(START, out[2 * END]);
        assertEquals(START + 3, out[2 * (END + 3)]);
    }

    @Test
    void theFadeKeepsThePower() throws IOException
    {
        // a loud tail over a silent lead-in, then the reverse: the two gains are a cosine and a sine of the same angle
        final short[] tail = new short[FRAMES];
        final short[] lead = new short[FRAMES];
        for (int frame = 0; frame < FRAMES; frame++)
        {
            tail[frame] = (short) (frame >= END - FADE ? 10000 : 0);
            lead[frame] = (short) (frame >= START - FADE && frame < START ? 10000 : 0);
        }
        final ShortBuffer falling = ShortBuffer.allocate(END);
        new LoopedPcm(new Chunks(tail, 64), 1, START, END, FADE).read(falling);
        final ShortBuffer rising = ShortBuffer.allocate(END);
        new LoopedPcm(new Chunks(lead, 64), 1, START, END, FADE).read(rising);
        for (int i = END - FADE; i < END; i++)
        {
            final double power = Math.pow(falling.get(i), 2) + Math.pow(rising.get(i), 2);
            assertEquals(1D, power / 1.0e8, 0.001, "puissance à " + i);
        }
    }

    @Test
    void decodesNoFurtherThanNeeded() throws IOException
    {
        final Chunks source = new Chunks(ramp(), 2);
        final LoopedPcm pcm = new LoopedPcm(source, 2, START, END, FADE);
        read(pcm, 10, 10);
        assertEquals(20, source.given);
        read(pcm, 4 * FRAMES, 64);
        assertEquals(END * 2, source.given);
    }

    @Test
    void refusesImpossiblePointsAndShortFiles()
    {
        assertThrows(IllegalArgumentException.class, () -> new LoopedPcm(out -> false, 2, FADE - 1, END, FADE));
        assertThrows(IllegalArgumentException.class, () -> new LoopedPcm(out -> false, 2, START, START, 0));
        assertThrows(IllegalArgumentException.class, () -> new LoopedPcm(out -> false, 2, START, START + FADE - 1, FADE));
        assertThrows(IOException.class, () -> read(new LoopedPcm(new Chunks(new short[END], 64), 2, START, END, FADE), END, END));
    }

    @Test
    void pointsAreReadByTrack()
    {
        final String json = "{\"music.arene.x\":{\"sha256\":\"ab\",\"sampleRate\":44100,\"frames\":10,\"loopStart\":2,\"loopEnd\":8,"
            + "\"crossfade\":1,\"bpm\":128.0,\"bars\":4}}";
        assertEquals(new LoopedPcm.Points("ab", 44100, 10, 2, 8, 1, 128D, 4), LoopedPcm.Points.read(new StringReader(json), "music.arene.x"));
        assertNull(LoopedPcm.Points.read(new StringReader(json), "music.cite.y"));
    }
}
