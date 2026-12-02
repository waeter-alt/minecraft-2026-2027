package fr.kodistan.interregne.cite.kit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every kit block must come with a blockstate, a model, its textures, an item model, a loot table and a French name:
 * a missing one only shows in game as a purple cube or a raw key.
 */
class KitResourcesTest
{
    private static final String NS = "interregne";
    private static final List<KitCatalog.Entry> ENTRIES = KitCatalog.load();

    private static JsonObject json(final String path)
    {
        try (InputStream in = KitResourcesTest.class.getResourceAsStream("/" + path))
        {
            assertNotNull(in, "missing resource " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        catch (final IOException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static boolean exists(final String path)
    {
        return KitResourcesTest.class.getResource("/" + path) != null;
    }

    private static String modelPath(final String ref)
    {
        return "assets/" + NS + "/models/" + ref.substring(ref.indexOf(':') + 1) + ".json";
    }

    private static void checkModel(final String id, final String modelRef, final Set<String> textures)
    {
        final String ref = modelRef.substring(modelRef.indexOf(':') + 1);
        if (modelRef.startsWith("minecraft:"))
        {
            return;
        }
        final JsonObject model = json("assets/" + NS + "/models/" + ref + ".json");
        if (model.has("parent"))
        {
            checkModel(id, model.get("parent").getAsString(), textures);
        }
        if (model.has("textures"))
        {
            for (final var e : model.getAsJsonObject("textures").entrySet())
            {
                final String v = e.getValue().getAsString();
                if (!v.startsWith("#"))
                {
                    textures.add(v);
                }
            }
        }
        if (model.has("elements"))
        {
            final Set<String> declared = model.getAsJsonObject("textures").keySet();
            for (final JsonElement el : model.getAsJsonArray("elements"))
            {
                for (final var f : el.getAsJsonObject().getAsJsonObject("faces").entrySet())
                {
                    final String t = f.getValue().getAsJsonObject().get("texture").getAsString();
                    assertTrue(t.startsWith("#") && declared.contains(t.substring(1)), id + ": face texture " + t + " not declared");
                }
            }
        }
    }

    @Test
    void catalogIsNotEmptyAndIdsAreUnique()
    {
        assertTrue(ENTRIES.size() >= 50, "the kit has many blocks");
        final Set<String> ids = new HashSet<>();
        for (final KitCatalog.Entry e : ENTRIES)
        {
            assertTrue(ids.add(e.id()), "duplicate id " + e.id());
        }
    }

    @Test
    void everyBlockHasItsResources() throws IOException
    {
        final JsonObject lang = json("assets/" + NS + "/lang/fr_fr.json");
        for (final KitCatalog.Entry e : ENTRIES)
        {
            final String id = e.id();
            final JsonObject state = json("assets/" + NS + "/blockstates/" + id + ".json");
            assertTrue(state.has("variants"), id + " blockstate has variants");
            final Set<String> textures = new HashSet<>();
            for (final var v : state.getAsJsonObject("variants").entrySet())
            {
                checkModel(id, v.getValue().getAsJsonObject().get("model").getAsString(), textures);
            }
            assertTrue(exists("assets/" + NS + "/models/item/" + id + ".json"), id + " item model");
            checkModel(id, NS + ":item/" + id, textures);
            assertTrue(exists("data/" + NS + "/loot_table/blocks/" + id + ".json"), id + " loot table");
            assertTrue(lang.has("block." + NS + "." + id), id + " French name");
            assertEquals(e.name(), lang.get("block." + NS + "." + id).getAsString(), id + " name matches the catalogue");
            assertFalse(textures.isEmpty(), id + " uses textures");
            for (final String t : textures)
            {
                final String path = "assets/" + NS + "/textures/" + t.substring(t.indexOf(':') + 1) + ".png";
                try (InputStream in = KitResourcesTest.class.getResourceAsStream("/" + path))
                {
                    assertNotNull(in, id + ": missing texture " + path);
                    final BufferedImage img = ImageIO.read(in);
                    assertEquals(16, img.getWidth(), path + " is 16 px wide");
                    assertEquals(0, img.getHeight() % 16, path + " height is a multiple of 16");
                    assertFalse(isBlank(img), path + " is blank (an export before the texture finished loading)");
                }
            }
        }
        assertTrue(lang.has("itemGroup.interregne.cite_kit"), "creative tab name");
    }

    @Test
    void customModelsHaveTheirBlockbenchSource()
    {
        final Path dir = Path.of("..", "art", "cite-kit", "bbmodel");
        if (!Files.isDirectory(dir))
        {
            return; // sources live in art/, absent when only mod/ is checked out
        }
        for (final KitCatalog.Entry e : ENTRIES)
        {
            assertTrue(Files.exists(dir.resolve(e.id() + ".bbmodel")), e.id() + " has its .bbmodel source");
        }
    }

    @Test
    void everyShopTradeHasItsFrontSign()
    {
        final Set<String> ids = new HashSet<>();
        ENTRIES.forEach(e -> ids.add(e.id()));
        for (final String trade : List.of("apothicaire", "forgeron", "armurier", "joaillier", "enchanteur", "mage", "ecuries", "taverne", "bazar",
          "banque", "hotel_des_ventes", "casino", "stand_de_tir"))
        {
            assertTrue(ids.contains("devanture_" + trade), "missing shop front sign for " + trade);
        }
    }

    @Test
    void modelsStayInsideWhatTheGameAcceptsAndNeverReadOutsideTheirTexture()
    {
        for (final KitCatalog.Entry e : ENTRIES)
        {
            final JsonObject state = json("assets/" + NS + "/blockstates/" + e.id() + ".json");
            for (final var v : state.getAsJsonObject("variants").entrySet())
            {
                final String ref = v.getValue().getAsJsonObject().get("model").getAsString();
                final JsonObject model = json(modelPath(ref));
                if (!model.has("elements"))
                {
                    continue;
                }
                for (final JsonElement el : model.getAsJsonArray("elements"))
                {
                    final JsonObject cube = el.getAsJsonObject();
                    for (final String key : List.of("from", "to"))
                    {
                        for (final JsonElement c : cube.getAsJsonArray(key))
                        {
                            assertTrue(c.getAsDouble() >= -16 && c.getAsDouble() <= 32, e.id() + ": element beyond the -16..32 limit");
                        }
                    }
                    for (final var f : cube.getAsJsonObject("faces").entrySet())
                    {
                        final JsonElement uv = f.getValue().getAsJsonObject().get("uv");
                        if (uv == null)
                        {
                            continue;
                        }
                        for (final JsonElement c : uv.getAsJsonArray())
                        {
                            assertTrue(c.getAsDouble() >= 0 && c.getAsDouble() <= 16, e.id() + ": uv outside the texture (bleeds into the atlas)");
                        }
                    }
                }
            }
        }
    }

    private static boolean isBlank(final BufferedImage img)
    {
        final Set<Integer> colours = new HashSet<>();
        boolean opaque = false;
        for (int y = 0; y < img.getHeight(); y++)
        {
            for (int x = 0; x < img.getWidth(); x++)
            {
                final int argb = img.getRGB(x, y);
                colours.add(argb);
                opaque |= (argb >>> 24) > 0;
            }
        }
        return colours.size() < 2 || !opaque;
    }

    @Test
    void stairsFaceTheirHighSideLikeVanilla()
    {
        // the roof rule: a stair's tall side looks toward "facing" (the ridge). Vanilla blockstate: east = no turn, south = y90...
        for (final KitCatalog.Entry e : ENTRIES)
        {
            if (!e.kind().equals("stairs"))
            {
                continue;
            }
            final JsonObject variants = json("assets/" + NS + "/blockstates/" + e.id() + ".json").getAsJsonObject("variants");
            assertEquals(40, variants.size(), e.id() + " covers every stair state");
            final int[] expected = {0, 90, 180, 270};
            final String[] facings = {"east", "south", "west", "north"};
            for (int i = 0; i < 4; i++)
            {
                final JsonObject v = variants.getAsJsonObject("facing=" + facings[i] + ",half=bottom,shape=straight");
                assertEquals(expected[i], v.has("y") ? v.get("y").getAsInt() : 0, e.id() + " facing " + facings[i]);
                assertFalse(v.has("x"), "bottom stairs are not flipped");
                final JsonObject top = variants.getAsJsonObject("facing=" + facings[i] + ",half=top,shape=straight");
                assertEquals(180, top.get("x").getAsInt(), "top stairs are flipped");
                assertEquals(expected[i], top.has("y") ? top.get("y").getAsInt() : 0, e.id() + " top facing " + facings[i]);
            }
        }
    }

    @Test
    void boxesTurnLikeTheModels()
    {
        // a box on the north edge goes to the east edge after one quarter turn, like blockstate "y": 90
        assertArrayEquals(new double[] {14, 0, 2, 16, 8, 6}, KitShapes.rotateBox(new double[] {2, 0, 0, 6, 8, 2}, 1), 1e-9);
        assertArrayEquals(new double[] {2, 0, 0, 6, 8, 2}, KitShapes.rotateBox(new double[] {2, 0, 0, 6, 8, 2}, 4), 1e-9);
        assertArrayEquals(new double[] {10, 0, 14, 14, 8, 16}, KitShapes.rotateBox(new double[] {2, 0, 0, 6, 8, 2}, 2), 1e-9);
    }

    @Test
    void boxesStayInsideTheBlock()
    {
        for (final KitCatalog.Entry e : ENTRIES)
        {
            for (final double[] b : e.boxes())
            {
                for (final double v : b)
                {
                    assertTrue(v >= 0 && v <= 16, e.id() + " box out of the block");
                }
                assertTrue(b[0] < b[3] && b[1] < b[4] && b[2] < b[5], e.id() + " box is empty");
            }
        }
    }
}
