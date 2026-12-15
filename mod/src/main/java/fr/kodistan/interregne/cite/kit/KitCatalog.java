package fr.kodistan.interregne.cite.kit;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The list of kit blocks, read from {@code data/interregne/cite_kit/kit.json}, which {@code art/cite-kit/gen_kit.py}
 * writes next to the models and textures: one source for the registry, the hitboxes and the resource checks.
 */
public final class KitCatalog
{
    public static final String RESOURCE = "/data/interregne/cite_kit/kit.json";

    /**
     * @param boxes hitbox boxes (x1, y1, z1, x2, y2, z2 in 0..16) for a block facing north; empty for a full block
     * @param seat  whether a player sits on it with a right click ({@code "assise"} in the json)
     */
    public record Entry(String id, String kind, String name, String base, int light, float hardness, String sound, List<double[]> boxes,
                        boolean seat)
    {
    }

    private KitCatalog()
    {
    }

    public static List<Entry> load()
    {
        final List<Entry> entries = new ArrayList<>();
        final JsonArray blocks = root().getAsJsonArray("blocks");
        for (final JsonElement element : blocks)
        {
            final JsonObject o = element.getAsJsonObject();
            final List<double[]> boxes = new ArrayList<>();
            if (o.has("boxes"))
            {
                for (final JsonElement b : o.getAsJsonArray("boxes"))
                {
                    final JsonArray a = b.getAsJsonArray();
                    final double[] box = new double[6];
                    for (int i = 0; i < 6; i++)
                    {
                        box[i] = a.get(i).getAsDouble();
                    }
                    boxes.add(box);
                }
            }
            entries.add(new Entry(o.get("id").getAsString(), o.get("kind").getAsString(), o.get("name").getAsString(),
              o.has("base") ? o.get("base").getAsString() : null, o.get("light").getAsInt(), o.get("hardness").getAsFloat(),
              o.get("sound").getAsString(), boxes, o.has("assise") && o.get("assise").getAsBoolean()));
        }
        return entries;
    }

    private static JsonObject root()
    {
        try (InputStream in = KitCatalog.class.getResourceAsStream(RESOURCE))
        {
            if (in == null)
            {
                throw new IllegalStateException("Missing " + RESOURCE);
            }
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        catch (final IOException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
