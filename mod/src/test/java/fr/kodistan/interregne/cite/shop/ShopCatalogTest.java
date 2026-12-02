package fr.kodistan.interregne.cite.shop;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reading vendor catalogues: every line kept or left out with a warning, never a crash; and every catalogue shipped in
 * data/interregne/cite_shops reads without a single warning.
 */
class ShopCatalogTest
{
    private static final HolderLookup.Provider REGISTRIES = VanillaRegistries.createLookup();

    private static ShopCatalog parse(final String json, final List<String> warnings)
    {
        return ShopCatalog.parse("essai", JsonParser.parseString(json).getAsJsonObject(), REGISTRIES, warnings::add);
    }

    @Test
    void readsOffersStockComponentsAndBuyback()
    {
        final List<String> warnings = new ArrayList<>();
        final ShopCatalog catalog = parse("""
          {
            "nom": "Boutique d'essai",
            "offres": [
              { "objet": "minecraft:bread", "quantite": 4, "prix": 6 },
              { "objet": "minecraft:lantern", "prix": 20, "stock": 5, "reappro_minutes": 30 },
              { "objet": "minecraft:paper", "composants": { "minecraft:custom_name": "\\"Carte du royaume\\"" }, "prix": 15 }
            ],
            "rachat": [ { "objet": "minecraft:wheat", "quantite": 16, "prix": 4 } ]
          }
          """, warnings);
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertEquals("Boutique d'essai", catalog.displayName());
        assertEquals(3, catalog.offers().size());

        final ShopCatalog.Offer bread = catalog.offer(0);
        assertNotNull(bread);
        assertEquals(Items.BREAD, bread.item().getItem());
        assertEquals(4, bread.item().getCount());
        assertEquals(6, bread.price());
        assertTrue(!bread.limited());

        final ShopCatalog.Offer lantern = catalog.offer(1);
        assertNotNull(lantern);
        assertEquals(1, lantern.item().getCount());
        assertEquals(5, lantern.stock());
        assertEquals(30, lantern.restockMinutes());

        final ShopCatalog.Offer map = catalog.offer(2);
        assertNotNull(map);
        assertEquals("Carte du royaume", map.item().get(DataComponents.CUSTOM_NAME).getString());

        final ShopCatalog.Offer wheat = catalog.buyback(0);
        assertNotNull(wheat);
        assertEquals(16, wheat.item().getCount());
        assertEquals(4, wheat.price());
    }

    @Test
    void badLinesAreLeftOutWithAWarning()
    {
        final List<String> warnings = new ArrayList<>();
        final ShopCatalog catalog = parse("""
          {
            "offres": [
              { "objet": "minecraft:pas_un_objet", "prix": 6 },
              { "objet": "minecraft:bread" },
              { "objet": "minecraft:apple", "composants": { "minecraft:pas_un_composant": 3 }, "prix": 2 },
              { "objet": "minecraft:diamond_sword", "quantite": 5, "prix": 100 },
              { "objet": "minecraft:apple", "prix": 1 }
            ]
          }
          """, warnings);
        assertEquals(4, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("pas_un_objet"), warnings.get(0));
        // The sword is kept, one per sale; the apple keeps its place in the list (index 4) so its stock stays its own
        assertEquals(2, catalog.offers().size());
        assertEquals(1, catalog.offer(3).item().getCount());
        assertNotNull(catalog.offer(4));
        assertNull(catalog.offer(0));
        assertEquals(Vendors.name("essai"), catalog.displayName());
    }

    @Test
    void shippedCataloguesReadCleanly() throws IOException
    {
        // The tests run from build/minecraft-junit: the sources are next to the build folder
        File build = new File(ShopCatalogTest.class.getProtectionDomain().getCodeSource().getLocation().getPath());
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        assertNotNull(build);
        final File folder = new File(build.getParentFile(), "src/main/resources/data/interregne/" + ShopCatalogs.FOLDER);
        final File[] files = folder.listFiles((dir, name) -> name.endsWith(".json"));
        assertNotNull(files, "no folder " + folder.getAbsolutePath());
        assertTrue(files.length > 0);
        for (final File file : files)
        {
            final String vendor = file.getName().replace(".json", "");
            assertTrue(Vendors.known(vendor), vendor + " is not in Vendors.IDS");
            final List<String> warnings = new ArrayList<>();
            final JsonObject json = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            final ShopCatalog catalog = ShopCatalog.parse(vendor, json, REGISTRIES, warnings::add);
            assertTrue(warnings.isEmpty(), file.getName() + ": " + warnings);
            assertTrue(!catalog.offers().isEmpty() || !catalog.buyback().isEmpty(), file.getName() + " sells and buys nothing");
        }
    }
}
