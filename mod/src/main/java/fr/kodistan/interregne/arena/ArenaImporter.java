package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CommandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
 * An import spans a few ticks: entities of a chunk load after its blocks, and an arena placed earlier keeps its item
 * frames and armour stands on disk. Clearing before they are back would place a second copy next to the first.
 */
public final class ArenaImporter
{
    /** Clients see the blocks; no neighbour or shape update, so nothing reacts while the arena goes up. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int MAX_WAIT_TICKS = 200;
    private static final long REPORT_MAX_BYTES = 2_000_000;
    private static final String REPORT = "interregne-arenes-import.txt";

    private static final Map<String, Job> JOBS = new LinkedHashMap<>();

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

    /** An import in progress: chunks forced, waiting for their entities before clearing. */
    public static final class Job
    {
        private final ArenaDefinition arena;
        private final ServerLevel level;
        private final List<ChunkPos> chunks = new ArrayList<>();
        private final List<Consumer<Result>> callbacks = new ArrayList<>();
        private int waited;
        @Nullable
        private Result result;

        private Job(final ArenaDefinition arena, final ServerLevel level)
        {
            this.arena = arena;
            this.level = level;
            final BoundingBox box = arena.box();
            for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++)
            {
                for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++)
                {
                    chunks.add(new ChunkPos(x, z));
                }
            }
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

        private boolean tick()
        {
            final boolean ready = chunks.stream().allMatch(chunk -> level.areEntitiesLoaded(chunk.toLong()));
            if (!ready && waited++ < MAX_WAIT_TICKS)
            {
                return false;
            }
            if (!ready)
            {
                InterregneMod.LOGGER.warn("Arène {} : entités pas toutes chargées après {} ticks, pose quand même", arena.id(), MAX_WAIT_TICKS);
            }
            try
            {
                result = place(level, arena);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène {} : la pose a échoué", arena.id(), e);
                result = Result.failure("la pose a échoué : " + e);
            }
            release();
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
            return true;
        }

        private void release()
        {
            for (final ChunkPos chunk : chunks)
            {
                level.setChunkForced(chunk.x, chunk.z, false);
            }
        }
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
            for (final ChunkPos chunk : job.chunks)
            {
                level.setChunkForced(chunk.x, chunk.z, true);
            }
            JOBS.put(arena.id(), job);
        }
        if (done != null)
        {
            job.callbacks.add(done);
        }
        return job;
    }

    static void tick()
    {
        JOBS.values().removeIf(Job::tick);
    }

    static void stopAll()
    {
        JOBS.values().forEach(Job::release);
        JOBS.clear();
    }

    private static Result place(final ServerLevel level, final ArenaDefinition arena)
    {
        final List<StructureTemplate> templates = new ArrayList<>();
        final List<BoundingBox> footprints = new ArrayList<>();
        for (final ArenaDefinition.Layer layer : arena.layers())
        {
            final Optional<StructureTemplate> template = level.getServer().getStructureManager().get(layer.structure());
            if (template.isEmpty())
            {
                return Result.failure("structure " + layer.structure() + " introuvable");
            }
            templates.add(template.get());
            footprints.add(template.get().getBoundingBox(settings(), layer.origin()));
        }

        final BoundingBox box = arena.box();
        final AABB area = AABB.of(box);
        int removed = discardEntities(level, area);

        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        final int minY = Math.max(box.minY(), level.getMinBuildHeight());
        final int maxY = Math.min(box.maxY(), level.getMaxBuildHeight() - 1);
        for (int x = box.minX(); x <= box.maxX(); x++)
        {
            for (int z = box.minZ(); z <= box.maxZ(); z++)
            {
                final boolean underStructure = arena.ground() != null && covered(footprints, x, z);
                for (int y = minY; y <= maxY; y++)
                {
                    pos.set(x, y, z);
                    final BlockState target = !underStructure || y > arena.ground() ? Blocks.AIR.defaultBlockState()
                      : y == arena.ground() ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState();
                    if (level.getBlockState(pos) != target)
                    {
                        Clearable.tryClear(level.getBlockEntity(pos));
                        level.setBlock(pos, target, FLAGS | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
            }
        }
        removed += discardEntities(level, area);

        final Filter filter = new Filter(box);
        for (int i = 0; i < templates.size(); i++)
        {
            final BlockPos origin = arena.layers().get(i).origin();
            templates.get(i).placeInWorld(level, origin, origin, settings().addProcessor(filter), level.getRandom(), FLAGS);
        }
        final int placed = level.getEntities((Entity) null, area, entity -> !(entity instanceof Player)).size();
        final long kept = filter.commands.stream().filter(line -> line.verdict().kept()).count();
        return new Result(true, String.format("posée : %d blocs, %d barrières retirées, %d/%d blocs de commande gardés, %d entités retirées puis %d posées",
          filter.blocks, filter.barriers, kept, filter.commands.size(), removed, placed),
          filter.blocks, filter.barriers, removed, placed, List.copyOf(filter.commands));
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
