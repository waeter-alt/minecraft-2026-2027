package fr.kodistan.interregne.cite.jeux;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kirri's Casino plays in tokens everywhere: the dev client (mod/env/config), the players' pack (launcher/pack/config) and
 * the playtest server (launcher/serveur/config), where Kirri checks the bets. One file left on Couronnes and the changer's
 * tokens would be refused at the tables. Read from the files: the GameTest server never gets the pack's config.
 */
class KirriJetonsConfigTest
{
    private static final String JETON = "interregne:jeton";
    private static final String[] FILES = {"mod/env/config/kirriscasino.json", "launcher/pack/config/kirriscasino.json",
      "launcher/serveur/config/kirriscasino.json"};

    @Test
    void theThreeConfigsPlayInTokens() throws IOException
    {
        final Path root = repoRoot();
        final List<String> problems = new ArrayList<>();
        for (final String file : FILES)
        {
            final Path path = root.resolve(file);
            if (!Files.isRegularFile(path))
            {
                problems.add(file + " : absent");
                continue;
            }
            final JsonObject json;
            try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8))
            {
                json = JsonParser.parseReader(r).getAsJsonObject();
            }
            for (final String key : new String[] {"currency", "slotMaterial"})
            {
                final String value = json.has(key) ? json.get(key).getAsString() : null;
                if (!JETON.equals(value))
                {
                    problems.add(file + " : " + key + " = " + value);
                }
            }
            final JsonArray accepted = json.has("acceptedMaterials") ? json.getAsJsonArray("acceptedMaterials") : new JsonArray();
            if (accepted.size() != 1 || !JETON.equals(accepted.get(0).getAsString()))
            {
                problems.add(file + " : acceptedMaterials = " + accepted);
            }
            if (!json.has("allowAnyMaterial") || json.get("allowAnyMaterial").getAsBoolean())
            {
                problems.add(file + " : allowAnyMaterial doit valoir false");
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void theThreeConfigsAreTheSame() throws IOException
    {
        final Path root = repoRoot();
        final JsonObject reference = read(root.resolve(FILES[0]));
        for (int i = 1; i < FILES.length; i++)
        {
            assertEquals(reference, read(root.resolve(FILES[i])), FILES[i] + " diffère de " + FILES[0]);
        }
    }

    private static JsonObject read(final Path path) throws IOException
    {
        assertTrue(Files.isRegularFile(path), path + " absent");
        try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8))
        {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    /** The repository's root: the first parent holding both mod/ and launcher/, from the working directory or the classes. */
    private static Path repoRoot()
    {
        Path classes = null;
        try
        {
            classes = Path.of(KirriJetonsConfigTest.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        }
        catch (final Exception ignored)
        {
            // the working directory is enough
        }
        for (final Path start : new Path[] {Path.of("").toAbsolutePath(), classes})
        {
            for (Path dir = start; dir != null; dir = dir.getParent())
            {
                if (Files.isDirectory(dir.resolve("mod")) && Files.isDirectory(dir.resolve("launcher")))
                {
                    return dir;
                }
            }
        }
        throw new IllegalStateException("racine du dépôt introuvable depuis " + Path.of("").toAbsolutePath());
    }
}
