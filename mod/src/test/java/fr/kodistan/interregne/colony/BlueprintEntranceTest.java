package fr.kodistan.interregne.colony;

import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The door of the Relais, the Banque and the Dépôt is on the front edge of their shared box, at the same place on
 * every level (playtest 2026-11-29, point 5b: the door sat in the middle of the level-5 box, so no road could be lined
 * up with it and every upgrade moved it). Same rule as {@code entrance()} in mod/tools/check_blueprints.py: walking
 * out of the hut the way it faces, the door bay is the last cell with something over it and a wall or pillar on both
 * sides; at most {@link #DEPTH} blocks lie between it and the edge, with a floor (the forecourt) all the way.
 * <p>
 * Reads the palette by name, not through Blueprint: Create is not loaded in the unit tests (see BlueprintGroundTest).
 */
class BlueprintEntranceTest
{
    private static final String[] PACKS = {"commerce/relais", "regions/banque", "regions/depot", "mine/mine", "ecurie/ecurie"};
    private static final int DEPTH = 2;
    private static final int FLANK = 3;
    private static final Set<String> EMPTY = Set.of("minecraft:air", "minecraft:cave_air", "structurize:blocksubstitution");
    private static final String[] FREE = {"_door", "fence_gate", "ladder", "banner", "carpet", "button", "pressure_plate", "_sign", "torch"};

    /** One level: its blocks by palette entry, and where the hut is. */
    private record Level(int sx, int sy, int sz, int[] cells, ListTag palette, int hx, int hy, int hz)
    {
        CompoundTag at(final int x, final int y, final int z)
        {
            return palette.getCompound(cells[(y * sz + z) * sx + x]);
        }

        boolean empty(final int x, final int y, final int z)
        {
            return EMPTY.contains(at(x, y, z).getString("Name"));
        }

        boolean passable(final int x, final int y, final int z)
        {
            final CompoundTag block = at(x, y, z);
            final String name = block.getString("Name");
            if (EMPTY.contains(name))
            {
                return true;
            }
            if (name.endsWith("_trapdoor"))
            {
                return "true".equals(block.getCompound("Properties").getString("open"));
            }
            for (final String word : FREE)
            {
                if (name.contains(word))
                {
                    return true;
                }
            }
            return false;
        }
    }

    private static Level load(final String path) throws Exception
    {
        try (InputStream in = BlueprintEntranceTest.class.getResourceAsStream("/blueprints/interregne/interregne/" + path + ".blueprint"))
        {
            assertNotNull(in, path + ".blueprint is missing from the resources");
            return level(NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap()));
        }
    }

    private static Level level(final CompoundTag root)
    {
        final int sx = root.getShort("size_x");
        final int sy = root.getShort("size_y");
        final int sz = root.getShort("size_z");
        final int[] packed = root.getIntArray("blocks");
        final int[] cells = new int[sx * sy * sz];
        // two palette indexes per int, high half first, index = (y * sizeZ + z) * sizeX + x
        for (int i = 0; i < cells.length; i++)
        {
            cells[i] = (i % 2 == 0 ? packed[i / 2] >>> 16 : packed[i / 2]) & 0xFFFF;
        }
        final CompoundTag hut = root.getCompound("optional_data").getCompound("structurize").getCompound("primary_offset");
        return new Level(sx, sy, sz, cells, root.getList("palette", Tag.TAG_COMPOUND), hut.getInt("x"), hut.getInt("y"), hut.getInt("z"));
    }

    /** The part of a level inside the box lo..hi, relative to the hut (bounds included). */
    private static Level crop(final Level l, final int[] lo, final int[] hi)
    {
        final int sx = hi[0] - lo[0] + 1;
        final int sy = hi[1] - lo[1] + 1;
        final int sz = hi[2] - lo[2] + 1;
        final int[] cells = new int[sx * sy * sz];
        for (int y = 0; y < sy; y++)
        {
            for (int z = 0; z < sz; z++)
            {
                for (int x = 0; x < sx; x++)
                {
                    cells[(y * sz + z) * sx + x] = l.cells[((y + lo[1] + l.hy) * l.sz + z + lo[2] + l.hz) * l.sx + x + lo[0] + l.hx];
                }
            }
        }
        return new Level(sx, sy, sz, cells, l.palette, -lo[0], -lo[1], -lo[2]);
    }

    private static final Pattern POSITION = Pattern.compile("(-?\\d+),(-?\\d+),(-?\\d+)");

    /** What {@link #entrance} found, with every position given from the hut, so two boxes can be compared. */
    private static String fromTheHut(final Object found, final Level l)
    {
        if (found instanceof int[] bay)
        {
            return "door bay at " + (bay[0] - l.hx) + "," + (bay[1] - l.hz) + " from the hut, " + bay[2] + " block(s) from the front edge";
        }
        final Matcher m = POSITION.matcher((String) found);
        final StringBuilder out = new StringBuilder();
        while (m.find())
        {
            m.appendReplacement(out, (Integer.parseInt(m.group(1)) - l.hx) + "," + (Integer.parseInt(m.group(2)) - l.hy) + ","
                    + (Integer.parseInt(m.group(3)) - l.hz));
        }
        return m.appendTail(out) + " (from the hut)";
    }

    /**
     * @return {x, z, blocks to the front edge} of the door bay, or a description of what is wrong.
     */
    private static Object entrance(final Level l)
    {
        final String facing = l.at(l.hx, l.hy, l.hz).getCompound("Properties").getString("facing");
        final int dx = "east".equals(facing) ? 1 : "west".equals(facing) ? -1 : 0;
        final int dz = "south".equals(facing) ? 1 : "north".equals(facing) ? -1 : 0;
        if (dx == 0 && dz == 0)
        {
            return "the hut has no horizontal facing";
        }
        final List<int[]> path = new ArrayList<>();
        for (int x = l.hx + dx, z = l.hz + dz; x >= 0 && x < l.sx && z >= 0 && z < l.sz; x += dx, z += dz)
        {
            path.add(new int[] {x, z});
        }
        int bay = -1;
        for (int i = 0; i < path.size(); i++)
        {
            final int x = path.get(i)[0];
            final int z = path.get(i)[1];
            if (!l.passable(x, l.hy, z) || !l.passable(x, l.hy + 1, z))
            {
                return "the way out of the hut is blocked at " + x + "," + l.hy + "," + z;
            }
            boolean covered = false;
            for (int y = l.hy + 2; y < l.sy && !covered; y++)
            {
                covered = !l.empty(x, y, z);
            }
            boolean sides = true;
            for (final int s : new int[] {1, -1})
            {
                boolean wall = false;
                for (int k = 1; k <= FLANK && !wall; k++)
                {
                    final int wx = x + s * dz * k;
                    final int wz = z + s * dx * k;
                    if (wx >= 0 && wx < l.sx && wz >= 0 && wz < l.sz)
                    {
                        wall = !l.passable(wx, l.hy, wz) || !l.passable(wx, l.hy + 1, wz);
                    }
                }
                sides &= wall;
            }
            if (covered && sides)
            {
                bay = i;
            }
        }
        if (bay < 0)
        {
            return "no door bay on the way out of the hut";
        }
        for (int i = bay; i < path.size(); i++)
        {
            if (l.empty(path.get(i)[0], l.hy - 1, path.get(i)[1]))
            {
                return "no forecourt between the door and the edge at " + path.get(i)[0] + "," + (l.hy - 1) + "," + path.get(i)[1];
            }
        }
        return new int[] {path.get(bay)[0], path.get(bay)[1], path.size() - 1 - bay};
    }

    @Test
    void theDoorIsOnTheFrontEdgeAtTheSamePlaceOnEveryLevel() throws Exception
    {
        final List<String> problems = new ArrayList<>();
        for (final String pack : PACKS)
        {
            String first = null;
            for (int level = 1; level <= 5; level++)
            {
                final Object found = entrance(load(pack + level));
                if (!(found instanceof int[] bay))
                {
                    problems.add(pack + level + ": " + found);
                    continue;
                }
                if (bay[2] > DEPTH)
                {
                    problems.add(pack + level + ": the door is " + bay[2] + " blocks from the front edge (at most " + DEPTH + ")");
                }
                final String where = bay[0] + "," + bay[1];
                if (first == null)
                {
                    first = where;
                }
                else if (!first.equals(where))
                {
                    problems.add(pack + level + ": the door is at " + where + ", level 1 has it at " + first);
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    /**
     * The farms of interregne_fermes keep MineColonies' building, whose door often fails the rule above (question Q2 of
     * the fermes-champ chantier): no regression only. The entrance found in each farm is the one found in the same plan
     * cut down to the original building's box (fields.json), so the field added behind never moves nor blocks the door.
     */
    @Test
    void theFarmFieldLeavesTheDoorAsItWas() throws Exception
    {
        final JsonObject fields = FarmBlueprintTest.fields();
        final List<String> problems = new ArrayList<>();
        for (final String variant : FarmBlueprintTest.variants())
        {
            final JsonObject box = fields.getAsJsonObject(variant).getAsJsonObject("box");
            final int[] lo = FarmBlueprintTest.xyz(box.get("lo"));
            final int[] hi = FarmBlueprintTest.xyz(box.get("hi"));
            for (int level = 1; level <= 5; level++)
            {
                final Level farm = level(FarmBlueprintTest.root(variant, level));
                final Level original = crop(farm, lo, hi);
                final String now = fromTheHut(entrance(farm), farm);
                final String before = fromTheHut(entrance(original), original);
                if (!now.equals(before))
                {
                    problems.add(variant + level + ": " + now + ", the original building gives " + before);
                }
            }
        }
        assertEquals(List.of(), problems);
    }
}
