package fr.kodistan.interregne.colony;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The farms written by mod/tools/merge_farms.py over MineColonies' own (interregne_fermes/): every level keeps the
 * farmer's hut as its anchor in one shared box, the scarecrow field is gone, and the field added behind the building
 * grows level after level. Its cells carry the {@code interregne_champ} tag that FarmFields plants, so each one must be
 * farmland with room above and a floor under it, never inside the original building's box, and the added ground has
 * no trench (procédure nouvelle hutte, chantier fermes-champ).
 * <p>
 * The original box comes from fields.json, written by the same script, so the test never reads MineColonies' jar.
 * Reads the palette by name, not through Blueprint: Create is not loaded in the unit tests (see BlueprintGroundTest).
 */
class FarmBlueprintTest
{
    static final String ROOT = "/interregne_fermes/";
    static final String TAG = "interregne_champ";
    private static final String HUT = "minecolonies:blockhutfarmer";
    private static final String SCARECROW = "minecolonies:blockhutfield";
    private static final Set<String> AIR = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air");

    /** One level of a farm: its blocks by palette entry, and where the hut is in the box. */
    record Plan(String name, CompoundTag root, int sx, int sy, int sz, int[] cells, ListTag palette, int hx, int hy, int hz)
    {
        String block(final int x, final int y, final int z)
        {
            return palette.getCompound(cells[(y * sz + z) * sx + x]).getString("Name");
        }

        /** The block at a position relative to the hut, or "" outside the box. */
        String relative(final int x, final int y, final int z)
        {
            final int bx = x + hx, by = y + hy, bz = z + hz;
            return bx < 0 || by < 0 || bz < 0 || bx >= sx || by >= sy || bz >= sz ? "" : block(bx, by, bz);
        }

        /** Positions relative to the hut carrying the given tag in the hut's posTagMap. */
        Set<List<Integer>> tagged(final String tag)
        {
            final Set<List<Integer>> found = new HashSet<>();
            for (final Tag t : root.getList("tile_entities", Tag.TAG_COMPOUND))
            {
                final CompoundTag tile = (CompoundTag) t;
                if (tile.getInt("x") != hx || tile.getInt("y") != hy || tile.getInt("z") != hz)
                {
                    continue;
                }
                for (final Tag p : tile.getCompound("blueprintDataProvider").getList("posTagMap", Tag.TAG_COMPOUND))
                {
                    final CompoundTag entry = (CompoundTag) p;
                    for (final Tag n : entry.getList("tagNameList", Tag.TAG_COMPOUND))
                    {
                        if (tag.equals(((CompoundTag) n).getString("tagName")))
                        {
                            final CompoundTag pos = entry.getCompound("tagPos");
                            found.add(List.of(pos.getInt("x"), pos.getInt("y"), pos.getInt("z")));
                        }
                    }
                }
            }
            return found;
        }
    }

    static List<String> variants() throws Exception
    {
        try (InputStream in = FarmBlueprintTest.class.getResourceAsStream(ROOT + "index.txt"))
        {
            assertNotNull(in, ROOT + "index.txt is missing: run mod/tools/merge_farms.py");
            final List<String> lines = new ArrayList<>();
            for (final String line : new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList())
            {
                if (!line.isBlank())
                {
                    lines.add(line.strip());
                }
            }
            return lines;
        }
    }

    static JsonObject fields() throws Exception
    {
        try (InputStream in = FarmBlueprintTest.class.getResourceAsStream(ROOT + "fields.json"))
        {
            assertNotNull(in, ROOT + "fields.json is missing: run mod/tools/merge_farms.py");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    static CompoundTag root(final String variant, final int level) throws Exception
    {
        final String path = ROOT + variant + level + ".blueprint";
        try (InputStream in = FarmBlueprintTest.class.getResourceAsStream(path))
        {
            assertNotNull(in, path + " is missing from the resources");
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
    }

    /** Two palette indexes per int, high half first, index = (y * sizeZ + z) * sizeX + x. */
    static int[] cells(final CompoundTag root)
    {
        final int[] packed = root.getIntArray("blocks");
        final int[] cells = new int[root.getShort("size_x") * root.getShort("size_y") * root.getShort("size_z")];
        for (int i = 0; i < cells.length; i++)
        {
            cells[i] = (i % 2 == 0 ? packed[i / 2] >>> 16 : packed[i / 2]) & 0xFFFF;
        }
        return cells;
    }

    static Plan load(final String variant, final int level) throws Exception
    {
        final CompoundTag root = root(variant, level);
        final CompoundTag hut = root.getCompound("optional_data").getCompound("structurize").getCompound("primary_offset");
        return new Plan(variant + level, root, root.getShort("size_x"), root.getShort("size_y"), root.getShort("size_z"), cells(root),
                root.getList("palette", Tag.TAG_COMPOUND), hut.getInt("x"), hut.getInt("y"), hut.getInt("z"));
    }

    static int[] xyz(final JsonElement element)
    {
        final JsonArray a = element.getAsJsonArray();
        return new int[] {a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()};
    }

    /** Is this position, relative to the hut, inside the box lo..hi (relative to the hut, bounds included)? */
    static boolean inside(final int[] lo, final int[] hi, final int x, final int y, final int z)
    {
        return x >= lo[0] && x <= hi[0] && y >= lo[1] && y <= hi[1] && z >= lo[2] && z <= hi[2];
    }

    @Test
    void indexAndFieldsDescribeTheSameFarms() throws Exception
    {
        final List<String> variants = variants();
        assertFalse(variants.isEmpty(), "index.txt lists no farm");
        assertEquals(new HashSet<>(variants), fields().keySet());
    }

    /**
     * The build tool (BuildMode, like Structurize) puts the plan's groundlevel layer on the block the player aims at, and
     * layer -1 when the plan has no such tag. Without the tag at the field's level, the medieval, dark oak and jungle farms
     * would have their field sunk in a pit; and a box grown downwards must not lift any farm onto a dirt stand.
     */
    @Test
    void everyFarmSitsWithItsFieldOnTheGround() throws Exception
    {
        final JsonObject fields = fields();
        final List<String> problems = new ArrayList<>();
        for (final String variant : variants())
        {
            final int yg = fields.getAsJsonObject(variant).get("yg").getAsInt();
            for (int level = 1; level <= 5; level++)
            {
                final Plan p = load(variant, level);
                final Set<Integer> ys = new HashSet<>();
                p.tagged("groundlevel").forEach(c -> ys.add(c.get(1)));
                if (!ys.equals(Set.of(yg)))
                {
                    problems.add(p.name + ": groundlevel tag(s) at y=" + ys + ", the field is at y=" + yg);
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void everyFarmHasItsFieldBehindTheBuilding() throws Exception
    {
        final JsonObject fields = fields();
        final List<String> problems = new ArrayList<>();
        for (final String variant : variants())
        {
            final JsonObject info = fields.getAsJsonObject(variant);
            final int yg = info.get("yg").getAsInt();
            final int[] lo = xyz(info.getAsJsonObject("box").get("lo"));
            final int[] hi = xyz(info.getAsJsonObject("box").get("hi"));
            final int[] glo = xyz(info.getAsJsonObject("grown").get("lo"));
            final int[] ghi = xyz(info.getAsJsonObject("grown").get("hi"));
            int previous = 0;
            for (int level = 1; level <= 5; level++)
            {
                final Plan p = load(variant, level);
                final String at = p.name + ": ";

                // the anchor: one farmer's hut, at the primary offset, the same for all 5 levels
                if (p.sx != ghi[0] - glo[0] + 1 || p.sy != ghi[1] - glo[1] + 1 || p.sz != ghi[2] - glo[2] + 1)
                {
                    problems.add(at + "size " + p.sx + "x" + p.sy + "x" + p.sz + " is not the shared box of fields.json");
                }
                if (p.hx != -glo[0] || p.hy != -glo[1] || p.hz != -glo[2])
                {
                    problems.add(at + "the hut is at " + p.hx + "," + p.hy + "," + p.hz + ", not at the offset of the shared box");
                }
                int huts = 0;
                for (int i = 0; i < p.cells.length; i++)
                {
                    final String block = p.palette.getCompound(p.cells[i]).getString("Name");
                    huts += block.equals(HUT) ? 1 : 0;
                    if (block.equals(SCARECROW))
                    {
                        problems.add(at + "a scarecrow is left at " + (i % p.sx) + "," + (i / (p.sx * p.sz)) + "," + (i / p.sx % p.sz));
                    }
                }
                if (huts != 1 || !HUT.equals(p.block(p.hx, p.hy, p.hz)))
                {
                    problems.add(at + huts + " farmer's hut(s), and " + p.block(p.hx, p.hy, p.hz) + " at the anchor");
                }

                // the field: tagged as fields.json says, growing, farmland with room above and a floor under it
                final Set<List<Integer>> tagged = p.tagged(TAG);
                final Set<List<Integer>> expected = new HashSet<>();
                for (final JsonElement cell : info.getAsJsonObject("levels").getAsJsonArray(String.valueOf(level)))
                {
                    final int[] c = xyz(cell);
                    expected.add(List.of(c[0], c[1], c[2]));
                }
                if (!tagged.equals(expected))
                {
                    problems.add(at + tagged.size() + " cell(s) tagged " + TAG + ", fields.json lists " + expected.size() + " others");
                }
                if (tagged.size() <= previous)
                {
                    problems.add(at + "the field has " + tagged.size() + " cell(s), not more than the level before (" + previous + ")");
                }
                previous = tagged.size();
                for (final List<Integer> c : tagged)
                {
                    final int x = c.get(0), y = c.get(1), z = c.get(2);
                    final String ground = p.relative(x, y, z);
                    final String above = p.relative(x, y + 1, z);
                    final String below = p.relative(x, y - 1, z);
                    if (!ground.equals("minecraft:farmland") || !(above.equals("minecraft:air") || above.equals("minecraft:cave_air"))
                            || !below.equals("structurize:blocksolidsubstitution"))
                    {
                        problems.add(at + "field cell " + c + " is " + ground + " under " + above + " over " + below);
                    }
                    if (inside(lo, hi, x, y, z))
                    {
                        problems.add(at + "field cell " + c + " lies inside the original building's box");
                    }
                }

                // the added ground: no air at the field's level or below it, so no trench and nothing floating
                for (int y = 0; y < p.sy; y++)
                {
                    if (y - p.hy > yg)
                    {
                        break;
                    }
                    for (int z = 0; z < p.sz; z++)
                    {
                        for (int x = 0; x < p.sx; x++)
                        {
                            if (!inside(lo, hi, x - p.hx, y - p.hy, z - p.hz) && AIR.contains(p.block(x, y, z)))
                            {
                                problems.add(at + "air in the added ground at " + (x - p.hx) + "," + (y - p.hy) + "," + (z - p.hz) + " (from the hut)");
                            }
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), problems.size() > 20 ? problems.subList(0, 20) : problems, problems.size() + " problem(s) in the farms");
    }
}
