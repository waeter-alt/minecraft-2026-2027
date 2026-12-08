package fr.kodistan.interregne.shop;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.cite.shop.ShopCatalogs;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The inn serves MineColonies cooking only (Duncan's feedback of 2026-12-08): no {@code minecraft:} item anywhere in
 * {@code aubergiste.json}, offers and buybacks alike. Every line is a MineColonies item of the pack's jar
 * ({@code objets_du_pack.txt}), except the night's rest, a service shown with the mod's tavern sign.
 */
class AubergisteSansVanillaTest
{
    private static File catalogue()
    {
        // The tests run from build/: the sources are next to the build folder (the path may hold a space)
        File build = new File(URLDecoder.decode(AubergisteSansVanillaTest.class.getProtectionDomain().getCodeSource().getLocation().getPath(), StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        assertNotNull(build);
        return new File(build.getParentFile(), "src/main/resources/data/interregne/" + ShopCatalogs.FOLDER + "/aubergiste.json");
    }

    private static Set<String> pack() throws IOException
    {
        final Set<String> ids = new HashSet<>();
        try (var in = AubergisteSansVanillaTest.class.getResourceAsStream("/objets_du_pack.txt"))
        {
            assertNotNull(in, "no objets_du_pack.txt in the test resources");
            for (final String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\s+"))
            {
                if (!line.isBlank())
                {
                    ids.add(line);
                }
            }
        }
        return ids;
    }

    @Test
    void theInnSellsAndBuysNothingVanilla() throws IOException
    {
        final JsonObject json = JsonParser.parseString(Files.readString(catalogue().toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
        final Set<String> pack = pack();
        final List<String> faults = new ArrayList<>();
        final List<String> ours = new ArrayList<>();
        int lines = 0;
        for (final String field : new String[] {"offres", "rachat"})
        {
            assertTrue(json.has(field), "no " + field + " in aubergiste.json");
            for (final JsonElement element : json.getAsJsonArray(field))
            {
                final JsonObject line = element.getAsJsonObject();
                final String id = line.get("objet").getAsString();
                lines++;
                if (id.startsWith("minecraft:"))
                {
                    faults.add(field + " : " + id + " est vanilla");
                }
                else if (id.startsWith("interregne:"))
                {
                    ours.add(id);
                    final JsonObject components = line.has("composants") ? line.getAsJsonObject("composants") : null;
                    final boolean night = components != null && components.has("minecraft:custom_data")
                            && "nuitee".equals(components.getAsJsonObject("minecraft:custom_data").get("service").getAsString());
                    if (!field.equals("offres") || !night)
                    {
                        faults.add(field + " : " + id + " est un objet du mod, mais pas la nuitée");
                    }
                }
                else if (!id.startsWith("minecolonies:") || !pack.contains(id))
                {
                    faults.add(field + " : " + id + " n'est pas un objet MineColonies du jar du pack");
                }
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults));
        assertEquals(1, ours.size(), "the night's rest is the inn's only line of the mod: " + ours);
        assertFalse(lines < 10, "an inn with " + lines + " lines");
    }
}
