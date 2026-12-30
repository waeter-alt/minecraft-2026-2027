package fr.kodistan.interregne.client.touches;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReglesTouchesTest
{
    /** The pack's mappings with their mods' defaults, written by {@code ./gradlew runClient -PreleveTouches}. */
    private static List<ReglesTouches.Touche> releve() throws IOException
    {
        Path dossier = Path.of("").toAbsolutePath();
        while (!Files.exists(dossier.resolve("env/touches.tsv")))
        {
            dossier = dossier.getParent();
        }
        final List<ReglesTouches.Touche> touches = new ArrayList<>();
        for (final String ligne : Files.readAllLines(dossier.resolve("env/touches.tsv"), StandardCharsets.UTF_8))
        {
            if (!ligne.startsWith("#") && !ligne.isBlank())
            {
                final String[] c = ligne.split("\t");
                touches.add(new ReglesTouches.Touche(c[0], c[1], c[2]));
            }
        }
        return touches;
    }

    @Test
    void noSettingsMenuHasAKeyAndNoUndeclaredConflict() throws IOException
    {
        assertEquals(List.of(), ReglesTouches.problemes(ReglesTouches.appliquer(releve())));
    }

    @Test
    void talkingIsAloneOnV() throws IOException
    {
        final List<ReglesTouches.Touche> touches = ReglesTouches.appliquer(releve());
        assertEquals(List.of("key.push_to_talk"), surTouche(touches, "key.keyboard.v"));
        assertTrue(surTouche(touches, "key.keyboard.x").containsAll(List.of("key.donjon.lest", "key.icys-better-horses.gear")));
        assertEquals(List.of("key.icys-better-horses.gear_down"), surTouche(touches, "key.keyboard.z"));
    }

    private static List<String> surTouche(final List<ReglesTouches.Touche> touches, final String touche)
    {
        return touches.stream().filter(t -> t.touche().equals(touche) && t.modificateur().equals("NONE")).map(ReglesTouches.Touche::nom).toList();
    }

    @Test
    void aNewModIsCaught() throws IOException
    {
        final List<ReglesTouches.Touche> touches = new ArrayList<>(ReglesTouches.appliquer(releve()));
        touches.add(new ReglesTouches.Touche("key.nouveau.open", "key.keyboard.y", "NONE"));
        touches.add(new ReglesTouches.Touche("key.nouveau.saut", "key.keyboard.space", "NONE"));
        final List<String> problemes = ReglesTouches.problemes(touches);
        assertTrue(problemes.stream().anyMatch(p -> p.startsWith("menu de réglages") && p.contains("key.nouveau.open")), problemes.toString());
        assertTrue(problemes.stream().anyMatch(p -> p.startsWith("conflit") && p.contains("key.nouveau.saut")), problemes.toString());
    }

    /** What each key prints on a French AZERTY keyboard, where it differs from QWERTY (glfwGetKeyName). */
    private static final Map<String, String> AZERTY = Map.of(
      "key.keyboard.q", "a", "key.keyboard.a", "q", "key.keyboard.w", "z", "key.keyboard.z", "w",
      "key.keyboard.semicolon", "m", "key.keyboard.m", ",", "key.keyboard.comma", ";", "key.keyboard.period", ":");

    private static String imprime(final Map<String, String> clavier, final String touche)
    {
        return clavier.getOrDefault(touche, touche.substring("key.keyboard.".length()));
    }

    @Test
    void theMapFollowsTheLetterMOnAzerty()
    {
        assertEquals("key.keyboard.semicolon", ReglesTouches.toucheDeLettre('m', t -> imprime(AZERTY, t)));
    }

    @Test
    void theMapStaysOnMOnQwerty()
    {
        assertEquals("key.keyboard.m", ReglesTouches.toucheDeLettre('m', t -> imprime(Map.of(), t)));
    }

    @Test
    void noNameKeepsTheQwertyPlace()
    {
        assertEquals("key.keyboard.m", ReglesTouches.toucheDeLettre('m', t -> null));
    }

    @Test
    void theMapIsNamedByItsLetter()
    {
        assertEquals('m', ReglesTouches.PAR_LETTRE.get("key.interregne.carte"));
    }
}
