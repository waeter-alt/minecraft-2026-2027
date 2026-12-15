package fr.kodistan.interregne.cite.sud;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.item.ItemStack;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The catalogues of the south's shops and the pure parts of their service vendors: the smith's quote, the stable-master's
 * five horses lining up with his catalogue, and the optional items of the RPG mods that must vanish without a warning when
 * the mod is absent.
 */
class SudShopsTest
{
    private static final HolderLookup.Provider REGISTRIES = VanillaRegistries.createLookup();

    private static ShopCatalog shipped(final String vendor) throws IOException
    {
        File build = new File(java.net.URLDecoder.decode(SudShopsTest.class.getProtectionDomain().getCodeSource().getLocation().getPath(), java.nio.charset.StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        assertNotNull(build);
        final File file = new File(build.getParentFile(), "src/main/resources/data/interregne/cite_shops/" + vendor + ".json");
        final List<String> warnings = new ArrayList<>();
        final JsonObject json = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
        final ShopCatalog catalog = ShopCatalog.parse(vendor, json, REGISTRIES, warnings::add);
        warnings.removeIf(w -> w.contains("objet inconnu « ") && !w.contains("« minecraft:") && !w.contains("« interregne:"));
        assertTrue(warnings.isEmpty(), vendor + ": " + warnings);
        return catalog;
    }

    @Test
    void everyShopOfTheSouthHasAFullCatalogue() throws IOException
    {
        for (final String vendor : new String[] {"armurier", "mage", "enchanteur", "apothicaire", "marchand_bazar", "joaillier", "forgeron", "palefrenier", "maitre_archer"})
        {
            final ShopCatalog catalog = shipped(vendor);
            assertTrue(catalog.offers().size() >= 10, vendor + " sells only " + catalog.offers().size() + " things with the mods absent");
            assertTrue(!catalog.buyback().isEmpty(), vendor + " buys nothing back");
            for (final ShopCatalog.Offer offer : catalog.offers())
            {
                assertTrue(offer.price() > 0 || vendor.equals("forgeron") && offer.index() < 2, vendor + " offer " + offer.index() + " is free");
            }
        }
    }

    /**
     * The stalls around the fountain: each vendor of place/Etals has a catalogue whose vanilla lines read cleanly, buys
     * something back, and sells at least the basics of its trade (fiche B2a, point 9).
     */
    @Test
    void everyStallOfTheMarketSellsItsBasics() throws IOException
    {
        final java.util.Map<String, List<String>> basics = java.util.Map.of(
          "fruitier", List.of("minecraft:apple"),
          "poissonnier", List.of("minecraft:cod", "minecraft:salmon"),
          "boucher", List.of("minecraft:beef", "minecraft:porkchop", "minecraft:mutton"),
          "fromager", List.of("minecolonies:cheddar_cheese"),
          "boulanger", List.of("minecraft:wheat", "minecraft:bread"),
          "maraicher", List.of("minecolonies:tomato", "minecolonies:onion", "minecolonies:garlic", "minecolonies:corn", "minecolonies:rice",
            "minecolonies:eggplant", "minecolonies:bell_pepper", "minecolonies:cabbage", "minecolonies:chickpea", "minecolonies:durum",
            "minecolonies:soybean", "minecolonies:peas", "minecolonies:mint", "minecolonies:nether_pepper", "minecolonies:butternut_squash"),
          "volailler", List.of("minecraft:chicken", "minecraft:egg"),
          "epicier", List.of("minecraft:sugar"));
        for (final var metier : fr.kodistan.interregne.cite.place.Etals.METIERS.values())
        {
            final String vendor = metier.vendeur();
            final ShopCatalog catalog = shipped(vendor);
            assertTrue(!catalog.offers().isEmpty(), vendor + " sells nothing with the mods absent");
            assertTrue(!catalog.buyback().isEmpty(), vendor + " buys nothing back");
            final List<String> sold = new ArrayList<>();
            final File file = new File(shippedFolder(), vendor + ".json");
            JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("offres")
              .forEach(e -> sold.add(e.getAsJsonObject().get("objet").getAsString()));
            assertTrue(basics.containsKey(vendor), "no basics listed for " + vendor);
            for (final String item : basics.get(vendor))
            {
                assertTrue(sold.contains(item), vendor + " does not sell " + item);
            }
        }
    }

    private static File shippedFolder()
    {
        File build = new File(java.net.URLDecoder.decode(SudShopsTest.class.getProtectionDomain().getCodeSource().getLocation().getPath(), java.nio.charset.StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        assertNotNull(build);
        return new File(build.getParentFile(), "src/main/resources/data/interregne/cite_shops");
    }

    @Test
    void optionalModItemsVanishWithoutAWarning()
    {
        final List<String> warnings = new ArrayList<>();
        final ShopCatalog catalog = ShopCatalog.parse("essai", JsonParser.parseString("""
          { "offres": [
            { "objet": "paladins:iron_claymore", "prix": 240, "facultatif": true },
            { "objet": "minecraft:bread", "prix": 6 },
            { "objet": "paladins:pas_facultatif", "prix": 1 } ] }
          """).getAsJsonObject(), REGISTRIES, warnings::add);
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("pas_facultatif"));
        assertEquals(1, catalog.offers().size());
        assertEquals(Items.BREAD, catalog.offer(1).item().getItem());
    }

    @Test
    void theSmithsRepairLinesComeFirst() throws IOException
    {
        final ShopCatalog smith = shipped("forgeron");
        assertEquals(Items.ANVIL, smith.offer(SudShops.REPAIR_HAND).item().getItem());
        assertEquals(0, smith.offer(SudShops.REPAIR_HAND).price());
        assertEquals(Items.SMITHING_TABLE, smith.offer(SudShops.REPAIR_ALL).item().getItem());
        assertEquals(0, smith.offer(SudShops.REPAIR_ALL).price());
    }

    @Test
    void repairQuoteFollowsTheMissingDurability()
    {
        final ItemStack whole = new ItemStack(Items.IRON_SWORD);
        assertEquals(0, SudShops.repairPrice(whole));
        assertEquals(0, SudShops.repairPrice(ItemStack.EMPTY));
        assertEquals(0, SudShops.repairPrice(new ItemStack(Items.APPLE)));
        final ItemStack worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(100);
        assertEquals(3 + 107 / 8, SudShops.repairPrice(worn));
        final ItemStack broken = new ItemStack(Items.DIAMOND_PICKAXE);
        broken.setDamageValue(1_000);
        assertTrue(SudShops.repairPrice(broken) > SudShops.repairPrice(worn), "more missing durability costs more");
        assertTrue(SudShops.repairPrice(broken) < 400, "a full diamond repair stays cheaper than a new tool");
    }

    @Test
    void theFiveHorsesLineUpWithTheStableMastersCatalogue() throws IOException
    {
        final ShopCatalog stable = shipped("palefrenier");
        assertEquals(5, SudShops.HORSES.size());
        long previous = 0;
        double speed = 0;
        for (int i = 0; i < SudShops.HORSES.size(); i++)
        {
            final ShopCatalog.Offer offer = stable.offer(i);
            assertNotNull(offer, "horse " + i);
            final String label = offer.item().get(DataComponents.CUSTOM_NAME).getString();
            assertTrue(label.startsWith(SudShops.HORSES.get(i).name()), label + " should be " + SudShops.HORSES.get(i).name());
            assertTrue(offer.price() > previous, "each horse costs more than the one before");
            assertTrue(SudShops.HORSES.get(i).speed() > speed, "and goes faster");
            previous = offer.price();
            speed = SudShops.HORSES.get(i).speed();
        }
        assertEquals("Étalon de parade", SudShops.HORSES.get(4).name());
        assertTrue(SudShops.HORSES.get(4).speed() <= 0.3375 && SudShops.HORSES.get(4).jump() <= 1.0, "within what a horse can be");
    }

    /** Spells cost no rune any more (Duncan, 2026-12-11): no shop of the city sells or buys runes, pouches or the altar. */
    @Test
    void noShopSellsRunes() throws IOException
    {
        File build = new File(java.net.URLDecoder.decode(SudShopsTest.class.getProtectionDomain().getCodeSource().getLocation().getPath(), StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        assertNotNull(build);
        final File[] shops = new File(build.getParentFile(), "src/main/resources/data/interregne/cite_shops").listFiles((d, n) -> n.endsWith(".json"));
        assertNotNull(shops);
        for (final File shop : shops)
        {
            final String text = Files.readString(shop.toPath(), StandardCharsets.UTF_8);
            assertTrue(!text.contains("\"runes:") && !text.matches("(?s).*mrpg_lib:(aqua|storm|terra)_stone.*"), shop.getName() + " still deals in runes");
        }
    }
}
