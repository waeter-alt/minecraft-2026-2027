package fr.kodistan.interregne.client.hut;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every hut of the catalogue has its « Aide » page written (role, besoin, niveau) or is declared without one
 * ({@code "aide": false}), and no page uses a word the player no longer meets.
 */
class AideHuttesTest
{
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern INTERDIT = Pattern.compile("colonie|citoyen|baguette|bâtisseur", FLAGS);
    /** The one allowed use of « bâtisseur »: the name of the item. */
    private static final Pattern SCEPTRE = Pattern.compile("sceptres? de bâtisseur", FLAGS);

    private static List<String> fautes(final JsonObject infos, final List<String> huttes)
    {
        final List<String> fautes = new ArrayList<>();
        for (final String hutte : huttes)
        {
            if (!(infos.get(hutte) instanceof JsonObject entry) || !entry.has("aide"))
            {
                fautes.add(hutte + " : ni expliquée ni déclarée sans aide");
            }
        }
        // Every entry that has a help, a hut outside the catalogue included
        for (final Map.Entry<String, JsonElement> info : infos.entrySet())
        {
            if (!(info.getValue() instanceof JsonObject entry) || !entry.has("aide"))
            {
                continue;
            }
            final JsonElement brut = entry.get("aide");
            if (brut.isJsonPrimitive() && brut.getAsJsonPrimitive().isBoolean() && !brut.getAsBoolean())
            {
                continue;
            }
            final CatalogueIndex.Aide aide = CatalogueIndex.Aide.de(entry);
            if (aide == null)
            {
                fautes.add(info.getKey() + " : aide incomplète (role, besoin et niveau, ou false)");
                continue;
            }
            for (final String texte : List.of(aide.role(), aide.besoin(), aide.niveau()))
            {
                final Matcher matcher = INTERDIT.matcher(SCEPTRE.matcher(Normalizer.normalize(texte, Normalizer.Form.NFC)).replaceAll(""));
                if (matcher.find())
                {
                    fautes.add(info.getKey() + " : « " + matcher.group() + " » dans « " + texte + " »");
                }
            }
        }
        return fautes;
    }

    private static List<String> exemple(final String aide)
    {
        return fautes(JsonParser.parseString("{\"_comment\": \"x\", \"ferme\": {\"desc\": \"d\"" + aide + "}}").getAsJsonObject(), List.of("ferme"));
    }

    private static String textes(final String role)
    {
        return ", \"aide\": {\"role\": \"" + role + "\", \"besoin\": \"Un habitant.\", \"niveau\": \"Va plus vite.\"}";
    }

    @Test
    void aCompleteHelpOrFalsePasses()
    {
        assertEquals(List.of(), exemple(textes("Nourrit la ville.")));
        assertEquals(List.of(), exemple(", \"aide\": false"));
        assertEquals(List.of(), exemple(textes("Se pose avec le Sceptre de bâtisseur.")));
    }

    @Test
    void aMissingOrIncompleteHelpFails()
    {
        assertEquals(1, exemple("").size());
        assertEquals(1, exemple(", \"aide\": true").size());
        assertEquals(1, exemple(", \"aide\": {\"role\": \"Nourrit la ville.\", \"besoin\": \"Un habitant.\"}").size());
        assertEquals(1, exemple(textes(" ")).size());
        assertEquals(List.of("ferme : ni expliquée ni déclarée sans aide"), fautes(new JsonObject(), List.of("ferme")));
    }

    @Test
    void theOldWordsFail()
    {
        for (final String mot : List.of("la colonie", "tes Citoyens", "la baguette", "le Bâtisseur", "le ba\u0302tisseur"))
        {
            assertEquals(1, exemple(textes("Sert à " + mot + ".")).size(), mot);
        }
    }

    /** What the game reads: the three texts, or no page at all. */
    @Test
    void theGameShowsNoPageWithoutTheThreeTexts()
    {
        final JsonObject entry = JsonParser.parseString("{\"aide\": {\"role\": \"a\", \"besoin\": \"b\", \"niveau\": \"c\"}}").getAsJsonObject();
        assertEquals(new CatalogueIndex.Aide("a", "b", "c"), CatalogueIndex.Aide.de(entry));
        entry.getAsJsonObject("aide").remove("niveau");
        assertNull(CatalogueIndex.Aide.de(entry));
        assertNull(CatalogueIndex.Aide.de(JsonParser.parseString("{\"aide\": false}").getAsJsonObject()));
        assertNull(CatalogueIndex.Aide.de(new JsonObject()));
    }

    private static JsonObject lire(final URL url) throws Exception
    {
        try (Reader reader = new InputStreamReader(url.openStream(), StandardCharsets.UTF_8))
        {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    /** Our French over MineColonies': of the two files of that name, the smaller. */
    private static JsonObject langue() throws Exception
    {
        JsonObject notre = null;
        for (final URL url : Collections.list(AideHuttesTest.class.getClassLoader().getResources("assets/minecolonies/lang/fr_fr.json")))
        {
            final JsonObject fichier = lire(url);
            notre = notre == null || fichier.size() < notre.size() ? fichier : notre;
        }
        return notre;
    }

    @Test
    void everyHutOfTheCatalogueIsExplainedOrDeclaredWithoutHelp() throws Exception
    {
        final JsonObject infos = lire(getClass().getResource("/assets/interregne/building_info.json"));
        final List<String> fautes = fautes(infos, BuildingUnlocks.rules().stream().map(BuildingUnlocks.Rule::id).toList());
        assertTrue(fautes.isEmpty(), String.join("\n", fautes));
    }

    /** « Au niveau suivant » describes the step from the level the building has: nothing during its first site, nor at the top. */
    @Test
    void theNextLevelIsOnlyToldOnceBuilt()
    {
        assertFalse(HelpScreen.niveauSuivant(0, 5));
        assertFalse(HelpScreen.niveauSuivant(0, 1));
        assertTrue(HelpScreen.niveauSuivant(1, 5));
        assertTrue(HelpScreen.niveauSuivant(4, 5));
        assertFalse(HelpScreen.niveauSuivant(5, 5));
        assertFalse(HelpScreen.niveauSuivant(1, 1));
    }

    /** A help that sends the player to a recipes page names it as the left column does. */
    @Test
    void theRecipePagesAreCalledByTheirName() throws Exception
    {
        final JsonObject langue = langue();
        final String page = "com.minecolonies.coremod.gui.workerhuts.recipe.";
        final JsonObject infos = lire(getClass().getResource("/assets/interregne/building_info.json"));
        for (final Map.Entry<String, String> attendu : Map.of("sawmill", "crafting", "kitchen", "crafting", "dyer", "crafting", "alchemist", "brewing").entrySet())
        {
            final String nom = langue.get(page + attendu.getValue()).getAsString();
            final String besoin = CatalogueIndex.Aide.de(infos.getAsJsonObject(attendu.getKey())).besoin();
            assertTrue(besoin.contains("dans " + nom), attendu.getKey() + " : « " + nom + " » absent de « " + besoin + " »");
        }
    }
}
