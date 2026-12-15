package fr.kodistan.interregne.arena.gimmick;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The traps of the Piège's roof (retours 2, point 5), read from the shipped piege.json and piege.nbt: on the roof, over a
 * full floor (iron bars and copper grates do not count), the roof's trapdoor over 6 blocks of air, and every console
 * where it belongs (laid by mod/tools/piege_toit.py).
 */
class PiegeRoofTrapsTest
{
    /** The roof's walking level: its blocks at y=93, one stands at y=94. */
    private static final int ROOF = 93;
    /** Below this share of full blocks under a volume, the roof trap stands over the void or the bars. */
    private static final double SOLID_SHARE = 0.8;
    /** What is not a full floor: air, the corridors' bars and grates, the slabs and everything thin. */
    private static final String[] NOT_SOLID = {"air", "structure_void", "iron_bars", "grate", "slab", "stairs", "pane", "fence", "wall", "door",
      "light", "carpet", "chain", "button", "torch", "lantern", "rod", "sign", "rail", "pressure_plate"};

    private static JsonObject arena;
    private static Map<Long, String> blocks;
    private static int ox, oy, oz;

    @BeforeAll
    static void load() throws Exception
    {
        try (InputStream in = PiegeRoofTrapsTest.class.getResourceAsStream("/data/interregne/arene/piege.json"))
        {
            assertNotNull(in, "piege.json is missing");
            arena = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        final JsonArray origin = arena.getAsJsonArray("couches").get(0).getAsJsonObject().getAsJsonArray("origine");
        ox = origin.get(0).getAsInt();
        oy = origin.get(1).getAsInt();
        oz = origin.get(2).getAsInt();
        final CompoundTag structure;
        try (InputStream in = PiegeRoofTrapsTest.class.getResourceAsStream("/data/interregne/structure/arene/piege.nbt"))
        {
            assertNotNull(in, "piege.nbt is missing");
            structure = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
        final ListTag palette = structure.getList("palette", Tag.TAG_COMPOUND);
        blocks = new HashMap<>();
        for (final Tag tag : structure.getList("blocks", Tag.TAG_COMPOUND))
        {
            final CompoundTag block = (CompoundTag) tag;
            final ListTag pos = block.getList("pos", Tag.TAG_INT);
            blocks.put(key(pos.getInt(0) + ox, pos.getInt(1) + oy, pos.getInt(2) + oz), palette.getCompound(block.getInt("state")).getString("Name"));
        }
    }

    @Test
    void thereAreThreeRoofTrapsAboveTheRoof()
    {
        final List<JsonObject> roof = roofTraps();
        assertTrue(roof.size() >= 3, "moins de 3 pièges toit_* : " + roof.size());
        for (final JsonObject trap : roof)
        {
            final int[][] volume = box(trap.getAsJsonObject("volume"));
            final int lowest = "trappe".equals(trap.get("type").getAsString()) ? ROOF : ROOF + 1;
            assertTrue(volume[0][1] >= lowest, id(trap) + " descend sous le toit : y " + volume[0][1]);
        }
    }

    @Test
    void theRoofTrapsStandOnAFullFloor()
    {
        for (final JsonObject trap : roofTraps())
        {
            if ("trappe".equals(trap.get("type").getAsString()))
            {
                continue;
            }
            final int[][] volume = box(trap.getAsJsonObject("volume"));
            int full = 0;
            int columns = 0;
            for (int x = volume[0][0]; x <= volume[1][0]; x++)
            {
                for (int z = volume[0][2]; z <= volume[1][2]; z++)
                {
                    columns++;
                    if (solid(at(x, ROOF, z)))
                    {
                        full++;
                    }
                }
            }
            assertTrue(full >= SOLID_SHARE * columns, id(trap) + " : sol plein sous " + full + " colonne(s) sur " + columns);
        }
    }

    @Test
    void theRoofTrapdoorIsAFullFloorOverSixBlocksOfAir()
    {
        int trapdoors = 0;
        for (final JsonObject trap : roofTraps())
        {
            if (!"trappe".equals(trap.get("type").getAsString()))
            {
                continue;
            }
            trapdoors++;
            assertTrue(trap.has("plancher"), id(trap) + " sans plancher");
            final int[][] floor = box(trap.getAsJsonObject("plancher"));
            assertEquals(ROOF, floor[0][1], id(trap) + " : plancher hors du toit");
            assertEquals(ROOF, floor[1][1], id(trap) + " : plancher sur plusieurs couches");
            final List<String> faults = new ArrayList<>();
            for (int x = floor[0][0]; x <= floor[1][0]; x++)
            {
                for (int z = floor[0][2]; z <= floor[1][2]; z++)
                {
                    if (!solid(at(x, ROOF, z)))
                    {
                        faults.add(x + "," + ROOF + "," + z + " " + at(x, ROOF, z));
                    }
                    for (int y = ROOF - 6; y < ROOF; y++)
                    {
                        if (!air(at(x, y, z)))
                        {
                            faults.add(x + "," + y + "," + z + " " + at(x, y, z) + " sous le plancher");
                        }
                    }
                }
            }
            assertTrue(faults.isEmpty(), id(trap) + " : " + faults);
        }
        assertTrue(trapdoors >= 1, "aucune trappe sur le toit");
    }

    @Test
    void everyConsoleIsLaidWhereItBelongs()
    {
        final List<int[][]> zones = new ArrayList<>();
        for (final JsonElement element : traps())
        {
            final JsonObject trap = element.getAsJsonObject();
            zones.add(box(trap.getAsJsonObject("volume")));
            if (trap.has("plancher"))
            {
                zones.add(box(trap.getAsJsonObject("plancher")));
            }
        }
        final List<int[][]> safe = new ArrayList<>();
        final List<int[]> keepAway = new ArrayList<>();
        for (final JsonElement element : arena.getAsJsonArray("zonesSures"))
        {
            safe.add(box(element.getAsJsonObject()));
            if (element.getAsJsonObject().has("atterrissage"))
            {
                keepAway.add(pos(element.getAsJsonObject().getAsJsonArray("atterrissage")));
            }
        }
        for (final JsonElement element : arena.getAsJsonArray("tremplins"))
        {
            keepAway.add(pos(element.getAsJsonObject().getAsJsonArray("atterrissage")));
        }
        for (final JsonElement element : arena.getAsJsonArray("socles"))
        {
            keepAway.add(pos(element.getAsJsonObject().getAsJsonArray("pos")));
        }
        final List<String> faults = new ArrayList<>();
        for (final JsonElement element : traps())
        {
            final JsonObject trap = element.getAsJsonObject();
            for (final JsonElement c : trap.getAsJsonArray("consoles"))
            {
                final int[] console = pos(c.getAsJsonArray());
                final String where = id(trap) + " " + console[0] + "," + console[1] + "," + console[2];
                if (!"interregne:arena_console".equals(at(console[0], console[1], console[2])))
                {
                    faults.add(where + " : pas de console dans le .nbt (" + at(console[0], console[1], console[2]) + ")");
                }
                for (final int[][] zone : zones)
                {
                    if (inside(console, zone))
                    {
                        faults.add(where + " : dans un volume ou un plancher");
                    }
                }
                for (final int[][] zone : safe)
                {
                    if (inside(console, zone))
                    {
                        faults.add(where + " : dans une zone sûre");
                    }
                }
                for (final int[] p : keepAway)
                {
                    final double d = Math.sqrt(Math.pow(p[0] - console[0], 2) + Math.pow(p[1] - console[1], 2) + Math.pow(p[2] - console[2], 2));
                    if (d < 2)
                    {
                        faults.add(where + " : à moins de 2 blocs d'un atterrissage ou d'un socle");
                    }
                }
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults));
    }

    // ---------------------------------------------------------------------------------------------------------------

    private static JsonArray traps()
    {
        return arena.getAsJsonObject("gimmick").getAsJsonArray("pieges");
    }

    private static List<JsonObject> roofTraps()
    {
        final List<JsonObject> roof = new ArrayList<>();
        for (final JsonElement element : traps())
        {
            if (element.getAsJsonObject().get("id").getAsString().startsWith("toit_"))
            {
                roof.add(element.getAsJsonObject());
            }
        }
        return roof;
    }

    private static String id(final JsonObject trap)
    {
        return trap.get("id").getAsString();
    }

    private static int[] pos(final JsonArray array)
    {
        return new int[] {array.get(0).getAsInt(), array.get(1).getAsInt(), array.get(2).getAsInt()};
    }

    private static int[][] box(final JsonObject box)
    {
        final int[] a = pos(box.getAsJsonArray("de"));
        final int[] b = pos(box.getAsJsonArray("a"));
        return new int[][] {{Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2])}, {Math.max(a[0], b[0]), Math.max(a[1], b[1]), Math.max(a[2], b[2])}};
    }

    private static boolean inside(final int[] p, final int[][] box)
    {
        for (int i = 0; i < 3; i++)
        {
            if (p[i] < box[0][i] || p[i] > box[1][i])
            {
                return false;
            }
        }
        return true;
    }

    private static String at(final int x, final int y, final int z)
    {
        return blocks.get(key(x, y, z));
    }

    private static boolean air(final String name)
    {
        return name == null || name.endsWith(":air") || name.endsWith("cave_air") || name.equals("minecraft:structure_void");
    }

    private static boolean solid(final String name)
    {
        if (name == null)
        {
            return false;
        }
        for (final String thin : NOT_SOLID)
        {
            if (name.contains(thin))
            {
                return false;
            }
        }
        return true;
    }

    private static long key(final int x, final int y, final int z)
    {
        return ((long) x & 0xFFFF) << 32 | ((long) y & 0xFFFF) << 16 | ((long) z & 0xFFFF);
    }
}
