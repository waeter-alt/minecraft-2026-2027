package fr.kodistan.interregne.arena;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.arena.build.ArenaBuild;
import fr.kodistan.interregne.arena.build.ArenaBuilds;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sixteen build files: two per class, four spells (three for the archer), two bonuses and a third, and every id
 * they name is a spell of the installed mods or of ours.
 */
class ArenaBuildsTest
{
    private static File mod()
    {
        // The JUnit run may start from a folder under mod/
        for (File at = new File("").getAbsoluteFile(); at != null; at = at.getParentFile())
        {
            if (new File(at, "src/main/resources/data/interregne/" + ArenaBuilds.DOSSIER).isDirectory())
            {
                return at;
            }
        }
        throw new IllegalStateException("dossier mod/ introuvable");
    }

    private static List<ArenaBuild> builds() throws IOException
    {
        final File[] files = new File(mod(), "src/main/resources/data/interregne/" + ArenaBuilds.DOSSIER).listFiles((d, n) -> n.endsWith(".json"));
        assertNotNull(files);
        final List<ArenaBuild> builds = new ArrayList<>();
        for (final File file : files)
        {
            builds.add(ArenaBuild.parse(file.getName().replace(".json", ""),
              JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject()));
        }
        return builds;
    }

    /** Ids of every spell of the jars of run/client/mods, and of ours. */
    private static Set<String> spells() throws IOException
    {
        final Set<String> ids = new HashSet<>();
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
                for (final Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements();)
                {
                    final String[] path = e.nextElement().getName().split("/", 4);
                    if (path.length == 4 && path[0].equals("data") && path[2].equals("spell") && path[3].endsWith(".json"))
                    {
                        ids.add(path[1] + ":" + path[3].replace(".json", ""));
                    }
                }
            }
        }
        return ids;
    }

    @Test
    void sixteenBuildsTwoPerClass() throws IOException
    {
        final List<ArenaBuild> builds = builds();
        assertEquals(16, builds.size());
        for (final ClasseRpg classe : ClasseRpg.values())
        {
            assertEquals(List.of(0, 1), builds.stream().filter(b -> b.classe() == classe).map(ArenaBuild::rang).sorted().toList(), classe.id);
        }
    }

    @Test
    void eachBuildHasItsSpellsAndBonuses() throws IOException
    {
        for (final ArenaBuild build : builds())
        {
            final int natif = build.classe() == ClasseRpg.ARCHER ? 0 : 1;
            assertEquals(3 + natif, build.sorts().size(), build.id());
            assertEquals(2, build.bonus().size(), build.id());
            assertFalse(build.bonus().contains(build.bonusAjoute()), build.id() + " : le troisième bonus est déjà au niveau 1");
            // The weapon's own spell has no upgrade, the three others have one each
            assertEquals(new HashSet<>(build.sorts().subList(natif, build.sorts().size())), build.ameliorations().keySet(), build.id());
        }
    }

    @Test
    void everyIdExists() throws IOException
    {
        final Set<String> spells = spells();
        final Set<String> missing = new TreeSet<>();
        for (final ArenaBuild build : builds())
        {
            for (final String id : build.identifiants())
            {
                final boolean there = id.startsWith("interregne:")
                  ? new File(mod(), "src/main/resources/data/interregne/spell/" + id.substring("interregne:".length()) + ".json").isFile()
                  : spells.contains(id);
                if (!there)
                {
                    missing.add(build.id() + " : " + id);
                }
            }
        }
        assertEquals(Set.of(), missing);
    }

    @Test
    void levelTwoAddsAndReplaces()
    {
        final ArenaBuild build = ArenaBuild.parse("feu_essai", json("""
          {"classe": "feu", "rang": 0, "sorts": ["a:natif", "a:sort"], "ameliorations": {"a:sort": ["a:plus", "a:encore"]},
           "bonus": ["a:un", "a:deux"], "bonus_niveau_2": {"a:un": "interregne:arene/un_n2"}, "bonus_ajoute": "a:trois"}"""));
        assertEquals(List.of("a:un", "a:deux"), build.prets(1));
        assertEquals(List.of("interregne:arene/un_n2", "a:deux", "a:trois", "a:plus", "a:encore"), build.prets(2), "the copy replaces the original");
        assertEquals(Map.of("a:sort", List.of("a:plus", "a:encore")), build.ameliorations());
    }

    @Test
    void aBrokenFileIsRefusedByName()
    {
        final String good = "{\"classe\": \"feu\", \"rang\": 0, \"sorts\": [\"a:s\"], \"bonus\": [\"a:b\"], \"bonus_ajoute\": \"a:c\"}";
        ArenaBuild.parse("feu_essai", json(good));
        refused("archer_essai", good, "feu_");
        refused("feu_essai", good.replace("\"feu\"", "\"nain\""), "classe");
        refused("feu_essai", good.replace("\"rang\": 0", "\"rang\": 2"), "rang");
        refused("feu_essai", good.replace("[\"a:s\"]", "[]"), "sorts");
        refused("feu_essai", good.replace("a:s", "sans_mod"), "sans_mod");
        refused("feu_essai", good.replace("[\"a:b\"]", "[\"a:b\", \"a:b\"]"), "deux fois");
        refused("feu_essai", good.replace("\"bonus_ajoute\": \"a:c\"", "\"rien\": 0"), "bonus_ajoute");
        refused("feu_essai", good.replace("\"rang\"", "\"ameliorations\": {\"a:x\": [\"a:y\"]}, \"rang\""), "a:x");
        refused("feu_essai", good.replace("\"rang\"", "\"bonus_niveau_2\": {\"a:x\": \"a:y\"}, \"rang\""), "a:x");
    }

    private static void refused(final String id, final String text, final String named)
    {
        final IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ArenaBuild.parse(id, json(text)), named);
        assertTrue(e.getMessage().contains(named), e.getMessage());
    }

    private static JsonObject json(final String text)
    {
        return JsonParser.parseString(text).getAsJsonObject();
    }
}
