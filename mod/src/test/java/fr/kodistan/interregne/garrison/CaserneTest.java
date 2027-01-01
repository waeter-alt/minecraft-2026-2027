package fr.kodistan.interregne.garrison;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.neoforged.fml.ModList;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The barracks as one building (point 15): its places and claim by level, and the merged blueprints of every converted
 * style (mod/tools/merge_barracks.py): read in place of MineColonies' files, one barracks hut at the anchor, no tower hut
 * left, one size for the five levels. Read as raw NBT: MineColonies' blocks are not registered in unit tests.
 */
class CaserneTest
{
    private static final String HUT = "minecolonies:blockhutbarracks";
    private static final String TOWER_HUT = "minecolonies:blockhutbarrackstower";
    /** A tower stands at least this many blocks above the barracks' ground level. */
    private static final int TOWER_RISE = 4;

    @Test
    void placesAreEightPerLevel()
    {
        assertEquals(0, Caserne.places(0));
        assertEquals(8, Caserne.places(1));
        assertEquals(16, Caserne.places(2));
        assertEquals(40, Caserne.places(5));
        assertEquals(40, Caserne.places(6), "no level beyond 5");
    }

    @Test
    void claimFollowsTheLevelOnly()
    {
        assertEquals(0, Caserne.claimRadius(0));
        for (int level = 1; level <= 5; level++)
        {
            assertTrue(Caserne.claimRadius(level) >= Caserne.claimRadius(Math.max(1, level - 1)), "claim never shrinks with the level");
        }
    }

    @Test
    void onlyConvertedBarracksAreReadFromUs()
    {
        assertEquals("/interregne_caserne/medievalspruce/military/barracks3.blueprint",
          Caserne.override(Path.of("blueprints", "minecolonies", "medievalspruce", "military", "barracks3.blueprint")));
        assertEquals("/interregne_caserne/medievalspruce/military/altbarracks1.blueprint",
          Caserne.override(Path.of("blueprints", "minecolonies", "medievalspruce", "military", "altbarracks1.blueprint")));
        assertEquals("/interregne_caserne/cavern/military/megahall/barracks5.blueprint",
          Caserne.override(Path.of("blueprints", "minecolonies", "cavern", "military", "megahall", "barracks5.blueprint")));
        assertNull(Caserne.override(Path.of("blueprints", "minecolonies", "nordic", "military", "altbarracks3.blueprint")), "nordic has no alt barracks");
        assertNull(Caserne.override(Path.of("blueprints", "minecolonies", "medievalspruce", "military", "barrackstower3.blueprint")));
        assertNull(Caserne.override(Path.of("blueprints", "minecolonies", "medievalspruce", "military", "guardtower3.blueprint")));
    }

    /** Every barracks MineColonies ships (its {@code barracks1}/{@code altbarracks1} files), as index keys. */
    private static Set<String> shippedBarracks() throws Exception
    {
        final var mod = ModList.get().getModFileById("minecolonies");
        assertNotNull(mod, "MineColonies is not loaded in the unit tests");
        final Path root = mod.getFile().findResource("blueprints", "minecolonies");
        try (Stream<Path> files = Files.walk(root))
        {
            return files.filter(f -> f.getFileName() != null && f.getFileName().toString().matches("(alt)?barracks1\\.blueprint"))
              .map(f -> root.relativize(f).toString().replace('\\', '/'))
              .map(f -> f.substring(0, f.length() - "1.blueprint".length()))
              .collect(Collectors.toSet());
        }
    }

    @Test
    void everyStyleHasItsBarracksConverted() throws Exception
    {
        final Set<String> shipped = shippedBarracks();
        assertEquals(30, shipped.size(), "MineColonies changed its barracks: rerun mod/tools/merge_barracks.py");
        assertEquals(shipped, Set.copyOf(Caserne.VARIANTS), "a style a player can choose has no merged barracks (mod/tools/merge_barracks.py)");
    }

    private static CompoundTag load(final String variant, final int level) throws Exception
    {
        final String path = "/interregne_caserne/" + variant + level + ".blueprint";
        try (InputStream in = CaserneTest.class.getResourceAsStream(path))
        {
            assertNotNull(in, path + " is missing: run mod/tools/merge_barracks.py");
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
    }

    private static String name(final ListTag palette, final int index)
    {
        return palette.getCompound(index).getString("Name");
    }

    @Test
    void mergedBlueprintsHoldOneHutAndNoTower() throws Exception
    {
        for (final String variant : Caserne.VARIANTS)
        {
            final CompoundTag first = load(variant, 1);
            for (int level = 1; level <= 5; level++)
            {
                final String what = variant + level;
                final CompoundTag tag = load(variant, level);
                assertEquals(first.getShort("size_x"), tag.getShort("size_x"), what + ": width");
                assertEquals(first.getShort("size_y"), tag.getShort("size_y"), what + ": height");
                assertEquals(first.getShort("size_z"), tag.getShort("size_z"), what + ": depth");
                final ListTag palette = tag.getList("palette", Tag.TAG_COMPOUND);
                final int[] packed = tag.getIntArray("blocks");
                final int sx = tag.getShort("size_x");
                final int sz = tag.getShort("size_z");
                final int volume = sx * tag.getShort("size_y") * sz;
                final CompoundTag offset = tag.getCompound("optional_data").getCompound("structurize").getCompound("primary_offset");
                final int anchor = (offset.getInt("y") * sz + offset.getInt("z")) * sx + offset.getInt("x");
                int huts = 0;
                for (int i = 0; i < volume; i++)
                {
                    final int value = packed[i / 2];
                    final String block = name(palette, i % 2 == 0 ? value >>> 16 : value & 0xFFFF);
                    assertTrue(!TOWER_HUT.equals(block), what + ": a tower hut is left");
                    if (HUT.equals(block))
                    {
                        huts++;
                        assertEquals(anchor, i, what + ": the barracks hut is not at the anchor");
                    }
                }
                assertEquals(1, huts, what + ": exactly one barracks hut");
                for (final Tag tile : tag.getList("tile_entities", Tag.TAG_COMPOUND))
                {
                    assertTrue(!((CompoundTag) tile).getString("type").equals("minecolonies:barrackstower"), what + ": a tower hut's data is left");
                }
            }
        }
    }

    /** The blocks of a blueprint as palette names, indexed (y * sz + z) * sx + x. */
    private static String[] blocks(final CompoundTag tag)
    {
        final ListTag palette = tag.getList("palette", Tag.TAG_COMPOUND);
        final int[] packed = tag.getIntArray("blocks");
        final String[] out = new String[tag.getShort("size_x") * tag.getShort("size_y") * tag.getShort("size_z")];
        for (int i = 0; i < out.length; i++)
        {
            out[i] = name(palette, i % 2 == 0 ? packed[i / 2] >>> 16 : packed[i / 2] & 0xFFFF);
        }
        return out;
    }

    private static int[] anchor(final CompoundTag tag)
    {
        final CompoundTag offset = tag.getCompound("optional_data").getCompound("structurize").getCompound("primary_offset");
        return new int[] {offset.getInt("x"), offset.getInt("y"), offset.getInt("z")};
    }

    /** The tower hut spots (x, z, relative to the barracks hut) of MineColonies' level 5 barracks of a variant. */
    private static List<int[]> towerSpots(final String variant) throws Exception
    {
        final Path file = ModList.get().getModFileById("minecolonies").getFile().findResource("blueprints", "minecolonies", variant + "5.blueprint");
        final CompoundTag tag;
        try (InputStream in = Files.newInputStream(file))
        {
            tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
        final String[] blocks = blocks(tag);
        final int sx = tag.getShort("size_x");
        final int sz = tag.getShort("size_z");
        final int[] o = anchor(tag);
        final List<int[]> spots = new ArrayList<>();
        for (int i = 0; i < blocks.length; i++)
        {
            if (TOWER_HUT.equals(blocks[i]))
            {
                spots.add(new int[] {i % sx - o[0], (i / sx) % sz - o[2]});
            }
        }
        return spots;
    }

    /** The ground level of a merged barracks, relative to its hut: the hut's {@code groundlevel} tag, else the bottom. */
    private static int ground(final CompoundTag tag)
    {
        final int[] o = anchor(tag);
        for (final Tag t : tag.getList("tile_entities", Tag.TAG_COMPOUND))
        {
            final CompoundTag tile = (CompoundTag) t;
            if (tile.getShort("x") == o[0] && tile.getShort("y") == o[1] && tile.getShort("z") == o[2])
            {
                for (final Tag pos : tile.getCompound("blueprintDataProvider").getList("posTagMap", Tag.TAG_COMPOUND))
                {
                    for (final Tag name : ((CompoundTag) pos).getList("tagNameList", Tag.TAG_COMPOUND))
                    {
                        if ("groundlevel".equals(((CompoundTag) name).getString("tagName")))
                        {
                            return ((CompoundTag) pos).getCompound("tagPos").getInt("y");
                        }
                    }
                }
            }
        }
        return -o[1];
    }

    /**
     * Point 15 (Duncan, 2026-12-02): the four towers stand from level 1 in every style, including those where MineColonies
     * draws them into the barracks over the levels (acacia, jungle, shire, spacewars, lostcity: merge_barracks.py
     * DRAWN_TOWERS). At every level, each tower spot of the level 5 barracks has a column at least {@code TOWER_RISE} blocks
     * above the ground near it, and no tower shrinks from one level to the next (one block of slack: MineColonies' own
     * fortress does it). This checks that a tower is there, not its look: that is what render_caserne.py is for.
     */
    @Test
    void fourTowersStandFromLevelOne() throws Exception
    {
        final int window = 2;
        for (final String variant : Caserne.VARIANTS)
        {
            final List<int[]> spots = towerSpots(variant);
            final int[] previous = new int[spots.size()];
            Arrays.fill(previous, Integer.MIN_VALUE + 1);
            for (int level = 1; level <= 5; level++)
            {
                final CompoundTag tag = load(variant, level);
                final String[] blocks = blocks(tag);
                final int sx = tag.getShort("size_x");
                final int sy = tag.getShort("size_y");
                final int sz = tag.getShort("size_z");
                final int[] o = anchor(tag);
                final int ground = ground(tag);
                for (int s = 0; s < spots.size(); s++)
                {
                    int top = Integer.MIN_VALUE + 1;
                    for (int x = spots.get(s)[0] - window; x <= spots.get(s)[0] + window; x++)
                    {
                        for (int z = spots.get(s)[1] - window; z <= spots.get(s)[1] + window; z++)
                        {
                            final int bx = x + o[0];
                            final int bz = z + o[2];
                            if (bx < 0 || bx >= sx || bz < 0 || bz >= sz)
                            {
                                continue;
                            }
                            for (int y = sy - 1; y >= 0; y--)
                            {
                                final String block = blocks[(y * sz + bz) * sx + bx];
                                if (!block.endsWith("air") && !block.startsWith("structurize:") && !block.endsWith("leaves"))
                                {
                                    top = Math.max(top, y - o[1] - ground);
                                    break;
                                }
                            }
                        }
                    }
                    final String what = variant + level + ", tower at " + spots.get(s)[0] + "," + spots.get(s)[1];
                    assertTrue(top >= TOWER_RISE, what + ": no tower (top " + top + " above the ground)");
                    assertTrue(top >= previous[s] - 1, what + ": the tower shrinks (" + previous[s] + " -> " + top + ")");
                    previous[s] = top;
                }
            }
        }
    }

    /** Same thresholds as mod/tools/check_flottants.py, which explains them. */
    private static final int PIECE = 8;
    private static final int VIDE = 3;
    private static final int PORTEE = 2;
    private static final int RAYON = 6;
    private static final Pattern LEGER = Pattern.compile("leaves|fence|_wall$|wall_compat|lantern|chain|torch|banner|carpet|vine|ladder|trapdoor|_pane|panel|glass|rope"
      + "|flower|grass$|sign|button|lever|rail|candle|cobweb|bars|light|barrier|scaffolding|post|water|mushroom|coral|moss|log_|roots|head|skull|pot");
    /** Built inside a cavern whose rock carries everything; neither style is offered to the players. */
    private static final Set<String> IN_THE_ROCK = Set.of("cavern", "truedwarven");

    private record Cell(int x, int y, int z)
    {
    }

    /**
     * Playtest 2026-12-30, the Japanese barracks: at levels 1 to 3 the towers hung in the air beside the body MineColonies only
     * draws later. They touched the next roof, so looking for detached pieces is not enough: a floor must also lie on, or
     * near, what stands under it. mod/tools/check_flottants.py --casernes prints where.
     */
    @Test
    void nothingFloats() throws Exception
    {
        final List<String> floating = new ArrayList<>();
        for (final String variant : Caserne.VARIANTS)
        {
            if (IN_THE_ROCK.contains(variant.substring(0, variant.indexOf('/'))))
            {
                continue;
            }
            for (int level = 1; level <= 5; level++)
            {
                final CompoundTag tag = load(variant, level);
                final String[] blocks = blocks(tag);
                final int sx = tag.getShort("size_x");
                final int sy = tag.getShort("size_y");
                final int sz = tag.getShort("size_z");
                final int[] o = anchor(tag);
                final int tagged = ground(tag);
                // No groundlevel tag: the row under the hut
                final int ground = o[1] + (tagged == -o[1] ? -1 : tagged);
                final Set<Cell> solid = new HashSet<>();
                final Set<Cell> heavy = new HashSet<>();
                for (int i = 0; i < blocks.length; i++)
                {
                    if (blocks[i].endsWith("air") || blocks[i].equals("structurize:blocksubstitution") || blocks[i].equals("minecraft:structure_void"))
                    {
                        continue;
                    }
                    final Cell c = new Cell(i % sx, i / (sx * sz), (i / sx) % sz);
                    solid.add(c);
                    if (!LEGER.matcher(blocks[i]).find())
                    {
                        heavy.add(c);
                    }
                }
                for (final List<Cell> part : groups(solid, 1))
                {
                    if (part.size() >= PIECE && part.stream().mapToInt(Cell::y).min().orElseThrow() > ground + 1)
                    {
                        floating.add(variant + level + ": " + part.size() + " detached blocks near " + fromHut(part.getFirst(), o));
                    }
                }
                for (final List<Cell> part : groups(overhanging(solid, heavy, ground, sx, sy, sz), 2))
                {
                    if (part.size() >= PIECE)
                    {
                        floating.add(variant + level + ": " + part.size() + " blocks hanging in the air near " + fromHut(part.getFirst(), o));
                    }
                }
            }
        }
        assertEquals(List.of(), floating, "pieces of barracks float (positions from the hut)");
    }

    private static String fromHut(final Cell c, final int[] o)
    {
        return (c.x() - o[0]) + " " + (c.y() - o[1]) + " " + (c.z() - o[2]);
    }

    /** Neighbouring cells together, corners included; {@code rise}: how far apart two cells may be in height. */
    private static List<List<Cell>> groups(final Set<Cell> cells, final int rise)
    {
        final Set<Cell> left = new HashSet<>(cells);
        final List<List<Cell>> out = new ArrayList<>();
        while (!left.isEmpty())
        {
            final Cell start = left.iterator().next();
            left.remove(start);
            final List<Cell> part = new ArrayList<>(List.of(start));
            for (int i = 0; i < part.size(); i++)
            {
                final Cell c = part.get(i);
                for (int dx = -1; dx <= 1; dx++)
                {
                    for (int dy = -rise; dy <= rise; dy++)
                    {
                        for (int dz = -1; dz <= 1; dz++)
                        {
                            final Cell next = new Cell(c.x() + dx, c.y() + dy, c.z() + dz);
                            if (left.remove(next))
                            {
                                part.add(next);
                            }
                        }
                    }
                }
            }
            out.add(part);
        }
        return out;
    }

    /** Heavy blocks over a void and too far from what is held, going up floor by floor from the ground. */
    private static Set<Cell> overhanging(final Set<Cell> solid, final Set<Cell> heavy, final int ground, final int sx, final int sy, final int sz)
    {
        final Set<Cell> far = new HashSet<>();
        boolean[][] held = new boolean[sx][sz];
        for (final boolean[] row : held)
        {
            Arrays.fill(row, true);
        }
        for (int y = ground + 1; y < sy; y++)
        {
            final boolean[][] now = new boolean[sx][sz];
            final boolean[][] under = new boolean[sx][sz];
            for (int x = 0; x < sx; x++)
            {
                for (int z = 0; z < sz; z++)
                {
                    now[x][z] = held[x][z] && solid.contains(new Cell(x, y, z));
                    under[x][z] = now[x][z] || held[x][z] && (y == ground + 1 || solid.contains(new Cell(x, y - 1, z)));
                }
            }
            for (int x = 0; x < sx; x++)
            {
                for (int z = 0; z < sz; z++)
                {
                    final Cell c = new Cell(x, y, z);
                    if (now[x][z] || !solid.contains(c))
                    {
                        continue;
                    }
                    if (hullDistance(under, x, z) <= PORTEE)
                    {
                        now[x][z] = true;
                    }
                    else if (heavy.contains(c) && y > ground + VIDE
                      && IntStream.rangeClosed(1, VIDE).noneMatch(d -> solid.contains(new Cell(c.x(), c.y() - d, c.z()))))
                    {
                        far.add(c);
                    }
                }
            }
            held = now;
        }
        return far;
    }

    /** Distance from (x, z) to the convex hull of the cells of {@code under} at most RAYON away, 0 inside. */
    private static double hullDistance(final boolean[][] under, final int x, final int z)
    {
        final List<int[]> near = new ArrayList<>();
        for (int i = Math.max(0, x - RAYON); i <= Math.min(under.length - 1, x + RAYON); i++)
        {
            for (int k = Math.max(0, z - RAYON); k <= Math.min(under[0].length - 1, z + RAYON); k++)
            {
                if (under[i][k])
                {
                    near.add(new int[] {i, k});
                }
            }
        }
        if (near.isEmpty())
        {
            return Double.MAX_VALUE;
        }
        final List<int[]> ring = new ArrayList<>(near.size() == 1 ? near : half(near));
        if (near.size() > 1)
        {
            ring.addAll(half(near.reversed()));
        }
        boolean inside = ring.size() > 2;
        double best = Double.MAX_VALUE;
        for (int i = 0; i < ring.size(); i++)
        {
            final int[] a = ring.get(i);
            final int[] b = ring.get((i + 1) % ring.size());
            final int ux = b[0] - a[0];
            final int uz = b[1] - a[1];
            inside &= ux * (z - a[1]) - uz * (x - a[0]) >= 0;
            final int n = ux * ux + uz * uz;
            final double t = n == 0 ? 0 : Math.clamp((double) ((x - a[0]) * ux + (z - a[1]) * uz) / n, 0, 1);
            best = Math.min(best, Math.hypot(a[0] + t * ux - x, a[1] + t * uz - z));
        }
        return inside ? 0 : best;
    }

    /** One side of the convex hull of sorted points, without its last point. */
    private static List<int[]> half(final List<int[]> points)
    {
        final List<int[]> out = new ArrayList<>();
        for (final int[] p : points)
        {
            while (out.size() > 1)
            {
                final int[] a = out.get(out.size() - 2);
                final int[] b = out.getLast();
                if ((b[0] - a[0]) * (p[1] - a[1]) - (b[1] - a[1]) * (p[0] - a[0]) > 0)
                {
                    break;
                }
                out.removeLast();
            }
            out.add(p);
        }
        return out.subList(0, out.size() - 1);
    }
}
