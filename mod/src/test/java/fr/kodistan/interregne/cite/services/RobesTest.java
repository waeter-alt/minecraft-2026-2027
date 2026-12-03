package fr.kodistan.interregne.cite.services;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The stables' five coats: one texture per horse of chevaux.json, covering the whole horse (an uncovered pixel would let
 * the vanilla coat show through) and leaving the saddle and bridle to the game; the generated écuries horses get theirs.
 */
class RobesTest
{
    /** (u, v, width, height, depth) of each part of the 1.21.1 HorseModel (box UV). */
    private static final int[][] PARTS = {
      {0, 32, 10, 10, 22}, {0, 35, 4, 12, 7}, {0, 13, 6, 5, 7}, {56, 36, 2, 16, 2}, {0, 25, 4, 5, 5}, {48, 21, 4, 11, 4}, {42, 36, 3, 14, 4}, {19, 16, 2, 3, 1}};

    private static BufferedImage texture(final String coat) throws IOException
    {
        try (InputStream in = RobesTest.class.getResourceAsStream("/assets/interregne/textures/entity/cheval/" + coat + ".png"))
        {
            assertNotNull(in, "texture of " + coat);
            return ImageIO.read(in);
        }
    }

    @Test
    void oneCoatPerHorseOfTheStables() throws IOException
    {
        try (InputStream in = RobesTest.class.getResourceAsStream("/data/interregne/cite_services/chevaux.json"))
        {
            assertNotNull(in);
            final List<String> ids = new ArrayList<>();
            for (final JsonElement h : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("chevaux"))
            {
                ids.add(h.getAsJsonObject().get("id").getAsString());
            }
            assertEquals(Robes.COATS, ids);
        }
    }

    @Test
    void coatsCoverTheHorseAndLeaveTheSaddle() throws IOException
    {
        for (final String coat : Robes.COATS)
        {
            final BufferedImage img = texture(coat);
            assertEquals(64, img.getWidth(), coat);
            assertEquals(64, img.getHeight(), coat);
            final boolean[][] part = new boolean[64][64];
            for (final int[] p : PARTS)
            {
                final int u = p[0], v = p[1], w = p[2], h = p[3], d = p[4];
                fill(part, u + d, v, 2 * w, d);
                fill(part, u, v + d, 2 * d + 2 * w, h);
            }
            int holes = 0, saddle = 0;
            for (int x = 0; x < 64; x++)
            {
                for (int y = 0; y < 64; y++)
                {
                    final int alpha = img.getRGB(x, y) >>> 24;
                    if (part[x][y] && alpha != 255)
                    {
                        holes++;
                    }
                    if (!part[x][y] && alpha != 0)
                    {
                        saddle++;
                    }
                }
            }
            assertEquals(0, holes, coat + ": pixels of the horse left uncovered");
            assertEquals(0, saddle, coat + ": pixels painted outside the horse (saddle, bridle)");
        }
    }

    private static void fill(final boolean[][] mask, final int x0, final int y0, final int w, final int h)
    {
        for (int x = x0; x < x0 + w; x++)
        {
            for (int y = y0; y < y0 + h; y++)
            {
                mask[x][y] = true;
            }
        }
    }

    @Test
    void generatedHorsesWearTheirCoat()
    {
        assertEquals("roncin", Robes.coatForMarker("sud_ecuries/cheval-4"));
        assertEquals("palefroi", Robes.coatForMarker("sud_ecuries/cheval-12"));
        assertEquals("parade", Robes.coatForMarker("sud_ecuries/cheval-20"));
        assertEquals("palefroi", Robes.coatForMarker("sud_ecuries/pre-est-1"));
        assertNull(Robes.coatForMarker("sud_ecuries/cheval-24"));
        assertNull(Robes.coatForMarker("mur_chat_3_1"));
        assertTrue(Robes.COATS.contains(Robes.coatForMarker("sud_ecuries/pre-ouest-2")));
    }
}
