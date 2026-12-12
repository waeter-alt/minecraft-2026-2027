package fr.kodistan.interregne.cite.shop;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.rarete.Rarete;
import fr.kodistan.interregne.rarete.RareteRegles;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * No legendary item is sold in the city's shops (Duncan, 2026-12-08): legendaries come from the dungeons only. Every offer of
 * data/interregne/cite_shops is classed with the rarity rules (hand corrections, keywords, lowest unit price across the
 * shops), and with the generated data map when it lists the item. Reads the files: no game, no pack needed.
 */
class BoutiquesSansLegendaireTest
{
    @Test
    void noOfferIsLegendary() throws IOException
    {
        final Path mod = modDir();
        final Map<String, Rarete> corrections;
        try (Reader r = Files.newBufferedReader(mod.resolve("tools/raretes/corrections.json"), StandardCharsets.UTF_8))
        {
            corrections = RareteRegles.lireCorrections(r);
        }
        final Map<String, Rarete> dataMap = dataMap(mod.resolve("src/main/resources/data/interregne/data_maps/item/rarete.json"));

        // vendor -> offers, and the lowest unit price of each item across all the shops (the rule's price)
        final Map<String, List<JsonObject>> offers = new TreeMap<>();
        final Map<String, Double> lowest = new HashMap<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(mod.resolve("src/main/resources/data/interregne/cite_shops"), "*.json"))
        {
            for (final Path file : files)
            {
                final JsonObject json;
                try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8))
                {
                    json = JsonParser.parseReader(r).getAsJsonObject();
                }
                final List<JsonObject> list = new ArrayList<>();
                if (json.has("offres"))
                {
                    for (final JsonElement e : json.getAsJsonArray("offres"))
                    {
                        final JsonObject o = e.getAsJsonObject();
                        list.add(o);
                        final int quantity = o.has("quantite") ? o.get("quantite").getAsInt() : 1;
                        final double unit = RareteRegles.prixUnitaire(o.get("prix").getAsInt(), quantity);
                        lowest.merge(o.get("objet").getAsString(), unit, Math::min);
                    }
                }
                offers.put(file.getFileName().toString().replace(".json", ""), list);
            }
        }
        assertFalse(offers.isEmpty(), "aucun catalogue lu dans cite_shops");

        final List<String> legendary = new ArrayList<>();
        offers.forEach((vendor, list) -> {
            for (int index = 0; index < list.size(); index++)
            {
                final String id = list.get(index).get("objet").getAsString();
                final Rarete byRules = RareteRegles.classer(id, true, lowest.get(id), corrections).rarete();
                final Rarete byMap = dataMap.get(id);
                if (byRules == Rarete.LEGENDAIRE || byMap == Rarete.LEGENDAIRE)
                {
                    legendary.add(vendor + "[" + index + "] " + id);
                }
            }
        });
        assertEquals(List.of(), legendary, "offres légendaires en boutique");
    }

    @Test
    void theRulesStillCatchALegendary()
    {
        // The check above is only worth something if the rules call a legendary one so
        assertEquals(Rarete.LEGENDAIRE, RareteRegles.classer("paladins:aether_claymore", true, 10500.0, Map.of()).rarete());
    }

    private static Map<String, Rarete> dataMap(final Path path) throws IOException
    {
        final Map<String, Rarete> map = new HashMap<>();
        if (!Files.isRegularFile(path))
        {
            return map;
        }
        final JsonObject json;
        try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8))
        {
            json = JsonParser.parseReader(r).getAsJsonObject();
        }
        if (!json.has("values"))
        {
            return map;
        }
        for (final Map.Entry<String, JsonElement> e : json.getAsJsonObject("values").entrySet())
        {
            final JsonElement v = e.getValue();
            final String value = v.isJsonObject() ? v.getAsJsonObject().get("value").getAsString() : v.getAsString();
            final Rarete rarete = Rarete.parId(value);
            if (rarete != null)
            {
                map.put(e.getKey(), rarete);
            }
        }
        return map;
    }

    private static Path modDir()
    {
        Path classes = null;
        try
        {
            classes = Path.of(BoutiquesSansLegendaireTest.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        }
        catch (final Exception ignored)
        {
            // the working directory is enough
        }
        for (final Path start : new Path[] {Path.of("").toAbsolutePath(), classes})
        {
            for (Path dir = start; dir != null; dir = dir.getParent())
            {
                if (Files.isRegularFile(dir.resolve("tools/raretes/corrections.json")) && Files.isDirectory(dir.resolve("src/main/resources/data/interregne/cite_shops")))
                {
                    return dir;
                }
            }
        }
        throw new IllegalStateException("dossier mod/ introuvable depuis " + Path.of("").toAbsolutePath());
    }
}
