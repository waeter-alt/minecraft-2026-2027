package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Scenario {@code graines}: looks for the seed and the spot of the playtest world WITHOUT generating any world. For
 * many seeds, a {@link RandomState} is built on the running server's own overworld generator (so the mods' biome and
 * structure changes count), and biomes and terrain heights are sampled on grids around candidate spots of the imperial
 * city. Candidates are judged on: gentle, temperate land under the city and its surroundings, no ocean nearby, flat
 * land for towns in every direction of the ring around it, no village or temple under it.
 * <p>
 * Keys of {@code request.properties}: {@code graines} (how many random seeds, default 400), {@code depart} (base of the
 * seed draw), {@code liste} (explicit seeds, comma separated, instead of the draw), {@code threads}, {@code cartes}
 * (maps of the best ones, default 3). Results in {@code scenario/graines/} of the server folder. The heavy work runs on
 * worker threads, so the server keeps ticking; give a large {@code ticks=} and {@code max-tick-time=-1}.
 */
final class GrainesScenario implements ScenarioRunner.WithoutColony
{
    /** Half size of the city with its blending ring, around the fountain (the city itself is about 550 x 670). */
    static final int HALF_X = 450;
    static final int HALF_Z = 500;
    /** The fountain may go anywhere this close to the world origin. */
    private static final int CENTER_MAX = 2000;
    private static final int CENTER_STEP = 128;
    private static final int BIOME_STEP = 64;
    /**
     * Height the biomes are read at: above the ground, so the surface biome comes out; lower, inland hills (far from
     * the sea, the very land looked for) give their cave biome (dripstone) instead.
     */
    private static final int SURFACE_Y = 160;
    private static final int BIOME_EXTENT = 5056;
    private static int OCEAN_MIN = 1500;
    /** Per seed, the farthest any spot of it stands from the ocean: to see how rare the rule is. */
    private static final java.util.concurrent.ConcurrentHashMap<Long, Double> FARTHEST = new java.util.concurrent.ConcurrentHashMap<>();
    private static final int RING_IN = 500;
    private static final int RING_OUT = 3000;
    /** A town needs about 150 x 150: the ring is cut in cells of this side, sampled every {@link #FINE} blocks. */
    private static final int CELL = 160;
    private static final int FINE = 32;
    private static final int MAP_EXTENT = 3500;
    private static final int MAP_STEP = 16;

    private static final Set<String> TEMPERATE = Set.of(
      "minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "minecraft:forest", "minecraft:flower_forest",
      "minecraft:birch_forest", "minecraft:old_growth_birch_forest");
    /** Structures that must not stand under the city: they are big, on the surface, or full of mobs. */
    private static final Set<String> FORBIDDEN = Set.of(
      "village", "pillager_outpost", "mansion", "desert_pyramid", "jungle_pyramid", "swamp_hut", "igloo", "ancient_city",
      "trail_ruins", "trial_chambers");

    private final List<String> lines = Collections.synchronizedList(new ArrayList<>());
    /** Spots looked at, then turned down for the ocean, then for the biomes under the city. */
    private static final AtomicInteger SPOTS = new AtomicInteger();
    private static final AtomicInteger NO_OCEAN = new AtomicInteger();
    private static final AtomicInteger NO_BIOME = new AtomicInteger();
    private volatile boolean done;
    private boolean sprintStopped;

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        final Properties props = ScenarioRunner.request();
        final MinecraftServer server = level.getServer();
        if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator))
        {
            done = true;
            return List.of("FAIL le monde du serveur n'a pas un générateur normal : " + level.getChunkSource().getGenerator());
        }
        final int count = Integer.parseInt(props.getProperty("graines", "400").trim());
        final long base = Long.parseLong(props.getProperty("depart", "20261216").trim());
        final int threads = Integer.parseInt(props.getProperty("threads", String.valueOf(Math.max(2, Runtime.getRuntime().availableProcessors() / 2))).trim());
        final int maps = Integer.parseInt(props.getProperty("cartes", "3").trim());
        OCEAN_MIN = Integer.parseInt(props.getProperty("ocean_min", "1500").trim());
        final List<Long> seeds = new ArrayList<>();
        final String list = props.getProperty("liste", "").trim();
        if (!list.isEmpty())
        {
            for (final String part : list.split(","))
            {
                seeds.add(Long.parseLong(part.trim()));
            }
        }
        else
        {
            final SplittableRandom draw = new SplittableRandom(base);
            for (int i = 0; i < count; i++)
            {
                seeds.add(draw.nextLong());
            }
        }
        final Path out = server.getServerDirectory().resolve("scenario").resolve("graines");
        final Thread worker = new Thread(() -> {
            try
            {
                search(server, level, generator, seeds, threads, maps, out);
            }
            catch (final Exception e)
            {
                InterregneMod.LOGGER.error("Seed search failed", e);
                lines.add("ERROR " + e);
            }
            done = true;
        }, "interregne-graines");
        worker.setDaemon(true);
        worker.start();
        return List.of(seeds.size() + " graines, " + threads + " fils, sortie " + out);
    }

    @Override
    public void tick(final IColony colony, final ServerLevel level, final long tick)
    {
        // The search runs on its own threads: sprinting the empty server would only steal them a core
        if (!sprintStopped)
        {
            sprintStopped = true;
            level.getServer().tickRateManager().stopSprinting();
        }
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return done;
    }

    @Override
    public String snapshot(final IColony ignored, final ServerLevel level)
    {
        return done ? "fini" : "en cours";
    }

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        synchronized (lines)
        {
            return new ArrayList<>(lines);
        }
    }

    /** What the search knows of one seed: its generator state, and its biome grid. */
    private record World(long seed, RandomState random, ChunkGeneratorStructureState structures, byte[] kinds, Holder<Biome>[] biomes, int side)
    {
        int index(final int x, final int z)
        {
            final int i = Math.round((x + BIOME_EXTENT) / (float) BIOME_STEP);
            final int j = Math.round((z + BIOME_EXTENT) / (float) BIOME_STEP);
            if (i < 0 || j < 0 || i >= side || j >= side)
            {
                return -1;
            }
            return j * side + i;
        }
    }

    private static final byte OK = 0;
    private static final byte RIVER = 1;
    private static final byte OCEAN = 2;
    private static final byte OTHER = 3;

    /** One possible spot of the fountain in one seed, with its measures. */
    private static final class Candidate
    {
        final World world;
        final int fx;
        final int fz;
        double oceanDist;
        double footOk;
        double footRiver;
        double footOther;
        double ringLand;
        int ringVariety;
        double inRange;
        double mean;
        double std;
        double water;
        double gradMean;
        int gradMax;
        int low;
        int high;
        int flat;
        int minOctant;
        int flatVariety;
        int relief;
        final List<String> structures = new ArrayList<>();
        int forbidden;
        double score;
        boolean deep;

        Candidate(final World world, final int fx, final int fz)
        {
            this.world = world;
            this.fx = fx;
            this.fz = fz;
        }

        double scoreA()
        {
            return Math.min(oceanDist, 3000) / 1500.0 + 3 * footOk - 4 * footOther - 2 * footRiver + ringLand + Math.min(ringVariety, 8) / 8.0;
        }

        void rate()
        {
            score = 4 * inRange - 0.08 * std - 3 * water - 0.04 * Math.abs(mean - 70) - 0.25 * gradMean
                      + 2.0 * Math.min(oceanDist, 2500) / 1000.0 - 4 * footOther - 2 * Math.max(0, footRiver - 0.02)
                      - 0.3 * Math.hypot(fx, fz) / CENTER_MAX;
            if (deep)
            {
                score += Math.min(flat / 200.0, 1.0) + Math.min(minOctant / 15.0, 1.0) + 0.3 * Math.min(flatVariety / 5.0, 1.0)
                           + 0.3 * (relief >= 10 && relief <= 200 ? 1 : 0) - 2 * forbidden - 0.2 * (structures.size() - forbidden);
            }
        }

        String line()
        {
            return String.format(Locale.ROOT,
              "graine %d fontaine (%d, %d) score %.2f | océan à %.0f | emprise : biomes ok %.0f%% rivière %.0f%% autres %.0f%%, sol Y moy %.1f écart-type %.1f, 63-80 %.0f%%, "
                + "min %d max %d, eau %.1f%%, pente moy %.1f/32 max %d/32 | anneau : terre %.0f%%, %d biomes, %d zones plates 160x160 (min par octant %d, %d biomes), %d reliefs | structures : %s",
              world.seed, fx, fz, score, oceanDist, 100 * footOk, 100 * footRiver, 100 * footOther, mean, std, 100 * inRange, low, high, 100 * water,
              gradMean, gradMax, 100 * ringLand, ringVariety, flat, minOctant, flatVariety, relief, structures.isEmpty() ? "aucune" : String.join(", ", structures));
        }
    }

    private void search(final MinecraftServer server, final ServerLevel level, final NoiseBasedChunkGenerator generator, final List<Long> seeds,
      final int threads, final int maps, final Path out) throws Exception
    {
        Files.createDirectories(out);
        final long t0 = System.currentTimeMillis();
        final RegistryAccess access = server.registryAccess();
        final ExecutorService pool = Executors.newFixedThreadPool(threads, r -> {
            final Thread t = new Thread(r, "interregne-graines-calc");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        try
        {
            // Stage A + B: biome grid of each seed, then heights under the best spots of each seed
            final List<Candidate> all = Collections.synchronizedList(new ArrayList<>());
            final AtomicInteger seen = new AtomicInteger();
            final List<Future<?>> jobs = new ArrayList<>();
            for (final long seed : seeds)
            {
                jobs.add(pool.submit(() -> {
                    if (!quick(generator, seed, access))
                    {
                        final int n = seen.incrementAndGet();
                        if (n % 500 == 0)
                        {
                            InterregneMod.LOGGER.info("Graines : {}/{} ({} s)", n, seeds.size(), (System.currentTimeMillis() - t0) / 1000);
                        }
                        return null;
                    }
                    final World world = world(access, generator, seed);
                    if (seen.get() < 3)
                    {
                        final Map<String, Integer> census = new TreeMap<>();
                        for (final Holder<Biome> b : world.biomes)
                        {
                            census.merge(name(b), 1, Integer::sum);
                        }
                        lines.add("graine " + seed + " : " + census);
                    }
                    for (final Candidate c : stageA(world))
                    {
                        heights(generator, level, c);
                        c.rate();
                        all.add(c);
                    }
                    final int n = seen.incrementAndGet();
                    if (n % 500 == 0)
                    {
                        InterregneMod.LOGGER.info("Graines : {}/{} ({} s)", n, seeds.size(), (System.currentTimeMillis() - t0) / 1000);
                    }
                    return null;
                }));
            }
            for (final Future<?> job : jobs)
            {
                job.get();
            }
 lines.add("étapes A+B : " + seeds.size() + " graines, " + SPOTS.get() + " emplacements vus, " + NO_OCEAN.get() + " écartés pour l'océan, " + NO_BIOME.get()
                        + " pour les biomes, " + all.size() + " retenus en " + (System.currentTimeMillis() - t0) / 1000 + " s");
            final List<Double> far = new ArrayList<>(FARTHEST.values());
            far.sort(Comparator.reverseOrder());
            lines.add("distance à l'océan la plus grande par graine (10 meilleures graines) : " + far.subList(0, Math.min(10, far.size()))
                        + " ; graines avec un emplacement à 1000+ : " + far.stream().filter(d -> d >= 1000).count() + ", 1500+ : " + far.stream().filter(d -> d >= 1500).count());
            final List<Candidate> sorted = new ArrayList<>(all);
            sorted.sort(Comparator.comparingDouble((Candidate c) -> -c.score));
            // Stage C: ring and structures, for the best spots, one per seed
            final List<Candidate> deep = new ArrayList<>();
            final Set<Long> taken = new HashSet<>();
            for (final Candidate c : sorted)
            {
                if (deep.size() >= Integer.parseInt(ScenarioRunner.request().getProperty("approfondis", "40").trim()))
                {
                    break;
                }
                if (taken.add(c.world.seed))
                {
                    deep.add(c);
                }
            }
            final List<Future<?>> deepJobs = new ArrayList<>();
            for (final Candidate c : deep)
            {
                deepJobs.add(pool.submit(() -> {
                    ring(generator, level, c);
                    structures(access, generator, server, level, c);
                    c.deep = true;
                    c.rate();
                    return null;
                }));
            }
            for (final Future<?> job : deepJobs)
            {
                job.get();
            }
            lines.add("étape C : " + deep.size() + " emplacements approfondis, " + (System.currentTimeMillis() - t0) / 1000 + " s");
            deep.sort(Comparator.comparingDouble((Candidate c) -> -c.score));
            final List<String> csv = new ArrayList<>();
            csv.add("graine;fx;fz;score;approfondi;ocean;foot_ok;foot_riviere;foot_autre;sol_moy;ecart;in63_80;min;max;eau;pente_moy;pente_max;anneau_terre;anneau_biomes;plates;min_octant;plates_biomes;reliefs;structures");
            for (final Candidate c : sorted)
            {
                csv.add(String.format(Locale.ROOT, "%d;%d;%d;%.3f;%b;%.0f;%.3f;%.3f;%.3f;%.1f;%.1f;%.3f;%d;%d;%.3f;%.2f;%d;%.3f;%d;%d;%d;%d;%d;%s",
                  c.world.seed, c.fx, c.fz, c.score, c.deep, c.oceanDist, c.footOk, c.footRiver, c.footOther, c.mean, c.std, c.inRange, c.low, c.high, c.water,
                  c.gradMean, c.gradMax, c.ringLand, c.ringVariety, c.flat, c.minOctant, c.flatVariety, c.relief, String.join("|", c.structures)));
            }
            Files.write(out.resolve("tous.csv"), csv, StandardCharsets.UTF_8);
            final List<String> top = new ArrayList<>();
            for (int i = 0; i < Math.min(10, deep.size()); i++)
            {
                top.add((i + 1) + ". " + deep.get(i).line());
            }
            Files.write(out.resolve("top10.txt"), top, StandardCharsets.UTF_8);
            lines.addAll(top);
            for (int i = 0; i < Math.min(maps, deep.size()); i++)
            {
                map(generator, level, deep.get(i), out, i + 1, pool);
            }
            lines.add("PASS recherche finie en " + (System.currentTimeMillis() - t0) / 1000 + " s, cartes dans " + out);
        }
        finally
        {
            pool.shutdownNow();
        }
    }

    @SuppressWarnings("unchecked")
    private static World world(final RegistryAccess access, final NoiseBasedChunkGenerator generator, final long seed)
    {
        final RandomState random = RandomState.create(generator.generatorSettings().value(), access.lookupOrThrow(Registries.NOISE), seed);
        final BiomeSource source = generator.getBiomeSource();
        final ChunkGeneratorStructureState structures = generator.createState(access.lookupOrThrow(Registries.STRUCTURE_SET), random, seed);
        final int side = 2 * BIOME_EXTENT / BIOME_STEP + 1;
        final byte[] kinds = new byte[side * side];
        final Holder<Biome>[] biomes = new Holder[side * side];
        final int qy = QuartPos.fromBlock(SURFACE_Y);
        for (int j = 0; j < side; j++)
        {
            for (int i = 0; i < side; i++)
            {
                final int x = -BIOME_EXTENT + i * BIOME_STEP;
                final int z = -BIOME_EXTENT + j * BIOME_STEP;
                final Holder<Biome> biome = source.getNoiseBiome(QuartPos.fromBlock(x), qy, QuartPos.fromBlock(z), random.sampler());
                biomes[j * side + i] = biome;
                kinds[j * side + i] = kind(biome);
            }
        }
        return new World(seed, random, structures, kinds, biomes, side);
    }

    /**
     * A first look at one point in four of the biome grid, for the ocean only: a seed where every spot of the fountain
     * already sees an ocean too close is dropped before the full grid is sampled.
     */
    private static boolean quick(final NoiseBasedChunkGenerator generator, final long seed, final RegistryAccess access)
    {
        final RandomState random = RandomState.create(generator.generatorSettings().value(), access.lookupOrThrow(Registries.NOISE), seed);
        final int step = 2 * BIOME_STEP;
        final int reach = CENTER_MAX + Math.max(HALF_X, HALF_Z) + OCEAN_MIN;
        final List<int[]> oceans = new ArrayList<>();
        final int qy = QuartPos.fromBlock(SURFACE_Y);
        for (int x = -reach; x <= reach; x += step)
        {
            for (int z = -reach; z <= reach; z += step)
            {
                if (kind(generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), qy, QuartPos.fromBlock(z), random.sampler())) == OCEAN)
                {
                    oceans.add(new int[] {x, z});
                }
            }
        }
        for (int fx = -CENTER_MAX + 8; fx <= CENTER_MAX; fx += CENTER_STEP)
        {
            for (int fz = -CENTER_MAX; fz <= CENTER_MAX; fz += CENTER_STEP)
            {
                if (Math.hypot(fx, fz) > CENTER_MAX)
                {
                    continue;
                }
                boolean free = true;
                for (final int[] o : oceans)
                {
                    if (Math.hypot(Math.max(0, Math.abs(o[0] - fx) - HALF_X), Math.max(0, Math.abs(o[1] - fz) - HALF_Z)) < OCEAN_MIN)
                    {
                        free = false;
                        break;
                    }
                }
                if (free)
                {
                    return true;
                }
            }
        }
        return false;
    }

    static byte kind(final Holder<Biome> biome)
    {
        final String key = name(biome);
        if (TEMPERATE.contains(key))
        {
            return OK;
        }
        if (key.equals("minecraft:river"))
        {
            return RIVER;
        }
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH) || key.equals("minecraft:stony_shore"))
        {
            return OCEAN;
        }
        return OTHER;
    }

    static String name(final Holder<Biome> biome)
    {
        return biome.unwrapKey().map(k -> k.location().toString()).orElse("?");
    }

    /**
     * Every fountain spot of the seed judged on its biome grid; the hard rules (ocean far enough, almost only temperate
     * land under the city) sort out most, the three best that stand apart are kept.
     */
    private static List<Candidate> stageA(final World world)
    {
        final List<int[]> oceans = new ArrayList<>();
        for (int j = 0; j < world.side; j++)
        {
            for (int i = 0; i < world.side; i++)
            {
                if (world.kinds[j * world.side + i] == OCEAN)
                {
                    oceans.add(new int[] {-BIOME_EXTENT + i * BIOME_STEP, -BIOME_EXTENT + j * BIOME_STEP});
                }
            }
        }
        // Ocean count of every grid rectangle in O(1): most spots fall at once on an ocean inside the cross of
        // their area stretched by OCEAN_MIN along x and along z, before the exact distance is worked out
        final int side = world.side;
        final int[] prefix = new int[(side + 1) * (side + 1)];
        for (int j = 0; j < side; j++)
        {
            for (int i = 0; i < side; i++)
            {
                prefix[(j + 1) * (side + 1) + i + 1] = (world.kinds[j * side + i] == OCEAN ? 1 : 0) + prefix[j * (side + 1) + i + 1]
                                                         + prefix[(j + 1) * (side + 1) + i] - prefix[j * (side + 1) + i];
            }
        }
        final List<Candidate> passed = new ArrayList<>();
        for (int fx = -CENTER_MAX + 8; fx <= CENTER_MAX; fx += CENTER_STEP)
        {
            for (int fz = -CENTER_MAX; fz <= CENTER_MAX; fz += CENTER_STEP)
            {
                if (Math.hypot(fx, fz) > CENTER_MAX)
                {
                    continue;
                }
                final Candidate c = new Candidate(world, fx, fz);
                SPOTS.incrementAndGet();
                if (oceans(prefix, side, fx - HALF_X - OCEAN_MIN, fz - HALF_Z, fx + HALF_X + OCEAN_MIN, fz + HALF_Z) > 0
                      || oceans(prefix, side, fx - HALF_X, fz - HALF_Z - OCEAN_MIN, fx + HALF_X, fz + HALF_Z + OCEAN_MIN) > 0)
                {
                    NO_OCEAN.incrementAndGet();
                    continue;
                }
                double ocean = BIOME_EXTENT;
                for (final int[] o : oceans)
                {
                    final double dx = Math.max(0, Math.abs(o[0] - fx) - HALF_X);
                    final double dz = Math.max(0, Math.abs(o[1] - fz) - HALF_Z);
                    final double d = Math.hypot(dx, dz);
                    if (d < ocean)
                    {
                        ocean = d;
                    }
                }
                // the edge of the grid is as far as the search sees
                final double edge = Math.min(BIOME_EXTENT - Math.abs(fx) - HALF_X, BIOME_EXTENT - Math.abs(fz) - HALF_Z);
                c.oceanDist = Math.min(ocean, edge);
                FARTHEST.merge(world.seed, c.oceanDist, Math::max);
                if (c.oceanDist < OCEAN_MIN)
                {
                    NO_OCEAN.incrementAndGet();
                    continue;
                }
                int n = 0;
                int ok = 0;
                int river = 0;
                int other = 0;
                for (int x = fx - HALF_X; x <= fx + HALF_X; x += BIOME_STEP)
                {
                    for (int z = fz - HALF_Z; z <= fz + HALF_Z; z += BIOME_STEP)
                    {
                        final int idx = world.index(x, z);
                        n++;
                        switch (world.kinds[idx])
                        {
                            case OK -> ok++;
                            case RIVER -> river++;
                            default -> other++;
                        }
                    }
                }
                c.footOk = ok / (double) n;
                c.footRiver = river / (double) n;
                c.footOther = other / (double) n;
                if (c.footOther > 0.08 || c.footRiver > 0.1)
                {
                    NO_BIOME.incrementAndGet();
                    continue;
                }
                int ringN = 0;
                int land = 0;
                final Set<String> variety = new TreeSet<>();
                for (int x = fx - RING_OUT; x <= fx + RING_OUT; x += BIOME_STEP)
                {
                    for (int z = fz - RING_OUT; z <= fz + RING_OUT; z += BIOME_STEP)
                    {
                        final double d = Math.hypot(x - fx, z - fz);
                        final int idx = world.index(x, z);
                        if (d < RING_IN || d > RING_OUT || idx < 0)
                        {
                            continue;
                        }
                        ringN++;
                        final byte k = world.kinds[idx];
                        if (k == OK || k == OTHER)
                        {
                            land++;
                            variety.add(name(world.biomes[idx]));
                        }
                    }
                }
                c.ringLand = land / (double) Math.max(1, ringN);
                c.ringVariety = variety.size();
                passed.add(c);
            }
        }
        passed.sort(Comparator.comparingDouble((Candidate c) -> -c.scoreA()));
        final List<Candidate> kept = new ArrayList<>();
        for (final Candidate c : passed)
        {
            boolean apart = true;
            for (final Candidate k : kept)
            {
                if (Math.hypot(k.fx - c.fx, k.fz - c.fz) < 768)
                {
                    apart = false;
                    break;
                }
            }
            if (apart)
            {
                kept.add(c);
                if (kept.size() >= 3)
                {
                    break;
                }
            }
        }
        return kept;
    }

    private static int oceans(final int[] prefix, final int side, final int x0, final int z0, final int x1, final int z1)
    {
        final int i0 = Math.max(0, Math.floorDiv(x0 + BIOME_EXTENT + BIOME_STEP - 1, BIOME_STEP));
        final int j0 = Math.max(0, Math.floorDiv(z0 + BIOME_EXTENT + BIOME_STEP - 1, BIOME_STEP));
        final int i1 = Math.min(side - 1, Math.floorDiv(x1 + BIOME_EXTENT, BIOME_STEP));
        final int j1 = Math.min(side - 1, Math.floorDiv(z1 + BIOME_EXTENT, BIOME_STEP));
        if (i1 < i0 || j1 < j0)
        {
            return 0;
        }
        final int w = side + 1;
        return prefix[(j1 + 1) * w + i1 + 1] - prefix[j0 * w + i1 + 1] - prefix[(j1 + 1) * w + i0] + prefix[j0 * w + i0];
    }

    /** Ground Y (top solid block) and whether water covers it, from the generator alone. */
    private static int[] column(final ChunkGenerator generator, final ServerLevel level, final RandomState random, final int x, final int z)
    {
        final int floor = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random) - 1;
        final int surface = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random) - 1;
        return new int[] {floor, surface > floor ? 1 : 0};
    }

    private static void heights(final ChunkGenerator generator, final ServerLevel level, final Candidate c)
    {
        final int nx = 2 * HALF_X / FINE + 1;
        final int nz = 2 * HALF_Z / FINE + 1;
        final int[][] h = new int[nx][nz];
        int in = 0;
        int water = 0;
        double sum = 0;
        double sq = 0;
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int i = 0; i < nx; i++)
        {
            for (int j = 0; j < nz; j++)
            {
                final int[] col = column(generator, level, c.world.random, c.fx - HALF_X + i * FINE, c.fz - HALF_Z + j * FINE);
                h[i][j] = col[0];
                water += col[1];
                if (col[1] == 0 && col[0] >= 63 && col[0] <= 80)
                {
                    in++;
                }
                sum += col[0];
                sq += (double) col[0] * col[0];
                low = Math.min(low, col[0]);
                high = Math.max(high, col[0]);
            }
        }
        final int n = nx * nz;
        c.inRange = in / (double) n;
        c.water = water / (double) n;
        c.mean = sum / n;
        c.std = Math.sqrt(Math.max(0, sq / n - c.mean * c.mean));
        c.low = low;
        c.high = high;
        int grads = 0;
        double gsum = 0;
        int gmax = 0;
        for (int i = 0; i < nx; i++)
        {
            for (int j = 0; j < nz; j++)
            {
                if (i + 1 < nx)
                {
                    final int d = Math.abs(h[i + 1][j] - h[i][j]);
                    gsum += d;
                    grads++;
                    gmax = Math.max(gmax, d);
                }
                if (j + 1 < nz)
                {
                    final int d = Math.abs(h[i][j + 1] - h[i][j]);
                    gsum += d;
                    grads++;
                    gmax = Math.max(gmax, d);
                }
            }
        }
        c.gradMean = gsum / Math.max(1, grads);
        c.gradMax = gmax;
    }

    /**
     * The ring around the city cut in cells of {@link #CELL}: a cell is flat land when none of its 36 samples is under
     * water nor below the sea, and they stay within 6 blocks. Counted per eighth of the compass, so a spot whose flat
     * land all lies on one side scores low.
     */
    private static void ring(final ChunkGenerator generator, final ServerLevel level, final Candidate c)
    {
        final int cells = 2 * RING_OUT / CELL;
        final int perCell = CELL / FINE;
        final int side = cells * perCell + 1;
        final int x0 = c.fx - cells * CELL / 2;
        final int z0 = c.fz - cells * CELL / 2;
        final int[][] floor = new int[side][side];
        final boolean[][] wet = new boolean[side][side];
        final boolean[][] known = new boolean[side][side];
        final int[] octants = new int[8];
        final Set<String> flatBiomes = new TreeSet<>();
        int flat = 0;
        int relief = 0;
        for (int ci = 0; ci < cells; ci++)
        {
            for (int cj = 0; cj < cells; cj++)
            {
                final double ccx = x0 + ci * CELL + CELL / 2.0;
                final double ccz = z0 + cj * CELL + CELL / 2.0;
                final double d = Math.hypot(ccx - c.fx, ccz - c.fz);
                if (d < RING_IN + CELL / 2.0 || d > RING_OUT)
                {
                    continue;
                }
                int lo = Integer.MAX_VALUE;
                int hi = Integer.MIN_VALUE;
                int wetCount = 0;
                for (int a = 0; a <= perCell; a++)
                {
                    for (int b = 0; b <= perCell; b++)
                    {
                        final int i = ci * perCell + a;
                        final int j = cj * perCell + b;
                        if (!known[i][j])
                        {
                            final int[] col = column(generator, level, c.world.random, x0 + i * FINE, z0 + j * FINE);
                            floor[i][j] = col[0];
                            wet[i][j] = col[1] == 1;
                            known[i][j] = true;
                        }
                        if (wet[i][j] || floor[i][j] < 62)
                        {
                            wetCount++;
                            continue;
                        }
                        lo = Math.min(lo, floor[i][j]);
                        hi = Math.max(hi, floor[i][j]);
                    }
                }
                final int idx = c.world.index((int) ccx, (int) ccz);
                final byte k = idx < 0 ? OTHER : c.world.kinds[idx];
                // a pond or a cave mouth in one or two samples does not spoil a town site
                final boolean dry = wetCount <= 2;
                if (dry && hi - lo <= 8 && k != RIVER && k != OCEAN)
                {
                    flat++;
                    final double angle = Math.atan2(ccz - c.fz, ccx - c.fx) + Math.PI;
                    octants[Math.min(7, (int) (angle / (Math.PI / 4)))]++;
                    if (idx >= 0)
                    {
                        flatBiomes.add(name(c.world.biomes[idx]));
                    }
                }
                if (hi - lo >= 25)
                {
                    relief++;
                }
            }
        }
        int min = Integer.MAX_VALUE;
        for (final int o : octants)
        {
            min = Math.min(min, o);
        }
        c.flat = flat;
        c.minOctant = min;
        c.flatVariety = flatBiomes.size();
        c.relief = relief;
    }

    /**
     * The structures that would start near the city, worked out as the generator does it (placement, weighted pick in
     * the set, biome check, then the structure's own generation point), kept when their box crosses the city's area.
     * Strongholds (rings) are left out: they lie deep and their ring positions are slow to compute.
     */
    private static void structures(final RegistryAccess access, final ChunkGenerator generator, final MinecraftServer server, final ServerLevel level, final Candidate c)
    {
        final ChunkGeneratorStructureState state = c.world.structures;
        final BoundingBox area = new BoundingBox(c.fx - HALF_X, -64, c.fz - HALF_Z, c.fx + HALF_X, 320, c.fz + HALF_Z);
        final int margin = 128;
        final int cx0 = SectionPos.blockToSectionCoord(c.fx - HALF_X - margin);
        final int cx1 = SectionPos.blockToSectionCoord(c.fx + HALF_X + margin);
        final int cz0 = SectionPos.blockToSectionCoord(c.fz - HALF_Z - margin);
        final int cz1 = SectionPos.blockToSectionCoord(c.fz + HALF_Z + margin);
        final Map<String, Integer> found = new HashMap<>();
        for (final Holder<StructureSet> set : state.possibleStructureSets())
        {
            final StructurePlacement placement = set.value().placement();
            if (placement instanceof ConcentricRingsStructurePlacement)
            {
                continue;
            }
            for (int cx = cx0; cx <= cx1; cx++)
            {
                for (int cz = cz0; cz <= cz1; cz++)
                {
                    if (!placement.isStructureChunk(state, cx, cz))
                    {
                        continue;
                    }
                    final StructureStart start = pick(access, generator, server, level, state, set.value(), new ChunkPos(cx, cz));
                    if (start != null && start.getBoundingBox().intersects(area))
                    {
                        final String key = String.valueOf(access.registryOrThrow(Registries.STRUCTURE).getKey(start.getStructure()));
                        found.merge(key, 1, Integer::sum);
                    }
                }
            }
        }
        for (final Map.Entry<String, Integer> e : found.entrySet())
        {
            c.structures.add(e.getKey() + (e.getValue() > 1 ? " x" + e.getValue() : ""));
            final String path = e.getKey().substring(e.getKey().indexOf(':') + 1);
            for (final String f : FORBIDDEN)
            {
                if (path.startsWith(f))
                {
                    c.forbidden += e.getValue();
                    break;
                }
            }
        }
        Collections.sort(c.structures);
    }

    /** {@code ChunkGenerator.createStructures} for one set and one chunk, without a chunk. */
    private static StructureStart pick(final RegistryAccess access, final ChunkGenerator generator, final MinecraftServer server, final ServerLevel level,
      final ChunkGeneratorStructureState state, final StructureSet set, final ChunkPos pos)
    {
        final List<StructureSet.StructureSelectionEntry> entries = new ArrayList<>(set.structures());
        if (entries.size() == 1)
        {
            return attempt(access, generator, server, level, state, entries.get(0), pos);
        }
        final WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(state.getLevelSeed(), pos.x, pos.z);
        int total = 0;
        for (final StructureSet.StructureSelectionEntry e : entries)
        {
            total += e.weight();
        }
        while (!entries.isEmpty())
        {
            int r = random.nextInt(total);
            int k = 0;
            for (final StructureSet.StructureSelectionEntry e : entries)
            {
                r -= e.weight();
                if (r < 0)
                {
                    break;
                }
                k++;
            }
            final StructureSet.StructureSelectionEntry chosen = entries.get(k);
            final StructureStart start = attempt(access, generator, server, level, state, chosen, pos);
            if (start != null)
            {
                return start;
            }
            entries.remove(k);
            total -= chosen.weight();
        }
        return null;
    }

    private static StructureStart attempt(final RegistryAccess access, final ChunkGenerator generator, final MinecraftServer server, final ServerLevel level,
      final ChunkGeneratorStructureState state, final StructureSet.StructureSelectionEntry entry, final ChunkPos pos)
    {
        final Structure structure = entry.structure().value();
        final StructureStart start = structure.generate(access, generator, generator.getBiomeSource(), state.randomState(), server.getStructureManager(),
          state.getLevelSeed(), pos, 0, level, structure.biomes()::contains);
        return start.isValid() ? start : null;
    }

    /** Biome and relief maps of a candidate, {@link #MAP_EXTENT} around the fountain, one pixel per {@link #MAP_STEP} blocks. */
    private void map(final ChunkGenerator generator, final ServerLevel level, final Candidate c, final Path out, final int rank, final ExecutorService pool)
      throws Exception
    {
        final int side = 2 * MAP_EXTENT / MAP_STEP + 1;
        final BufferedImage biomes = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
        final BufferedImage relief = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
        final int[][] floor = new int[side][side];
        final boolean[][] wet = new boolean[side][side];
        final Map<String, Integer> legend = Collections.synchronizedMap(new HashMap<>());
        final int qy = QuartPos.fromBlock(SURFACE_Y);
        final List<Future<?>> rows = new ArrayList<>();
        for (int j0 = 0; j0 < side; j0++)
        {
            final int j = j0;
            rows.add(pool.submit(() -> {
                for (int i = 0; i < side; i++)
                {
                    final int x = c.fx - MAP_EXTENT + i * MAP_STEP;
                    final int z = c.fz - MAP_EXTENT + j * MAP_STEP;
                    final Holder<Biome> b = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), qy, QuartPos.fromBlock(z), c.world.random.sampler());
                    final String key = name(b);
                    final int rgb = biomeColour(key, b);
                    legend.putIfAbsent(key, rgb);
                    synchronized (biomes)
                    {
                        biomes.setRGB(i, j, rgb);
                    }
                    final int[] col = column(generator, level, c.world.random, x, z);
                    floor[i][j] = col[0];
                    wet[i][j] = col[1] == 1;
                }
                return null;
            }));
        }
        for (final Future<?> row : rows)
        {
            row.get();
        }
        for (int j = 0; j < side; j++)
        {
            for (int i = 0; i < side; i++)
            {
                relief.setRGB(i, j, heightColour(floor, wet, i, j, side));
            }
        }
        for (final BufferedImage img : List.of(biomes, relief))
        {
            overlay(img, c, side);
        }
        final String stem = String.format(Locale.ROOT, "%d_graine_%d", rank, c.world.seed);
        ImageIO.write(biomes, "png", out.resolve(stem + "_biomes.png").toFile());
        ImageIO.write(relief, "png", out.resolve(stem + "_hauteurs.png").toFile());
        final List<String> text = new ArrayList<>();
        text.add(c.line());
        text.add("Carte : " + side + " px, 1 px = " + MAP_STEP + " blocs, centre = fontaine (" + c.fx + ", " + c.fz + "), nord en haut.");
        text.add("Tracés : rectangle blanc = emprise " + 2 * HALF_X + " x " + 2 * HALF_Z + ", cercles noirs = 500 et 3000 blocs, contour rouge = 1500 au-delà de l'emprise,"
                   + " croix magenta = origine du monde (0, 0).");
        text.add("Hauteurs : bleu = eau, vert 63..70, jaune 71..80, orange 81..100, brun 101..130, gris au-dessus, ombrage d'est ; courbes tous les 10 blocs.");
        text.add("Légende des biomes (couleur RGB hex) :");
        legend.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> text.add(String.format(Locale.ROOT, "  %06x %s", e.getValue(), e.getKey())));
        Files.write(out.resolve(stem + "_legende.txt"), text, StandardCharsets.UTF_8);
    }

    private static void overlay(final BufferedImage img, final Candidate c, final int side)
    {
        final int mid = side / 2;
        final int hx = HALF_X / MAP_STEP;
        final int hz = HALF_Z / MAP_STEP;
        for (int i = -hx; i <= hx; i++)
        {
            put(img, mid + i, mid - hz, 0xFFFFFF);
            put(img, mid + i, mid + hz, 0xFFFFFF);
        }
        for (int j = -hz; j <= hz; j++)
        {
            put(img, mid - hx, mid + j, 0xFFFFFF);
            put(img, mid + hx, mid + j, 0xFFFFFF);
        }
        for (int a = 0; a < 3600; a++)
        {
            final double t = a * Math.PI / 1800;
            for (final int r : new int[] {RING_IN, RING_OUT})
            {
                put(img, mid + (int) Math.round(Math.cos(t) * r / MAP_STEP), mid + (int) Math.round(Math.sin(t) * r / MAP_STEP), 0x000000);
            }
        }
        final int ox = (HALF_X + OCEAN_MIN) / MAP_STEP;
        final int oz = (HALF_Z + OCEAN_MIN) / MAP_STEP;
        for (int i = -ox; i <= ox; i++)
        {
            for (int j = -oz; j <= oz; j++)
            {
                final double dx = Math.max(0, Math.abs(i) - hx);
                final double dz = Math.max(0, Math.abs(j) - hz);
                final double d = Math.hypot(dx, dz) * MAP_STEP;
                if (Math.abs(d - OCEAN_MIN) < MAP_STEP / 2.0)
                {
                    put(img, mid + i, mid + j, 0xFF0000);
                }
            }
        }
        final int ox0 = mid - c.fx / MAP_STEP;
        final int oz0 = mid - c.fz / MAP_STEP;
        for (int k = -6; k <= 6; k++)
        {
            put(img, ox0 + k, oz0, 0xFF00FF);
            put(img, ox0, oz0 + k, 0xFF00FF);
        }
    }

    private static void put(final BufferedImage img, final int x, final int y, final int rgb)
    {
        if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight())
        {
            img.setRGB(x, y, rgb);
        }
    }

    private static int heightColour(final int[][] floor, final boolean[][] wet, final int i, final int j, final int side)
    {
        final int h = floor[i][j];
        int rgb;
        if (wet[i][j])
        {
            rgb = h < 50 ? 0x1E3C8C : 0x3264C8;
        }
        else if (h <= 70)
        {
            rgb = 0x5AA03C;
        }
        else if (h <= 80)
        {
            rgb = 0xC8C850;
        }
        else if (h <= 100)
        {
            rgb = 0xD28C3C;
        }
        else if (h <= 130)
        {
            rgb = 0x8C5A32;
        }
        else
        {
            rgb = 0xB4B4B4;
        }
        if (!wet[i][j] && i + 1 < side)
        {
            final int d = floor[i + 1][j] - h;
            rgb = scale(rgb, Math.max(0.55, Math.min(1.3, 1.0 - d * 0.06)));
            if (h / 10 != floor[i + 1][j] / 10 || j + 1 < side && h / 10 != floor[i][j + 1] / 10)
            {
                rgb = scale(rgb, 0.75);
            }
        }
        return rgb;
    }

    private static int scale(final int rgb, final double f)
    {
        final int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * f));
        final int g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * f));
        final int b = Math.min(255, (int) ((rgb & 0xFF) * f));
        return r << 16 | g << 8 | b;
    }

    private static final Map<String, Integer> COLOURS = Map.ofEntries(
      Map.entry("minecraft:plains", 0x8DB360), Map.entry("minecraft:sunflower_plains", 0xB5DB88), Map.entry("minecraft:meadow", 0x60A445),
      Map.entry("minecraft:forest", 0x056621), Map.entry("minecraft:flower_forest", 0x2D8E49), Map.entry("minecraft:birch_forest", 0x307444),
      Map.entry("minecraft:old_growth_birch_forest", 0x589C6C), Map.entry("minecraft:dark_forest", 0x40511A), Map.entry("minecraft:river", 0x3F76E4),
      Map.entry("minecraft:frozen_river", 0xA0A0FF), Map.entry("minecraft:beach", 0xFADE55), Map.entry("minecraft:stony_shore", 0xA2A284),
      Map.entry("minecraft:desert", 0xFA9418), Map.entry("minecraft:savanna", 0xBDB25F), Map.entry("minecraft:savanna_plateau", 0xA79D64),
      Map.entry("minecraft:windswept_savanna", 0xE5DA87), Map.entry("minecraft:taiga", 0x0B6659), Map.entry("minecraft:snowy_taiga", 0x31554A),
      Map.entry("minecraft:snowy_plains", 0xFFFFFF), Map.entry("minecraft:swamp", 0x07F9B2), Map.entry("minecraft:mangrove_swamp", 0x67352B),
      Map.entry("minecraft:jungle", 0x537B09), Map.entry("minecraft:sparse_jungle", 0x628B17), Map.entry("minecraft:bamboo_jungle", 0x768E14),
      Map.entry("minecraft:badlands", 0xD94515), Map.entry("minecraft:wooded_badlands", 0xB09765), Map.entry("minecraft:eroded_badlands", 0xFF6D3D),
      Map.entry("minecraft:windswept_hills", 0x606060), Map.entry("minecraft:windswept_forest", 0x507050), Map.entry("minecraft:windswept_gravelly_hills", 0x888888),
      Map.entry("minecraft:old_growth_pine_taiga", 0x596651), Map.entry("minecraft:old_growth_spruce_taiga", 0x818E79),
      Map.entry("minecraft:grove", 0x47875A), Map.entry("minecraft:snowy_slopes", 0xC4C4C4), Map.entry("minecraft:jagged_peaks", 0xDCDCC8),
      Map.entry("minecraft:frozen_peaks", 0xA0A0C8), Map.entry("minecraft:stony_peaks", 0x7B8F74), Map.entry("minecraft:cherry_grove", 0xFFB6D9),
      Map.entry("minecraft:mushroom_fields", 0xFF00FF), Map.entry("minecraft:snowy_beach", 0xFAF0C0), Map.entry("minecraft:ice_spikes", 0xB4DCDC),
      Map.entry("minecraft:dripstone_caves", 0x7A5A3A), Map.entry("minecraft:lush_caves", 0x2AA02A), Map.entry("minecraft:deep_dark", 0x101820));

    private static int biomeColour(final String key, final Holder<Biome> biome)
    {
        final Integer known = COLOURS.get(key);
        if (known != null)
        {
            return known;
        }
        if (biome.is(BiomeTags.IS_DEEP_OCEAN))
        {
            return 0x000050;
        }
        if (biome.is(BiomeTags.IS_OCEAN))
        {
            return 0x0000A0;
        }
        return 0x800000 | (key.hashCode() & 0x7F7F7F);
    }
}
