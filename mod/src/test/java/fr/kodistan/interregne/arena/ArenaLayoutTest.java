package fr.kodistan.interregne.arena;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.arena.gimmick.Gimmicks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The lots 5 to 8 fields of an arena file (mod/docs/arenes-gameplay.md, 9): the shipped files without them read as
 * {@link ArenaLayout#EMPTY}, the documented example reads whole, a broken field is refused with its name.
 */
class ArenaLayoutTest
{
    private static final List<String> ARENAS = List.of("croissant", "feu", "jungle", "piege", "abysses", "tenebres", "portes");

    private static final String EXAMPLE = """
      {
        "active": true,
        "zonesSures": [
          { "cote": "est", "de": [44, 99, -4], "a": [52, 104, 4],
            "tremplin": [44, 99, 0], "atterrissage": [30, 87, 0], "apogee": 4, "sortie": [43, 99, 0] },
          { "cote": "Nord", "type": "chute", "de": [-4, 98, -52], "a": [4, 103, -44],
            "tremplin": [0, 98, -44], "atterrissage": [0, 88, -40], "sortie": [0, 98, -43] }
        ],
        "tremplins": [
          { "pos": [10, 87, 30], "atterrissage": [3, 110, 0], "apogee": 3 },
          { "pos": [0, 98, 40], "type": "chute", "atterrissage": [0, 88, 40] }
        ],
        "equipement": [
          { "case": "barre:7", "pile": { "id": "donjon:grappin" } },
          { "case": "accessoire:back", "pile": { "id": "donjon:cape_lestee" } }
        ],
        "gimmick": { "type": "feu", "volcan": [0, 95, 0], "lits": [ { "de": [1, 2, 3], "a": [4, 5, 6] } ] },
        "objectifs": [
          { "id": "forge", "type": "zone", "positions": [[0, 88, 0], [2, 66, -1]], "rayon": 5, "hauteur": 4, "points": 0 },
          { "id": "relique", "type": "porteur", "positions": [[3, 312, -3]] }
        ],
        "ancrages": [[1, 2, 3], [4, 5, 6]]
      }
      """;

    private static JsonObject json(final String text)
    {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static JsonObject file(final String id) throws IOException
    {
        try (InputStream in = ArenaLayoutTest.class.getResourceAsStream("/data/interregne/arene/" + id + ".json"))
        {
            assertNotNull(in, "data/interregne/arene/" + id + ".json is missing");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void theShippedFilesRead() throws IOException
    {
        for (final String id : ARENAS)
        {
            final ArenaLayout layout = ArenaLayout.parse(id, file(id));
            if (layout.gimmick() != null)
            {
                Gimmicks.validate(layout.gimmick());
            }
            if (layout.isEmpty())
            {
                assertSame(ArenaLayout.EMPTY, layout, id);
            }
        }
    }

    @Test
    void aFileWithoutTheNewFieldsIsEmpty()
    {
        assertSame(ArenaLayout.EMPTY, ArenaLayout.parse("x", json("{\"active\": true, \"objectifs\": []}")));
    }

    @Test
    void theDocumentedExampleReadsWhole()
    {
        final ArenaLayout layout = ArenaLayout.parse("feu", json(EXAMPLE));
        assertEquals(2, layout.safeZones().size());
        final ArenaLayout.SafeZone east = layout.zoneOn("est");
        assertNotNull(east);
        assertEquals(ArenaLayout.Exit.ARC, east.type());
        assertEquals(new BlockPos(44, 99, 0), east.pad());
        assertEquals(new BlockPos(30, 87, 0), east.landing());
        assertEquals(4, east.apex());
        assertEquals(new BlockPos(43, 99, 0), east.exit());
        assertTrue(east.contains(new BlockPos(52, 104, 4)), "both corners are in the zone");
        assertTrue(east.contains(new Vec3(52.9, 104.9, 4.9)));
        assertSame(east, layout.zoneAt(new Vec3(48.5, 100, 0.5)));
        assertNull(layout.zoneAt(new Vec3(43.5, 100, 0.5)), "the exit point is outside");
        final ArenaLayout.SafeZone north = layout.zoneOn("nord");
        assertNotNull(north, "sides are read in lower case");
        assertEquals(ArenaLayout.Exit.DROP, north.type());
        assertEquals(3, north.apex(), "the default apex");

        assertEquals(List.of(ArenaLayout.Exit.ARC, ArenaLayout.Exit.DROP), layout.launchpads().stream().map(ArenaLayout.Launchpad::type).toList());

        final ArenaLayout.Equipment grapple = layout.equipment().get(0);
        assertEquals("barre", grapple.where());
        assertEquals(7, grapple.index());
        assertEquals("donjon:grappin", grapple.item().toString());
        final ArenaLayout.Equipment cape = layout.equipment().get(1);
        assertEquals("accessoire", cape.where());
        assertEquals(-1, cape.index());
        assertEquals("back", cape.accessory());

        assertNotNull(layout.gimmick());
        assertEquals("feu", layout.gimmick().type());
        assertEquals(new BlockPos(0, 95, 0), layout.gimmick().pos("volcan"));
        assertEquals(1, layout.gimmick().boxes("lits").size());
        assertEquals(7.5, layout.gimmick().number("absent", 7.5));
        Gimmicks.validate(layout.gimmick());

        final ArenaLayout.Objective forge = layout.objective("forge");
        assertNotNull(forge);
        assertEquals("zone", forge.type());
        assertEquals(2, forge.positions().size());
        assertEquals(5, forge.radius());
        assertEquals(0, forge.points());
        assertEquals(4, layout.objective("relique").radius(), "the default radius");
        assertEquals(2, layout.anchors().size());
    }

    @Test
    void brokenFieldsAreNamed()
    {
        assertRefused("{\"zonesSures\": [{\"cote\": \"haut\", \"de\": [0,0,0], \"a\": [1,1,1], \"tremplin\": [0,0,0], \"atterrissage\": [0,0,0], \"sortie\": [0,0,0]}]}", "cote");
        final String zone = "{\"cote\": \"est\", \"de\": [0,0,0], \"a\": [1,1,1], \"tremplin\": [0,0,0], \"atterrissage\": [0,0,0], \"sortie\": [0,0,0]}";
        assertRefused("{\"zonesSures\": [" + zone + ", " + zone + "]}", "est");
        assertRefused("{\"zonesSures\": [{\"cote\": \"est\", \"de\": [0,0,0], \"a\": [1,1,1], \"tremplin\": [0,0,0], \"atterrissage\": [0,0,0]}]}", "sortie");
        assertRefused("{\"tremplins\": [{\"pos\": [0,0,0], \"type\": \"fusee\", \"atterrissage\": [0,0,0]}]}", "type");
        assertRefused("{\"equipement\": [{\"case\": \"barre:9\", \"pile\": {\"id\": \"donjon:grappin\"}}]}", "barre:9");
        assertRefused("{\"equipement\": [{\"case\": \"poche:1\", \"pile\": {\"id\": \"donjon:grappin\"}}]}", "poche");
        assertRefused("{\"objectifs\": [{\"id\": \"a\", \"type\": \"drapeau\", \"positions\": [[0,0,0]]}]}", "drapeau");
        assertRefused("{\"objectifs\": [{\"id\": \"a\", \"type\": \"zone\", \"positions\": []}]}", "position");
        assertRefused("{\"objectifs\": [{\"id\": \"a\", \"type\": \"zone\", \"positions\": [[0,0,0]]}, {\"id\": \"a\", \"type\": \"zone\", \"positions\": [[0,0,0]]}]}", "a");
        assertRefused("{\"ancrages\": [[0, 0]]}", "ancrages");
        final IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class,
          () -> Gimmicks.validate(ArenaLayout.parse("x", json("{\"gimmick\": {\"type\": \"lune\"}}")).gimmick()));
        assertTrue(unknown.getMessage().contains("lune"), unknown.getMessage());
    }

    private static void assertRefused(final String text, final String named)
    {
        final IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ArenaLayout.parse("x", json(text)), text);
        assertTrue(e.getMessage().contains(named), "« " + e.getMessage() + " » should name " + named);
    }
}
