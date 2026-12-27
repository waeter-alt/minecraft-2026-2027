package fr.kodistan.interregne.lang;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the player reads of MineColonies in French, our override laid over its own file: « habitant », « ville », « tu »
 * (vérification 2, G10: « Tous les citoyens sont au lit »).
 */
class LangueMinecoloniesTest
{
    private static final Pattern INTERDIT = Pattern.compile("citoyen|\\bcolonies?\\b|\\bvous\\b|\\bvotre\\b|\\bvos\\b|\\bveuillez\\b",
      Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    /**
     * Not shown in game: configuration screens, commands, the template of a quest, and MineColonies' own help pages
     * ({@code WindowInfo}): only its hut windows open them, and {@code BOWindowMixin} replaces every one of those with our
     * screens as long as {@code Config.INSTANT_BUILD} is on.
     */
    private static final Pattern HORS_JEU = Pattern.compile("config|command|questtemplate|coremod\\.info");
    /** Reworded on purpose with fewer values. */
    private static final java.util.Set<String> REDITS = java.util.Set.of("com.minecolonies.coremod.colonysizechange", "com.minecolonies.core.gui.supplies.place");
    private static final Pattern FORMAT = Pattern.compile("%(?:\\d+\\$)?[\\w%]");

    /** Ours and MineColonies' own, whichever the class path gives first. */
    private static List<JsonObject> fichiers() throws Exception
    {
        final List<JsonObject> out = new ArrayList<>();
        for (final URL url : Collections.list(LangueMinecoloniesTest.class.getClassLoader().getResources("assets/minecolonies/lang/fr_fr.json")))
        {
            try (Reader reader = new InputStreamReader(url.openStream(), StandardCharsets.UTF_8))
            {
                out.add(JsonParser.parseReader(reader).getAsJsonObject());
            }
        }
        assertTrue(out.size() >= 2, "our file and MineColonies'");
        // MineColonies' file holds every key, ours only what it rewords
        out.sort(java.util.Comparator.comparingInt(JsonObject::size));
        return out;
    }

    @Test
    void theColonyIsATownAndItsCitizensInhabitants() throws Exception
    {
        final Map<String, String> lu = new TreeMap<>();
        for (final JsonObject fichier : fichiers().reversed())
        {
            for (final Map.Entry<String, JsonElement> entry : fichier.entrySet())
            {
                lu.put(entry.getKey(), entry.getValue().getAsString());
            }
        }
        final List<String> fautes = new ArrayList<>();
        lu.forEach((cle, texte) -> {
            if (!HORS_JEU.matcher(cle).find() && INTERDIT.matcher(texte).find())
            {
                fautes.add(cle + " : " + texte);
            }
        });
        assertTrue(fautes.isEmpty(), String.join("\n", fautes));
    }

    @Test
    void theValuesKeepTheirPlace() throws Exception
    {
        final List<JsonObject> fichiers = fichiers();
        for (final Map.Entry<String, JsonElement> entry : fichiers.getFirst().entrySet())
        {
            final JsonElement origine = fichiers.getLast().get(entry.getKey());
            if (origine != null && !REDITS.contains(entry.getKey()))
            {
                assertEquals(formats(origine.getAsString()), formats(entry.getValue().getAsString()), entry.getKey());
            }
        }
    }

    private static List<String> formats(final String texte)
    {
        final List<String> out = new ArrayList<>();
        final Matcher matcher = FORMAT.matcher(texte);
        while (matcher.find())
        {
            out.add(matcher.group());
        }
        return out;
    }
}
