package fr.kodistan.interregne.cite.foule;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every skin the crowd can draw exists on the classpath (foule/ first, then vendeur/), so none falls back silently. */
class FoulePeauxTest
{
    private static final String BASE = "/assets/interregne/textures/entity/";

    @Test
    void everySkinHasItsFile() throws Exception
    {
        final List<String> ids = new ArrayList<>(FouleSim.PEAUX_ADULTES);
        ids.addAll(FouleSim.PEAUX_ENFANTS);
        for (final String id : ids)
        {
            InputStream in = FoulePeauxTest.class.getResourceAsStream(BASE + "foule/" + id + ".png");
            if (in == null) in = FoulePeauxTest.class.getResourceAsStream(BASE + "vendeur/" + id + ".png");
            assertNotNull(in, "missing skin " + id);
            final InputStream flux = in;
            try (flux)
            {
                final byte[] png = flux.readAllBytes();
                assertTrue(png.length > 8 && png[1] == 'P' && png[2] == 'N' && png[3] == 'G', id + " is not a PNG");
                final int w = ((png[16] & 255) << 24) | ((png[17] & 255) << 16) | ((png[18] & 255) << 8) | (png[19] & 255);
                final int h = ((png[20] & 255) << 24) | ((png[21] & 255) << 16) | ((png[22] & 255) << 8) | (png[23] & 255);
                assertEquals(64, w, id + " width");
                assertEquals(64, h, id + " height");
            }
        }
    }
}
