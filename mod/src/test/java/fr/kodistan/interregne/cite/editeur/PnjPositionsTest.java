package fr.kodistan.interregne.cite.editeur;

import fr.kodistan.interregne.cite.editeur.PnjEcarts.Ecart;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The NPC editor's data without a game: the JSON form, the merge of the three sources (shipped file, server file, world
 * data, the later winning key by key, a withdrawal included), and the keys no marker carries any more.
 */
class PnjPositionsTest
{
    @Test
    void offsetsSnapToSixteenthsAndYawToOneTurn()
    {
        final Ecart e = Ecart.of(2.03, -0.97, 1.0 / 3, 450);
        assertEquals(2.0, e.dx(), 1e-9);
        assertEquals(-1.0, e.dy(), 1e-9);
        assertEquals(5.0 / 16, e.dz(), 1e-9);
        assertEquals(90f, e.lacet(), 1e-6);
        assertEquals(-180f, PnjEcarts.normalise(180f), 1e-6);
        assertTrue(PnjEcarts.dansLesBornes(16, -16, 0));
        assertFalse(PnjEcarts.dansLesBornes(16.0625, 0, 0));
        assertFalse(PnjEcarts.dansLesBornes(Double.NaN, 0, 0));
    }

    @Test
    void jsonRoundTripKeepsEditsAndWithdrawals()
    {
        final Map<String, Ecart> in = new LinkedHashMap<>();
        in.put("boutiques/forge/forgeron", Ecart.of(2, 0, -1, 90));
        in.put("rue:120:44", Ecart.ORIGINE);
        final String json = PnjEcarts.ecrire(in, "note");
        assertTrue(json.contains("\"_lisezmoi\""));
        final Map<String, Ecart> out = PnjEcarts.lire(json);
        assertEquals(in, out);
    }

    @Test
    void brokenEntriesAreSkippedNotFatal()
    {
        final Map<String, Ecart> out = PnjEcarts.lire("{\"_note\": \"x\", \"a\": {\"dx\": 1, \"dy\": 0, \"dz\": 0, \"lacet\": 0}, \"b\": {\"dx\": 1},"
          + " \"c\": {\"dx\": 40, \"dy\": 0, \"dz\": 0, \"lacet\": 0}, \"d\": 3}");
        assertEquals(Set.of("a"), out.keySet());
        assertTrue(PnjEcarts.lire("pas du json").isEmpty());
        assertTrue(PnjEcarts.lire("").isEmpty());
    }

    @Test
    void laterSourceWinsKeyByKey()
    {
        final Map<String, Ecart> livre = Map.of("a", Ecart.of(1, 0, 0, 0), "b", Ecart.of(2, 0, 0, 0), "c", Ecart.of(3, 0, 0, 0));
        final Map<String, Ecart> serveur = Map.of("b", Ecart.of(0, 2, 0, 45), "d", Ecart.of(4, 0, 0, 0));
        final Map<String, Ecart> monde = Map.of("c", Ecart.ORIGINE, "d", Ecart.of(0, 0, 4, -90));
        final Map<String, Ecart> merged = PnjEcarts.fusion(livre, serveur, monde);
        assertEquals(Ecart.of(1, 0, 0, 0), merged.get("a"));
        assertEquals(Ecart.of(0, 2, 0, 45), merged.get("b"));
        // A withdrawal in the world beats an older edit shipped in the jar
        assertTrue(merged.get("c").origine());
        assertEquals(Ecart.of(0, 0, 4, -90), merged.get("d"));
        // A missing source counts as empty
        assertEquals(livre.keySet(), PnjEcarts.fusion(java.util.Arrays.asList(livre, null)).keySet());
    }

    @Test
    void orphanKeysAreTheOnesNoMarkerCarries()
    {
        final Map<String, Ecart> ecarts = Map.of("a", Ecart.of(1, 0, 0, 0), "rue12", Ecart.of(0, 0, 1, 0));
        assertEquals(Set.of("rue12"), PnjEcarts.orphelins(ecarts, List.of("a", "b")));
        assertTrue(PnjEcarts.orphelins(ecarts, List.of("a", "rue12")).isEmpty());
    }

    @Test
    void shippedFileIsValid() throws IOException
    {
        try (InputStream in = PnjPositionsTest.class.getResourceAsStream(PnjPositions.LIVRE))
        {
            assertNotNull(in, "pnj-positions.json must ship in the jar");
            final Map<String, Ecart> shipped = PnjEcarts.lire(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            for (final Ecart e : shipped.values())
            {
                assertTrue(e.origine() || PnjEcarts.dansLesBornes(e.dx(), e.dy(), e.dz()));
            }
        }
    }
}
