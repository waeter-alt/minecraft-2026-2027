package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.ArenaVerifier;
import fr.kodistan.interregne.arena.Arenas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Placing the arenas in their dimensions (mod/docs/mode-pvp.md, 3.3): the blocks land, barriers and server-wide
 * command blocks do not, a second placement duplicates nothing, and the positions of Les Portes pass /arene verifier.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaImportTests
{
    private static final int IMPORT_TICKS = 900;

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

    @GameTest(template = "empty", timeoutTicks = IMPORT_TICKS * 2)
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
    @GameTest(template = "empty", batch = OLD_SIGNS_BATCH, timeoutTicks = IMPORT_TICKS * 2)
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
}
