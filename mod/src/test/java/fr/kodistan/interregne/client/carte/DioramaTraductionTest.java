package fr.kodistan.interregne.client.carte;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every text of the Diorama we ship has its French: a new version's new texts make this fail.
 */
class DioramaTraductionTest
{
    private static final Pattern MARQUEUR = Pattern.compile("%(?:\\d+\\$)?[sdf%]|%\\.\\d+f");

    private static JsonObject langue(final String nom) throws IOException, ClassNotFoundException
    {
        // Two jars hold the folder: each is asked through a class of its own
        final Class<?> chez = nom.equals("en_us") ? Class.forName("dev.diorama.Settings", false, DioramaTraductionTest.class.getClassLoader()) : Relief.class;
        try (InputStream in = chez.getModule().getResourceAsStream("assets/diorama/lang/" + nom + ".json"))
        {
            assertNotNull(in, nom);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static List<String> marqueurs(final String texte)
    {
        final List<String> marqueurs = new ArrayList<>();
        final Matcher matcher = MARQUEUR.matcher(texte);
        while (matcher.find())
        {
            marqueurs.add(matcher.group());
        }
        marqueurs.sort(null);
        return marqueurs;
    }

    @Test
    void toutEstTraduit() throws IOException, ClassNotFoundException
    {
        final JsonObject anglais = langue("en_us");
        final JsonObject francais = langue("fr_fr");
        assertTrue(anglais.size() > 600, "les textes de Diorama ne sont pas lus : " + anglais.size());
        assertEquals(anglais.keySet(), francais.keySet());
        for (final String cle : anglais.keySet())
        {
            final String texte = francais.get(cle).getAsString();
            assertEquals(anglais.get(cle).getAsString().isBlank(), texte.isBlank(), cle);
            assertEquals(marqueurs(anglais.get(cle).getAsString()), marqueurs(texte), cle);
        }
    }
}
