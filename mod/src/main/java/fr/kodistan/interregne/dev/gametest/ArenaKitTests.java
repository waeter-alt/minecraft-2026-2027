package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaKitParts;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The base kit and the clerks of the counters (mod/docs/mode-pvp.md, 4.1 and 4.3). The builds lent at the counter are in
 * {@link ArenaBuildTests}, the player's own equipment in {@link ArenaOwnGearTests}.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaKitTests
{
    private static final String BATCH = "arene_kits";

    private ArenaKitTests()
    {
    }

    /**
     * No ammunition any more (Duncan, 2026-12-11): the base kit gives no arrow, and in a game a bow or a crossbow finds an
     * intangible arrow all the same (ArenaInfiniteArrows), which it does not outside a game.
     */
    @GameTest(template = "empty", batch = BATCH)
    public static void theBaseKitHasNoAmmunitionAndTheBowShootsWithout(final GameTestHelper helper)
    {
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        helper.assertTrue(player.getProjectile(new ItemStack(Items.BOW)).isEmpty(), "une flèche hors partie : le test ne prouve rien");
        ArenaSessionTests.enter(helper, player);
        helper.assertTrue(ArenaSessionTests.count(player, Items.BOW) == 1, "pas de kit de base");
        helper.assertTrue(ArenaSessionTests.count(player, Items.ARROW) == 0, "le kit de base donne des flèches");
        for (final ItemStack weapon : List.of(new ItemStack(Items.BOW), new ItemStack(Items.CROSSBOW)))
        {
            final ItemStack arrow = player.getProjectile(weapon);
            helper.assertFalse(arrow.isEmpty(), weapon.getItem() + " : pas de flèche en partie");
            helper.assertTrue(arrow.has(DataComponents.INTANGIBLE_PROJECTILE), weapon.getItem() + " : la flèche donnée n'est pas intangible");
        }
        ArenaSessions.exit(player, true);
        ArenaSessionTests.leave(player);
        helper.succeed();
    }

    /**
     * A clerk at each of the four counters of Les Portes, put by the fixtures without doubling, put back once taken away
     * (what an unloaded chunk does to an entity that is never saved), and taken away at the closing. A batch of its own:
     * it closes the arena.
     */
    @GameTest(template = "empty", batch = "arene_kits_guichetiers", timeoutTicks = 400)
    public static void theClerksArePutBackAndTakenAwayAtTheClosing(final GameTestHelper helper)
    {
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final MinecraftServer server = helper.getLevel().getServer();
        final ServerLevel level = ArenaImporter.level(server, arena);
        final Set<ChunkPos> chunks = new HashSet<>();
        arena.counters().forEach(counter -> chunks.add(new ChunkPos(counter.pos())));
        chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
        whenLoaded(helper, level, chunks, 300, () -> {
            try
            {
                helper.assertTrue(arena.counters().size() == 4, "Les Portes ont " + arena.counters().size() + " guichets");
                helper.assertFalse(ArenaKitParts.VENDOR.get().canSerialize(), "le guichetier serait sauvé : il survivrait à un redémarrage");
                ArenaRuntime.ensureFixtures(level, arena);
                ArenaRuntime.ensureFixtures(level, arena);
                for (final ArenaDefinition.Placement counter : arena.counters())
                {
                    helper.assertTrue(near(level, counter).size() == 1, "guichetiers au guichet " + counter.side() + " : " + near(level, counter).size());
                }
                helper.assertTrue(all(level, arena).size() == 4, "guichetiers dans l'arène : " + all(level, arena).size());

                near(level, arena.counters().getFirst()).forEach(Entity::discard);
                ArenaRuntime.ensureFixtures(level, arena);
                helper.assertTrue(near(level, arena.counters().getFirst()).size() == 1, "guichetier pas reposé après son retrait");
                helper.assertTrue(all(level, arena).size() == 4, "guichetiers après la repose : " + all(level, arena).size());

                ArenaState.get(server).setForcing(ArenaRotation.Forcing.CLOSED);
                ArenaRuntime.apply(server);
                helper.assertTrue(all(level, arena).isEmpty(), "guichetiers restés après la fermeture : " + all(level, arena).size());
            }
            finally
            {
                all(level, arena).forEach(Entity::discard);
                chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, false));
                ArenaState.get(server).setForcing(ArenaRotation.Forcing.open("portes"));
                ArenaRuntime.apply(server);
            }
            helper.succeed();
        });
    }

    private static void whenLoaded(final GameTestHelper helper, final ServerLevel level, final Set<ChunkPos> chunks, final int ticksLeft,
      final Runnable then)
    {
        if (chunks.stream().allMatch(chunk -> level.areEntitiesLoaded(chunk.toLong())))
        {
            then.run();
            return;
        }
        if (ticksLeft <= 0)
        {
            chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, false));
            helper.fail("les entités des chunks des guichets ne se chargent pas");
            return;
        }
        helper.runAfterDelay(1, () -> whenLoaded(helper, level, chunks, ticksLeft - 1, then));
    }

    private static List<ArenaVendor> near(final ServerLevel level, final ArenaDefinition.Placement counter)
    {
        return level.getEntities(ArenaKitParts.VENDOR.get(), new AABB(counter.pos()).inflate(1), vendor -> true);
    }

    private static List<ArenaVendor> all(final ServerLevel level, final ArenaDefinition arena)
    {
        return level.getEntities(ArenaKitParts.VENDOR.get(), AABB.of(arena.box()).inflate(4), vendor -> true);
    }
}
