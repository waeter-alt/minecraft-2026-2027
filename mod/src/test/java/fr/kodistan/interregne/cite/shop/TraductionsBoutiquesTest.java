package fr.kodistan.interregne.cite.shop;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Every object sold or bought back in the city shops has a French name: its item./block. key is found in the fr_fr of the
 * installed mods, of MineColonies (libs/) or of our own overrides in assets/<mod>/lang. Mojang translates minecraft:, and
 * lines with a custom name show that name instead.
 */
class TraductionsBoutiquesTest
{
    @Test
    void everySoldObjectHasAFrenchName() throws IOException
    {
        final File mod = modFolder();
        final Set<String> keys = new HashSet<>();

        File mods = new File(mod, "run/client/mods");
        if (jars(mods).isEmpty())
        {
            mods = new File(mod, "run/.env-cache/mods");
        }
        final List<File> modJars = jars(mods);
        if (modJars.isEmpty())
        {
            fail("Aucun jar dans run/client/mods : lancez d'abord ./gradlew syncEnv (CLAUDE.md, étape 4)");
        }
        for (final File jar : modJars)
        {
            readJar(jar, keys);
        }
        for (final File jar : jars(new File(mod, "libs")))
        {
            readJar(jar, keys);
        }
        final File[] assets = new File(mod, "src/main/resources/assets").listFiles(File::isDirectory);
        assertNotNull(assets);
        for (final File ns : assets)
        {
            final File fr = new File(ns, "lang/fr_fr.json");
            if (fr.isFile())
            {
                addKeys(Files.readString(fr.toPath(), StandardCharsets.UTF_8), fr.getPath(), keys);
            }
        }

        final File[] shops = new File(mod, "src/main/resources/data/interregne/" + ShopCatalogs.FOLDER).listFiles((d, n) -> n.endsWith(".json"));
        assertNotNull(shops);
        assertTrue(shops.length > 0, "aucun catalogue dans cite_shops");

        final Set<String> objects = new TreeSet<>();
        for (final File shop : shops)
        {
            final JsonObject root = JsonParser.parseString(Files.readString(shop.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            for (final String list : new String[] {"offres", "rachat"})
            {
                if (!root.has(list))
                {
                    continue;
                }
                for (final JsonElement e : root.getAsJsonArray(list))
                {
                    final JsonObject line = e.getAsJsonObject();
                    if (line.has("composants") && line.getAsJsonObject("composants").has("minecraft:custom_name"))
                    {
                        continue;
                    }
                    final String id = line.get("objet").getAsString();
                    if (!id.startsWith("minecraft:"))
                    {
                        objects.add(id);
                    }
                }
            }
        }
        assertTrue(!objects.isEmpty(), "aucun objet de mod dans les catalogues");

        final Map<String, List<String>> missing = new TreeMap<>();
        for (final String id : objects)
        {
            final int colon = id.indexOf(':');
            final String ns = id.substring(0, colon);
            final String path = id.substring(colon + 1);
            boolean found = false;
            for (final String p : new String[] {path, path.replace('/', '.')})
            {
                found |= keys.contains("item." + ns + "." + p) || keys.contains("block." + ns + "." + p);
            }
            if (!found)
            {
                missing.computeIfAbsent(ns, k -> new ArrayList<>()).add(id);
            }
        }
        if (!missing.isEmpty())
        {
            final StringBuilder sb = new StringBuilder("Objets vendus sans nom fr_fr (surcharge à ajouter dans assets/<mod>/lang/fr_fr.json) :");
            missing.forEach((ns, ids) -> sb.append("\n  ").append(ns).append(" (").append(ids.size()).append(") : ").append(ids));
            fail(sb.toString());
        }
    }

    private static List<File> jars(final File folder)
    {
        final File[] files = folder.listFiles((d, n) -> n.endsWith(".jar"));
        return files == null ? List.of() : List.of(files);
    }

    private static void readJar(final File jar, final Set<String> keys) throws IOException
    {
        try (ZipFile zip = new ZipFile(jar))
        {
            final Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements())
            {
                final ZipEntry entry = entries.nextElement();
                if (entry.getName().startsWith("assets/") && entry.getName().endsWith("/lang/fr_fr.json"))
                {
                    try (InputStream in = zip.getInputStream(entry))
                    {
                        addKeys(new String(in.readAllBytes(), StandardCharsets.UTF_8), jar.getName() + "!" + entry.getName(), keys);
                    }
                }
            }
        }
    }

    private static void addKeys(final String text, final String source, final Set<String> keys)
    {
        final String json = text.startsWith("﻿") ? text.substring(1) : text;
        final JsonElement root;
        try
        {
            root = JsonParser.parseString(json);
        }
        catch (final RuntimeException e)
        {
            // A third-party file we cannot read only loses its keys; ours must parse
            assertTrue(source.contains("!"), "fr_fr illisible : " + source + " (" + e.getMessage() + ")");
            return;
        }
        if (root.isJsonObject())
        {
            keys.addAll(root.getAsJsonObject().keySet());
        }
    }

    private static File modFolder()
    {
        // The tests run from build/...: the sources are next to the build folder
        File build = new File(java.net.URLDecoder.decode(TraductionsBoutiquesTest.class.getProtectionDomain().getCodeSource().getLocation().getPath(), StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        assertNotNull(build);
        return build.getParentFile();
    }
}
