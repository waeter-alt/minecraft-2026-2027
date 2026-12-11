package fr.kodistan.interregne.arena.gimmick;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Noyau's Overload tells its side « Les pièges frappent l'ennemi », without « pas vous » (Duncan, retours 2,
 * point 4: the context says it). The two language files and the fallback written in PiegeGimmick.
 */
class OverloadTextTest
{
    private static final String KEY = "interregne.arena.piege.overload_ours";

    @Test
    void theLanguagesSayItWithoutPasVous() throws Exception
    {
        assertEquals("Les pièges frappent l'ennemi", lang("fr_fr").get(KEY).getAsString());
        assertEquals("The traps strike the enemy", lang("en_us").get(KEY).getAsString());
    }

    @Test
    void theFallbackInTheCodeSaysItToo() throws Exception
    {
        // The tests do not run from mod/: walk up to it
        Path mod = Path.of("").toAbsolutePath();
        while (mod != null && !Files.isDirectory(mod.resolve("src/main/java/fr/kodistan/interregne")))
        {
            mod = mod.getParent();
        }
        assertNotNull(mod, "mod/ not found");
        final String source = Files.readString(mod.resolve("src/main/java/fr/kodistan/interregne/arena/gimmick/PiegeGimmick.java"), StandardCharsets.UTF_8);
        assertFalse(source.contains("pas vous"), "« pas vous » est encore dans PiegeGimmick.java");
        assertTrue(source.contains("\"" + KEY + "\", \"Les pièges frappent l'ennemi\""), "le texte de repli de " + KEY + " a changé");
    }

    private static JsonObject lang(final String name) throws Exception
    {
        try (InputStream in = OverloadTextTest.class.getResourceAsStream("/assets/interregne/lang/" + name + ".json"))
        {
            assertNotNull(in, name + ".json est absent");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
