package fr.kodistan.interregne.cite.editeur;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The pure part of the NPC editor's data, with no game class so JUnit tests it alone: an offset per marker key, its JSON
 * form, and the merge of the three sources read when the city is generated (shipped file, server file, world data).
 */
public final class PnjEcarts
{
    /**
     * Offsets go by sixteenths of a block, and stay within this many blocks of the marker on each axis.
     */
    public static final double PAS = 1.0 / 16.0;
    public static final double MAX = 16.0;

    /**
     * Where an NPC stands relative to its marker's spot, and the way it faces (degrees, Minecraft's yaw). {@code origine}
     * is a withdrawn edit: the NPC goes back to its marker, and an older source cannot bring the edit back.
     */
    public record Ecart(double dx, double dy, double dz, float lacet, boolean origine)
    {
        public static final Ecart ORIGINE = new Ecart(0, 0, 0, 0, true);

        public static Ecart of(final double dx, final double dy, final double dz, final float lacet)
        {
            return new Ecart(snap(dx), snap(dy), snap(dz), normalise(lacet), false);
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private PnjEcarts()
    {
    }

    public static double snap(final double v)
    {
        return Math.round(v / PAS) * PAS;
    }

    /**
     * The yaw brought into [-180, 180).
     */
    public static float normalise(final float yaw)
    {
        float y = yaw % 360f;
        if (y >= 180f)
        {
            y -= 360f;
        }
        if (y < -180f)
        {
            y += 360f;
        }
        return y;
    }

    public static boolean dansLesBornes(final double dx, final double dy, final double dz)
    {
        return Double.isFinite(dx) && Double.isFinite(dy) && Double.isFinite(dz) && Math.abs(dx) <= MAX && Math.abs(dy) <= MAX && Math.abs(dz) <= MAX;
    }

    /**
     * The sources merged key by key, the later one winning (shipped file, then server file, then world data).
     */
    @SafeVarargs
    public static Map<String, Ecart> fusion(final Map<String, Ecart>... sources)
    {
        return fusion(java.util.Arrays.asList(sources));
    }

    public static Map<String, Ecart> fusion(final List<Map<String, Ecart>> sources)
    {
        final Map<String, Ecart> merged = new LinkedHashMap<>();
        for (final Map<String, Ecart> source : sources)
        {
            if (source != null)
            {
                merged.putAll(source);
            }
        }
        return merged;
    }

    /**
     * The keys that no marker of the plan carries any more: their offsets are ignored, and counted in the log.
     */
    public static Set<String> orphelins(final Map<String, Ecart> ecarts, final Collection<String> clesDuPlan)
    {
        final Set<String> orphans = new LinkedHashSet<>(ecarts.keySet());
        orphans.removeAll(clesDuPlan);
        return orphans;
    }

    /**
     * Reads the JSON form; keys starting with "_" are notes, and a broken entry is skipped rather than losing the others.
     */
    public static Map<String, Ecart> lire(final String json)
    {
        final Map<String, Ecart> out = new LinkedHashMap<>();
        if (json == null || json.isBlank())
        {
            return out;
        }
        final JsonElement root;
        try
        {
            root = JsonParser.parseString(json);
        }
        catch (final RuntimeException e)
        {
            return out;
        }
        if (!root.isJsonObject())
        {
            return out;
        }
        for (final Map.Entry<String, JsonElement> e : root.getAsJsonObject().entrySet())
        {
            if (e.getKey().startsWith("_") || !e.getValue().isJsonObject())
            {
                continue;
            }
            final JsonObject o = e.getValue().getAsJsonObject();
            try
            {
                if (o.has("origine") && o.get("origine").getAsBoolean())
                {
                    out.put(e.getKey(), Ecart.ORIGINE);
                    continue;
                }
                final double dx = o.get("dx").getAsDouble();
                final double dy = o.get("dy").getAsDouble();
                final double dz = o.get("dz").getAsDouble();
                final float lacet = o.get("lacet").getAsFloat();
                if (dansLesBornes(dx, dy, dz) && Float.isFinite(lacet))
                {
                    out.put(e.getKey(), Ecart.of(dx, dy, dz, lacet));
                }
            }
            catch (final RuntimeException ignored)
            {
                // A hand-edited line that lost a field: the others still count
            }
        }
        return out;
    }

    /**
     * The JSON form, keys sorted so that a commit of the shipped file only shows the lines that moved.
     */
    public static String ecrire(final Map<String, Ecart> ecarts, final String note)
    {
        final JsonObject root = new JsonObject();
        if (note != null)
        {
            root.addProperty("_lisezmoi", note);
        }
        for (final Map.Entry<String, Ecart> e : new TreeMap<>(ecarts).entrySet())
        {
            final JsonObject o = new JsonObject();
            if (e.getValue().origine())
            {
                o.addProperty("origine", true);
            }
            else
            {
                o.addProperty("dx", e.getValue().dx());
                o.addProperty("dy", e.getValue().dy());
                o.addProperty("dz", e.getValue().dz());
                o.addProperty("lacet", e.getValue().lacet());
            }
            root.add(e.getKey(), o);
        }
        return GSON.toJson(root) + "\n";
    }
}
