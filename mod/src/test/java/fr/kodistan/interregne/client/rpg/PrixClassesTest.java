package fr.kodistan.interregne.client.rpg;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The class screen ({@code EcranClasses}) shows each piece of the free outfit with its price at the imperial city,
 * copied by hand because the client has no shop data. This fails as soon as a copied price drifts from
 * {@code data/interregne/cite_shops} (mage.json then armurier.json, first plain offer of the item, as the screen reads
 * them). The screen's source is read as text: its class can't load without a game.
 */
class PrixClassesTest
{
    private static final Path ECRAN = ecran();

    /** The tests don't run from mod/ : the source is looked for from the working folder upwards. */
    private static Path ecran()
    {
        final String relatif = "src/main/java/fr/kodistan/interregne/client/rpg/classes/EcranClasses.java";
        for (Path d = Path.of("").toAbsolutePath(); d != null; d = d.getParent())
        {
            for (final Path essai : new Path[] {d.resolve(relatif), d.resolve("mod").resolve(relatif)})
            {
                if (Files.exists(essai))
                {
                    return essai;
                }
            }
        }
        return Path.of(relatif);
    }
    private static final String[] BOUTIQUES = {"mage", "armurier"};

    @Test
    void prixRecopiesEgauxAuxBoutiques() throws IOException
    {
        final Map<String, Integer> ecran = prixEcran();
        assertFalse(ecran.isEmpty(), "aucun prix lu dans " + ECRAN);
        for (final Map.Entry<String, Integer> e : ecran.entrySet())
        {
            final JsonObject offre = offre(e.getKey());
            assertNotNull(offre, e.getKey() + " n'est vendu ni chez le mage ni chez l'armurier");
            assertEquals(offre.get("prix").getAsInt(), e.getValue(), "prix de " + e.getKey() + " dans EcranClasses");
        }
    }

    /** The screen counts 64 arrows as twice the city's first arrow offer: that offer must be a pack of 32. */
    @Test
    void flechesVenduesPar32()
    {
        final JsonObject fleches = offre("minecraft:arrow");
        assertNotNull(fleches);
        assertEquals(32, fleches.has("quantite") ? fleches.get("quantite").getAsInt() : 1);
    }

    private static Map<String, Integer> prixEcran() throws IOException
    {
        final String source = Files.readString(ECRAN, StandardCharsets.UTF_8);
        final int debut = source.indexOf("Map<String, Integer> PRIX");
        final int fin = source.indexOf(");", debut);
        final Matcher m = Pattern.compile("Map\\.entry\\(\"([^\"]+)\",\\s*(\\d+)\\)").matcher(source.substring(debut, fin));
        final Map<String, Integer> prix = new LinkedHashMap<>();
        while (m.find())
        {
            prix.put(m.group(1), Integer.parseInt(m.group(2)));
        }
        return prix;
    }

    /** First offer of {@code id} without components, mage.json first. */
    private static JsonObject offre(final String id)
    {
        for (final String boutique : BOUTIQUES)
        {
            for (final JsonElement el : boutique(boutique).getAsJsonArray("offres"))
            {
                final JsonObject o = el.getAsJsonObject();
                if (id.equals(o.get("objet").getAsString()) && !o.has("composants"))
                {
                    return o;
                }
            }
        }
        return null;
    }

    private static JsonObject boutique(final String nom)
    {
        try (InputStream in = PrixClassesTest.class.getResourceAsStream("/data/interregne/cite_shops/" + nom + ".json"))
        {
            assertNotNull(in, "cite_shops/" + nom + ".json introuvable");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        catch (final IOException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
