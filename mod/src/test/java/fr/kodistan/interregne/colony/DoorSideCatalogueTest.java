package fr.kodistan.interregne.colony;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.neoforged.fml.ModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link DoorSide} on every hut plan the catalogue can put down (tutoriel 1b, point 8): MineColonies' styles from its jar
 * (less the styles StylePacks.EXCLUDED hides, the huts CatalogueIndex hides, the barracks and farms our merged plans
 * replace), our pack {@code blueprints/interregne/}, the merged barracks {@code interregne_caserne/} and farms
 * {@code interregne_fermes/}.
 * <ul>
 * <li>On the four packs Duncan turned toward their door (those of BlueprintEntranceTest), the side is the one of the bay
 * rule ({@code entrance()}), at every level.</li>
 * <li>Where the bay rule alone gives another side, the plan is written to {@code build/doorside-desaccords.txt}: not a
 * failure, the bay rule was only ever proved on our four packs.</li>
 * <li>Every plan has a side, or is listed by hand in {@code doorside-sans-porte.txt} (test resource). The test never
 * fills that list: it writes what is missing to {@code build/doorside-sans-porte.txt} and fails. The list stays under 5 %
 * of the plans, holds none of our own pack, and no plan that has a side now.</li>
 * <li>The plans that only get the hut block's facing (rule FACADE) are written to {@code build/doorside-facade.txt}.</li>
 * </ul>
 */
class DoorSideCatalogueTest
{
    private static final String[] VALIDATED = {"commerce/relais", "regions/banque", "regions/depot", "mine/mine"};
    /** CatalogueIndex.HIDDEN, as hut blocks; the jar's barracks are offered only as their interregne_caserne merge. */
    private static final Set<String> HIDDEN_HUTS = Set.of("minecolonies:blockhutbuilder", "minecolonies:blockhutdeliveryman",
      "minecolonies:blockhutbarrackstower", "minecolonies:blockhutbarracks");
    private static final String OUR_PACK = "blueprints/interregne/";
    private static final double MAX_SANS_PORTE = 0.05;

    /**
     * Every hut plan read, with the side the bay rule gives it (null when it concludes nothing). Only these results are
     * kept, never the plans' grids: the whole catalogue's grids at once ran the test JVM out of its default heap.
     */
    private static final Map<String, Direction> PLANS = new TreeMap<>();
    private static final Map<String, DoorSide.Result> FOUND = new HashMap<>();

    @BeforeAll
    static void readCatalogue() throws Exception
    {
        final Set<String> excluded = excludedStyles();
        final Path jar = root("minecolonies", "blueprints", "minecolonies");
        final Map<String, String> styleNames = new HashMap<>();
        try (Stream<Path> styles = Files.list(jar))
        {
            for (final Path style : styles.toList())
            {
                final Path pack = style.resolve("pack.json");
                if (Files.exists(pack))
                {
                    styleNames.put(name(style), JsonParser.parseString(Files.readString(pack)).getAsJsonObject().get("name").getAsString());
                }
            }
        }
        final Set<String> farms = new HashSet<>(lines("/interregne_fermes/index.txt"));
        read(jar, "blueprints/minecolonies/", path -> {
            final String style = path.substring(0, path.indexOf('/'));
            return !excluded.contains(styleNames.get(style)) && !farms.contains(path.replaceAll("\\d+\\.blueprint$", ""));
        }, true);
        read(root("interregne", "blueprints", "interregne"), OUR_PACK, path -> true, false);
        for (final String merged : new String[] {"interregne_caserne", "interregne_fermes"})
        {
            read(root("interregne", merged), merged + "/", path -> {
                final String style = path.substring(0, path.indexOf('/'));
                return !excluded.contains(styleNames.get(style));
            }, false);
        }
        final Map<DoorSide.Rule, Integer> byRule = new EnumMap<>(DoorSide.Rule.class);
        FOUND.values().stream().filter(r -> r != null).forEach(r -> byRule.merge(r.rule(), 1, Integer::sum));
        System.out.println("DoorSide: " + PLANS.size() + " hut plans, " + byRule + ", without a side "
          + FOUND.values().stream().filter(r -> r == null).count());
    }

    private interface Keep
    {
        boolean test(String path);
    }

    private static void read(final Path dir, final String label, final Keep keep, final boolean skipHidden) throws Exception
    {
        try (Stream<Path> files = Files.walk(dir))
        {
            for (final Path file : files.filter(f -> f.toString().endsWith(".blueprint")).toList())
            {
                final String path = dir.relativize(file).toString().replace('\\', '/');
                if (!keep.test(path))
                {
                    continue;
                }
                final CompoundTag root;
                try (InputStream in = Files.newInputStream(file))
                {
                    root = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
                }
                final NbtGrid grid = NbtGrid.of(root);
                if (grid == null || skipHidden && HIDDEN_HUTS.contains(grid.hutBlock()))
                {
                    continue;
                }
                PLANS.put(label + path, bay(grid));
                FOUND.put(label + path, DoorSide.find(grid));
            }
        }
    }

    private static String name(final Path path)
    {
        final String name = path.getFileName().toString();
        return name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
    }

    /** A folder of a loaded mod, in its jar or its build output (as CaserneTest reads MineColonies). */
    private static Path root(final String modId, final String... path)
    {
        final var mod = ModList.get().getModFileById(modId);
        assertNotNull(mod, modId + " is not loaded in the unit tests");
        final Path root = mod.getFile().findResource(path);
        assertTrue(Files.isDirectory(root), String.join("/", path) + " is missing from " + modId);
        return root;
    }

    private static List<String> lines(final String resource) throws Exception
    {
        try (InputStream in = DoorSideCatalogueTest.class.getResourceAsStream(resource))
        {
            assertNotNull(in, resource + " is missing");
            final List<String> out = new ArrayList<>();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)))
            {
                String line;
                while ((line = reader.readLine()) != null)
                {
                    line = line.strip();
                    if (!line.isEmpty() && !line.startsWith("#"))
                    {
                        out.add(line);
                    }
                }
            }
            return out;
        }
    }

    /** StylePacks.EXCLUDED, read rather than copied so the two never drift apart. */
    @SuppressWarnings("unchecked")
    private static Set<String> excludedStyles() throws Exception
    {
        final Field field = Class.forName("fr.kodistan.interregne.client.catalogue.StylePacks").getDeclaredField("EXCLUDED");
        field.setAccessible(true);
        return (Set<String>) field.get(null);
    }

    private static void write(final String file, final List<String> lines) throws Exception
    {
        // The unit tests run in build/minecraft-junit: write next to it, in mod/build
        final Path here = Path.of("").toAbsolutePath();
        final Path out = ("minecraft-junit".equals(here.getFileName().toString()) ? here.getParent() : here.resolve("build")).resolve(file);
        Files.createDirectories(out.getParent());
        Files.write(out, lines, StandardCharsets.UTF_8);
    }

    /**
     * The bay rule alone, as {@code entrance()} in mod/tools/check_blueprints.py and BlueprintEntranceTest: walking out
     * of the hut the way it faces, the last cell with something over it and a wall or pillar within 3 blocks on both
     * sides. Gives the hut's facing when there is such a bay, null otherwise. The forecourt check is left out: it is
     * about lining a road up, not about where the door is.
     */
    static Direction bay(final DoorSide.BlockGrid g)
    {
        final Direction facing = DoorSide.hutFacing(g);
        if (facing == null)
        {
            return null;
        }
        final BlockPos hut = g.hut();
        final int dx = facing.getStepX();
        final int dz = facing.getStepZ();
        final int hy = hut.getY();
        boolean bay = false;
        for (int x = hut.getX() + dx, z = hut.getZ() + dz; x >= 0 && x < g.sizeX() && z >= 0 && z < g.sizeZ(); x += dx, z += dz)
        {
            if (!passable(g, x, hy, z) || !passable(g, x, hy + 1, z))
            {
                return null;
            }
            boolean covered = false;
            for (int y = hy + 2; y < g.sizeY() && !covered; y++)
            {
                covered = !empty(g, x, y, z);
            }
            boolean sides = true;
            for (final int s : new int[] {1, -1})
            {
                boolean wall = false;
                for (int k = 1; k <= 3 && !wall; k++)
                {
                    final int wx = x + s * dz * k;
                    final int wz = z + s * dx * k;
                    if (wx >= 0 && wx < g.sizeX() && wz >= 0 && wz < g.sizeZ())
                    {
                        wall = !passable(g, wx, hy, wz) || !passable(g, wx, hy + 1, wz);
                    }
                }
                sides &= wall;
            }
            bay |= covered && sides;
        }
        return bay ? facing : null;
    }

    private static final Set<String> EMPTY = Set.of("minecraft:air", "minecraft:cave_air", "structurize:blocksubstitution");
    private static final String[] FREE = {"_door", "fence_gate", "ladder", "banner", "carpet", "button", "pressure_plate", "_sign", "torch"};

    private static boolean empty(final DoorSide.BlockGrid g, final int x, final int y, final int z)
    {
        return y >= g.sizeY() || EMPTY.contains(g.name(x, y, z));
    }

    private static boolean passable(final DoorSide.BlockGrid g, final int x, final int y, final int z)
    {
        if (y >= g.sizeY())
        {
            return true;
        }
        final String name = g.name(x, y, z);
        if (EMPTY.contains(name))
        {
            return true;
        }
        if (name.endsWith("_trapdoor"))
        {
            return "true".equals(g.property(x, y, z, "open"));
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

    @Test
    void ourValidatedPacksGetTheSideOfTheirBayAtEveryLevel()
    {
        final List<String> problems = new ArrayList<>();
        for (final String pack : VALIDATED)
        {
            for (int level = 1; level <= 5; level++)
            {
                final String plan = OUR_PACK + "interregne/" + pack + level + ".blueprint";
                if (!PLANS.containsKey(plan))
                {
                    problems.add(plan + ": not read as a hut plan");
                    continue;
                }
                final Direction expected = PLANS.get(plan);
                final DoorSide.Result found = FOUND.get(plan);
                if (expected == null || found == null || found.side() != expected)
                {
                    problems.add(plan + ": DoorSide " + found + ", bay rule " + expected);
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void disagreementsWithTheBayRuleAreWrittenOut() throws Exception
    {
        final List<String> out = new ArrayList<>();
        int compared = 0;
        for (final Map.Entry<String, Direction> plan : PLANS.entrySet())
        {
            final Direction bay = plan.getValue();
            if (bay == null)
            {
                continue;
            }
            compared++;
            final DoorSide.Result found = FOUND.get(plan.getKey());
            if (found == null || found.side() != bay)
            {
                out.add(plan.getKey() + " | DoorSide " + (found == null ? "aucun" : found.side() + " (" + found.rule() + " " + found.cell().toShortString() + ")")
                  + " | baie " + bay);
            }
        }
        out.add(0, "# " + out.size() + " désaccords sur " + compared + " plans où la règle de la baie conclut (" + PLANS.size() + " plans de hutte)");
        write("doorside-desaccords.txt", out);
        System.out.println("DoorSide: " + out.get(0).substring(2));
    }

    @Test
    void everyPlanHasASideOrIsListedByHand() throws Exception
    {
        final List<String> listed = lines("/doorside-sans-porte.txt");
        final List<String> missing = new ArrayList<>();
        for (final String plan : PLANS.keySet())
        {
            if (FOUND.get(plan) == null)
            {
                missing.add(plan);
            }
        }
        write("doorside-sans-porte.txt", missing);
        final List<String> problems = new ArrayList<>();
        for (final String plan : missing)
        {
            if (!listed.contains(plan))
            {
                problems.add(plan + ": no side and not in doorside-sans-porte.txt (see build/doorside-sans-porte.txt)");
            }
        }
        for (final String plan : listed)
        {
            if (plan.startsWith(OUR_PACK))
            {
                problems.add(plan + ": our own pack must have a door");
            }
            else if (!PLANS.containsKey(plan))
            {
                problems.add(plan + ": listed but not a hut plan of the catalogue");
            }
            else if (FOUND.get(plan) != null)
            {
                problems.add(plan + ": listed but has a side now (" + FOUND.get(plan) + "): remove it from the list");
            }
        }
        if (listed.size() > MAX_SANS_PORTE * PLANS.size())
        {
            problems.add("doorside-sans-porte.txt lists " + listed.size() + " plans, more than 5 % of " + PLANS.size());
        }
        System.out.println("DoorSide: " + listed.size() + " plans in SANS_PORTE out of " + PLANS.size());
        assertEquals(List.of(), problems);
    }

    /**
     * The plans DoorSide gives the hut block's facing because nothing roofs their way out: a guess the conception (2.10)
     * did not plan, so they are written to {@code build/doorside-facade.txt} for the report rather than left unseen.
     */
    @Test
    void facadePlansAreWrittenOut() throws Exception
    {
        final List<String> out = new ArrayList<>();
        for (final Map.Entry<String, DoorSide.Result> found : new TreeMap<>(FOUND).entrySet())
        {
            final DoorSide.Result result = found.getValue();
            if (result != null && result.rule() == DoorSide.Rule.FACADE)
            {
                out.add(found.getKey() + " | " + result.side());
            }
        }
        final long ours = out.stream().filter(line -> line.startsWith(OUR_PACK)).count();
        out.add(0, "# " + out.size() + " plans sur " + PLANS.size() + " ont le côté du bloc de hutte (règle FACADE, devinée), dont "
          + ours + " de notre pack");
        write("doorside-facade.txt", out);
        System.out.println("DoorSide: " + out.get(0).substring(2));
    }

    /** Warnings only: MineColonies' own plans sometimes move their entrance from one level to the next. */
    @Test
    void sameSideAtEveryLevel()
    {
        final Map<String, Map<Integer, Direction>> byBuilding = new LinkedHashMap<>();
        for (final Map.Entry<String, DoorSide.Result> found : FOUND.entrySet())
        {
            if (found.getValue() == null)
            {
                continue;
            }
            final String plan = found.getKey();
            final String base = plan.replaceAll("\\d+\\.blueprint$", "");
            final String digits = plan.substring(base.length()).replace(".blueprint", "");
            final int level = digits.isEmpty() ? 1 : Integer.parseInt(digits);
            byBuilding.computeIfAbsent(base, k -> new TreeMap<>()).put(level, found.getValue().side());
        }
        int moving = 0;
        for (final Map.Entry<String, Map<Integer, Direction>> building : byBuilding.entrySet())
        {
            if (new HashSet<>(building.getValue().values()).size() > 1)
            {
                moving++;
                if (building.getKey().startsWith(OUR_PACK))
                {
                    System.out.println("AVERTISSEMENT DoorSide: " + building.getKey() + " change de côté selon le niveau " + building.getValue());
                }
            }
        }
        System.out.println("DoorSide: " + moving + " bâtiments sur " + byBuilding.size() + " changent de côté d'un niveau à l'autre");
        assertTrue(byBuilding.size() > 0);
    }
}
