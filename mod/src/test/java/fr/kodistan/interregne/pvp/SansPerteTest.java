package fr.kodistan.interregne.pvp;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.cite.eglise.DonjonInstances;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Duncan's rule of 2026-12-20: a death in a dungeon costs nothing, which the type of its dimension declares ({@link SansPerte}). */
class SansPerteTest
{
    @Test
    void onNePerdRienEnMourantDansUnDonjon() throws IOException
    {
        final List<String> lossless = new ArrayList<>();
        json("tags/dimension_type/sans_perte.json").getAsJsonArray("values").forEach(type -> lossless.add(type.getAsString()));
        for (final DonjonInstances.Instance dungeon : DonjonInstances.all())
        {
            final String type = json("dimension/" + dungeon.id() + ".json").get("type").getAsString();
            assertTrue(lossless.contains(type), dungeon.id() + " : on y perd son or, ses sacs et ses accessoires en mourant, son type " + type
              + " n'est pas dans sans_perte.json");
        }
    }

    private static JsonObject json(final String path) throws IOException
    {
        try (InputStream in = SansPerteTest.class.getResourceAsStream("/data/interregne/" + path))
        {
            assertNotNull(in, "data/interregne/" + path + " is missing");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
