package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.music.MusiqueDurees;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The archery game lasts its track (cite-retouches-3): warm-up + shooting = the length of minijeu/stand_de_tir, read from
 * durees.json on the classpath. When the synchronised .ogg is on this machine, its header is read again and must give the
 * same length to a tick; without it (fresh clone, no syncEnv) that part is skipped and checkEnv keeps the file honest.
 */
class ArcheryDureeTest
{
    private static final String OGG = "stand_de_tir.ogg";

    @Test
    void theGameLastsItsTrack()
    {
        final int track = MusiqueDurees.ticks(ArcheryGame.MUSIC_KEY);
        assertTrue(track > ArcheryGame.WARMUP, "no length for " + ArcheryGame.MUSIC_KEY + " in " + MusiqueDurees.RESOURCE + ": " + track);
        assertEquals(track, ArcheryGame.WARMUP + ArcheryGame.duree());
        // The track of the pack today: 2 761 248 samples at 44.1 kHz, 62.6 s
        assertEquals(1252, track);
        assertEquals(1192, ArcheryGame.duree());
    }

    @Test
    void unknownTracksHaveNoLength()
    {
        assertEquals(-1, MusiqueDurees.ticks("minijeu/aucun_morceau"));
    }

    @Test
    void durationsMatchTheSynchronisedFile() throws IOException
    {
        // The test JVM does not run from mod/: the first folder above that holds mod/env.gradle is this checkout's root
        Path root = null;
        for (Path p = Path.of("").toAbsolutePath(); p != null && root == null; p = p.getParent())
        {
            if (Files.isRegularFile(p.resolve("mod/env.gradle")))
            {
                root = p;
            }
        }
        assumeTrue(root != null, "no checkout above " + Path.of("").toAbsolutePath());
        final Path run = root.resolve("mod/run");
        final List<Path> candidates = new ArrayList<>();
        candidates.add(run.resolve("client/interregne/musiques/assets/interregne/sounds/music/minijeu").resolve(OGG));
        final Path cache = run.resolve(".env-cache/musiques");
        if (Files.isDirectory(cache))
        {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(cache, "*-" + OGG))
            {
                files.forEach(candidates::add);
            }
        }
        final Path ogg = candidates.stream().filter(Files::isRegularFile).findFirst().orElse(null);
        assumeTrue(ogg != null, "stand_de_tir.ogg not synchronised here (./gradlew syncEnv): checkEnv checks durees.json instead");
        final long[] read = samplesAndRate(ogg);
        final int ticks = (int) Math.round(read[0] * 20.0 / read[1]);
        assertEquals(ticks, MusiqueDurees.ticks(ArcheryGame.MUSIC_KEY), 1, ogg + ": " + read[0] + " samples at " + read[1] + " Hz");
    }

    /** Same reading as env.gradle: the rate in the Vorbis identification header, the samples in the last page's granule. */
    private static long[] samplesAndRate(final Path ogg) throws IOException
    {
        try (RandomAccessFile raf = new RandomAccessFile(ogg.toFile(), "r"))
        {
            final byte[] head = new byte[64];
            raf.readFully(head);
            assertEquals("OggS", new String(head, 0, 4, StandardCharsets.ISO_8859_1));
            final int packet = 27 + (head[26] & 0xFF);
            assertEquals("vorbis", new String(head, packet + 1, 6, StandardCharsets.ISO_8859_1));
            final long rate = le(head, packet + 12, 4);
            final int window = (int) Math.min(raf.length(), 65536);
            final byte[] tail = new byte[window];
            raf.seek(raf.length() - window);
            raf.readFully(tail);
            for (int i = window - 27; i >= 0; i--)
            {
                if (tail[i] == 'O' && tail[i + 1] == 'g' && tail[i + 2] == 'g' && tail[i + 3] == 'S')
                {
                    final long granule = le(tail, i + 6, 8);
                    if (granule > 0)
                    {
                        return new long[] {granule, rate};
                    }
                }
            }
            throw new AssertionError("no last page in " + ogg);
        }
    }

    private static long le(final byte[] b, final int off, final int n)
    {
        long v = 0;
        for (int i = n - 1; i >= 0; i--)
        {
            v = (v << 8) | (b[off + i] & 0xFF);
        }
        return v;
    }
}
