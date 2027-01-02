package fr.kodistan.interregne.arena;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.arena.build.ArenaBuild;
import fr.kodistan.interregne.arena.build.ArenaBuildFiches;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The texts of the lent builds carry no figure of their own: every one is a token that the server reads in the spell
 * engine, so that a spell that changes never makes a text lie.
 */
class FichesSansChiffreTest
{
    private static final String PREFIXE = "interregne.arena.build.";
    private static final Pattern JETON = Pattern.compile("\\{([^{}]+)}");
    /** A figure written out is a figure copied by hand all the same. */
    private static final Pattern EN_LETTRES = Pattern.compile(
      "(?iu)\\b(deux fois|trois|quatre|cinq|dix|double[sz]?|doubler|triple|moitié|three|four|five|ten|twice|doubled?|half|halve[sd]?)\\b");
    /** Keys allowed a figure outside a token: none today. A value written only in the Java of another mod would go here. */
    private static final Set<String> EXCEPTIONS = Set.of();

    private static JsonObject langue(final String code) throws IOException
    {
        try (InputStream in = FichesSansChiffreTest.class.getResourceAsStream("/assets/interregne/lang/" + code + ".json"))
        {
            assertNotNull(in, "absent : " + code);
            final JsonObject tout = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            final JsonObject builds = new JsonObject();
            tout.entrySet().stream().filter(e -> e.getKey().startsWith(PREFIXE)).forEach(e -> builds.add(e.getKey(), e.getValue()));
            return builds;
        }
    }

    private static List<ArenaBuild> builds() throws IOException
    {
        // The JUnit run may start from a folder under mod/
        Path mod = Path.of("").toAbsolutePath();
        while (mod != null && !Files.isDirectory(mod.resolve("src/main/resources/data/interregne/arene_build")))
        {
            mod = mod.getParent();
        }
        assertNotNull(mod, "dossier mod/ introuvable");
        final List<ArenaBuild> builds = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(mod.resolve("src/main/resources/data/interregne/arene_build"), "*.json"))
        {
            for (final Path file : files)
            {
                final String nom = file.getFileName().toString();
                builds.add(ArenaBuild.parse(nom.substring(0, nom.length() - 5), JsonParser.parseString(Files.readString(file)).getAsJsonObject()));
            }
        }
        assertEquals(16, builds.size());
        return builds;
    }

    private static Set<String> jetons(final String texte)
    {
        final Set<String> jetons = new TreeSet<>();
        final Matcher m = JETON.matcher(texte);
        while (m.find())
        {
            jetons.add(m.group(1));
        }
        return jetons;
    }

    @Test
    void noFigureOutsideAToken() throws IOException
    {
        final List<String> fautes = new ArrayList<>();
        for (final String code : List.of("fr_fr", "en_us"))
        {
            langue(code).entrySet().forEach(e -> {
                final String nu = JETON.matcher(e.getValue().getAsString()).replaceAll("");
                if (!EXCEPTIONS.contains(e.getKey()) && (nu.chars().anyMatch(Character::isDigit) || EN_LETTRES.matcher(nu).find()
                      || nu.contains("{") || nu.contains("}")))
                {
                    fautes.add(code + " " + e.getKey() + " : " + e.getValue().getAsString());
                }
            });
        }
        assertTrue(fautes.isEmpty(), String.join("\n", fautes));
    }

    /** The screen paints damage and healing by the first letter, and links a control word by its brackets. */
    @Test
    void tokensAndControlWordsAreWellFormed() throws IOException
    {
        final List<String> fautes = new ArrayList<>();
        for (final String code : List.of("fr_fr", "en_us"))
        {
            langue(code).entrySet().forEach(e -> {
                final String texte = e.getValue().getAsString();
                for (final String jeton : jetons(texte))
                {
                    if ((jeton.startsWith("d") || jeton.startsWith("h")) && !jeton.startsWith("d:") && !jeton.startsWith("h:"))
                    {
                        fautes.add(code + " " + e.getKey() + " : " + jeton + " serait peint en dégâts ou en soin");
                    }
                }
                if (!JETON.matcher(texte).replaceAll("").replaceAll("\\[[^\\[\\]]+]", "").matches("[^\\[\\]]*") || texte.matches(".*\\[[^]]*\\{.*"))
                {
                    fautes.add(code + " " + e.getKey() + " : crochets mal fermés, ou autour d'un jeton");
                }
            });
        }
        assertTrue(fautes.isEmpty(), String.join("\n", fautes));
    }

    @Test
    void frenchAndEnglishHaveTheSameKeysAndTheSameTokens() throws IOException
    {
        final JsonObject fr = langue("fr_fr");
        final JsonObject en = langue("en_us");
        assertEquals(new TreeSet<>(fr.keySet()), new TreeSet<>(en.keySet()));
        final List<String> fautes = new ArrayList<>();
        for (final String cle : fr.keySet())
        {
            if (fr.get(cle).getAsString().isBlank() || en.get(cle).getAsString().isBlank())
            {
                fautes.add(cle + " : vide");
            }
            if (!jetons(fr.get(cle).getAsString()).equals(jetons(en.get(cle).getAsString())))
            {
                fautes.add(cle + " : " + jetons(fr.get(cle).getAsString()) + " / " + jetons(en.get(cle).getAsString()));
            }
        }
        assertTrue(fautes.isEmpty(), String.join("\n", fautes));
    }

    @Test
    void everyBuildSpellAndBonusHasItsTexts() throws IOException
    {
        final JsonObject fr = langue("fr_fr");
        final Set<String> attendues = new TreeSet<>();
        final Set<String> sorts = new TreeSet<>();
        final Set<String> propres = new TreeSet<>();
        for (final ArenaBuild build : builds())
        {
            List.of("nom", "etiquettes", "fort", "faible").forEach(s -> attendues.add(build.cle(s)));
            sorts.addAll(build.sorts());
            sorts.addAll(build.bonus());
            sorts.add(build.bonusAjoute());
            // A text of its own for this build, or the one of every build that lends it
            for (final String sort : build.identifiants())
            {
                final String texte = PREFIXE + "sort." + sort.substring(sort.indexOf(':') + 1) + ".texte";
                if (fr.has(texte + "." + build.id()))
                {
                    propres.add(texte);
                }
                else if (propres.contains(texte))
                {
                    attendues.add(texte);
                }
            }
        }
        final Set<String> chemins = new TreeSet<>();
        for (final String sort : sorts)
        {
            final String chemin = sort.substring(sort.indexOf(':') + 1);
            assertTrue(chemins.add(chemin), "deux sorts partagent la clé " + chemin);
            attendues.add(PREFIXE + "sort." + chemin + ".nom");
            if (!propres.contains(PREFIXE + "sort." + chemin + ".texte"))
            {
                attendues.add(PREFIXE + "sort." + chemin + ".texte");
            }
            assertEquals(attendus(fr, chemin), new TreeSet<>(ArenaBuildFiches.jetons(sort)), sort);
        }
        attendues.removeIf(fr::has);
        assertTrue(attendues.isEmpty(), "textes absents :\n" + String.join("\n", attendues));
        // Nor a text that no build reads any more
        final Set<String> orphelines = new TreeSet<>();
        for (final String cle : fr.keySet())
        {
            final String suite = cle.substring(PREFIXE.length());
            if (suite.startsWith("sort.") && !chemins.contains(suite.substring(5, suite.indexOf('.', 5))))
            {
                orphelines.add(cle);
            }
        }
        assertTrue(orphelines.isEmpty(), "textes sans sort :\n" + String.join("\n", orphelines));
        assertFalse(chemins.isEmpty());
    }

    private static Set<String> attendus(final JsonObject textes, final String chemin)
    {
        final Set<String> jetons = new TreeSet<>();
        for (final Map.Entry<String, com.google.gson.JsonElement> e : textes.entrySet())
        {
            if (e.getKey().startsWith(PREFIXE + "sort." + chemin + "."))
            {
                jetons.addAll(jetons(e.getValue().getAsString()));
            }
        }
        return jetons;
    }
}
