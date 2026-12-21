package fr.kodistan.interregne.cite.kit;

import fr.kodistan.interregne.cite.build.Geant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shop signs of the city (conception cite-retouches-2, §2.2): their names are painted into the textures by build6.js in
 * Blockbench, so a typo would only show in game. This test reads build6.js itself: the texts glued back from their lines are
 * exactly the ten of the brief (accents and case included), and every character has a glyph in the font of its sign. The
 * giant book's two texts became the enchanter's parchment (2026-12-21), one sign of three lines.
 */
class EnseignesTextesTest
{
    /** The ten texts of the brief, word for word. */
    private static final List<String> FICHE = List.of("BAZAR", "Apothicaire", "FORGE", "Stand de Tir", "Enchantements de qualité supérieure",
      "Magie et sortilèges", "Armurerie", "Hôtel des ventes", "Écuries", "PUB");
    private static final Set<String> ACCENT_KINDS = Set.of("aigu", "grave", "circ", "trema", "cedille");

    private static String script;

    @BeforeAll
    static void read() throws IOException
    {
        // the test JVM runs in mod/build/minecraft-junit: walk up to the root of the repository (or worktree)
        Path file = null;
        for (Path dir = Path.of("").toAbsolutePath(); dir != null && file == null; dir = dir.getParent())
        {
            final Path p = dir.resolve("art/cite-kit/blockbench-scripts/build6.js");
            if (Files.exists(p))
            {
                file = p;
            }
        }
        assertNotNull(file, "build6.js not found from " + Path.of("").toAbsolutePath());
        script = Files.readString(file, StandardCharsets.UTF_8);
    }

    /** Lines of the table {@code var NAME = { ... };}, one entry per line. */
    private static List<String> table(final String name)
    {
        final int start = script.indexOf("var " + name + " = {");
        assertTrue(start >= 0, "no table " + name + " in build6.js");
        final int end = script.indexOf("\n};", start);
        assertTrue(end > start, "table " + name + " not closed");
        return script.substring(script.indexOf('\n', start) + 1, end).lines().map(String::strip)
          .filter(l -> !l.isEmpty() && !l.startsWith("//")).toList();
    }

    private static Map<String, String> strings(final String name)
    {
        final Pattern entry = Pattern.compile("'([^']+)':\\s*'([^']*)',?");
        final Map<String, String> out = new LinkedHashMap<>();
        for (final String l : table(name))
        {
            final Matcher m = entry.matcher(l);
            assertTrue(m.matches(), name + ": unreadable line " + l);
            out.put(m.group(1), m.group(2));
        }
        return out;
    }

    private static Map<String, List<String>> font(final String name)
    {
        final Pattern entry = Pattern.compile("'?(\\S)'?:\\s*\\[(.*)\\],?");
        final Pattern row = Pattern.compile("'([01]+)'");
        final Map<String, List<String>> out = new LinkedHashMap<>();
        for (final String l : table(name))
        {
            final Matcher m = entry.matcher(l);
            assertTrue(m.matches(), name + ": unreadable glyph line " + l);
            final List<String> rows = new ArrayList<>();
            final Matcher r = row.matcher(m.group(2));
            while (r.find())
            {
                rows.add(r.group(1));
            }
            out.put(m.group(1), rows);
        }
        return out;
    }

    private static Map<String, String[]> accents()
    {
        final Pattern entry = Pattern.compile("'(\\S)':\\s*\\['(\\S)',\\s*'(\\w+)'\\],?");
        final Map<String, String[]> out = new LinkedHashMap<>();
        for (final String l : table("ACCENTS"))
        {
            final Matcher m = entry.matcher(l);
            assertTrue(m.matches(), "ACCENTS: unreadable line " + l);
            out.put(m.group(1), new String[] {m.group(2), m.group(3)});
        }
        return out;
    }

    @Test
    void theTextsGluedBackAreExactlyThoseOfTheBrief()
    {
        final Map<String, String> textes = strings("TEXTES");
        final List<String> glued = textes.values().stream().map(t -> t.replace('|', ' ')).sorted().toList();
        assertEquals(FICHE.stream().sorted().toList(), glued, "the signs say exactly what the brief says");
        assertEquals(List.of("Magie et", "sortilèges"), List.of(textes.get("enseigne_mage").split("\\|")), "the mage's sign on two lines");
        assertEquals(List.of("Hôtel", "des ventes"), List.of(textes.get("enseigne_hotel_ventes").split("\\|")), "the auction house on two lines");
        final Set<String> pieces = Geant.pieces().stream().map(Geant.Piece::id).collect(Collectors.toSet());
        for (final String id : textes.keySet())
        {
            final String piece = id.contains("/") ? id.substring(0, id.indexOf('/')) : id;
            assertTrue(pieces.contains(piece), id + ": not a giant piece of geants.json");
        }
        for (final String id : List.of("enseigne_bazar", "enseigne_apothicaire", "ecriteau_forge", "enseigne_stand_tir", "enseigne_mage",
          "enseigne_armurerie", "enseigne_hotel_ventes", "ecriteau_ecuries", "enseigne_pub"))
        {
            assertTrue(textes.containsKey(id), id + " has its text");
        }
    }

    @Test
    void bothFontsAreCompleteAndWellDrawn()
    {
        for (final String name : List.of("BATON", "ETROITE"))
        {
            final Map<String, List<String>> f = font(name);
            for (char c = 'A'; c <= 'Z'; c++)
            {
                assertTrue(f.containsKey(String.valueOf(c)), name + " lacks " + c);
                assertTrue(f.containsKey(String.valueOf(Character.toLowerCase(c))), name + " lacks " + Character.toLowerCase(c));
            }
            assertTrue(f.containsKey("ı"), name + " lacks the dotless i under î and ï");
            for (final Map.Entry<String, List<String>> g : f.entrySet())
            {
                final List<String> rows = g.getValue();
                assertTrue(rows.size() == 7 || rows.size() == 9, name + " " + g.getKey() + ": 7 rows, or 9 with a descender");
                final int w = rows.get(0).length();
                assertTrue(w >= 3 && w <= 5, name + " " + g.getKey() + ": 3 to 5 columns");
                rows.forEach(r -> assertEquals(w, r.length(), name + " " + g.getKey() + ": every row as wide"));
                assertTrue(rows.stream().anyMatch(r -> r.contains("1")), name + " " + g.getKey() + " draws something");
            }
        }
        assertEquals(5, font("BATON").get("A").get(0).length(), "the stick font is 5 wide");
        assertTrue(font("ETROITE").get("A").get(0).length() < font("BATON").get("A").get(0).length(), "the narrow font is narrower");
        final Map<String, String[]> acc = accents();
        for (final String c : List.of("É", "é", "è", "ô", "Ô"))
        {
            assertTrue(acc.containsKey(c), "accent " + c);
        }
        for (final Map.Entry<String, String[]> a : acc.entrySet())
        {
            assertTrue(ACCENT_KINDS.contains(a.getValue()[1]), a.getKey() + ": unknown accent " + a.getValue()[1]);
            assertTrue(font("BATON").containsKey(a.getValue()[0]) && font("ETROITE").containsKey(a.getValue()[0]), a.getKey() + ": base letter in both fonts");
        }
    }

    @Test
    void everyCharacterOfEverySignHasItsGlyph()
    {
        final Map<String, String> textes = strings("TEXTES");
        final Map<String, String> polices = strings("POLICE");
        final Map<String, String[]> acc = accents();
        final Map<String, Map<String, List<String>>> fonts = Map.of("baton", font("BATON"), "etroite", font("ETROITE"));
        assertEquals(textes.keySet(), polices.keySet(), "every text has its font");
        for (final Map.Entry<String, String> t : textes.entrySet())
        {
            final Map<String, List<String>> f = fonts.get(polices.get(t.getKey()));
            assertNotNull(f, t.getKey() + ": unknown font " + polices.get(t.getKey()));
            t.getValue().codePoints().mapToObj(Character::toString).filter(c -> !c.equals(" ") && !c.equals("|")).forEach(c -> {
                final String base = acc.containsKey(c) ? acc.get(c)[0] : c;
                assertTrue(f.containsKey(base), t.getKey() + ": no glyph for « " + c + " » in " + polices.get(t.getKey()));
            });
        }
    }
}
