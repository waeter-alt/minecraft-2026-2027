package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.DonjonInstances;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Clearable;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CommandBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

/**
 * Places an arena in its dimension (mod/docs/mode-pvp.md, 3.3): empty the arena box, entities then blocks, then place
 * its structures without neighbour updates, barriers turned to air and command blocks filtered
 * ({@link ArenaCommandFilter}). Every command block met is written to logs/interregne-arenes-import.txt.
 * <p>
 * The arenas were built in a flat world (Arene Semaine: dirt up to Y85, grass at Y86) and lean on it: cells the
 * structures leave undefined were that ground, Le Piège digs its pits into it, the sand of Les Abysses rests on it. So
 * under the structures, an arena with a {@code sol} gets that ground back before being placed; around it stays the void.
 * <p>
 * An import never holds the server up: it is a list of steps ({@link Job}) sharing {@code arena.placeBudgetMs} of each tick,
 * without a limit while nobody is connected. The structures are read off the server thread, the chunks asked for without
 * waiting. Until the last block is down the chunks are loaded but asleep: no scheduled tick runs, or water would flow into
 * an arena half placed. Those ticks are then spread ({@link DonjonInstances#spread}) and the arena left awake until they are
 * over, before anyone comes in. Nobody may be in an arena being placed ({@link ArenaSessions#sendEveryoneOut}).
 * <p>
 * Entities of a chunk load after its blocks, and an arena placed earlier keeps its item frames and armour stands on disk:
 * clearing before they are back would place a second copy next to the first.
 */
public final class ArenaImporter
{
    /** Clients see the blocks; no neighbour or shape update, so nothing reacts while the arena goes up. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** Holds the arena's chunks for the time of the placing: loaded and no more, then alive. Each hold has its own tickets. */
    private static final TicketType<Integer> TICKET = TicketType.create("interregne_arene_pose", Comparator.<Integer>naturalOrder());
    private static final int ASLEEP = 0;
    private static final int AWAKE = 2;
    private static final int FLUIDS_PER_TICK = 3000;
    private static final int BLOCKS_PER_TICK = 100;
    /** What goes on moving this long after the last tick the placing scheduled (a clock, a machine) is the arena's own life. */
    private static final int MAX_SETTLE_TICKS = 600;
    /** Nobody connected: a whole step in one tick, the server starts as fast as it can. */
    private static final long NO_LIMIT = Long.MAX_VALUE;
    /** The clock is read once for this many blocks. */
    private static final int BATCH = 32;
    private static final long REPORT_MAX_BYTES = 2_000_000;
    private static final String REPORT = "interregne-arenes-import.txt";

    private static final Map<String, Job> JOBS = new LinkedHashMap<>();
    private static int holds;

    /** Measuring run (tools/arene_pose_ticks.sh): the log says when each phase begins and ends. */
    private static final boolean MEASURED = System.getenv("INTERREGNE_TICKS") != null;

    /** A phase of an opening begins or ends, for the measuring run only. */
    public static void mark(final String arena, final String phase, final boolean begin)
    {
        if (MEASURED)
        {
            InterregneMod.LOGGER.info("[pose] {} {} {} {}", System.currentTimeMillis(), arena, phase, begin ? "debut" : "fin");
        }
    }

    /** One command block of the arena and what became of it. */
    public record CommandLine(BlockPos pos, String command, ArenaCommandFilter.Verdict verdict)
    {
    }

    public record Result(boolean success, String message, int blocks, int barriers, int entitiesRemoved, int entitiesPlaced,
                         List<CommandLine> commands)
    {
        static Result failure(final String message)
        {
            return new Result(false, message, 0, 0, 0, 0, List.of());
        }
    }

    /** A structure of the arena: what its blocks become once filtered, in its own order. */
    private record Piece(StructureTemplate template, StructurePlaceSettings settings, BlockPos origin, List<StructureTemplate.StructureBlockInfo> blocks)
    {
    }

    /** The structures of an arena, read off the server thread. */
    private record Model(List<Piece> pieces, List<BoundingBox> footprints, Filter filter)
    {
    }

    /** The chunks of an arena, asked for without waiting and kept while they are needed. */
    static final class Hold
    {
        private final String arena;
        private final ServerLevel level;
        private final List<ChunkPos> chunks;
        private final DonjonInstances.Loading loading = new DonjonInstances.Loading();
        /** The level of the tickets, null without any. */
        @Nullable
        private Integer held;
        private final int number = holds++;

        Hold(final ArenaDefinition arena, final ServerLevel level)
        {
            this.arena = arena.id();
            this.level = level;
            final BoundingBox box = arena.box();
            chunks = ChunkPos.rangeClosed(new ChunkPos(box.minX() >> 4, box.minZ() >> 4), new ChunkPos(box.maxX() >> 4, box.maxZ() >> 4)).toList();
        }

        void asleep()
        {
            hold(ASLEEP);
        }

        private void awake()
        {
            hold(AWAKE);
        }

        /** The new tickets before the old ones go: nothing unloads in between. */
        private void hold(final int distance)
        {
            chunks.forEach(chunk -> level.getChunkSource().addRegionTicket(TICKET, chunk, distance, number));
            release();
            held = distance;
        }

        /**
         * All at once: a chunk stays loaded as long as one around it is held, so letting them go a few per tick unloads
         * nothing before the last. The game writes them to disk in the time its ticks have left.
         */
        void release()
        {
            if (held != null)
            {
                chunks.forEach(chunk -> level.getChunkSource().removeRegionTicket(TICKET, chunk, held, number));
                held = null;
            }
        }

        private int missingBlocks()
        {
            return (int) chunks.stream().filter(chunk -> level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null).count();
        }

        private int missingEntities()
        {
            return (int) chunks.stream().filter(chunk -> !level.areEntitiesLoaded(chunk.toLong())).count();
        }

        /** Whether all of it is there now, asked for or not. */
        boolean complete()
        {
            return missingBlocks() + missingEntities() == 0;
        }

        /** To call every tick from {@link #asleep}: whether all of it is there, or the rest will never come. */
        boolean ready()
        {
            final int blocks = missingBlocks();
            final int entities = missingEntities();
            if (!loading.over(blocks, entities, Util.getMillis()))
            {
                return false;
            }
            if (blocks + entities > 0)
            {
                InterregneMod.LOGGER.warn("Arène {} : {} chunks et {} lots d'entités ne se chargent pas, on continue sans", arena, blocks, entities);
            }
            return true;
        }
    }

    private enum Step
    {
        MODEL,
        CHUNKS,
        ENTITIES,
        SWEEP,
        BLOCKS,
        BLOCK_ENTITIES,
        WAKE,
        SETTLE,
        DONE
    }

    /** An import in progress. */
    public static final class Job
    {
        private final ArenaDefinition arena;
        private final ServerLevel level;
        private final AABB area;
        private final Hold hold;
        private final List<ChunkPos> chunks;
        private final List<Consumer<Result>> callbacks = new ArrayList<>();
        private CompletableFuture<Model> reading = CompletableFuture.failedFuture(new IllegalStateException("pose jamais commencée"));
        private Step step = Step.MODEL;
        /** How far the step is: a chunk or a block of the structure. */
        private int at;
        private int y;
        private int piece;
        @Nullable
        private Model model;
        private final List<BlockPos> withData = new ArrayList<>();
        private int removed;
        private int placed;
        private long wake;
        private int fluidTicks;
        private int blockTicks;
        private final DonjonInstances.Loading waking = new DonjonInstances.Loading();
        private boolean awake;
        private long settledBy;
        @Nullable
        private Result result;

        private Job(final ArenaDefinition arena, final ServerLevel level)
        {
            this.arena = arena;
            this.level = level;
            area = AABB.of(arena.box());
            hold = new Hold(arena, level);
            chunks = hold.chunks;
        }

        public boolean done()
        {
            return result != null;
        }

        @Nullable
        public Result result()
        {
            return result;
        }

        private void begin()
        {
            mark(arena.id(), "lecture", true);
            reading = CompletableFuture.supplyAsync(() -> read(level, arena), Util.backgroundExecutor());
        }

        /**
         * Goes as far as the time allows.
         *
         * @return whether the import is over
         */
        private boolean tick(final long deadline)
        {
            try
            {
                while (step != Step.DONE)
                {
                    if (!run(deadline))
                    {
                        return false;
                    }
                    step = step == Step.BLOCK_ENTITIES && piece < model.pieces().size() ? Step.BLOCKS : Step.values()[step.ordinal() + 1];
                    at = 0;
                }
                result = success();
            }
            catch (final RuntimeException e)
            {
                final Throwable cause = e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
                InterregneMod.LOGGER.error("Arène {} : la pose a échoué", arena.id(), cause);
                result = Result.failure(cause instanceof MissingStructure ? cause.getMessage() : "la pose a échoué : " + cause);
            }
            return true;
        }

        /** @return whether the step is over; it stops by itself when the time is up, and goes on from there at the next tick. */
        private boolean run(final long deadline)
        {
            return switch (step)
            {
                case MODEL -> model();
                case CHUNKS -> load();
                case ENTITIES ->
                {
                    removed = discardEntities(level, area);
                    yield true;
                }
                case SWEEP -> sweep(deadline);
                case BLOCKS -> blocks(deadline);
                case BLOCK_ENTITIES -> blockEntities(deadline);
                case WAKE -> wake(deadline);
                case SETTLE -> settle();
                case DONE -> true;
            };
        }

        private boolean model()
        {
            if (!reading.isDone())
            {
                return false;
            }
            model = reading.join();
            mark(arena.id(), "lecture", false);
            mark(arena.id(), "chunks", true);
            hold.asleep();
            return true;
        }

        private boolean load()
        {
            // What the features put in it goes first, if this very arena is closing
            if (!hold.ready() || ArenaRuntime.closing(arena.id()))
            {
                return false;
            }
            mark(arena.id(), "chunks", false);
            mark(arena.id(), "pose", true);
            y = bottom();
            return true;
        }

        private int bottom()
        {
            return Math.max(arena.box().minY(), level.getMinBuildHeight());
        }

        /** Every cell of the box back to air, or to its ground under the structures, one layer of a chunk at a time. */
        private boolean sweep(final long deadline)
        {
            final BoundingBox box = arena.box();
            final int top = Math.min(box.maxY(), level.getMaxBuildHeight() - 1);
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            while (at < chunks.size())
            {
                final ChunkPos chunk = chunks.get(at);
                final LevelChunk blocks = level.getChunk(chunk.x, chunk.z);
                while (y <= top)
                {
                    final LevelChunkSection section = blocks.getSection(blocks.getSectionIndex(y));
                    if (section.hasOnlyAir() && (arena.ground() == null || y > arena.ground()))
                    {
                        y = (y | 15) + 1;
                        continue;
                    }
                    for (int x = Math.max(box.minX(), chunk.getMinBlockX()); x <= Math.min(box.maxX(), chunk.getMaxBlockX()); x++)
                    {
                        for (int z = Math.max(box.minZ(), chunk.getMinBlockZ()); z <= Math.min(box.maxZ(), chunk.getMaxBlockZ()); z++)
                        {
                            final BlockState target = arena.ground() == null || y > arena.ground() || !covered(model.footprints(), x, z) ? Blocks.AIR.defaultBlockState()
                              : y == arena.ground() ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState();
                            if (section.getBlockState(x & 15, y & 15, z & 15) != target)
                            {
                                pos.set(x, y, z);
                                Clearable.tryClear(level.getBlockEntity(pos));
                                level.setBlock(pos, target, FLAGS | Block.UPDATE_SUPPRESS_DROPS);
                            }
                        }
                    }
                    y++;
                    if (late(deadline))
                    {
                        return false;
                    }
                }
                at++;
                y = bottom();
            }
            // What the blocks taken away dropped
            removed += discardEntities(level, area);
            return true;
        }

        /** StructureTemplate.placeInWorld, which cannot stop on the way: its blocks in its order, its flags, no neighbour update. */
        private boolean blocks(final long deadline)
        {
            final List<StructureTemplate.StructureBlockInfo> blocks = model.pieces().get(piece).blocks();
            while (at < blocks.size())
            {
                final StructureTemplate.StructureBlockInfo block = blocks.get(at++);
                if (block.nbt() != null)
                {
                    Clearable.tryClear(level.getBlockEntity(block.pos()));
                    level.setBlock(block.pos(), Blocks.BARRIER.defaultBlockState(), Block.UPDATE_INVISIBLE | Block.UPDATE_KNOWN_SHAPE);
                }
                if (level.setBlock(block.pos(), block.state(), FLAGS) && block.nbt() != null)
                {
                    withData.add(block.pos());
                    final BlockEntity entity = level.getBlockEntity(block.pos());
                    if (entity != null)
                    {
                        if (entity instanceof RandomizableContainer)
                        {
                            block.nbt().putLong("LootTableSeed", level.getRandom().nextLong());
                        }
                        entity.loadWithComponents(block.nbt(), level.registryAccess());
                    }
                }
                if ((block.nbt() != null || at % BATCH == 0) && late(deadline))
                {
                    return false;
                }
            }
            return true;
        }

        /** Once all the blocks of the structure are there: what its block entities tell around them, then its entities, once. */
        private boolean blockEntities(final long deadline)
        {
            while (at < withData.size())
            {
                final BlockEntity entity = level.getBlockEntity(withData.get(at++));
                if (entity != null)
                {
                    entity.setChanged();
                }
                if (late(deadline))
                {
                    return false;
                }
            }
            withData.clear();
            final Piece done = model.pieces().get(piece++);
            done.template().addEntitiesToWorld(level, done.origin(), done.settings());
            if (piece == model.pieces().size())
            {
                placed = level.getEntities((Entity) null, area, entity -> !(entity instanceof Player)).size();
                mark(arena.id(), "pose", false);
                mark(arena.id(), "ecoulement", true);
            }
            return true;
        }

        /**
         * The ticks the blocks scheduled (165,000 of water in Les Abysses) start from now, a few at a time: all of them are
         * late by now, and would run in the first tick of the arena.
         */
        private boolean wake(final long deadline)
        {
            final boolean alone = deadline == NO_LIMIT;
            if (at == 0)
            {
                // Spreading takes some ticks too: none of what it spreads may be due before the chunks wake up
                wake = level.getGameTime() + 1 + (alone ? 0 : chunks.size());
                fluidTicks = 0;
                blockTicks = 0;
            }
            while (at < chunks.size())
            {
                final LevelChunk chunk = level.getChunk(chunks.get(at).x, chunks.get(at).z);
                at++;
                // Those saved with the chunk, if the arena was left before they were over
                chunk.unpackTicks(level.getGameTime());
                fluidTicks = DonjonInstances.spread(chunk.getFluidTicks(), fluidTicks, alone ? Integer.MAX_VALUE : FLUIDS_PER_TICK, wake);
                blockTicks = DonjonInstances.spread(chunk.getBlockTicks(), blockTicks, alone ? Integer.MAX_VALUE : BLOCKS_PER_TICK, wake);
                if (at < chunks.size() && late(deadline))
                {
                    return false;
                }
            }
            hold.awake();
            settledBy = (alone ? 0 : Math.max(fluidTicks / FLUIDS_PER_TICK, blockTicks / BLOCKS_PER_TICK)) + MAX_SETTLE_TICKS;
            mark(arena.id(), "reveil", true);
            return true;
        }

        /** The arena lives until nothing is scheduled in it any more. */
        private boolean settle()
        {
            // Without a player, a level stops its entities after a while: the sand would hang in the air
            level.resetEmptyTime();
            if (!awake)
            {
                // A chunk runs its ticks once those around it are there, made on other threads: counted from before, the
                // arena could open with all its water still waiting, which would flow under the first player
                final int asleep = (int) chunks.stream().filter(chunk -> !level.getChunkSource().isPositionTicking(chunk.toLong())).count();
                if (!waking.over(asleep, 0, Util.getMillis()))
                {
                    return false;
                }
                if (asleep > 0)
                {
                    InterregneMod.LOGGER.warn("Arène {} : {} chunks ne s'éveillent pas, on continue sans", arena.id(), asleep);
                }
                awake = true;
                settledBy += Math.max(wake, level.getGameTime());
                mark(arena.id(), "reveil", false);
            }
            if (level.getGameTime() < settledBy && chunks.stream().anyMatch(chunk -> pending(level.getChunk(chunk.x, chunk.z))))
            {
                return false;
            }
            if (level.getGameTime() >= settledBy)
            {
                InterregneMod.LOGGER.info("Arène {} : il reste des blocs qui bougent {} ticks après la pose, ouverte ainsi", arena.id(), MAX_SETTLE_TICKS);
            }
            mark(arena.id(), "ecoulement", false);
            return true;
        }

        /** A fire schedules its next tick for ever: it is not waited for. */
        private static boolean pending(final LevelChunk chunk)
        {
            return chunk.getFluidTicks().count() > 0 || chunk.getBlockTicks() instanceof final LevelChunkTicks<Block> ticks
              && ticks.getAll().anyMatch(tick -> !(tick.type() instanceof BaseFireBlock));
        }

        private Result success()
        {
            final Filter filter = model.filter();
            final long kept = filter.commands.stream().filter(line -> line.verdict().kept()).count();
            return new Result(true, String.format("posée : %d blocs, %d barrières retirées, %d/%d blocs de commande gardés, %d entités retirées puis %d posées",
              filter.blocks, filter.barriers, kept, filter.commands.size(), removed, placed),
              filter.blocks, filter.barriers, removed, placed, List.copyOf(filter.commands));
        }

        private void conclude()
        {
            if (result.success())
            {
                ArenaState.get(level.getServer()).markPlaced(arena.id(), arena.version(), System.currentTimeMillis());
            }
            writeReport(level.getServer(), arena, result);
            InterregneMod.LOGGER.info("Arène {} : {}", arena.name(), result.message());
            for (final Consumer<Result> callback : callbacks)
            {
                callback.accept(result);
            }
        }
    }

    private static boolean late(final long deadline)
    {
        return deadline != NO_LIMIT && System.nanoTime() >= deadline;
    }

    private static final class MissingStructure extends RuntimeException
    {
        MissingStructure(final ResourceLocation structure)
        {
            super("structure " + structure + " introuvable");
        }
    }

    /** Off the server thread: touches no block of the world. */
    private static Model read(final ServerLevel level, final ArenaDefinition arena)
    {
        final Filter filter = new Filter(arena.box());
        final List<Piece> pieces = new ArrayList<>();
        final List<BoundingBox> footprints = new ArrayList<>();
        for (final ArenaDefinition.Layer layer : arena.layers())
        {
            final StructureTemplate template = level.getServer().getStructureManager().get(layer.structure())
              .orElseThrow(() -> new MissingStructure(layer.structure()));
            final BlockPos origin = layer.origin();
            final StructurePlaceSettings settings = settings().addProcessor(filter);
            final List<StructureTemplate.StructureBlockInfo> raw = template.palettes.isEmpty() ? List.of()
              : settings.getRandomPalette(template.palettes, origin).blocks();
            pieces.add(new Piece(template, settings, origin, StructureTemplate.processBlockInfos(level, origin, origin, settings, raw, template)));
            footprints.add(template.getBoundingBox(settings, origin));
        }
        return new Model(pieces, footprints, filter);
    }

    private ArenaImporter()
    {
    }

    /** Whether arenas are placed on their own at startup and on opening (off in the GameTest server). */
    public static boolean autoImport()
    {
        return Config.ARENA_AUTO_IMPORT.get() && !"false".equalsIgnoreCase(System.getProperty("interregne.arena.autoImport"));
    }

    @Nullable
    public static ServerLevel level(final MinecraftServer server, final ArenaDefinition arena)
    {
        return server.getLevel(ArenaDimensions.key(arena.dimension()));
    }

    public static boolean busy(final String arena)
    {
        return JOBS.containsKey(arena);
    }

    /**
     * Starts placing an arena; the callback runs on the server thread once it is placed (or failed). Asking again
     * while it is running joins the running import.
     */
    public static Job start(final MinecraftServer server, final ArenaDefinition arena, @Nullable final Consumer<Result> done)
    {
        Job job = JOBS.get(arena.id());
        if (job == null)
        {
            final ServerLevel level = level(server, arena);
            if (level == null)
            {
                final Job failed = new Job(arena, server.overworld());
                failed.result = Result.failure("dimension " + arena.dimension() + " absente du serveur");
                if (done != null)
                {
                    done.accept(failed.result);
                }
                return failed;
            }
            job = new Job(arena, level);
            InterregneMod.LOGGER.info("Arène {} : pose en cours…", arena.name());
            JOBS.put(arena.id(), job);
            ArenaSessions.sendEveryoneOut(level, arena.id());
            job.begin();
        }
        if (done != null)
        {
            job.callbacks.add(done);
        }
        return job;
    }

    static void tick(final MinecraftServer server)
    {
        final long end = server.getPlayerCount() == 0 ? NO_LIMIT : System.nanoTime() + Config.ARENA_PLACE_BUDGET_MS.get() * 1_000_000L;
        int left = JOBS.size();
        for (final Job job : List.copyOf(JOBS.values()))
        {
            final long now = System.nanoTime();
            if (job.tick(end == NO_LIMIT ? NO_LIMIT : now + Math.max(0, end - now) / left--))
            {
                // Out of the list first: what it calls may start another one, of the same arena too
                JOBS.remove(job.arena.id());
                try
                {
                    job.conclude();
                }
                finally
                {
                    // After the opening, which holds them in its turn: nothing unloads in between
                    job.hold.release();
                }
            }
        }
    }

    static void stopAll()
    {
        JOBS.values().forEach(job -> job.hold.release());
        JOBS.clear();
    }

    private static boolean covered(final List<BoundingBox> footprints, final int x, final int z)
    {
        for (final BoundingBox footprint : footprints)
        {
            if (x >= footprint.minX() && x <= footprint.maxX() && z >= footprint.minZ() && z <= footprint.maxZ())
            {
                return true;
            }
        }
        return false;
    }

    private static int discardEntities(final ServerLevel level, final AABB area)
    {
        final List<Entity> entities = level.getEntities((Entity) null, area, entity -> !(entity instanceof Player));
        entities.forEach(Entity::discard);
        return entities.size();
    }

    private static StructurePlaceSettings settings()
    {
        return new StructurePlaceSettings().setKnownShape(true).setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING);
    }

    /**
     * The command blocks of an arena once placed, judged as the import would, without placing anything (for
     * /arene verifier).
     */
    public static List<CommandLine> commands(final MinecraftServer server, final ArenaDefinition arena)
    {
        final List<CommandLine> lines = new ArrayList<>();
        for (final ArenaDefinition.Layer layer : arena.layers())
        {
            server.getStructureManager().get(layer.structure()).ifPresent(template -> {
                for (final Block block : List.of(Blocks.COMMAND_BLOCK, Blocks.CHAIN_COMMAND_BLOCK, Blocks.REPEATING_COMMAND_BLOCK))
                {
                    for (final StructureTemplate.StructureBlockInfo info : template.filterBlocks(layer.origin(), settings(), block))
                    {
                        final String command = info.nbt() == null ? "" : info.nbt().getString("Command");
                        lines.add(new CommandLine(info.pos(), command, ArenaCommandFilter.judge(command, info.pos(), arena.box())));
                    }
                }
            });
        }
        return lines;
    }

    /** Barriers become air (Duncan, 2026-11-08: no invisible walls), command blocks keep their command only if allowed. */
    private static final class Filter extends StructureProcessor
    {
        private final BoundingBox box;
        private final List<CommandLine> commands = new ArrayList<>();
        private int blocks;
        private int barriers;

        Filter(final BoundingBox box)
        {
            this.box = box;
        }

        @Nullable
        @Override
        public StructureTemplate.StructureBlockInfo processBlock(final LevelReader level, final BlockPos offset, final BlockPos pos,
          final StructureTemplate.StructureBlockInfo original, final StructureTemplate.StructureBlockInfo current, final StructurePlaceSettings settings)
        {
            blocks++;
            final BlockState state = current.state();
            if (state.is(Blocks.BARRIER))
            {
                barriers++;
                return new StructureTemplate.StructureBlockInfo(current.pos(), Blocks.AIR.defaultBlockState(), null);
            }
            if (state.getBlock() instanceof CommandBlock && current.nbt() != null)
            {
                final String command = current.nbt().getString("Command");
                final ArenaCommandFilter.Verdict verdict = ArenaCommandFilter.judge(command, current.pos(), box);
                commands.add(new CommandLine(current.pos(), command, verdict));
                if (!verdict.kept())
                {
                    // The block stays with an empty command: removing it would cut the chain behind it (the portals of
                    // Les Portes all hang on a repeating block whose own command is a removed gamerule)
                    final CompoundTag nbt = current.nbt().copy();
                    nbt.putString("Command", "");
                    return new StructureTemplate.StructureBlockInfo(current.pos(), state, nbt);
                }
            }
            return current;
        }

        @Override
        protected StructureProcessorType<?> getType()
        {
            // Never serialised: this processor only lives for one placement
            return StructureProcessorType.NOP;
        }
    }

    private static void writeReport(final MinecraftServer server, final ArenaDefinition arena, final Result result)
    {
        final Path file = server.getServerDirectory().resolve("logs").resolve(REPORT);
        final StringBuilder text = new StringBuilder();
        text.append("=== ").append(arena.name()).append(" (").append(arena.id()).append(", version ").append(arena.version()).append(") ")
          .append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append(" : ")
          .append(result.success() ? "" : "ÉCHEC, ").append(result.message()).append('\n');
        for (final CommandLine line : result.commands())
        {
            text.append(line.verdict().kept() ? "GARDÉ   " : "RETIRÉ  ")
              .append(line.pos().getX()).append(' ').append(line.pos().getY()).append(' ').append(line.pos().getZ())
              .append(" | ").append(line.verdict().reason()).append(" | ").append(line.command()).append('\n');
        }
        text.append('\n');
        try
        {
            Files.createDirectories(file.getParent());
            final boolean fresh = !Files.exists(file) || Files.size(file) > REPORT_MAX_BYTES;
            Files.writeString(file, text, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
              fresh ? StandardOpenOption.TRUNCATE_EXISTING : StandardOpenOption.APPEND);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("Arène {} : rapport de pose non écrit ({})", arena.id(), e.getMessage());
        }
    }
}
