package fr.kodistan.interregne.client.touches;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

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
    void aNewModIsCaught() throws IOException
    {
        final List<ReglesTouches.Touche> touches = new ArrayList<>(ReglesTouches.appliquer(releve()));
        touches.add(new ReglesTouches.Touche("key.nouveau.open", "key.keyboard.y", "NONE"));
        touches.add(new ReglesTouches.Touche("key.nouveau.saut", "key.keyboard.space", "NONE"));
        final List<String> problemes = ReglesTouches.problemes(touches);
        assertTrue(problemes.stream().anyMatch(p -> p.startsWith("menu de réglages") && p.contains("key.nouveau.open")), problemes.toString());
        assertTrue(problemes.stream().anyMatch(p -> p.startsWith("conflit") && p.contains("key.nouveau.saut")), problemes.toString());
    }
}
