package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.cite.foule.Dialogues.Replique;
import fr.kodistan.interregne.cite.shop.Vendors;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The lines of the city (dialogues.json): every tip names a file of the repository that exists (the tip was checked
 * against it, see mod/docs/cite-imperiale-foule.md), no line is empty or said twice, at least fifteen tips, at least
 * eight lines per passer-by's role (the children's included), every role a known figurant, and no tip about the arena
 * of the day.
 */
class DialoguesTest
{
    /** The repository's root: the first folder up from where the tests run that holds mod/src. */
    private static Path depot()
    {
        for (Path p = Path.of("").toAbsolutePath(); p != null; p = p.getParent())
        {
            if (Files.isDirectory(p.resolve("mod").resolve("src")))
            {
                return p;
            }
        }
        throw new AssertionError("no repository above " + Path.of("").toAbsolutePath());
    }

    @Test
    void everyTipNamesAFeatureThatExists()
    {
        final List<String> missing = new ArrayList<>();
        int tips = 0;
        for (final Map.Entry<String, List<Replique>> role : Dialogues.roles().entrySet())
        {
            for (final Replique r : role.getValue())
            {
                if (!r.astuce())
                {
                    continue;
                }
                tips++;
                if (r.feature().isBlank() || !Files.isRegularFile(depot().resolve(r.feature())))
                {
                    missing.add(role.getKey() + " : « " + r.texte() + " » → " + r.feature());
                }
                assertTrue(!r.texte().toLowerCase(Locale.ROOT).contains("arène"), "a tip about the arena: " + r.texte());
            }
        }
        assertTrue(missing.isEmpty(), "astuces sans feature existante :\n" + String.join("\n", missing));
        assertTrue(tips >= 15, "only " + tips + " tips");
    }

    @Test
    void noLineEmptyOrSaidTwice()
    {
        final Set<String> seen = new HashSet<>();
        for (final Map.Entry<String, List<Replique>> role : Dialogues.roles().entrySet())
        {
            assertTrue(Vendors.known(role.getKey()), "unknown figurant " + role.getKey());
            assertTrue(!role.getValue().isEmpty(), role.getKey() + " has nothing to say");
            for (final Replique r : role.getValue())
            {
                assertTrue(!r.texte().isBlank(), role.getKey() + " has an empty line");
                assertTrue(seen.add(r.texte().trim()), "said twice: " + r.texte());
                assertTrue(!r.texte().contains("\n") && r.texte().length() <= 160, "too long for a chat line: " + r.texte());
            }
        }
    }

    @Test
    void eightLinesPerPasserBy()
    {
        final List<String> roles = new ArrayList<>(FouleSim.ROLES);
        roles.add(FouleSim.ROLE_ENFANT);
        for (final String role : roles)
        {
            assertTrue(Dialogues.de(role).size() >= 8, role + " has only " + Dialogues.de(role).size() + " lines");
        }
        assertTrue(Vendors.STROLLERS.equals(Set.copyOf(FouleSim.ROLES)), "the crowd's roles are not the old strollers");
    }
}
