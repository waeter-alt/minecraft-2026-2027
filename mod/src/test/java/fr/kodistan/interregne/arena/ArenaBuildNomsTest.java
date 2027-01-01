package fr.kodistan.interregne.arena;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.arena.build.ArenaBuildNoms;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** No spell of ours shows its raw key: the name and description it borrows exist, in both languages. */
class ArenaBuildNomsTest
{
    private static File mod()
    {
        // The JUnit run may start from a folder under mod/
        for (File at = new File("").getAbsoluteFile(); at != null; at = at.getParentFile())
        {
            if (new File(at, "src/main/resources/data/interregne/spell/arene").isDirectory())
            {
                return at;
            }
        }
        throw new IllegalStateException("dossier mod/ introuvable");
    }

    @Test
    void everySpellHasANameAndADescription() throws IOException
    {
        final File[] sorts = new File(mod(), "src/main/resources/data/interregne/spell/arene").listFiles((d, n) -> n.endsWith(".json"));
        assertNotNull(sorts);
        assertTrue(sorts.length >= 34);
        for (final String langue : new String[] {"fr_fr", "en_us"})
        {
            final Set<String> cles = cles(langue);
            for (final File fichier : sorts)
            {
                final ResourceLocation sort = ArenaBuildNoms.origine(
                  ResourceLocation.fromNamespaceAndPath("interregne", "arene/" + fichier.getName().replace(".json", "")));
                for (final String quoi : new String[] {".name", ".description"})
                {
                    final String cle = "spell." + sort.getNamespace() + "." + sort.getPath() + quoi;
                    assertTrue(cles.contains(cle), langue + " : " + fichier.getName() + " sans texte (" + cle + ")");
                }
            }
        }
    }

    @Test
    void onlyOurCopiesBorrowAName()
    {
        assertEquals(ResourceLocation.parse("skill_tree_rpgs:rogue_tier_3_passive_1"),
          ArenaBuildNoms.origine(ResourceLocation.parse("interregne:arene/rogue_tier_3_passive_1_n2")));
        assertEquals(ResourceLocation.parse("rogues:shadow_step"), ArenaBuildNoms.origine(ResourceLocation.parse("rogues:shadow_step")));
    }

    /** The keys of our own file and of the skill tree's jar. */
    private static Set<String> cles(final String langue) throws IOException
    {
        final Set<String> cles = new HashSet<>(json(Files.readString(
          new File(mod(), "src/main/resources/assets/interregne/lang/" + langue + ".json").toPath())).keySet());
        File[] jars = new File(mod(), "run/client/mods").listFiles((d, n) -> n.endsWith(".jar"));
        if (jars == null || jars.length == 0)
        {
            jars = new File(mod(), "run/.env-cache/mods").listFiles((d, n) -> n.endsWith(".jar"));
        }
        assertTrue(jars != null && jars.length > 0, "Aucun jar dans run/client/mods : lancez d'abord ./gradlew syncEnv (CLAUDE.md, étape 4)");
        for (final File jar : jars)
        {
            try (ZipFile zip = new ZipFile(jar))
            {
                final ZipEntry lang = zip.getEntry("assets/skill_tree_rpgs/lang/" + langue + ".json");
                if (lang != null)
                {
                    cles.addAll(json(new String(zip.getInputStream(lang).readAllBytes(), StandardCharsets.UTF_8)).keySet());
                }
            }
        }
        return cles;
    }

    private static JsonObject json(final String texte)
    {
        return JsonParser.parseString(texte).getAsJsonObject();
    }
}
