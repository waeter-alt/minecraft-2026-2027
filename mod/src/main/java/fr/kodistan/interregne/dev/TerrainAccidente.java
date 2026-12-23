package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * Scenario {@code terrain-accidente} (chantier terraformation, vague 0): on a world of normal terrain just generated from a
 * fixed seed (tools/monde_accidente.sh), finds a spot where a town can be founded on flat ground with, within reach of its
 * first territory, the kinds of ground a player meets: a gentle slope, a steep slope, a dense forest, a hollow (ravine, sink)
 * and a shore. Every spot is a square of {@link #SIDE} blocks judged by measure (natural ground of each column, read through
 * the trees by {@link Terrain#probe}), never by eye. The flat spot becomes the world spawn (radius 0); the spots are written,
 * with their measures, into {@code interregne_terrain_accidente.txt} at the root of the world, where the scenario
 * {@code terrain-avant} and the doc read them.
 * <p>
 * Terraformation v2 adds two spots around the same flat one, looked for once the first ones are chosen so that those never
 * move: {@code raide16} (a slope of about 16 blocks of relief over the square, the refusal of Duncan's screen 7) and
 * {@code creux24} (a wooded hollow of about 24). When the hollow found has fewer than {@link #BOISE} trunks, oaks are planted
 * on it ({@code /place feature}) and the line says so.
 * <p>
 * Keys: {@code rayon} (half side of the square scanned around the original spawn, default 224), {@code portee} (largest
 * distance on each axis between the flat spot and another one, default 56: the whole square stays inside the 5 chunks a new
 * town claims).
 */
final class TerrainAccidente implements ScenarioRunner.WithoutColony
{
    /** Side of a spot: a level 1 building of the first huts fits, with a little room around. */
    static final int SIDE = 15;
    static final String FILE = "interregne_terrain_accidente.txt";
    private static final int STEP = 3;
    /** Least distance between the centres of two spots, and between the flat spot and any other one. */
    private static final int APART = 24;
    private static final int NEAR = 26;
    static final String RAIDE = "raide16";
    static final String CREUX_BOISE = "creux24";
    /** Trunks on its square for the hollow to count as wooded. */
    private static final int BOISE = 6;
    /**
     * Second reach tried for an added spot the first reach does not hold: the town's territory goes 5 chunks around the
     * town hall's chunk (80 blocks at least), so a small building 72 blocks away still stands inside it.
     */
    private static final int LOIN = 72;

    /** The kinds of spot, scarcest first: the greedy pick serves them in this order. */
    enum Kind
    {
        CREUX("creux"), RIVE("rive"), FORTE("pente forte"), FORET("forêt dense"), DOUCE("pente douce");

        final String label;

        Kind(final String label)
        {
            this.label = label;
        }
    }

    /** A measured square: centre column, its ground height there, and what was read over the whole square. */
    record Spot(String kind, int x, int y, int z, int min, int max, int water, int trunks, int hollow, double score)
    {
        int relief()
        {
            return max - min;
        }

        String describe()
        {
            return String.format(Locale.ROOT, "%s centre %d %d %d : sol de Y %d à Y %d (dénivelé %d), %d colonnes d'eau sur %d, %d troncs, creux de %d",
              kind, x, y, z, min, max, relief(), water, SIDE * SIDE, trunks, hollow);
        }
    }

    private final List<String> lines = new ArrayList<>();

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        final Properties props = ScenarioRunner.request();
        final int radius = Integer.parseInt(props.getProperty("rayon", "224").trim());
        final int reach = Integer.parseInt(props.getProperty("portee", "56").trim());
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), "gamerule spawnRadius 0");

        final BlockPos origin = level.getSharedSpawnPos();
        final int x0 = origin.getX() - radius;
        final int z0 = origin.getZ() - radius;
        final int n = radius * 2 + 1;
        final long started = System.currentTimeMillis();
        for (int cx = x0 >> 4; cx <= x0 + n - 1 >> 4; cx++)
        {
            for (int cz = z0 >> 4; cz <= z0 + n - 1 >> 4; cz++)
            {
                level.getChunk(cx, cz);
            }
        }
        final int[][] ground = new int[n][n];
        final boolean[][] water = new boolean[n][n];
        final boolean[][] trunk = new boolean[n][n];
        for (int i = 0; i < n; i++)
        {
            for (int j = 0; j < n; j++)
            {
                final Terrain.Probe probe = Terrain.probe(level, x0 + i, z0 + j);
                ground[i][j] = probe.ground();
                water[i][j] = probe.water();
                final BlockPos above = new BlockPos(x0 + i, probe.ground() + 1, z0 + j);
                final BlockState state = level.getBlockState(above);
                trunk[i][j] = !probe.water() && state.is(BlockTags.LOGS) && Terrain.treeLog(level, above);
            }
        }
        lines.add("terrain lu : " + n + " x " + n + " colonnes autour de l'apparition d'origine " + origin.toShortString() + " en "
                    + (System.currentTimeMillis() - started) / 1000 + " s");

        final List<Spot> flats = new ArrayList<>();
        final List<List<Spot>> byKind = new ArrayList<>();
        for (int k = 0; k < Kind.values().length; k++)
        {
            byKind.add(new ArrayList<>());
        }
        final int half = SIDE / 2;
        for (int i = half; i < n - half; i += STEP)
        {
            for (int j = half; j < n - half; j += STEP)
            {
                final Spot flat = judge(null, ground, water, trunk, i, j, x0, z0);
                if (flat != null)
                {
                    flats.add(flat);
                }
                for (final Kind kind : Kind.values())
                {
                    final Spot spot = judge(kind, ground, water, trunk, i, j, x0, z0);
                    if (spot != null)
                    {
                        byKind.get(kind.ordinal()).add(spot);
                    }
                }
            }
        }
        lines.add("candidats : " + flats.size() + " plats" + countList(byKind));
        flats.sort(Comparator.comparingDouble(s -> Math.hypot(s.x() - origin.getX(), s.z() - origin.getZ())));

        for (final Spot flat : flats)
        {
            final List<Spot> picked = pick(flat, byKind, reach);
            if (picked == null)
            {
                continue;
            }
            final BlockPos spawn = new BlockPos(flat.x(), flat.y() + 1, flat.z());
            level.setDefaultSpawnPos(spawn, 0.0F);
            final List<String> file = new ArrayList<>();
            file.add("# Emplacements types du monde Terrain_accidente, mesurés par le scénario terrain-accidente (dev/TerrainAccidente)");
            file.add("# type x y z : centre d'un carré de " + SIDE + " x " + SIDE + " blocs, y = sol naturel de la colonne du centre");
            file.add(line("plat", flat));
            lines.add("PASS emplacement " + flat.describe() + ", point d'apparition fixé en " + spawn.toShortString());
            for (final Spot spot : picked)
            {
                file.add(line(key(spot.kind()), spot));
                lines.add("PASS emplacement " + spot.describe() + String.format(Locale.ROOT, ", à %.0f blocs du plat", Math.hypot(spot.x() - flat.x(), spot.z() - flat.z())));
            }
            final List<Spot> taken = new ArrayList<>(picked);
            for (final String key : List.of(RAIDE, CREUX_BOISE))
            {
                Spot extra = extra(key, flat, taken, ground, water, trunk, x0, z0, reach, reach >= LOIN);
                if (extra == null && reach < LOIN)
                {
                    extra = extra(key, flat, taken, ground, water, trunk, x0, z0, LOIN, true);
                }
                if (extra == null)
                {
                    continue;
                }
                if (key.equals(CREUX_BOISE) && extra.trunks() < BOISE)
                {
                    extra = boiser(level, extra);
                }
                taken.add(extra);
                file.add(line(key, extra));
                lines.add("PASS emplacement " + extra.describe() + String.format(Locale.ROOT, ", à %.0f blocs du plat", Math.hypot(extra.x() - flat.x(), extra.z() - flat.z())));
            }
            try
            {
                Files.write(server.getWorldPath(LevelResource.ROOT).resolve(FILE), file, StandardCharsets.UTF_8);
            }
            catch (final IOException e)
            {
                lines.add("FAIL " + FILE + " non écrit : " + e);
                return List.of();
            }
            final boolean ok = level.getSharedSpawnPos().equals(spawn);
            lines.add((ok ? "PASS " : "FAIL ") + "point d'apparition " + level.getSharedSpawnPos().toShortString() + " (rayon 0), emplacements dans " + FILE);
            server.saveEverything(true, true, true);
            return List.of();
        }
        lines.add("FAIL aucun plat de ce monde n'a tous les types de terrain à moins de " + reach + " blocs (sur chaque axe) : autre graine");
        return List.of();
    }

    private static String countList(final List<List<Spot>> byKind)
    {
        final StringBuilder out = new StringBuilder();
        for (final Kind kind : Kind.values())
        {
            out.append(", ").append(byKind.get(kind.ordinal()).size()).append(' ').append(kind.label);
        }
        return out.toString();
    }

    static String key(final String label)
    {
        return switch (label)
        {
            case "pente douce" -> "douce";
            case "pente forte" -> "forte";
            case "forêt dense" -> "foret";
            default -> label;
        };
    }

    private static String line(final String key, final Spot spot)
    {
        return String.format(Locale.ROOT, "%s %d %d %d    # dénivelé %d (Y %d..%d), eau %d, troncs %d, creux %d", key, spot.x(), spot.y(), spot.z(),
          spot.relief(), spot.min(), spot.max(), spot.water(), spot.trunks(), spot.hollow());
    }

    /**
     * The other kinds around this flat spot, scarcest first, each the best of its kind still free; null when one is missing.
     */
    @Nullable
    private static List<Spot> pick(final Spot flat, final List<List<Spot>> byKind, final int reach)
    {
        final List<Spot> picked = new ArrayList<>();
        for (final Kind kind : Kind.values())
        {
            Spot best = null;
            for (final Spot spot : byKind.get(kind.ordinal()))
            {
                if (Math.abs(spot.x() - flat.x()) > reach || Math.abs(spot.z() - flat.z()) > reach
                      || Math.hypot(spot.x() - flat.x(), spot.z() - flat.z()) < NEAR)
                {
                    continue;
                }
                boolean free = true;
                for (final Spot other : picked)
                {
                    if (Math.hypot(spot.x() - other.x(), spot.z() - other.z()) < APART)
                    {
                        free = false;
                        break;
                    }
                }
                if (free && (best == null || spot.score() < best.score()))
                {
                    best = spot;
                }
            }
            if (best == null)
            {
                return null;
            }
            picked.add(best);
        }
        return picked;
    }

    /**
     * The best square of this added kind within reach of the flat spot and clear of the spots already taken, or null (with
     * a FAIL line that lists the nearest misses). Every column is tried, not one in {@link #STEP}: these reliefs are scarce.
     */
    @Nullable
    private Spot extra(final String key, final Spot flat, final List<Spot> taken, final int[][] ground, final boolean[][] water, final boolean[][] trunk,
      final int x0, final int z0, final int reach, final boolean last)
    {
        final int half = SIDE / 2;
        final int n = ground.length;
        final boolean raide = key.equals(RAIDE);
        final int target = raide ? 16 : 24;
        Spot best = null;
        final List<Spot> misses = new ArrayList<>();
        for (int i = Math.max(half, flat.x() - x0 - reach); i <= Math.min(n - half - 1, flat.x() - x0 + reach); i++)
        {
            for (int j = Math.max(half, flat.z() - z0 - reach); j <= Math.min(n - half - 1, flat.z() - z0 + reach); j++)
            {
                final int x = x0 + i;
                final int z = z0 + j;
                if (Math.hypot(x - flat.x(), z - flat.z()) < NEAR)
                {
                    continue;
                }
                boolean free = true;
                for (final Spot other : taken)
                {
                    free &= Math.hypot(x - other.x(), z - other.z()) >= APART;
                }
                if (!free)
                {
                    continue;
                }
                int min = Integer.MAX_VALUE;
                int max = Integer.MIN_VALUE;
                int wet = 0;
                int trunks = 0;
                long rim = 0;
                int rimCount = 0;
                long core = 0;
                int coreCount = 0;
                for (int a = -half; a <= half; a++)
                {
                    for (int b = -half; b <= half; b++)
                    {
                        final int g = ground[i + a][j + b];
                        wet += water[i + a][j + b] ? 1 : 0;
                        trunks += trunk[i + a][j + b] ? 1 : 0;
                        min = Math.min(min, g);
                        max = Math.max(max, g);
                        if (Math.abs(a) == half || Math.abs(b) == half)
                        {
                            rim += g;
                            rimCount++;
                        }
                        else if (Math.abs(a) <= 2 && Math.abs(b) <= 2)
                        {
                            core += g;
                            coreCount++;
                        }
                    }
                }
                if (wet > 0)
                {
                    continue;
                }
                final int relief = max - min;
                final int hollow = (int) Math.round((double) rim / rimCount - (double) core / coreCount);
                // A slope, not a pit nor a peak, for raide16; a real hollow, the more wooded the better, for creux24
                final double score = raide ? Math.abs(relief - target) * 2 + Math.abs(hollow) + trunks * 0.2
                                       : Math.abs(relief - target) * 2 - Math.min(trunks, BOISE) + (hollow >= 4 ? 0 : 6);
                final Spot spot = new Spot(key, x, ground[i][j], z, min, max, wet, trunks, hollow, score);
                if (Math.abs(relief - target) > 2)
                {
                    if (Math.abs(relief - target) <= 10)
                    {
                        misses.add(spot);
                    }
                    continue;
                }
                if (best == null || score < best.score())
                {
                    best = spot;
                }
            }
        }
        if (best == null && last)
        {
            misses.sort(Comparator.comparingDouble(Spot::score));
            lines.add("FAIL aucun emplacement " + key + " (dénivelé " + (target - 2) + " à " + (target + 2) + " sur " + SIDE + " x " + SIDE
                        + ", sans eau) à " + reach + " blocs du plat ; les plus proches : " + misses.stream().limit(5).map(Spot::describe).toList());
        }
        return best;
    }

    /** Oaks planted on the grass of this hollow's square, one column in four, until it counts as wooded; measured again. */
    private Spot boiser(final ServerLevel level, final Spot spot)
    {
        final MinecraftServer server = level.getServer();
        final int half = SIDE / 2;
        for (int a = -half + 1; a <= half; a += 4)
        {
            for (int b = -half + 1; b <= half; b += 4)
            {
                final int x = spot.x() + a + (b / 4 & 1);
                final int z = spot.z() + b;
                final Terrain.Probe probe = Terrain.probe(level, x, z);
                if (probe.water() || !level.getBlockState(new BlockPos(x, probe.ground() + 1, z)).isAir())
                {
                    continue;
                }
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(),
                  "place feature minecraft:oak " + x + " " + (probe.ground() + 1) + " " + z);
            }
        }
        int trunks = 0;
        for (int a = -half; a <= half; a++)
        {
            for (int b = -half; b <= half; b++)
            {
                final Terrain.Probe probe = Terrain.probe(level, spot.x() + a, spot.z() + b);
                final BlockPos above = new BlockPos(spot.x() + a, probe.ground() + 1, spot.z() + b);
                if (level.getBlockState(above).is(BlockTags.LOGS) && Terrain.treeLog(level, above))
                {
                    trunks++;
                }
            }
        }
        lines.add("creux24 : " + spot.trunks() + " troncs naturels seulement, chênes plantés (/place feature minecraft:oak) : " + trunks + " troncs");
        return new Spot(spot.kind(), spot.x(), spot.y(), spot.z(), spot.min(), spot.max(), spot.water(), trunks, spot.hollow(), spot.score());
    }

    /**
     * The square centred on column (i, j) as a spot of this kind (flat when kind is null), or null when it is not one.
     * Lower scores are better.
     */
    @Nullable
    private static Spot judge(@Nullable final Kind kind, final int[][] ground, final boolean[][] water, final boolean[][] trunk, final int i, final int j,
      final int x0, final int z0)
    {
        final int half = SIDE / 2;
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        int wet = 0;
        int trunks = 0;
        long rim = 0;
        int rimCount = 0;
        long core = 0;
        int coreCount = 0;
        for (int a = -half; a <= half; a++)
        {
            for (int b = -half; b <= half; b++)
            {
                final int g = ground[i + a][j + b];
                if (water[i + a][j + b])
                {
                    wet++;
                }
                else
                {
                    min = Math.min(min, g);
                    max = Math.max(max, g);
                }
                if (trunk[i + a][j + b])
                {
                    trunks++;
                }
                if (Math.abs(a) == half || Math.abs(b) == half)
                {
                    rim += g;
                    rimCount++;
                }
                else if (Math.abs(a) <= 2 && Math.abs(b) <= 2)
                {
                    core += g;
                    coreCount++;
                }
            }
        }
        if (min == Integer.MAX_VALUE)
        {
            return null;
        }
        final int relief = max - min;
        final int hollow = (int) Math.round((double) rim / rimCount - (double) core / coreCount);
        final double wetShare = wet / (double) (SIDE * SIDE);
        final double score;
        if (kind == null)
        {
            if (relief > 1 || wet > 0 || trunks > 2)
            {
                return null;
            }
            score = relief + trunks;
        }
        else
        {
            switch (kind)
            {
                case DOUCE ->
                {
                    if (relief < 2 || relief > 4 || wet > 0 || trunks > 4 || hollow > 1)
                    {
                        return null;
                    }
                    score = Math.abs(relief - 3) + trunks * 0.2;
                }
                case FORTE ->
                {
                    if (relief < 7 || relief > 10 || wet > 0 || hollow > 2)
                    {
                        return null;
                    }
                    score = Math.abs(relief - 8);
                }
                case FORET ->
                {
                    if (trunks < 8 || wet > 0 || relief > 5)
                    {
                        return null;
                    }
                    score = -trunks + relief * 0.5;
                }
                case RIVE ->
                {
                    if (wetShare < 0.15 || wetShare > 0.45)
                    {
                        return null;
                    }
                    score = Math.abs(wetShare - 0.3) * 10 + trunks * 0.1;
                }
                case CREUX ->
                {
                    if (wet > 0 || hollow < 4)
                    {
                        return null;
                    }
                    score = -hollow;
                }
                default -> throw new IllegalStateException();
            }
        }
        return new Spot(kind == null ? "plat" : kind.label, x0 + i, ground[i][j], z0 + j, min, max, wet, trunks, hollow, score);
    }

    /**
     * The spots written by this scenario into a world, by key (plat, douce, forte, foret, rive, creux, raide16, creux24).
     */
    static java.util.Map<String, BlockPos> read(final MinecraftServer server) throws IOException
    {
        final java.util.Map<String, BlockPos> spots = new java.util.LinkedHashMap<>();
        for (final String raw : Files.readAllLines(server.getWorldPath(LevelResource.ROOT).resolve(FILE), StandardCharsets.UTF_8))
        {
            final String line = raw.contains("#") ? raw.substring(0, raw.indexOf('#')).trim() : raw.trim();
            if (line.isEmpty())
            {
                continue;
            }
            final String[] p = line.split("\\s+");
            spots.put(p[0], new BlockPos(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])));
        }
        return spots;
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return true;
    }

    @Override
    public String snapshot(final IColony ignored, final ServerLevel level)
    {
        return "apparition " + level.getSharedSpawnPos().toShortString();
    }

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        return lines;
    }
}
