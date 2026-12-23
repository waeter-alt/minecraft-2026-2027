package fr.kodistan.interregne.cite.shop;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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

    /** The ids of the pack's mods (read from their jars' language files), so a typo in a modded item is caught without the mods loaded. */
    private static Set<String> packItems() throws IOException
    {
        final Set<String> ids = new HashSet<>();
        try (var in = ShopCatalogTest.class.getResourceAsStream("/objets_du_pack.txt"))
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

    /**
     * A catalogue's JSON with every modded item swapped for a stick: the tests run without the mods, so only the vanilla
     * items, the components and the prices can be read for real. The modded ids are checked against the pack's list
     * instead (Sophisticated Backpacks' jar is not in the repository, its ids are taken on trust).
     */
    private static JsonObject withoutMods(final String file, final JsonObject json, final Set<String> pack, final List<String> problems)
    {
        for (final String field : new String[] {"offres", "rachat"})
        {
            if (!json.has(field))
            {
                continue;
            }
            for (final JsonElement element : json.getAsJsonArray(field))
            {
                final JsonObject line = element.getAsJsonObject();
                final String id = line.get("objet").getAsString();
                if (!id.startsWith("minecraft:"))
                {
                    if (!pack.contains(id) && !id.startsWith("sophisticatedbackpacks:") && !id.startsWith("interregne:"))
                    {
                        problems.add(file + " : " + id + " n'existe dans aucun mod du pack");
                    }
                    line.addProperty("objet", "minecraft:stick");
                }
            }
        }
        return json;
    }

    private static File shippedFolder()
    {
        // The tests run from build/minecraft-junit: the sources are next to the build folder
        File build = new File(java.net.URLDecoder.decode(ShopCatalogTest.class.getProtectionDomain().getCodeSource().getLocation().getPath(), java.nio.charset.StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        assertNotNull(build);
        return new File(build.getParentFile(), "src/main/resources/data/interregne/" + ShopCatalogs.FOLDER);
    }

    @Test
    void shippedCataloguesReadCleanly() throws IOException
    {
        final File folder = shippedFolder();
        final File[] files = folder.listFiles((dir, name) -> name.endsWith(".json"));
        assertNotNull(files, "no folder " + folder.getAbsolutePath());
        assertTrue(files.length > 0);
        final Set<String> pack = packItems();
        for (final File file : files)
        {
            final String vendor = file.getName().replace(".json", "");
            assertTrue(Vendors.known(vendor), vendor + " is not in Vendors.IDS");
            final List<String> warnings = new ArrayList<>();
            final JsonObject json = withoutMods(file.getName(), JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject(), pack, warnings);
            final ShopCatalog catalog = ShopCatalog.parse(vendor, json, REGISTRIES, warnings::add);
            assertTrue(warnings.isEmpty(), file.getName() + ": " + warnings);
            assertTrue(!catalog.offers().isEmpty() || !catalog.buyback().isEmpty(), file.getName() + " sells and buys nothing");
            for (final ShopCatalog.Offer offer : catalog.offers())
            {
                assertTrue(offer.price() > 0 || vendor.equals("forgeron") && offer.index() < 2, vendor + " offer " + offer.index() + " is free");
                if (catalog.offers().size() > 12)
                {
                    // A long list needs its category chips
                    assertTrue(!offer.category().isEmpty(), vendor + " offer " + offer.index() + " has no category");
                }
            }
        }
    }

    private static ShopCatalog shipped(final String vendor) throws IOException
    {
        final File file = new File(shippedFolder(), vendor + ".json");
        final List<String> warnings = new ArrayList<>();
        final JsonObject json = withoutMods(file.getName(), JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject(), packItems(), warnings);
        return ShopCatalog.parse(vendor, json, REGISTRIES, warnings::add);
    }

    @Test
    void theInnkeepersDishesCarryTheirEffects() throws IOException
    {
        final ShopCatalog inn = shipped("aubergiste");
        int dishes = 0;
        boolean night = false;
        for (final ShopCatalog.Offer offer : inn.offers())
        {
            final String name = offer.item().getHoverName().getString();
            if (offer.category().equals("Plats"))
            {
                final var food = offer.item().get(DataComponents.FOOD);
                assertNotNull(food, name + " has no food component");
                assertTrue(!food.effects().isEmpty(), name + " has no effect");
                assertNotNull(offer.item().get(DataComponents.LORE), "no tooltip on " + name);
                dishes++;
            }
            if (offer.category().equals("Boissons"))
            {
                final PotionContents drink = offer.item().get(DataComponents.POTION_CONTENTS);
                assertNotNull(drink);
                assertTrue(drink.hasEffects(), name + " has no effect");
            }
            if (offer.category().equals("Chambre"))
            {
                night = true;
                assertEquals("nuitee", offer.item().get(DataComponents.CUSTOM_DATA).copyTag().getString("service"));
                assertEquals("Nuitée à l'auberge", name);
            }
        }
        assertTrue(dishes >= 8, "dishes: " + dishes);
        assertTrue(night, "no night's rest on the inn's list");
    }

    /**
     * No money loop through the market: every item a stall around the fountain sells (without components) costs more per
     * unit than the best price per unit anyone in the city pays for it, any vendor's buyback as well as the Empire's
     * (cite_services/rachat.json, as services/Appraisal reads it). Same rule as gen_boutiques.py's boucles_d_argent.
     */
    @Test
    void theMarketLeavesNoMoneyLoop() throws IOException
    {
        final File folder = shippedFolder();
        final java.util.Map<String, Double> bought = new java.util.HashMap<>();
        final java.util.Map<String, String> buyer = new java.util.HashMap<>();
        final java.util.Map<String, JsonObject> catalogues = new java.util.HashMap<>();
        for (final File file : folder.listFiles((dir, name) -> name.endsWith(".json")))
        {
            final JsonObject json = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            final String vendor = file.getName().replace(".json", "");
            catalogues.put(vendor, json);
            if (json.has("rachat"))
            {
                for (final JsonElement element : json.getAsJsonArray("rachat"))
                {
                    final JsonObject line = element.getAsJsonObject();
                    if (line.has("composants"))
                    {
                        continue;
                    }
                    final double unit = line.get("prix").getAsDouble() / (line.has("quantite") ? line.get("quantite").getAsInt() : 1);
                    final String id = line.get("objet").getAsString();
                    if (unit > bought.getOrDefault(id, 0.0))
                    {
                        bought.put(id, unit);
                        buyer.put(id, vendor);
                    }
                }
            }
        }
        final File table = new File(folder.getParentFile(), "cite_services/rachat.json");
        final JsonObject empire = JsonParser.parseString(Files.readString(table.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
        final Set<String> refused = new HashSet<>();
        empire.getAsJsonArray("refuses").forEach(e -> refused.add(e.getAsString()));
        final List<String> loops = new ArrayList<>();
        for (final var metier : fr.kodistan.interregne.cite.place.Etals.METIERS.values())
        {
            final JsonObject json = catalogues.get(metier.vendeur());
            assertNotNull(json, "no catalogue for " + metier.vendeur());
            for (final JsonElement element : json.getAsJsonArray("offres"))
            {
                final JsonObject line = element.getAsJsonObject();
                if (line.has("composants"))
                {
                    continue;
                }
                final String id = line.get("objet").getAsString();
                final double sale = line.get("prix").getAsDouble() / (line.has("quantite") ? line.get("quantite").getAsInt() : 1);
                final double imperial = refused.contains(id) ? 0
                  : empire.getAsJsonObject("prix").has(id) ? empire.getAsJsonObject("prix").get(id).getAsDouble() : empire.get("defaut").getAsDouble();
                final double highest = Math.max(imperial, bought.getOrDefault(id, 0.0));
                if (sale <= highest)
                {
                    loops.add(metier.vendeur() + " sells " + id + " at " + sale + " a unit, "
                      + (imperial >= bought.getOrDefault(id, 0.0) ? "the Empire" : buyer.get(id)) + " buys it at " + highest);
                }
            }
        }
        assertTrue(loops.isEmpty(), String.join("\n", loops));
    }

    @Test
    void theEnchantersBooksAreEnchanted() throws IOException
    {
        final ShopCatalog shop = shipped("enchanteur");
        int books = 0;
        for (final ShopCatalog.Offer offer : shop.offers())
        {
            if (offer.item().getItem() == Items.ENCHANTED_BOOK)
            {
                final ItemEnchantments enchantments = offer.item().get(DataComponents.STORED_ENCHANTMENTS);
                assertNotNull(enchantments);
                assertEquals(1, enchantments.size(), "one enchantment per book (" + offer.index() + ")");
                books++;
            }
        }
        assertTrue(books >= 50, "books: " + books);
    }

    @Test
    void theApothecarysPotionsAreRealPotions() throws IOException
    {
        final ShopCatalog shop = shipped("apothicaire");
        int potions = 0;
        for (final ShopCatalog.Offer offer : shop.offers())
        {
            if (offer.category().equals("Potions") || offer.category().equals("Lancer"))
            {
                final PotionContents contents = offer.item().get(DataComponents.POTION_CONTENTS);
                assertNotNull(contents);
                assertTrue(contents.potion().isPresent(), "no potion on offer " + offer.index());
                potions++;
            }
        }
        assertTrue(potions >= 20, "potions: " + potions);
    }
}
