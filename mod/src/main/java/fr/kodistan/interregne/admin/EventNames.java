package fr.kodistan.interregne.admin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.InterregneMod;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The French names of the arena events for /admin, read from the mod's own fr_fr.json: a dedicated server only knows
 * en_us, and the screen speaks French.
 */
final class EventNames
{
    private static Map<String, String> names;

    private EventNames()
    {
    }

    static synchronized String of(final String id)
    {
        if (names == null)
        {
            names = new HashMap<>();
            try (InputStream in = EventNames.class.getResourceAsStream("/assets/interregne/lang/fr_fr.json"))
            {
                if (in != null)
                {
                    final JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    final String prefix = "interregne.arena.event.";
                    for (final var e : json.entrySet())
                    {
                        final String key = e.getKey();
                        if (key.startsWith(prefix) && key.indexOf('.', prefix.length()) < 0)
                        {
                            names.put(key.substring(prefix.length()), e.getValue().getAsString());
                        }
                    }
                }
            }
            catch (final Exception e)
            {
                InterregneMod.LOGGER.warn("[admin] noms des événements d'arène illisibles", e);
            }
        }
        return names.getOrDefault(id, id);
    }
}
