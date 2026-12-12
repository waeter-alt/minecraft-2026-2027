package fr.kodistan.interregne.arena;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.sounds.SoundEvent;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every arena sound has its subtitle (known defect 6 of lots 1 to 4, docs/oneshot/arenes-gameplay-conception.md 8):
 * each {@code arene.*} event of {@code sounds.json} names a {@code subtitles.interregne.*} key written in French and in
 * English, and each sound event {@link ArenaSounds} declares is in {@code sounds.json}.
 */
class ArenaSoundsSubtitleTest
{
    private static JsonObject read(final String path) throws IOException
    {
        try (InputStream in = ArenaSoundsSubtitleTest.class.getResourceAsStream(path))
        {
            assertNotNull(in, "absent : " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject sounds() throws IOException
    {
        return read("/assets/interregne/sounds.json");
    }

    @Test
    void everyArenaSoundHasASubtitleInBothLanguages() throws IOException
    {
        final JsonObject sounds = sounds();
        final JsonObject fr = read("/assets/interregne/lang/fr_fr.json");
        final JsonObject en = read("/assets/interregne/lang/en_us.json");
        final List<String> missing = new ArrayList<>();
        int arena = 0;
        for (final Map.Entry<String, JsonElement> entry : sounds.entrySet())
        {
            if (!entry.getKey().startsWith("arene."))
            {
                continue;
            }
            arena++;
            final JsonObject event = entry.getValue().getAsJsonObject();
            if (!event.has("subtitle"))
            {
                missing.add(entry.getKey() + " : pas de sous-titre");
                continue;
            }
            final String key = event.get("subtitle").getAsString();
            if (!key.startsWith("subtitles.interregne."))
            {
                missing.add(entry.getKey() + " : clé hors du mod (" + key + ")");
            }
            for (final Map.Entry<String, JsonObject> lang : Map.of("fr_fr", fr, "en_us", en).entrySet())
            {
                if (!lang.getValue().has(key) || lang.getValue().get(key).getAsString().isBlank())
                {
                    missing.add(entry.getKey() + " : " + key + " absent de " + lang.getKey());
                }
            }
        }
        assertTrue(arena >= 25, "seulement " + arena + " événements arene.* dans sounds.json");
        assertTrue(missing.isEmpty(), String.join("\n", missing));
    }

    @Test
    void everyDeclaredArenaSoundIsInSoundsJson() throws IOException, IllegalAccessException
    {
        final JsonObject sounds = sounds();
        final List<String> missing = new ArrayList<>();
        int declared = 0;
        for (final Field field : ArenaSounds.class.getDeclaredFields())
        {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != SoundEvent.class)
            {
                continue;
            }
            field.setAccessible(true);
            final SoundEvent event = (SoundEvent) field.get(null);
            declared++;
            if (!sounds.has(event.getLocation().getPath()))
            {
                missing.add(field.getName() + " (" + event.getLocation() + ")");
            }
        }
        assertTrue(declared >= 25, "seulement " + declared + " sons déclarés dans ArenaSounds");
        assertTrue(missing.isEmpty(), "absents de sounds.json : " + String.join(", ", missing));
    }

    @Test
    void subtitlesAreShortEnoughForTheCorner() throws IOException
    {
        // The vanilla subtitles stack in the bottom right corner, over the arena HUD's free space: a long line would run
        // under the hotbar at GUI scale 4 on a small window
        final JsonObject sounds = sounds();
        final JsonObject fr = read("/assets/interregne/lang/fr_fr.json");
        final List<String> tooLong = new ArrayList<>();
        for (final Map.Entry<String, JsonElement> entry : sounds.entrySet())
        {
            final JsonObject event = entry.getValue().getAsJsonObject();
            if (entry.getKey().startsWith("arene.") && event.has("subtitle") && fr.has(event.get("subtitle").getAsString()))
            {
                final String text = fr.get(event.get("subtitle").getAsString()).getAsString();
                if (text.length() > 28)
                {
                    tooLong.add(entry.getKey() + " : « " + text + " »");
                }
            }
        }
        assertTrue(tooLong.isEmpty(), "sous-titres trop longs : " + String.join(", ", tooLong));
    }
}
