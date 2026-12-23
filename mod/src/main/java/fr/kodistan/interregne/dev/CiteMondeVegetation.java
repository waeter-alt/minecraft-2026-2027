package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.politics.Empire;
import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.material.FluidState;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Scenario {@code cite-monde-vegetation}: after the city was copied into the fresh world and the ground around it
 * reshaped offline, grows back the biomes' own vegetation (trees, grass, flowers: the vanilla VEGETAL_DECORATION step
 * with its vanilla placements and the world's seed) on the columns a mask marks, then removes obvious floating blocks
 * there, lets the light settle, saves and (with {@code stop=true}) stops.
 * <p>
 * The mask ({@code masque=} path, relative to the server folder or absolute) is either
 * <ul>
 * <li>a binary file: {@code "IRMQ"}, then x0, z0, width, height as big-endian int32, then width * height bytes, row by
 * row (z), each row along x: 0 = leave alone, 1 = decorate;</li>
 * <li>or a PNG with {@code x0=} and {@code z0=}: pixel (i, j) is column (x0 + i, z0 + j), red channel over 127 = 1.</li>
 * </ul>
 * A feature is placed whole or not at all: if one of its blocks would land on a column of value 0, outside the mask or
 * in the city zone ({@code garde_cite=false} to ignore the zone), nothing of it is placed. Keys: {@code masque},
 * {@code x0}, {@code z0}, {@code nettoyer} (floating blocks, default true), {@code decorer} (default true).
 */
final class CiteMondeVegetation implements ScenarioRunner.WithoutColony
{
    private static final int TILE = 4;
    /** A floating clump bigger than this is left alone: the ground it hangs from is just out of reach. */
    private static final int FLOAT_CAP = 2048;

    private Mask mask;
    private List<FeatureSorter.StepFeatureData> steps;
    private final Deque<int[]> tiles = new ArrayDeque<>();
    private final List<ChunkPos> held = new ArrayList<>();
    private int[] current;
    private int waitTicks;
    private boolean sprintStopped;
    private boolean ended;
    private boolean decorate;
    private boolean clean;
    private CityZone city;
    private long startedAt;
    private int tilesTotal;
    private int tilesDone;
    private int chunksDecorated;
    private int placed;
    private int refused;
    private int floating;
    private int looseLeaves;
    private int setBlocks;
    private final Map<String, int[]> perFeature = new TreeMap<>();
    private final List<String> lines = new ArrayList<>();

    /** The columns to work on. */
    record Mask(int x0, int z0, int width, int height, byte[] values)
    {
        boolean on(final int x, final int z)
        {
            final int i = x - x0;
            final int j = z - z0;
            return i >= 0 && j >= 0 && i < width && j < height && values[j * width + i] == 1;
        }

        static Mask read(final Path path, final Properties props) throws IOException
        {
            if (path.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png"))
            {
                final BufferedImage img = ImageIO.read(path.toFile());
                final int x0 = Integer.parseInt(props.getProperty("x0").trim());
                final int z0 = Integer.parseInt(props.getProperty("z0").trim());
                final byte[] values = new byte[img.getWidth() * img.getHeight()];
                for (int j = 0; j < img.getHeight(); j++)
                {
                    for (int i = 0; i < img.getWidth(); i++)
                    {
                        values[j * img.getWidth() + i] = (byte) (((img.getRGB(i, j) >> 16) & 0xFF) > 127 ? 1 : 0);
                    }
                }
                return new Mask(x0, z0, img.getWidth(), img.getHeight(), values);
            }
            try (InputStream in = Files.newInputStream(path); DataInputStream data = new DataInputStream(new java.io.BufferedInputStream(in)))
            {
                final byte[] magic = new byte[4];
                data.readFully(magic);
                if (!Arrays.equals(magic, new byte[] {'I', 'R', 'M', 'Q'}))
                {
                    throw new IOException("pas un masque IRMQ : " + path);
                }
                final int x0 = data.readInt();
                final int z0 = data.readInt();
                final int width = data.readInt();
                final int height = data.readInt();
                final byte[] values = new byte[width * height];
                data.readFully(values);
                return new Mask(x0, z0, width, height, values);
            }
        }
    }

    @Override
    public List<String> setup(final IColony ignored, final ServerLevel level)
    {
        final Properties props = ScenarioRunner.request();
        decorate = Boolean.parseBoolean(props.getProperty("decorer", "true").trim());
        clean = Boolean.parseBoolean(props.getProperty("nettoyer", "true").trim());
        final String where = props.getProperty("masque", "").trim();
        try
        {
            Path path = Path.of(where);
            if (!path.isAbsolute())
            {
                path = level.getServer().getServerDirectory().resolve(where);
            }
            mask = Mask.read(path, props);
        }
        catch (final Exception e)
        {
            ended = true;
            lines.add("FAIL masque illisible (" + where + ") : " + e);
            return lines;
        }
        if (Boolean.parseBoolean(props.getProperty("garde_cite", "true").trim()))
        {
            city = Empire.get(level.getServer()).cityZone();
        }
        int on = 0;
        final LongSet chunks = new LongOpenHashSet();
        for (int j = 0; j < mask.height; j++)
        {
            for (int i = 0; i < mask.width; i++)
            {
                if (mask.values[j * mask.width + i] == 1)
                {
                    on++;
                    chunks.add(ChunkPos.asLong(mask.x0 + i >> 4, mask.z0 + j >> 4));
                }
            }
        }
        final LongSet tileKeys = new LongOpenHashSet();
        chunks.forEach(key -> tileKeys.add(ChunkPos.asLong(Math.floorDiv(ChunkPos.getX(key), TILE), Math.floorDiv(ChunkPos.getZ(key), TILE))));
        final List<int[]> sorted = new ArrayList<>();
        tileKeys.forEach(key -> sorted.add(new int[] {ChunkPos.getX(key), ChunkPos.getZ(key)}));
        sorted.sort((a, b) -> a[1] != b[1] ? Integer.compare(a[1], b[1]) : Integer.compare(a[0], b[0]));
        tiles.addAll(sorted);
        tilesTotal = tiles.size();
        startedAt = System.currentTimeMillis();
        lines.add("masque " + mask.width + " x " + mask.height + " depuis (" + mask.x0 + ", " + mask.z0 + "), " + on + " colonnes à décorer dans " + chunks.size()
                    + " chunks (" + tilesTotal + " tuiles de " + TILE + " x " + TILE + "), zone de la cité " + (city == null ? "absente ou ignorée" : "gardée"));
        return new ArrayList<>(lines);
    }

    @Override
    public void tick(final IColony colony, final ServerLevel level, final long tick)
    {
        if (!sprintStopped)
        {
            sprintStopped = true;
            level.getServer().tickRateManager().stopSprinting();
        }
        if (ended)
        {
            return;
        }
        final ServerChunkCache cache = level.getChunkSource();
        if (current == null)
        {
            if (tiles.isEmpty())
            {
                if (cache.getLightEngine().hasLightWork() && waitTicks++ < 400)
                {
                    return;
                }
                level.getServer().saveEverything(true, true, true);
                ended = true;
                return;
            }
            current = tiles.poll();
            // The tile and a ring of one chunk: a feature started in the tile may spill over, and reads its neighbours
            for (int x = current[0] * TILE - 1; x <= current[0] * TILE + TILE; x++)
            {
                for (int z = current[1] * TILE - 1; z <= current[1] * TILE + TILE; z++)
                {
                    final ChunkPos pos = new ChunkPos(x, z);
                    cache.addRegionTicket(MondePregen.TICKET, pos, 0, pos);
                    held.add(pos);
                }
            }
            waitTicks = 0;
            return;
        }
        for (final ChunkPos pos : held)
        {
            if (cache.getChunkNow(pos.x, pos.z) == null)
            {
                return;
            }
        }
        if (waitTicks == 0)
        {
            work(level);
        }
        // Let the light catch up on what was just placed before the chunks go back to disk
        if (cache.getLightEngine().hasLightWork() && waitTicks++ < 200)
        {
            return;
        }
        for (final ChunkPos pos : held)
        {
            cache.removeRegionTicket(MondePregen.TICKET, pos, 0, pos);
        }
        held.clear();
        current = null;
        tilesDone++;
        if (tilesDone % 50 == 0)
        {
            InterregneMod.LOGGER.info("Végétation : {}/{} tuiles ({} s)", tilesDone, tilesTotal, (System.currentTimeMillis() - startedAt) / 1000);
        }
    }

    private void work(final ServerLevel level)
    {
        waitTicks = 1;
        for (int x = current[0] * TILE; x < current[0] * TILE + TILE; x++)
        {
            for (int z = current[1] * TILE; z < current[1] * TILE + TILE; z++)
            {
                if (!touches(x, z))
                {
                    continue;
                }
                if (decorate)
                {
                    decorate(level, new ChunkPos(x, z));
                    chunksDecorated++;
                }
            }
        }
        if (clean)
        {
            for (int x = current[0] * TILE; x < current[0] * TILE + TILE; x++)
            {
                for (int z = current[1] * TILE; z < current[1] * TILE + TILE; z++)
                {
                    if (touches(x, z))
                    {
                        cleanChunk(level, new ChunkPos(x, z));
                    }
                }
            }
        }
    }

    private boolean touches(final int cx, final int cz)
    {
        for (int x = cx << 4; x < (cx << 4) + 16; x++)
        {
            for (int z = cz << 4; z < (cz << 4) + 16; z++)
            {
                if (mask.on(x, z))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean writable(final int x, final int z)
    {
        return mask.on(x, z) && (city == null || !city.contains(Level.OVERWORLD.location().toString(), x + 0.5, z + 0.5, false));
    }

    /** {@code ChunkGenerator.applyBiomeDecoration}, VEGETAL_DECORATION step only, through the guarded level. */
    private void decorate(final ServerLevel level, final ChunkPos chunk)
    {
        final ChunkGenerator generator = level.getChunkSource().getGenerator();
        final SectionPos section = SectionPos.of(chunk, level.getMinSection());
        final BlockPos origin = section.origin();
        if (steps == null)
        {
            steps = FeatureSorter.buildFeaturesPerStep(List.copyOf(generator.getBiomeSource().possibleBiomes()),
              biome -> biome.value().getGenerationSettings().features(), true);
        }
        final int step = GenerationStep.Decoration.VEGETAL_DECORATION.ordinal();
        if (step >= steps.size())
        {
            return;
        }
        final WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(RandomSupport.generateUniqueSeed()));
        final long seed = random.setDecorationSeed(level.getSeed(), origin.getX(), origin.getZ());
        final Set<Holder<Biome>> biomes = new java.util.HashSet<>();
        ChunkPos.rangeClosed(chunk, 1).forEach(pos -> {
            for (final LevelChunkSection s : level.getChunk(pos.x, pos.z).getSections())
            {
                s.getBiomes().getAll(biomes::add);
            }
        });
        biomes.retainAll(generator.getBiomeSource().possibleBiomes());
        final FeatureSorter.StepFeatureData data = steps.get(step);
        final IntSet indexes = new IntArraySet();
        for (final Holder<Biome> biome : biomes)
        {
            final List<HolderSet<PlacedFeature>> features = biome.value().getGenerationSettings().features();
            if (step < features.size())
            {
                features.get(step).stream().map(Holder::value).forEach(f -> indexes.add(data.indexMapping().applyAsInt(f)));
            }
        }
        final int[] sorted = indexes.toIntArray();
        Arrays.sort(sorted);
        final var registry = level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE);
        for (final int index : sorted)
        {
            final PlacedFeature feature = data.features().get(index);
            random.setFeatureSeed(seed, index, step);
            final String name = String.valueOf(registry.getKey(feature));
            final int[] count = perFeature.computeIfAbsent(name, k -> new int[2]);
            // PlacedFeature.placeWithBiomeCheck, spot by spot (same random draws, same order): each spot is placed on
            // its own guarded level, which keeps its writes until the whole tree or patch is known
            final Guard reader = new Guard(level);
            final PlacementContext context = new PlacementContext(reader.proxy, generator, Optional.of(feature));
            Stream<BlockPos> spots = Stream.of(origin);
            for (final PlacementModifier modifier : feature.placement())
            {
                spots = spots.flatMap(p -> modifier.getPositions(context, random, p));
            }
            final ConfiguredFeature<?, ?> configured = feature.feature().value();
            spots.forEach(spot -> {
                final Guard guard = new Guard(level);
                configured.place(guard.proxy, generator, random, spot);
                if (guard.writes.isEmpty())
                {
                    return;
                }
                if (guard.refused)
                {
                    refused++;
                    count[1]++;
                    return;
                }
                for (final Map.Entry<Long, Write> w : guard.writes.entrySet())
                {
                    level.setBlock(BlockPos.of(w.getKey()), w.getValue().state, w.getValue().flags);
                    setBlocks++;
                }
                placed++;
                count[0]++;
            });
        }
    }

    private record Write(BlockState state, int flags)
    {
    }

    /**
     * A {@link WorldGenLevel} that reads the real level (plus its own pending writes) and keeps every write for later.
     * One placed feature runs on it; the writes are applied only if none of them falls where the mask forbids.
     */
    private final class Guard implements InvocationHandler
    {
        final ServerLevel level;
        final WorldGenLevel proxy;
        final Map<Long, Write> writes = new LinkedHashMap<>();
        boolean refused;

        Guard(final ServerLevel level)
        {
            this.level = level;
            this.proxy = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(), new Class<?>[] {WorldGenLevel.class}, this);
        }

        private BlockState state(final BlockPos pos)
        {
            final Write w = writes.get(pos.asLong());
            return w != null ? w.state : level.getBlockState(pos);
        }

        private boolean write(final BlockPos pos, final BlockState state, final int flags)
        {
            if (!writable(pos.getX(), pos.getZ()))
            {
                refused = true;
            }
            writes.put(pos.asLong(), new Write(state, flags));
            return true;
        }

        @Override
        @SuppressWarnings("unchecked")
        public Object invoke(final Object self, final Method method, final Object[] args) throws Throwable
        {
            final String name = method.getName();
            final int n = args == null ? 0 : args.length;
            switch (name)
            {
                case "setBlock":
                    return write((BlockPos) args[0], (BlockState) args[1], (Integer) args[2]);
                case "removeBlock":
                    return write((BlockPos) args[0], ((BlockPos) args[0]).getY() < 0 ? Blocks.CAVE_AIR.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
                case "destroyBlock":
                    return write((BlockPos) args[0], Blocks.AIR.defaultBlockState(), 3);
                case "addFreshEntity":
                    return false;
                case "getBlockState":
                    return state((BlockPos) args[0]);
                case "getFluidState":
                    return state((BlockPos) args[0]).getFluidState();
                case "isStateAtPosition":
                    return ((Predicate<BlockState>) args[1]).test(state((BlockPos) args[0]));
                case "isFluidAtPosition":
                    return ((Predicate<FluidState>) args[1]).test(state((BlockPos) args[0]).getFluidState());
                case "isEmptyBlock":
                    return state((BlockPos) args[0]).isAir();
                case "getHeight":
                    if (n == 3)
                    {
                        return level.getHeight(finalType((Heightmap.Types) args[0]), (Integer) args[1], (Integer) args[2]);
                    }
                    break;
                case "getHeightmapPos":
                    return level.getHeightmapPos(finalType((Heightmap.Types) args[0]), (BlockPos) args[1]);
                case "equals":
                    return self == args[0];
                case "hashCode":
                    return System.identityHashCode(self);
                case "toString":
                    return "Guard[" + level + "]";
                default:
                    break;
            }
            try
            {
                return method.invoke(level, args);
            }
            catch (final InvocationTargetException e)
            {
                throw e.getCause();
            }
        }
    }

    /** A loaded chunk keeps only the final heightmaps; the worldgen ones a placement may ask for map onto them. */
    private static Heightmap.Types finalType(final Heightmap.Types type)
    {
        return switch (type)
        {
            case WORLD_SURFACE_WG -> Heightmap.Types.WORLD_SURFACE;
            case OCEAN_FLOOR_WG -> Heightmap.Types.OCEAN_FLOOR;
            default -> type;
        };
    }

    /**
     * Floating blocks on the mask's columns: a clump of blocks (leaves included, fluids not) with air under it, that
     * does not reach the ground within {@link #FLOAT_CAP} blocks, nor a column outside the mask, nor an unloaded chunk.
     * Leaves cut off from every log (distance 7, not placed by a player) go too.
     */
    private void cleanChunk(final ServerLevel level, final ChunkPos chunk)
    {
        final LongSet anchored = new LongOpenHashSet();
        final LevelChunk lc = level.getChunk(chunk.x, chunk.z);
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++)
        {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++)
            {
                if (!writable(x, z))
                {
                    continue;
                }
                final int top = lc.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
                for (int y = top; y > level.getMinBuildHeight() + 1 && y > 0; y--)
                {
                    pos.set(x, y, z);
                    final BlockState state = lc.getBlockState(pos);
                    if (state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT) && state.getValue(LeavesBlock.DISTANCE) >= LeavesBlock.DECAY_DISTANCE)
                    {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
                        looseLeaves++;
                        continue;
                    }
                    if (!solidish(state) || state.is(BlockTags.LEAVES))
                    {
                        continue;
                    }
                    final BlockState below = lc.getBlockState(pos.below());
                    if (!below.isAir() || anchored.contains(pos.asLong()))
                    {
                        continue;
                    }
                    final LongSet clump = clump(level, pos.immutable(), anchored);
                    if (clump == null)
                    {
                        continue;
                    }
                    clump.forEach(key -> {
                        final BlockPos p = BlockPos.of(key);
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
                        floating++;
                        // what grew on it (grass, flowers, a tall plant) goes with it
                        BlockPos up = p.above();
                        while (!clump.contains(up.asLong()))
                        {
                            final BlockState s = level.getBlockState(up);
                            if (s.isAir() || s.isSolid() || !s.getFluidState().isEmpty())
                            {
                                break;
                            }
                            level.setBlock(up, Blocks.AIR.defaultBlockState(), 2 | 16);
                            up = up.above();
                        }
                    });
                }
            }
        }
    }

    private static boolean solidish(final BlockState state)
    {
        return !state.isAir() && state.getFluidState().isEmpty() && (state.isSolid() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS));
    }

    /**
     * The clump holding {@code start}, or null when it is held up (too big, touches a column out of the mask, or an
     * unloaded chunk); every block of a held-up clump goes into {@code anchored} so it is never walked again.
     */
    private LongSet clump(final ServerLevel level, final BlockPos start, final LongSet anchored)
    {
        final LongSet seen = new LongOpenHashSet();
        final ArrayDeque<Long> queue = new ArrayDeque<>();
        seen.add(start.asLong());
        queue.add(start.asLong());
        boolean held = false;
        final BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty())
        {
            final BlockPos p = BlockPos.of(queue.poll());
            for (final Direction d : Direction.values())
            {
                next.setWithOffset(p, d);
                final long key = next.asLong();
                if (seen.contains(key))
                {
                    continue;
                }
                if (next.getY() <= level.getMinBuildHeight() + 1 || anchored.contains(key))
                {
                    held = true;
                    break;
                }
                if (level.getChunkSource().getChunkNow(next.getX() >> 4, next.getZ() >> 4) == null)
                {
                    held = true;
                    break;
                }
                final BlockState s = level.getBlockState(next);
                if (!solidish(s))
                {
                    continue;
                }
                if (!writable(next.getX(), next.getZ()))
                {
                    held = true;
                    break;
                }
                seen.add(key);
                queue.add(key);
                if (seen.size() > FLOAT_CAP)
                {
                    held = true;
                    break;
                }
            }
            if (held)
            {
                break;
            }
        }
        if (held)
        {
            anchored.addAll(seen);
            return null;
        }
        return seen;
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return ended;
    }

    @Override
    public String snapshot(final IColony ignored, final ServerLevel level)
    {
        return tilesDone + "/" + tilesTotal + " tuiles, " + placed + " placements, " + refused + " refusés, " + floating + " blocs flottants, "
                 + (System.currentTimeMillis() - startedAt) / 1000 + " s";
    }

    @Override
    public List<String> verdict(final IColony ignored, final ServerLevel level)
    {
        final List<String> out = new ArrayList<>();
        if (mask == null)
        {
            out.addAll(lines);
            return out;
        }
        out.add("Par feature (posées / refusées par le masque) :");
        perFeature.forEach((k, v) -> {
            if (v[0] + v[1] > 0)
            {
                out.add("  " + k + " : " + v[0] + " / " + v[1]);
            }
        });
        out.add((tilesDone == tilesTotal ? "PASS " : "FAIL ") + tilesDone + "/" + tilesTotal + " tuiles, " + chunksDecorated + " chunks redécorés : " + placed
                  + " placements posés (" + setBlocks + " blocs), " + refused + " refusés car ils touchaient une colonne 0 ou la cité ; " + floating
                  + " blocs flottants et " + looseLeaves + " feuilles orphelines retirés ; sauvegardé en " + (System.currentTimeMillis() - startedAt) / 1000 + " s");
        return out;
    }
}
