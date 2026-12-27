package fr.kodistan.interregne.lang;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The build wand has one name for the player, « Sceptre de bâtisseur » (R12): none of its older names is left in the code's
 * strings nor in the language files.
 */
class NomDuSceptreTest
{
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern ANCIENS = Pattern.compile("(baguette|outil|sceptre)s? de construction|(ton|ta|votre) outil pour l[ea] placer|build[- ]tool", FLAGS);
    private static final Pattern BAGUETTE = Pattern.compile("baguette", FLAGS);
    /** Comments first, so that a quote inside one opens no string. */
    private static final Pattern JAVA = Pattern.compile("//[^\\n]*|/\\*.*?\\*/|'(?:\\\\.|[^'\\\\\\n])+'|\"\"\"(.*?)\"\"\"|\"((?:\\\\.|[^\"\\\\\\n])*)\"", Pattern.DOTALL);

    /** Test tools: their texts go to a report, never to a player. */
    private static final List<String> OUTILS = List.of("dev/", "client/dev/");
    /** Where « baguette » alone would be the sceptre. */
    private static final List<String> DU_SCEPTRE = List.of("tutorial/", "client/tutorial/", "client/build/");
    /** The key of a fact or an icon, never drawn. */
    private static final Set<String> CLES = Set.of("client/tutorial/GesteHud.java", "client/tutorial/CarteHud.java",
      "client/tutorial/conseils/Monde.java", "client/tutorial/conseils/Cartes.java");
    /** Another item, « Baguette de niveau », kept as it is. */
    private static final Set<String> AUTRES_OBJETS = Set.of("item.interregne.baguette_de_niveau");
    /**
     * MineColonies' quests, never shown: {@code QuestJsonListenerMixin} drops « tutorial/* », and « guides/* » only start
     * after one of those.
     */
    private static final Pattern QUETES_RETIREES = Pattern.compile("^minecolonies\\.quests\\.(tutorial|guides)\\.");

    @Test
    void leCodeNeDitQueLeNouveauNom() throws IOException
    {
        final Path racine = module().resolve("src/main/java/fr/kodistan/interregne");
        final List<String> fautes = new ArrayList<>();
        int lus = 0;
        for (final Path fichier : fichiers(racine, ".java"))
        {
            final String nom = racine.relativize(fichier).toString().replace('\\', '/');
            if (OUTILS.stream().anyMatch(nom::startsWith))
            {
                continue;
            }
            lus++;
            for (final String texte : chaines(Files.readString(fichier, StandardCharsets.UTF_8)))
            {
                if (ANCIENS.matcher(texte).find()
                  || DU_SCEPTRE.stream().anyMatch(nom::startsWith) && BAGUETTE.matcher(texte).find() && !(texte.equals("baguette") && CLES.contains(nom)))
                {
                    fautes.add(nom + " : " + texte);
                }
            }
        }
        assertTrue(lus > 500, "sources introuvables : " + lus);
        assertEquals(List.of(), fautes);
    }

    @Test
    void nosFichiersDeDonneesAussi() throws IOException
    {
        final Path racine = module().resolve("src/main/resources");
        final List<String> fautes = new ArrayList<>();
        for (final String fin : List.of(".json", ".mcfunction"))
        {
            for (final Path fichier : fichiers(racine, fin))
            {
                final String nom = racine.relativize(fichier).toString().replace('\\', '/');
                // Read key by key below, over MineColonies' own
                if (!nom.equals("assets/minecolonies/lang/fr_fr.json") && ANCIENS.matcher(Files.readString(fichier, StandardCharsets.UTF_8)).find())
                {
                    fautes.add(nom);
                }
            }
        }
        assertEquals(List.of(), fautes);
        for (final String langue : List.of("fr_fr", "en_us"))
        {
            final JsonObject textes = JsonParser.parseString(Files.readString(racine.resolve("assets/interregne/lang/" + langue + ".json"), StandardCharsets.UTF_8)).getAsJsonObject();
            // The key BuildToolNameMixin gives the item; a dedicated server only reads en_us
            assertEquals("Sceptre de bâtisseur", textes.get("item.interregne.sceptre_batisseur").getAsString(), langue);
            for (final Map.Entry<String, JsonElement> texte : textes.entrySet())
            {
                assertTrue(AUTRES_OBJETS.contains(texte.getKey()) || !BAGUETTE.matcher(texte.getValue().getAsString()).find(), langue + " " + texte.getKey());
            }
        }
    }

    /** Our MineColonies texts laid over its own: what we do not reword is read too. */
    @Test
    void minecoloniesEnFrancaisAussi() throws IOException
    {
        minecolonies("fr_fr");
    }

    /** What a game set to English reads, and a dedicated server. */
    @Test
    void minecoloniesEnAnglaisAussi() throws IOException
    {
        minecolonies("en_us");
    }

    private static void minecolonies(final String langue) throws IOException
    {
        final List<JsonObject> fichiers = new ArrayList<>();
        for (final URL url : Collections.list(NomDuSceptreTest.class.getClassLoader().getResources("assets/minecolonies/lang/" + langue + ".json")))
        {
            try (Reader reader = new InputStreamReader(url.openStream(), StandardCharsets.UTF_8))
            {
                fichiers.add(JsonParser.parseReader(reader).getAsJsonObject());
            }
        }
        assertTrue(fichiers.size() >= 2, "le nôtre et celui de MineColonies");
        fichiers.sort(java.util.Comparator.comparingInt(JsonObject::size).reversed());
        final Map<String, String> lus = new TreeMap<>();
        fichiers.forEach(f -> f.entrySet().forEach(e -> lus.put(e.getKey(), e.getValue().getAsString())));
        final List<String> fautes = new ArrayList<>();
        lus.forEach((cle, texte) -> {
            if (ANCIENS.matcher(texte).find() && !QUETES_RETIREES.matcher(cle).find())
            {
                fautes.add(cle + " : " + texte);
            }
        });
        assertEquals(List.of(), fautes);
    }

    @Test
    void lesChainesSontBienLues()
    {
        assertEquals(List.of("a \\\" b", "", "c"), chaines("/* \"non\" */ x(\"a \\\" b\", '\"'); // \"non plus\"\n y(\"\", \"c\");"));
    }

    private static List<String> chaines(final String source)
    {
        final List<String> out = new ArrayList<>();
        final Matcher matcher = JAVA.matcher(source);
        while (matcher.find())
        {
            if (matcher.group(1) != null || matcher.group(2) != null)
            {
                out.add(matcher.group(1) != null ? matcher.group(1) : matcher.group(2));
            }
        }
        return out;
    }

    private static List<Path> fichiers(final Path racine, final String fin) throws IOException
    {
        assertTrue(Files.isDirectory(racine), "dossier absent : " + racine);
        try (Stream<Path> walk = Files.walk(racine))
        {
            return walk.filter(p -> p.toString().endsWith(fin)).toList();
        }
    }

    /** The tests run from build/: the sources are next to that folder. */
    private static Path module()
    {
        File build = new File(URLDecoder.decode(NomDuSceptreTest.class.getProtectionDomain().getCodeSource().getLocation().getPath(), StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        assertNotNull(build);
        return build.getParentFile().toPath();
    }
}
