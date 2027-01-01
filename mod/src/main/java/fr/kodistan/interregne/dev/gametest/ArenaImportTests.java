package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Pause;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.ArenaVerifier;
import fr.kodistan.interregne.arena.Arenas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import io.netty.channel.embedded.EmbeddedChannel;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.zip.GZIPOutputStream;

/**
 * Placing the arenas in their dimensions (mod/docs/mode-pvp.md, 3.3): the blocks land, barriers and server-wide
 * command blocks do not, a second placement duplicates nothing, and the positions of Les Portes pass /arene verifier.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaImportTests
{
    /**
     * For a test that waits for a placing. Reading the structures, loading and waking the chunks take real time, on other
     * threads, while the GameTest server runs its ticks without waiting, a thousand a second and more: this only ends a
     * placing that never does.
     */
    static final int IMPORT_TICKS = 40_000;

    private ArenaImportTests()
    {
    }

    private static ArenaDefinition arena(final GameTestHelper helper, final String id)
    {
        final ArenaDefinition arena = Arenas.get(id);
        if (arena == null)
        {
            throw new GameTestAssertException("arène " + id + " non chargée (data/interregne/arene/" + id + ".json)");
        }
        return arena;
    }

    private static ServerLevel level(final GameTestHelper helper, final ArenaDefinition arena)
    {
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), arena);
        if (level == null)
        {
            throw new GameTestAssertException("dimension " + arena.dimension() + " absente");
        }
        return level;
    }

    private static ArenaImporter.Result placed(final ArenaImporter.Job job)
    {
        if (!job.done())
        {
            throw new GameTestAssertException("pose en cours");
        }
        final ArenaImporter.Result result = job.result();
        if (!result.success())
        {
            throw new GameTestAssertException("pose échouée : " + result.message());
        }
        return result;
    }

    private static List<Entity> entities(final ServerLevel level, final BoundingBox box)
    {
        return level.getEntities((Entity) null, AABB.of(box), entity -> !(entity instanceof Player));
    }

    @GameTest(template = "empty")
    public static void theArenaDimensionsExist(final GameTestHelper helper)
    {
        for (final String id : List.of("croissant", "feu", "jungle", "piege", "abysses", "tenebres", "portes"))
        {
            final ServerLevel level = helper.getLevel().getServer()
              .getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_" + id)));
            helper.assertTrue(level != null, "dimension interregne:arene_" + id + " absente");
            helper.assertTrue(level.dimensionType().fixedTime().orElse(-1) == (id.equals("tenebres") ? 18000 : 6000), id + " : heure figée");
            final ResourceLocation biome = level.getBiome(new BlockPos(0, 90, 0)).unwrapKey().orElseThrow().location();
            helper.assertTrue(biome.toString().equals("interregne:arene_" + id), id + " : biome " + biome);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void autoImportIsOffInTheTestServer(final GameTestHelper helper)
    {
        helper.assertFalse(ArenaImporter.autoImport(), "arena.autoImport doit être coupé par la propriété système du serveur de test");
        helper.assertTrue(ArenaRuntime.startupImports() == 0, "une arène a été posée au démarrage du serveur de test");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = IMPORT_TICKS)
    public static void lesPortesIsPlacedAndChecked(final GameTestHelper helper)
    {
        final ArenaDefinition arena = arena(helper, "portes");
        final ServerLevel level = level(helper, arena);
        // The lots 1 to 4 tests leave their plain Portes behind them (ArenaSessionTests.openPlain): the check is the file's
        ArenaLayouts.clearOverride("portes");
        final ArenaImporter.Job job = ArenaImporter.start(level.getServer(), arena, null);
        helper.startSequence().thenWaitUntil(() -> placed(job)).thenExecute(() -> {
            // Witness blocks of the rebuilt Portes (atelier/scripts/arene_pvp_portes.py): the old east floor, the central dais
            check(helper, level, new BlockPos(45, 86, 0), Blocks.PURPUR_BLOCK);
            check(helper, level, new BlockPos(0, 86, 0), Blocks.SMOOTH_QUARTZ);
            // Portals, traps and the golden door are in Java now: not one command block left in the build
            helper.assertTrue(job.result().commands().isEmpty(), "blocs de commande dans les Portes : " + job.result().commands().size());
            // Each spawn on its balcony, high above the floor (Y86), standing on something
            for (final ArenaDefinition.Placement spawn : arena.spawns())
            {
                helper.assertTrue(spawn.pos().getY() > 90, "apparition " + spawn.side() + " pas en hauteur : " + spawn.pos().toShortString());
                helper.assertFalse(level.getBlockState(spawn.pos().below()).isAir(), "apparition " + spawn.side() + " dans le vide");
            }

            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            final BoundingBox box = arena.box();
            for (int x = box.minX(); x <= box.maxX(); x++)
            {
                for (int y = box.minY(); y <= box.maxY(); y++)
                {
                    for (int z = box.minZ(); z <= box.maxZ(); z++)
                    {
                        if (level.getBlockState(pos.set(x, y, z)).is(Blocks.BARRIER))
                        {
                            throw new GameTestAssertException("barrière restée en " + x + " " + y + " " + z);
                        }
                    }
                }
            }
            final List<String> problems = ArenaVerifier.check(level, arena);
            helper.assertTrue(problems.isEmpty(), "/arene verifier portes : " + problems);
        }).thenSucceed();
    }

    private static void check(final GameTestHelper helper, final ServerLevel level, final BlockPos pos, final Block block)
    {
        helper.assertTrue(level.getBlockState(pos).is(block), "en " + pos.toShortString() + " : " + level.getBlockState(pos) + " au lieu de " + block);
    }

    @GameTest(template = "empty", timeoutTicks = IMPORT_TICKS)
    public static void lesTenebresLoseTheirGlowing(final GameTestHelper helper)
    {
        final ArenaDefinition arena = arena(helper, "tenebres");
        final ArenaImporter.Job job = ArenaImporter.start(helper.getLevel().getServer(), arena, null);
        helper.startSequence().thenWaitUntil(() -> placed(job)).thenExecute(() -> {
            final ArenaImporter.Result result = job.result();
            long glowing = 0;
            long kept = 0;
            for (final ArenaImporter.CommandLine line : result.commands())
            {
                if (line.command().contains("glowing"))
                {
                    helper.assertFalse(line.verdict().kept(), "surbrillance gardée en " + line.pos().toShortString());
                    glowing++;
                }
                if (line.command().startsWith("time") || line.command().startsWith("gamerule") || line.command().startsWith("difficulty"))
                {
                    helper.assertFalse(line.verdict().kept(), "commande de serveur gardée : " + line.command());
                }
                if (line.verdict().kept())
                {
                    kept++;
                }
            }
            // Rebuilt around its gimmick, the arena has its sensors and the Flame in Java: no command block at all, so none glows
            helper.assertTrue(result.commands().isEmpty(), "blocs de commande dans les Ténèbres : " + result.commands().size()
              + " dont " + glowing + " de surbrillance et " + kept + " gardés");

            final Path report = helper.getLevel().getServer().getServerDirectory().resolve("logs").resolve("interregne-arenes-import.txt");
            try
            {
                for (final String line : Files.readAllLines(report, StandardCharsets.UTF_8))
                {
                    helper.assertFalse(line.startsWith("GARDÉ") && line.contains("glowing"), "rapport : " + line);
                }
            }
            catch (final IOException e)
            {
                throw new GameTestAssertException("rapport de pose illisible : " + e);
            }
        }).thenSucceed();
    }

    /**
     * Les Abysses were built on the ground of Arene Semaine: their sand must not fall, and their water must stay where
     * the structure put it (no ocean around here, unlike Arene Semaine).
     */
    @GameTest(template = "empty", timeoutTicks = IMPORT_TICKS)
    public static void lesAbyssesStayAsBuilt(final GameTestHelper helper)
    {
        final ArenaDefinition arena = arena(helper, "abysses");
        final ServerLevel level = level(helper, arena);
        final ArenaImporter.Job job = ArenaImporter.start(level.getServer(), arena, null);
        final int[] water = new int[1];
        helper.startSequence().thenWaitUntil(() -> placed(job)).thenExecute(() -> water[0] = count(level, arena.box(), Blocks.WATER))
          .thenIdle(100).thenExecute(() -> {
              final long falling = entities(level, arena.box()).stream().filter(entity -> entity instanceof FallingBlockEntity).count();
              helper.assertTrue(falling == 0, falling + " blocs tombent dans les Abysses");
              final StructureTemplate template = level.getStructureManager().get(arena.layers().getFirst().structure()).orElseThrow();
              int sand = 0;
              for (final StructureTemplate.StructureBlockInfo info : template.filterBlocks(arena.layers().getFirst().origin(), new StructurePlaceSettings(), Blocks.SAND))
              {
                  sand++;
                  helper.assertTrue(level.getBlockState(info.pos()).is(Blocks.SAND), "sable parti de " + info.pos().toShortString());
              }
              helper.assertTrue(sand > 0, "aucun sable dans la structure des Abysses");
              final int now = count(level, arena.box(), Blocks.WATER);
              helper.assertTrue(now == water[0], "l'eau s'est répandue : " + water[0] + " blocs à la pose, " + now + " 100 ticks après");
          }).thenSucceed();
    }

    private static int count(final ServerLevel level, final BoundingBox box, final Block block)
    {
        int count = 0;
        for (final BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
        {
            if (level.getBlockState(pos).is(block))
            {
                count++;
            }
        }
        return count;
    }

    @GameTest(template = "empty", timeoutTicks = IMPORT_TICKS)
    public static void aSecondPlacementDuplicatesNoEntity(final GameTestHelper helper)
    {
        // Le Piège: item frames, armour stands, a painting and a Create glue, placed with the structure
        final ArenaDefinition arena = arena(helper, "piege");
        final ServerLevel level = level(helper, arena);
        final ArenaImporter.Job first = ArenaImporter.start(level.getServer(), arena, null);
        final int[] count = new int[1];
        final ArenaImporter.Job[] second = new ArenaImporter.Job[1];
        helper.startSequence().thenWaitUntil(() -> placed(first)).thenExecute(() -> {
            count[0] = entities(level, arena.box()).size();
            helper.assertTrue(count[0] > 0, "aucune entité posée avec le Piège");
            // A pit of the Piège: undefined in the structure, it was the grass of Arene Semaine
            check(helper, level, new BlockPos(-16, 86, -6), Blocks.GRASS_BLOCK);
            second[0] = ArenaImporter.start(level.getServer(), arena, null);
        }).thenWaitUntil(() -> placed(second[0])).thenExecute(() -> {
            final List<Entity> again = entities(level, arena.box());
            helper.assertTrue(again.size() == count[0], count[0] + " entités après la 1re pose, " + again.size() + " après la 2e : "
              + again.stream().map(entity -> entity.getType().toShortString()).sorted().toList());
            helper.assertTrue(second[0].result().entitiesRemoved() >= count[0], "la 2e pose n'a pas retiré les entités de la 1re");
        }).thenSucceed();
    }

    private static final String OLD_SIGNS_BATCH = "arene_panneaux_anciens";
    private static final String AUTO_IMPORT = "interregne.arena.autoImport";

    /**
     * A world whose arena was placed with the « GUICHET » signs over the counters, whatever version it remembers: the
     * arena opening by the game's own path (automatic placing on, as for a player) takes them away.
     */
    @GameTest(template = "empty", batch = OLD_SIGNS_BATCH, timeoutTicks = IMPORT_TICKS)
    public static void anOldArenaLosesItsCounterSignsWhenItOpens(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        ArenaLayouts.clearOverride("croissant");
        final ArenaDefinition arena = arena(helper, "croissant");
        final ServerLevel level = level(helper, arena);
        // Where the four signs hung in the Croissant (structure 4 25 54, 54 25 4, 54 25 99, 97 25 54)
        final List<BlockPos> signs = List.of(new BlockPos(-48, 105, 2), new BlockPos(2, 105, -48), new BlockPos(2, 105, 47), new BlockPos(45, 105, 2));
        ArenaState.get(server).setForcing(ArenaRotation.Forcing.CLOSED);
        ArenaRuntime.apply(server);
        final ArenaImporter.Job old = ArenaImporter.start(server, arena, null);
        helper.startSequence().thenWaitUntil(() -> placed(old)).thenExecute(() -> {
            for (final BlockPos pos : signs)
            {
                level.setBlock(pos, Blocks.SPRUCE_HANGING_SIGN.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (!(level.getBlockEntity(pos) instanceof SignBlockEntity sign))
                {
                    throw new GameTestAssertException("panneau pas posé en " + pos.toShortString());
                }
                sign.setText(new SignText().setMessage(0, Component.literal("GUICHET")), true);
            }
            helper.assertTrue(hangingSigns(level, arena.box()) >= 4, "l'arène ancienne n'a pas ses panneaux");
            // The same version as the file's: it is the opening that places again, not a change of version
            ArenaState.get(server).markPlaced("croissant", arena.version(), 0);
            System.setProperty(AUTO_IMPORT, "true");
            ArenaState.get(server).setForcing(ArenaRotation.Forcing.open("croissant"));
            ArenaRuntime.apply(server);
        }).thenWaitUntil(() -> helper.assertTrue("croissant".equals(ArenaRuntime.open()), "le Croissant n'est pas encore ouvert")).thenExecute(() -> {
            helper.assertTrue(ArenaState.get(server).placed("croissant").at() > 0, "l'arène n'a pas été reposée à l'ouverture");
            final int left = hangingSigns(level, arena.box());
            helper.assertTrue(left == 0, left + " panneaux suspendus après la nouvelle pose");
            for (final BlockPos pos : signs)
            {
                helper.assertTrue(level.getBlockState(pos).isAir() && level.getBlockEntity(pos) == null, "en " + pos.toShortString() + " : " + level.getBlockState(pos));
            }
        }).thenSucceed();
    }

    /** Also after a failure: the other tests want the automatic placing off and Les Portes open. */
    @AfterBatch(batch = OLD_SIGNS_BATCH)
    public static void afterTheOldSigns(final ServerLevel level)
    {
        System.setProperty(AUTO_IMPORT, "false");
        ArenaState.get(level.getServer()).setForcing(ArenaRotation.Forcing.open("portes"));
        ArenaRuntime.apply(level.getServer());
    }

    private static final String JOINED_BATCH = "arene_pose_rejointe";
    private static final List<ServerPlayer> INSIDE = new ArrayList<>();
    private static final List<ArenaRuntime.ArenaHook> HOOKS = new ArrayList<>();

    /**
     * An arena already being placed by hand is asked for while the one before it closes over several ticks (players inside,
     * automatic placing on): it opens once placed, and only once. It used to stay « en préparation » for good.
     */
    @GameTest(template = "empty", batch = JOINED_BATCH, timeoutTicks = IMPORT_TICKS)
    public static void anArenaAlreadyBeingPlacedOpensAfterTheOldOneCloses(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        ArenaSessionTests.openPlain(helper);
        // Two: one goes home in the tick of the closing, the other in the next one
        for (int i = 0; i < 2; i++)
        {
            final ServerPlayer player = ArenaSessionTests.player(helper);
            INSIDE.add(player);
            ArenaSessionTests.enter(helper, player);
        }
        final List<Boolean> busyAtClosing = new ArrayList<>();
        final int[] openings = new int[1];
        HOOKS.add((level, arena) -> {
            if (arena.id().equals("portes"))
            {
                busyAtClosing.add(ArenaImporter.busy("abysses"));
            }
        });
        HOOKS.add((level, arena) -> openings[0] += arena.id().equals("abysses") ? 1 : 0);
        ArenaRuntime.addCloseHook(HOOKS.get(0));
        ArenaRuntime.addOpenHook(HOOKS.get(1));

        System.setProperty(AUTO_IMPORT, "true");
        // Les Abysses: their water takes seconds to settle, far longer than the closing
        final ArenaImporter.Job job = ArenaRuntime.reimport(server, arena(helper, "abysses"), result -> {
        });
        ArenaState.get(server).setForcing(ArenaRotation.Forcing.open("abysses"));
        ArenaRuntime.apply(server);
        helper.assertTrue(busyAtClosing.isEmpty(), "Les Portes se sont fermées en un seul tick : le test ne prouve rien");
        helper.assertTrue("abysses".equals(ArenaRuntime.preparing()), "en préparation : " + ArenaRuntime.preparing());
        helper.startSequence().thenWaitUntil(() -> placed(job)).thenIdle(40).thenExecute(() -> {
            helper.assertTrue(busyAtClosing.equals(List.of(true)), "pose en cours à la fin de la fermeture : " + busyAtClosing);
            helper.assertTrue("abysses".equals(ArenaRuntime.open()), "posée mais pas ouverte : ouverte " + ArenaRuntime.open()
              + ", en préparation " + ArenaRuntime.preparing());
            helper.assertTrue(openings[0] == 1, openings[0] + " ouvertures au lieu d'une");
            for (final ServerPlayer player : INSIDE)
            {
                helper.assertFalse(ArenaSessions.inGame(player), "un joueur est resté dans l'arène fermée");
            }
        }).thenSucceed();
    }

    @AfterBatch(batch = JOINED_BATCH)
    public static void afterTheJoinedPlacing(final ServerLevel level)
    {
        HOOKS.forEach(ArenaRuntime::removeHook);
        HOOKS.clear();
        afterTheOldSigns(level);
        INSIDE.forEach(ArenaSessionTests::leave);
        INSIDE.clear();
    }

    private static final String CANCELLED_BATCH = "arene_pose_annulee";

    /**
     * Closed or paused while it is being placed, an arena does not open once placed; asked for again, it opens, once, its
     * water still. Open, it keeps its chunks with nobody in it, so that whoever enters waits for none; closed, it lets them go.
     */
    @GameTest(template = "empty", batch = CANCELLED_BATCH, timeoutTicks = IMPORT_TICKS)
    public static void closingDuringThePlacingCancelsTheOpening(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ArenaDefinition arena = arena(helper, "abysses");
        final ServerLevel level = level(helper, arena);
        final int[] openings = new int[1];
        final int[] waiting = new int[1];
        HOOKS.add((where, opened) -> {
            if (opened.id().equals("abysses"))
            {
                openings[0]++;
                waiting[0] = chunks(opened).stream().mapToInt(chunk -> where.getChunk(chunk.x, chunk.z).getFluidTicks().count()).sum();
            }
        });
        ArenaRuntime.addOpenHook(HOOKS.getFirst());
        force(server, ArenaRotation.Forcing.CLOSED);

        System.setProperty(AUTO_IMPORT, "true");
        force(server, ArenaRotation.Forcing.open("abysses"));
        helper.assertTrue("abysses".equals(ArenaRuntime.preparing()), "en préparation : " + ArenaRuntime.preparing());
        force(server, ArenaRotation.Forcing.CLOSED);
        helper.assertTrue(ArenaRuntime.status() == ArenaRuntime.Status.CLOSED, "fermée pendant la pose : " + ArenaRuntime.status());
        force(server, ArenaRotation.Forcing.open("abysses"));
        helper.assertTrue("abysses".equals(ArenaRuntime.preparing()), "redemandée pendant la pose : " + ArenaRuntime.status());
        helper.assertTrue(Pause.pause(server, "test") == null, "pause refusée");
        helper.assertTrue(ArenaRuntime.status() == ArenaRuntime.Status.CLOSED, "en pause pendant la pose : " + ArenaRuntime.status());
        helper.assertTrue(ArenaImporter.busy("abysses"), "la pose est déjà finie : le test ne prouve rien");

        helper.startSequence().thenWaitUntil(() -> helper.assertFalse(ArenaImporter.busy("abysses"), "pose en cours")).thenIdle(40).thenExecute(() -> {
            helper.assertTrue(ArenaRuntime.open() == null && openings[0] == 0, "ouverte pendant la pause : " + ArenaRuntime.open());
            Pause.resume(server, "test");
        }).thenWaitUntil(() -> helper.assertTrue("abysses".equals(ArenaRuntime.open()), "pas ouverte à la reprise : " + ArenaRuntime.status()))
          .thenIdle(100).thenExecute(() -> {
              helper.assertTrue(openings[0] == 1, openings[0] + " ouvertures au lieu d'une");
              helper.assertTrue(waiting[0] == 0, "ouverte avant que son eau soit posée : " + waiting[0] + " écoulements en attente");
              helper.assertTrue(unloaded(level, arena) == 0, unloaded(level, arena) + " chunks de l'arène ouverte déchargés");
              force(server, ArenaRotation.Forcing.CLOSED);
          }).thenWaitUntil(() -> helper.assertTrue(unloaded(level, arena) > 0, "l'arène fermée garde tous ses chunks")).thenSucceed();
    }

    private static void force(final MinecraftServer server, final ArenaRotation.Forcing forcing)
    {
        ArenaState.get(server).setForcing(forcing);
        ArenaRuntime.apply(server);
    }

    private static int unloaded(final ServerLevel level, final ArenaDefinition arena)
    {
        return (int) chunks(arena).stream().filter(chunk -> level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null).count();
    }

    private static List<ChunkPos> chunks(final ArenaDefinition arena)
    {
        final BoundingBox box = arena.box();
        return ChunkPos.rangeClosed(new ChunkPos(box.minX() >> 4, box.minZ() >> 4), new ChunkPos(box.maxX() >> 4, box.maxZ() >> 4)).toList();
    }

    @AfterBatch(batch = CANCELLED_BATCH)
    public static void afterTheCancelledPlacing(final ServerLevel level)
    {
        if (Pause.active())
        {
            Pause.resume(level.getServer(), "test");
        }
        afterTheJoinedPlacing(level);
    }

    private static int hangingSigns(final ServerLevel level, final BoundingBox box)
    {
        int count = 0;
        for (final BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
        {
            if (level.getBlockState(pos).getBlock() instanceof CeilingHangingSignBlock)
            {
                count++;
            }
        }
        return count;
    }

    /**
     * The measuring run of a dedicated server (tools/arene_pose_ticks.sh, environment variable INTERREGNE_POSE = its output
     * folder): opens the seven arenas twice, a player in the overworld, then sends players in one by one, then changes arena
     * with players inside, and stops the server. INTERREGNE_POSE_QUOI=entree: only the entries. ReleveTicks writes how long each tick took; the phases are in the log ({@link ArenaImporter#mark}).
     * The players are on the server's list with nobody behind them: no client takes the processor from the server.
     */
    @EventBusSubscriber(modid = InterregneMod.MODID)
    public static final class Measure
    {
        @Nullable
        private static final String OUT = System.getenv("INTERREGNE_POSE");
        private static final List<String> ARENAS = List.of("croissant", "feu", "jungle", "piege", "abysses", "tenebres", "portes");
        private static final TicketType<ChunkPos> AWAKE = TicketType.create("interregne_mesure_pose", Comparator.comparingLong(ChunkPos::toLong));
        private static final boolean ENTRIES_ONLY = "entree".equals(System.getenv("INTERREGNE_POSE_QUOI"));
        private static final int AFTER_TICKS = 200;
        private static final int AWAKE_MIN_TICKS = 60;
        private static final int AWAKE_MAX_TICKS = 900;

        /** Each one is asked every tick whether it is over. */
        private static final Deque<BooleanSupplier> STEPS = new ArrayDeque<>();
        private static final List<ServerPlayer> PLAYERS = new ArrayList<>();
        private static int ticks;

        private Measure()
        {
        }

        @SubscribeEvent
        public static void onStart(final ServerAboutToStartEvent event)
        {
            if (OUT == null)
            {
                return;
            }
            // The arena of the day would be placed at startup, before anyone measures
            System.setProperty(AUTO_IMPORT, "false");
            final MinecraftServer server = event.getServer();
            idle(100);
            act(() -> {
                ArenaState.get(server).setForcing(ArenaRotation.Forcing.CLOSED);
                ArenaRuntime.apply(server);
                System.setProperty(AUTO_IMPORT, "true");
                join(server, "temoin");
            });
            idle(200);
            during("repos", "repos", AFTER_TICKS);
            if (ENTRIES_ONLY)
            {
                entries(server);
                end(server);
                return;
            }
            for (int pass = 1; pass <= 2; pass++)
            {
                for (final String id : ARENAS)
                {
                    change(server, id, "passage" + pass);
                    // Lived in between two placings, as in play: what the first one leaves behind shows in the second
                    awake(server, id, "vie", pass == 1 ? id + ".1" : id);
                }
            }
            entries(server);
            // Pairs of heavy arenas, one then ten players inside
            for (final int count : new int[] {1, 10})
            {
                act(() -> {
                    while (PLAYERS.size() <= count)
                    {
                        join(server, "joueur" + PLAYERS.size());
                    }
                });
                idle(100);
                for (final String id : List.of("abysses", "feu"))
                {
                    act(() -> PLAYERS.stream().skip(1).forEach(player -> {
                        final String refusal = ArenaSessions.enter(player);
                        if (refusal != null)
                        {
                            InterregneMod.LOGGER.error("[pose] {} n'entre pas : {}", player.getGameProfile().getName(), refusal);
                        }
                    }));
                    idle(100);
                    change(server, id, "dedans" + count);
                }
            }
            end(server);
        }

        /** Two players, one after the other, in three arenas: only the very first entry finds the game's classes not loaded yet. */
        private static void entries(final MinecraftServer server)
        {
            act(() -> {
                join(server, "entrant1");
                join(server, "entrant2");
            });
            idle(100);
            // Les Portes last: the open arena the rest of the run starts from
            for (final String id : List.of("feu", "abysses", "portes"))
            {
                change(server, id, "avantentree");
                for (int i = 1; i <= 2; i++)
                {
                    final int which = i;
                    act(() -> {
                        final ServerPlayer player = PLAYERS.get(which);
                        ArenaImporter.mark(id, "entree" + which, true);
                        final int missing = unloaded(ArenaImporter.level(server, Arenas.get(id)), Arenas.get(id));
                        final long start = System.nanoTime();
                        final String refusal = ArenaSessions.enter(player);
                        InterregneMod.LOGGER.info("[pose] {} entree{} : {} chunks sur {} à charger, {} ms, {}", id, which, missing, chunks(id).size(),
                          (System.nanoTime() - start) / 1_000_000, refusal == null ? "dedans" : "REFUS " + refusal);
                    });
                    idle(100);
                    act(() -> ArenaImporter.mark(id, "entree" + which, false));
                }
            }
            act(() -> {
                while (PLAYERS.size() > 1)
                {
                    final ServerPlayer player = PLAYERS.removeLast();
                    ArenaSessions.leave(player);
                    server.getPlayerList().remove(player);
                }
            });
            idle(100);
        }

        private static void end(final MinecraftServer server)
        {
            act(() -> {
                InterregneMod.LOGGER.info("[pose] {} - mesure fin", System.currentTimeMillis());
                server.halt(false);
            });
        }

        @SubscribeEvent
        public static void onTick(final ServerTickEvent.Post event)
        {
            if (OUT == null || STEPS.isEmpty())
            {
                return;
            }
            for (final ServerPlayer player : PLAYERS)
            {
                if (player.connection.getConnection().channel() instanceof final EmbeddedChannel channel)
                {
                    channel.runPendingTasks();
                    channel.outboundMessages().clear();
                }
                player.connection.chunkSender.onChunkBatchReceivedByClient(20);
            }
            if (STEPS.peek().getAsBoolean())
            {
                STEPS.poll();
                ticks = 0;
            }
            else
            {
                ticks++;
            }
        }

        private static void join(final MinecraftServer server, final String name)
        {
            final GameProfile profile = new GameProfile(UUID.randomUUID(), name);
            final CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
            final ServerPlayer player = new ServerPlayer(server, server.overworld(), profile, cookie.clientInformation());
            final Connection connection = new Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(connection);
            NetworkRegistry.configureMockConnection(connection);
            server.getPlayerList().placeNewPlayer(connection, player, cookie);
            PLAYERS.add(player);
        }

        private static void act(final Runnable action)
        {
            STEPS.add(() -> {
                action.run();
                return true;
            });
        }

        private static void idle(final int count)
        {
            STEPS.add(() -> ticks >= count);
        }

        private static void during(final String arena, final String phase, final int count)
        {
            act(() -> ArenaImporter.mark(arena, phase, true));
            idle(count);
            act(() -> ArenaImporter.mark(arena, phase, false));
        }

        private static void change(final MinecraftServer server, final String id, final String situation)
        {
            act(() -> {
                ArenaImporter.mark(id, situation, true);
                ArenaState.get(server).setForcing(ArenaRotation.Forcing.open(id));
                ArenaRuntime.apply(server);
            });
            STEPS.add(() -> id.equals(ArenaRuntime.open()));
            during(id, "apres", AFTER_TICKS);
            act(() -> ArenaImporter.mark(id, situation, false));
        }

        /** The arena lives, as when a player is in it, until what the placing woke up is over; then each of its blocks is written. */
        private static void awake(final MinecraftServer server, final String id, final String phase, final String file)
        {
            act(() -> {
                final ServerLevel arena = ArenaImporter.level(server, Arenas.get(id));
                InterregneMod.LOGGER.info("[pose] {} {} : {} chunks encore chargés", id, phase, chunks(id).stream()
                  .filter(chunk -> arena.getChunkSource().getChunkNow(chunk.x, chunk.z) != null).count());
                ArenaImporter.mark(id, phase, true);
                chunks(id).forEach(chunk -> ArenaImporter.level(server, Arenas.get(id)).getChunkSource().addRegionTicket(AWAKE, chunk, 2, chunk));
            });
            STEPS.add(() -> {
                final ServerLevel level = ArenaImporter.level(server, Arenas.get(id));
                level.resetEmptyTime();
                return ticks >= AWAKE_MAX_TICKS || ticks >= AWAKE_MIN_TICKS && chunks(id).stream().allMatch(chunk -> quiet(level, chunk));
            });
            act(() -> {
                ArenaImporter.mark(id, phase, false);
                final ServerLevel level = ArenaImporter.level(server, Arenas.get(id));
                InterregneMod.LOGGER.info("[pose] {} bouge encore : {}", id, moving(level, id));
                write(level, Arenas.get(id).box(), Path.of(OUT, file + ".txt.gz"));
                chunks(id).forEach(chunk -> level.getChunkSource().removeRegionTicket(AWAKE, chunk, 2, chunk));
            });
            idle(100);
        }

        private static List<ChunkPos> chunks(final String id)
        {
            return ArenaImportTests.chunks(Arenas.get(id));
        }

        private static boolean quiet(final ServerLevel level, final ChunkPos pos)
        {
            final LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            return chunk != null && level.areEntitiesLoaded(pos.toLong()) && chunk.getFluidTicks() instanceof final LevelChunkTicks<?> fluids && fluids.count() == 0
              && chunk.getBlockTicks() instanceof final LevelChunkTicks<?> blocks && blocks.count() == 0;
        }

        /** What is still scheduled in the arena, by kind. */
        private static java.util.Map<String, Integer> moving(final ServerLevel level, final String id)
        {
            final java.util.Map<String, Integer> kinds = new java.util.TreeMap<>();
            for (final ChunkPos pos : chunks(id))
            {
                final LevelChunk chunk = level.getChunk(pos.x, pos.z);
                if (chunk.getFluidTicks() instanceof final LevelChunkTicks<?> fluids)
                {
                    fluids.getAll().forEach(tick -> kinds.merge(level.getFluidState(tick.pos()).getType() + " " + level.getFluidState(tick.pos()).isSource(), 1, Integer::sum));
                }
                if (chunk.getBlockTicks() instanceof final LevelChunkTicks<?> blocks)
                {
                    blocks.getAll().forEach(tick -> kinds.merge(level.getBlockState(tick.pos()).getBlock().toString(), 1, Integer::sum));
                }
            }
            return kinds;
        }

        private static void write(final ServerLevel level, final BoundingBox box, final Path file)
        {
            try (BufferedWriter out = new BufferedWriter(new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(file)), StandardCharsets.UTF_8)))
            {
                for (final BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
                {
                    final BlockState state = level.getBlockState(pos);
                    if (!state.isAir())
                    {
                        final BlockEntity entity = level.getBlockEntity(pos);
                        out.write(pos.getX() + " " + pos.getY() + " " + pos.getZ() + "\t" + state
                          + (entity == null ? "" : "\t" + entity.saveWithFullMetadata(level.registryAccess())) + "\n");
                    }
                }
                for (final Entity entity : entities(level, box))
                {
                    out.write(String.format(Locale.ROOT, "entite\t%s %.2f %.2f %.2f%n", entity.getType().toShortString(), entity.getX(), entity.getY(), entity.getZ()));
                }
            }
            catch (final IOException e)
            {
                throw new UncheckedIOException(e);
            }
        }
    }
}
