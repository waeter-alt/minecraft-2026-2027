package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * The shared points the lot 2-4 features hook into (docs/oneshot/mode-pvp-conception.md, 1.3 and 1.4): death and exit
 * hooks kept apart, the opening hook run on the path without import (the only one of the GameTest server, where
 * autoImport is off), and fixtures put back without ever being doubled. Each test adds its own hooks and takes them off.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaHooksTests
{
    private static final String BATCH = "arene_crochets";
    private static final String FIXTURE_TAG = "interregne_test_installation";

    private ArenaHooksTests()
    {
    }

    /**
     * A death runs the before-clear hooks while the kit is still there, then the death hooks, never the exit hooks; the
     * exit runs the exit hooks (and the death hooks again: a player can leave without dying), never the before-clear ones.
     */
    @GameTest(template = "empty", batch = BATCH)
    public static void deathAndExitHooksAreApart(final GameTestHelper helper)
    {
        ArenaSessionTests.open(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final UUID id = player.getUUID();
        final AtomicInteger beforeClear = new AtomicInteger();
        final AtomicInteger kitSeen = new AtomicInteger();
        final AtomicInteger death = new AtomicInteger();
        final AtomicInteger exit = new AtomicInteger();
        final Consumer<ServerPlayer> beforeHook = p -> {
            if (p.getUUID().equals(id))
            {
                beforeClear.incrementAndGet();
                kitSeen.addAndGet(ArenaSessionTests.count(p, Items.IRON_SWORD));
            }
        };
        final Consumer<ServerPlayer> deathHook = p -> {
            if (p.getUUID().equals(id))
            {
                death.incrementAndGet();
            }
        };
        final Consumer<ServerPlayer> exitHook = p -> {
            if (p.getUUID().equals(id))
            {
                exit.incrementAndGet();
            }
        };
        ArenaSessions.addBeforeClearHook(beforeHook);
        ArenaSessions.addDeathHook(deathHook);
        ArenaSessions.addExitHook(exitHook);
        try
        {
            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(beforeClear.get() == 0 && death.get() == 0 && exit.get() == 0, "un crochet a joué à l'entrée");

            player.hurt(player.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(beforeClear.get() == 1, "crochet avant vidage joué " + beforeClear.get() + " fois à la mort");
            helper.assertTrue(kitSeen.get() == 1, "le crochet avant vidage n'a pas vu le kit (épées vues : " + kitSeen.get() + ")");
            helper.assertTrue(player.getInventory().isEmpty(), "le kit n'a pas été vidé après le crochet");
            helper.assertTrue(death.get() == 1, "crochet de mort joué " + death.get() + " fois à la mort");
            helper.assertTrue(exit.get() == 0, "un crochet de sortie a joué à la mort");

            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            helper.assertTrue(exit.get() == 1, "crochet de sortie joué " + exit.get() + " fois à la sortie");
            helper.assertTrue(beforeClear.get() == 1, "le crochet avant vidage a joué à la sortie");
            helper.assertTrue(death.get() == 2, "les crochets de mort ne rejouent pas à la sortie (" + death.get() + ")");
        }
        finally
        {
            ArenaSessions.removeHook(beforeHook);
            ArenaSessions.removeHook(deathHook);
            ArenaSessions.removeHook(exitHook);
            ArenaSessionTests.leave(player);
        }
        helper.succeed();
    }

    /** A hook that throws stops neither the others nor the exit. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aBrokenExitHookDoesNotStopTheExit(final GameTestHelper helper)
    {
        ArenaSessionTests.open(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final UUID id = player.getUUID();
        final AtomicInteger after = new AtomicInteger();
        final Consumer<ServerPlayer> broken = p -> {
            if (p.getUUID().equals(id))
            {
                throw new IllegalStateException("crochet cassé exprès");
            }
        };
        final Consumer<ServerPlayer> next = p -> {
            if (p.getUUID().equals(id))
            {
                after.incrementAndGet();
            }
        };
        ArenaSessions.addExitHook(broken);
        ArenaSessions.addExitHook(next);
        try
        {
            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            helper.assertFalse(ArenaSessions.inGame(player), "le crochet cassé a bloqué la sortie");
            helper.assertTrue(after.get() == 1, "le crochet suivant n'a pas joué");
        }
        finally
        {
            ArenaSessions.removeHook(broken);
            ArenaSessions.removeHook(next);
            ArenaSessionTests.leave(player);
        }
        helper.succeed();
    }

    /**
     * The GameTest server never imports (autoImport off): the arena opens by the path without import, which must still
     * call the opening hooks; closing calls the closing hooks. A batch of its own: it closes the arena.
     */
    @GameTest(template = "empty", batch = "arene_crochets_ouverture")
    public static void theOpeningHookRunsWithoutImport(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        helper.assertFalse(ArenaImporter.autoImport(), "la pose automatique est active sur le serveur de test : le test ne prouve rien");
        final List<String> opened = new ArrayList<>();
        final List<String> closed = new ArrayList<>();
        final ArenaRuntime.ArenaHook onOpen = (level, arena) -> opened.add(arena.id());
        final ArenaRuntime.ArenaHook onClose = (level, arena) -> closed.add(arena.id());
        ArenaRuntime.addOpenHook(onOpen);
        ArenaRuntime.addCloseHook(onClose);
        try
        {
            ArenaState.get(server).setForcing(ArenaRotation.Forcing.CLOSED);
            ArenaRuntime.apply(server);
            helper.assertTrue(ArenaRuntime.open() == null, "l'arène ne ferme pas");
            final int closings = closed.size();
            helper.assertTrue(opened.isEmpty(), "crochet d'ouverture joué à la fermeture : " + opened);

            ArenaState.get(server).setForcing(ArenaRotation.Forcing.open("portes"));
            ArenaRuntime.apply(server);
            helper.assertTrue("portes".equals(ArenaRuntime.open()), "Les Portes ne s'ouvrent pas");
            helper.assertTrue(opened.equals(List.of("portes")), "crochet d'ouverture : " + opened);

            ArenaRuntime.apply(server);
            helper.assertTrue(opened.size() == 1, "crochet d'ouverture rejoué sans nouvelle ouverture : " + opened);

            ArenaState.get(server).setForcing(ArenaRotation.Forcing.CLOSED);
            ArenaRuntime.apply(server);
            helper.assertTrue(closed.size() == closings + 1 && "portes".equals(closed.getLast()), "crochet de fermeture : " + closed);
        }
        finally
        {
            ArenaRuntime.removeHook(onOpen);
            ArenaRuntime.removeHook(onClose);
            ArenaState.get(server).setForcing(ArenaRotation.Forcing.open("portes"));
            ArenaRuntime.apply(server);
        }
        helper.succeed();
    }

    /**
     * A fixture put back by ensureFixtures: once, however often it is called; again once it is gone (an unloaded
     * chunk loses a non-persistent entity); never where the chunk is not loaded, and without loading it. The test
     * forces its own chunk and waits for its entities to load; a fixture never loads anything.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void ensureFixturesPutsBackWithoutDoubling(final GameTestHelper helper)
    {
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), arena);
        final BlockPos block = new BlockPos(3100, 150, 3100);
        final ChunkPos chunk = new ChunkPos(block);
        level.setChunkForced(chunk.x, chunk.z, true);
        whenEntitiesLoaded(helper, level, chunk, 250, () -> {
            try
            {
                checkFixtures(helper, level, arena, block);
            }
            finally
            {
                level.setChunkForced(chunk.x, chunk.z, false);
            }
            helper.succeed();
        });
    }

    private static void whenEntitiesLoaded(final GameTestHelper helper, final ServerLevel level, final ChunkPos chunk, final int ticksLeft,
      final Runnable then)
    {
        if (level.areEntitiesLoaded(chunk.toLong()))
        {
            then.run();
            return;
        }
        if (ticksLeft <= 0)
        {
            level.setChunkForced(chunk.x, chunk.z, false);
            helper.fail("les entités du chunk de test ne se chargent pas");
            return;
        }
        helper.runAfterDelay(1, () -> whenEntitiesLoaded(helper, level, chunk, ticksLeft - 1, then));
    }

    private static void checkFixtures(final GameTestHelper helper, final ServerLevel level, final ArenaDefinition arena, final BlockPos block)
    {
        final BlockPos stand = block.above();
        final BlockPos unloaded = new BlockPos(29_000, 150, 29_000);
        final AtomicInteger blocks = new AtomicInteger();
        final AtomicInteger entities = new AtomicInteger();
        final AtomicInteger unloadedPlaced = new AtomicInteger();
        final ArenaRuntime.ArenaHook fixture = (fixtureLevel, fixtureArena) -> {
            if (ArenaRuntime.ensureBlock(fixtureLevel, block, Blocks.GOLD_BLOCK.defaultBlockState()))
            {
                blocks.incrementAndGet();
            }
            if (ArenaRuntime.ensureEntity(fixtureLevel, stand, ArenaHooksTests::isFixture, () -> {
                final ArmorStand armorStand = new ArmorStand(EntityType.ARMOR_STAND, fixtureLevel);
                armorStand.addTag(FIXTURE_TAG);
                return armorStand;
            }) != null)
            {
                entities.incrementAndGet();
            }
            if (ArenaRuntime.ensureBlock(fixtureLevel, unloaded, Blocks.GOLD_BLOCK.defaultBlockState())
              || ArenaRuntime.ensureEntity(fixtureLevel, unloaded, ArenaHooksTests::isFixture, () -> new ArmorStand(EntityType.ARMOR_STAND, fixtureLevel)) != null)
            {
                unloadedPlaced.incrementAndGet();
            }
        };
        final boolean unloadedBefore = level.hasChunk(unloaded.getX() >> 4, unloaded.getZ() >> 4);
        ArenaRuntime.addFixture(fixture);
        try
        {
            ArenaRuntime.ensureFixtures(level, arena);
            ArenaRuntime.ensureFixtures(level, arena);
            ArenaRuntime.ensureFixtures(level, arena);
            helper.assertTrue(level.getBlockState(block).is(Blocks.GOLD_BLOCK), "bloc pas posé");
            helper.assertTrue(blocks.get() == 1, "bloc posé " + blocks.get() + " fois");
            helper.assertTrue(entities.get() == 1 && fixtures(level, stand).size() == 1,
              "entité posée " + entities.get() + " fois, " + fixtures(level, stand).size() + " présentes");

            fixtures(level, stand).forEach(Entity::discard);
            ArenaRuntime.ensureFixtures(level, arena);
            helper.assertTrue(entities.get() == 2 && fixtures(level, stand).size() == 1, "entité pas reposée après son retrait");

            helper.assertTrue(unloadedPlaced.get() == 0, "installation posée dans un chunk non chargé");
            if (!unloadedBefore)
            {
                helper.assertFalse(level.hasChunk(unloaded.getX() >> 4, unloaded.getZ() >> 4), "un chunk a été chargé par les installations");
            }
        }
        finally
        {
            ArenaRuntime.removeHook(fixture);
            fixtures(level, stand).forEach(Entity::discard);
            level.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState());
        }
    }

    private static boolean isFixture(final Entity entity)
    {
        return entity.getTags().contains(FIXTURE_TAG);
    }

    private static List<Entity> fixtures(final ServerLevel level, final BlockPos pos)
    {
        return level.getEntities((Entity) null, new AABB(pos).inflate(2), ArenaHooksTests::isFixture);
    }
}
