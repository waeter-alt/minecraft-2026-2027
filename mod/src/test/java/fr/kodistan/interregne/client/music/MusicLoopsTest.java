package fr.kodistan.interregne.client.music;

import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * {@code music_loops.json} against the published arena tracks, and against the files themselves where
 * {@code ./gradlew syncEnv} put them (decoded by the game's own Ogg decoder).
 */
class MusicLoopsTest
{
    private static final Path ROOT = root();
    private static final String TRACKS = "launcher/pack/interregne/musiques/assets/interregne/sounds/music/arene";
    private static final Path FILES = ROOT.resolve("mod/run/client/interregne/musiques/assets/interregne/sounds/music/arene");
    private static final Path LOOPS = ROOT.resolve("mod/src/main/resources/assets/interregne/music_loops.json");

    private static Path root()
    {
        Path at = Path.of("").toAbsolutePath();
        while (at != null && !Files.isDirectory(at.resolve("launcher/pack")))
        {
            at = at.getParent();
        }
        return at;
    }

    private static Map<String, String> published() throws IOException
    {
        final Map<String, String> hashes = new TreeMap<>();
        try (DirectoryStream<Path> sheets = Files.newDirectoryStream(ROOT.resolve(TRACKS), "*.ogg.pw.toml"))
        {
            for (final Path sheet : sheets)
            {
                final Matcher hash = Pattern.compile("(?m)^hash = \"([0-9a-f]{64})\"").matcher(Files.readString(sheet, StandardCharsets.UTF_8));
                assertTrue(hash.find(), sheet.toString());
                hashes.put(sheet.getFileName().toString().replace(".ogg.pw.toml", ""), hash.group(1));
            }
        }
        assertFalse(hashes.isEmpty());
        return hashes;
    }

    private static LoopedPcm.Points points(final String name) throws IOException
    {
        try (Reader json = Files.newBufferedReader(LOOPS, StandardCharsets.UTF_8))
        {
            return LoopedPcm.Points.read(json, "music.arene." + name);
        }
    }

    @Test
    void everyArenaTrackHasTheLoopOfItsPublishedFile() throws IOException
    {
        for (final Map.Entry<String, String> track : published().entrySet())
        {
            final LoopedPcm.Points points = points(track.getKey());
            assertNotNull(points, track.getKey());
            assertEquals(track.getValue(), points.sha256(), track.getKey());
            assertTrue(points.crossfade() > 0 && points.loopStart() >= points.crossfade() && points.loopEnd() > points.loopStart()
                  && points.loopEnd() <= points.frames(), track.getKey());
            final double bars = points.bars() * 4 * 60 / points.bpm();
            assertEquals(bars, (points.loopEnd() - points.loopStart()) / (double) points.sampleRate(), 0.010, track.getKey() + " : en mesures entières");
        }
    }

    /**
     * Serves music_loops.json and one track as the game's resource manager would.
     */
    private static ResourceProvider resources(final Path ogg)
    {
        return (ResourceLocation id) -> Optional.of(new Resource(null, () -> Files.newInputStream(id.getPath().endsWith(".json") ? LOOPS : ogg)));
    }

    private static short[] shorts(final ByteBuffer bytes)
    {
        final short[] out = new short[bytes.remaining() / 2];
        bytes.order(ByteOrder.nativeOrder()).asShortBuffer().get(out);
        return out;
    }

    @Test
    void theRealFilesLoopOnTheirPoints() throws IOException
    {
        assumeTrue(Files.isDirectory(FILES), "morceaux absents : ./gradlew syncEnv");
        final ResourceLocation file = ResourceLocation.fromNamespaceAndPath("interregne", "sounds/music/arene/test.ogg");
        for (final String name : published().keySet())
        {
            final Path ogg = FILES.resolve(name + ".ogg");
            final LoopedPcm.Points points = points(name);

            final short[] plain;
            try (JOrbisAudioStream decoder = new JOrbisAudioStream(Files.newInputStream(ogg)))
            {
                plain = shorts(decoder.readAll());
                // the script measured the points on libsndfile's samples: the game's decoder must count the same ones
                assertEquals(points.frames(), plain.length / decoder.getFormat().getChannels(), name);
            }

            // two seconds past the loop end, read a second at a time like the sound engine
            final int channels = 2;
            final short[] heard = new short[(points.loopEnd() + 2 * points.sampleRate()) * channels];
            try (LoopedAudioStream stream = LoopedAudioStream.open(resources(ogg), "music.arene." + name, file))
            {
                assertNotNull(stream, name);
                for (int at = 0; at < heard.length; )
                {
                    final short[] part = shorts(stream.read(points.sampleRate() * 2 * channels));
                    final int length = Math.min(part.length, heard.length - at);
                    System.arraycopy(part, 0, heard, at, length);
                    at += length;
                }
                assertEquals(1, stream.loops(), name);
            }

            final int end = points.loopEnd() * channels;
            final int start = points.loopStart() * channels;
            final int fade = points.crossfade() * channels;
            for (int i = 0; i < end - fade; i++)
            {
                if (heard[i] != plain[i])
                {
                    assertEquals(plain[i], heard[i], name + " : avant le fondu, échantillon " + i / channels);
                }
            }
            for (int i = 0; i < heard.length - end; i++)
            {
                if (heard[end + i] != plain[start + i])
                {
                    assertEquals(plain[start + i], heard[end + i], name + " : après la jonction, échantillon " + i / channels);
                }
            }
            // no click where the fade hands over to loopStart: no bigger a step than the file makes right there
            for (int channel = 0; channel < channels; channel++)
            {
                final int step = Math.abs(heard[end + channel] - heard[end - channels + channel]);
                final int own = Math.abs(plain[start + channel] - plain[start - channels + channel]);
                assertTrue(step <= own + 64, name + " : saut de " + step + " à la jonction, " + own + " dans le fichier");
            }
        }
    }

    /**
     * The domain's theme is not published yet: checked where its file was put by hand, else its points only.
     */
    @Test
    void theDomainsThemeLoopsForThreeTurnsAndIsTakenUpAnywhere() throws IOException
    {
        final String track = "music.domaine.hogwarts_day";
        final LoopedPcm.Points points;
        try (Reader json = Files.newBufferedReader(LOOPS, StandardCharsets.UTF_8))
        {
            points = LoopedPcm.Points.read(json, track);
        }
        assertNotNull(points);
        final int turn = points.loopEnd() - points.loopStart();
        // the whole piece is the turn: its ending is played, the loop returns to the silence put before its beginning
        assertEquals(points.crossfade(), points.loopStart());
        assertEquals(points.frames(), points.loopEnd());
        final Path ogg = FILES.resolveSibling("domaine").resolve("hogwarts_day.ogg");
        assumeTrue(Files.isRegularFile(ogg), "morceau absent");

        final ResourceLocation file = ResourceLocation.fromNamespaceAndPath("interregne", "sounds/music/domaine/test.ogg");
        final int second = points.sampleRate() * 4;
        final short[] heard = new short[(points.loopStart() + 3 * turn + 2 * points.sampleRate()) * 2];
        try (LoopedAudioStream stream = LoopedAudioStream.open(resources(ogg), track, file))
        {
            assertNotNull(stream);
            fill(stream, heard, second);
            assertEquals(3, stream.loops());
        }
        for (int i = points.loopEnd() * 2; i < heard.length; i++)
        {
            if (heard[i] != heard[i - turn * 2] && i >= (points.loopEnd() + turn) * 2)
            {
                assertEquals(heard[i - turn * 2], heard[i], "chaque tour est le même, échantillon " + i / 2);
            }
        }
        // taken up again after a minute and a half of listening, in the second turn: the same samples from there on
        final int ticks = 90 * 20;
        final short[] again = new short[second * 60];
        try (LoopedAudioStream stream = LoopedAudioStream.open(resources(ogg), track, file))
        {
            assertNotNull(stream);
            stream.seek(ticks);
            fill(stream, again, second);
        }
        final int from = 90 * points.sampleRate() * 2;
        for (int i = 0; i < Math.min(again.length, heard.length - from); i++)
        {
            if (again[i] != heard[from + i])
            {
                assertEquals(heard[from + i], again[i], "reprise, échantillon " + i / 2);
            }
        }
    }

    private static void fill(final LoopedAudioStream stream, final short[] into, final int bytes) throws IOException
    {
        for (int at = 0; at < into.length; )
        {
            final short[] part = shorts(stream.read(bytes));
            final int length = Math.min(part.length, into.length - at);
            System.arraycopy(part, 0, into, at, length);
            at += length;
        }
    }

    @Test
    void anotherFileOrNoPointsPlaysAsBefore() throws IOException
    {
        final ResourceLocation file = ResourceLocation.fromNamespaceAndPath("interregne", "sounds/music/arene/test.ogg");
        final Path other = Files.createTempFile("autre", ".ogg");
        try
        {
            Files.writeString(other, "pas le fichier mesuré");
            assertNull(LoopedAudioStream.open(resources(other), "music.arene.karacho", file));
            assertNull(LoopedAudioStream.open(resources(other), "music.cite.commons_classic", file));
        }
        catch (final UncheckedIOException e)
        {
            throw e.getCause();
        }
        finally
        {
            Files.deleteIfExists(other);
        }
    }
}
