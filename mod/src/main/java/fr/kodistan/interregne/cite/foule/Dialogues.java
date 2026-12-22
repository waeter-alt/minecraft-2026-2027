package fr.kodistan.interregne.cite.foule;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the figurants and the passers-by say: {@code interregne/cite_imperiale/dialogues.json}, read from the classpath
 * on both sides (the server answers a figurant's right-click, a client a passer-by's). A tip ({@code astuce}) names the
 * file of the repository that does what it says, so DialoguesTest can tell a tip from an invention.
 */
public final class Dialogues
{
    public static final String RESOURCE = "/interregne/cite_imperiale/dialogues.json";

    public record Replique(String texte, boolean astuce, String feature)
    {
    }

    private static Map<String, List<Replique>> roles;

    private Dialogues()
    {
    }

    /** Every role and its lines, in the file's order. */
    public static synchronized Map<String, List<Replique>> roles()
    {
        if (roles == null)
        {
            roles = lire();
        }
        return roles;
    }

    /** This role's lines, empty for a role the file does not know. */
    public static List<Replique> de(final String role)
    {
        return roles().getOrDefault(role, List.of());
    }

    private static Map<String, List<Replique>> lire()
    {
        try (InputStream in = Dialogues.class.getResourceAsStream(RESOURCE))
        {
            if (in == null)
            {
                throw new IllegalStateException("missing " + RESOURCE);
            }
            final JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            final Map<String, List<Replique>> map = new LinkedHashMap<>();
            for (final Map.Entry<String, JsonElement> role : root.getAsJsonObject("roles").entrySet())
            {
                final List<Replique> lines = new ArrayList<>();
                for (final JsonElement e : role.getValue().getAsJsonArray())
                {
                    final JsonObject o = e.getAsJsonObject();
                    lines.add(new Replique(o.get("texte").getAsString(), o.has("astuce") && o.get("astuce").getAsBoolean(),
                      o.has("feature") ? o.get("feature").getAsString() : ""));
                }
                map.put(role.getKey(), List.copyOf(lines));
            }
            return Collections.unmodifiableMap(map);
        }
        catch (final IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }
}
