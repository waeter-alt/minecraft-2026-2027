package fr.kodistan.interregne.music;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The length of each track of the music pack, read from the .ogg when it is published ({@code ./gradlew publishMusique} or
 * {@code musiqueDurees}) and shipped in the mod: the server never has the tracks themselves (client-side pack), yet a
 * mini-game sets its length on its track's. Read lazily from the classpath, like {@code Geant.PIECES}, so it is there on a
 * dedicated server, on a client joined to one, and in JUnit; no reload listener.
 */
public final class MusiqueDurees
{
    public static final String RESOURCE = "/data/interregne/musiques/durees.json";

    private static volatile Map<String, Integer> ticks;

    private MusiqueDurees()
    {
    }

    /**
     * The track's length in ticks (samples / rate × 20, rounded), or -1 when it has no entry.
     *
     * @param track pool and name, e.g. {@code minijeu/stand_de_tir}
     */
    public static int ticks(final String track)
    {
        Map<String, Integer> all = ticks;
        if (all == null)
        {
            all = read();
            ticks = all;
        }
        return all.getOrDefault(track, -1);
    }

    private static Map<String, Integer> read()
    {
        final Map<String, Integer> out = new HashMap<>();
        try (InputStream in = MusiqueDurees.class.getResourceAsStream(RESOURCE))
        {
            if (in == null)
            {
                return out;
            }
            final JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (final Map.Entry<String, JsonElement> e : root.entrySet())
            {
                final JsonObject o = e.getValue().getAsJsonObject();
                final long samples = o.get("echantillons").getAsLong();
                final long rate = o.get("frequence").getAsLong();
                if (samples > 0 && rate > 0)
                {
                    out.put(e.getKey(), (int) Math.round(samples * 20.0 / rate));
                }
            }
            return out;
        }
        catch (final IOException | RuntimeException e)
        {
            throw new IllegalStateException("Unreadable " + RESOURCE, e);
        }
    }
}
