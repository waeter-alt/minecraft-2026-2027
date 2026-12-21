package fr.kodistan.interregne.client.music;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.music.TrackPools;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * An arena track, or the imperial domain's theme, as the sound engine reads it: decoded as it goes and looped on the points of {@code music_loops.json}
 * (see {@link LoopedPcm}). Only for the very file those points were measured on: another one plays as before.
 */
final class LoopedAudioStream implements AudioStream
{
    private static final ResourceLocation POINTS = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "music_loops.json");

    private final String track;
    private final JOrbisAudioStream decoder;
    private final LoopedPcm pcm;
    private int loopsLogged;

    private LoopedAudioStream(final String track, final JOrbisAudioStream decoder, final LoopedPcm.Points points)
    {
        this.track = track;
        this.decoder = decoder;
        this.pcm = new LoopedPcm(decoder::readChunk, decoder.getFormat().getChannels(), points.loopStart(), points.loopEnd(), points.crossfade());
    }

    /**
     * @param track the sound event path, e.g. {@code music.arene.karacho}
     * @param file  the Ogg file that event plays
     * @return the looped stream, or null (with a warning for an arena track) when it has no points for this file
     */
    @Nullable
    static LoopedAudioStream open(final ResourceProvider resources, final String track, final ResourceLocation file)
    {
        try
        {
            final LoopedPcm.Points points;
            try (Reader reader = new InputStreamReader(resources.open(POINTS), StandardCharsets.UTF_8))
            {
                points = LoopedPcm.Points.read(reader, track);
            }
            if (points == null)
            {
                if (TrackPools.belongs(track, ClientMusic.ARENA_POOL)
                      || TrackPools.THEME_POOLS.stream().anyMatch(pool -> !pool.equals(TrackPools.CITY) && TrackPools.belongs(track, pool)))
                {
                    InterregneMod.LOGGER.warn("Musique « {} » : pas de points de boucle, le morceau entier reprend au début"
                        + " (mod/tools/boucles_musique.py)", track);
                }
                return null;
            }
            final byte[] ogg;
            try (InputStream in = resources.open(file))
            {
                ogg = in.readAllBytes();
            }
            final String sha256 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(ogg));
            if (!sha256.equals(points.sha256()))
            {
                InterregneMod.LOGGER.warn("Musique « {} » : {} n'est pas le fichier sur lequel les points de boucle ont été mesurés,"
                    + " le morceau entier reprend au début (mod/tools/boucles_musique.py)", track, file);
                return null;
            }
            final LoopedAudioStream stream = new LoopedAudioStream(track, new JOrbisAudioStream(new ByteArrayInputStream(ogg)), points);
            final double rate = points.sampleRate();
            InterregneMod.LOGGER.info(String.format(Locale.ROOT, "Musique « %s » en boucle : début à 0 s, puis %.2f → %.2f s sans fin (%d mesures, fondu %.0f ms)",
                track, points.loopStart() / rate, points.loopEnd() / rate, points.bars(), points.crossfade() * 1000 / rate));
            return stream;
        }
        catch (final IOException | NoSuchAlgorithmException | RuntimeException e)
        {
            InterregneMod.LOGGER.warn("Musique « {} » : boucle illisible, le morceau entier reprend au début", track, e);
            return null;
        }
    }

    @Override
    public AudioFormat getFormat()
    {
        return decoder.getFormat();
    }

    @Override
    public ByteBuffer read(final int size) throws IOException
    {
        final int frame = 2 * getFormat().getChannels();
        final ByteBuffer out = BufferUtils.createByteBuffer(size - size % frame);
        pcm.read(out.asShortBuffer());
        if (pcm.loops() > loopsLogged)
        {
            loopsLogged = pcm.loops();
            InterregneMod.LOGGER.info("Musique « {} » : raccord passé, retour au début de boucle (tour {})", track, loopsLogged);
        }
        return out;
    }

    /**
     * Starts this many ticks into what a listener hears, instead of at the beginning.
     */
    void seek(final int ticks) throws IOException
    {
        pcm.seek((long) (ticks * (double) getFormat().getSampleRate() / 20));
        InterregneMod.LOGGER.info("Musique « {} » : reprise après {} s d'écoute", track, ticks / 20);
    }

    int loops()
    {
        return pcm.loops();
    }

    @Override
    public void close() throws IOException
    {
        decoder.close();
    }
}
