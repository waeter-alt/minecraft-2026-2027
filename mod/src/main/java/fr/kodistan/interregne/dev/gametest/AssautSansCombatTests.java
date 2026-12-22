package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/**
 * GUE-06 (pré-test 2026-12-22): an assault that runs out its chrono without a blow struck gives no Influence to anyone,
 * so two complicit towns cannot farm it by sending one soldier at each other and waiting. A blow (a troop hit, or a
 * player of one side hitting the other) is combat, and a repelled assault then earns its Influence as before.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class AssautSansCombatTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();

    private AssautSansCombatTests()
    {
    }

    /** The loop: two rounds of "attack, wait for the chrono", each town in turn the defender. Nobody earns anything. */
    @GameTest(template = "empty", batch = "assaut_sans_combat", timeoutTicks = 200)
    public static void theChronoWithoutCombatGivesNoInfluence(final GameTestHelper helper)
    {
        scenario(helper, "nc", (attacker, defender) -> {
        }, false);
    }

    /** A troop hit by a defender is combat: the repelled assault pays the defender. */
    @GameTest(template = "empty", batch = "assaut_sans_combat_troupe", timeoutTicks = 200)
    public static void aTroopHitMakesItCombat(final GameTestHelper helper)
    {
        scenario(helper, "tr", (attacker, defender) -> {
            final List<AssaultTroop> troops = helper.getLevel().getEntitiesOfClass(AssaultTroop.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(300));
            helper.assertTrue(!troops.isEmpty(), "aucune troupe sur le terrain");
            troops.get(0).hurt(helper.getLevel().damageSources().playerAttack(defender), 1.0F);
        }, true);
    }

    /** Two players of the two sides trading a blow is combat too, without any troop touched. */
    @GameTest(template = "empty", batch = "assaut_sans_combat_joueur", timeoutTicks = 200)
    public static void aPlayerHitMakesItCombat(final GameTestHelper helper)
    {
        scenario(helper, "pj", (attacker, defender) -> defender.hurt(helper.getLevel().damageSources().playerAttack(attacker), 1.0F), true);
    }

    private static void scenario(final GameTestHelper helper, final String tag, final BiConsumer<ServerPlayer, ServerPlayer> blow, final boolean paid)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(-20, 1, -20)), helper.absolutePos(new BlockPos(60, 1, 60))))
        {
            helper.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        final ServerPlayer pa = player(helper, "gue06_a_" + tag, new BlockPos(1, 2, 1));
        final ServerPlayer pd = player(helper, "gue06_d_" + tag, new BlockPos(39, 2, 39));
        final IColony a = AdminTests.town(helper, pa, "Complice A " + tag, new BlockPos(2, 2, 2));
        final IColony d = AdminTests.town(helper, pd, "Complice B " + tag, new BlockPos(40, 2, 40));
        final Wars wars = Wars.get(server);
        final long t0 = server.overworld().getGameTime();
        wars.declare(a.getID(), d.getID(), t0 - Diplomacy.noticeTicks() - 1);
        wars.declare(d.getID(), a.getID(), t0 - Diplomacy.noticeTicks() - 1);
        final long[] before = {Influence.get(server, a.getID()), Influence.get(server, d.getID())};
        final Runnable clean = () -> {
            for (final IColony[] pair : WarAssaults.running())
            {
                WarAssaults.recall(pair[0], pair[1].getID());
            }
            for (final IColony town : new IColony[] {a, d})
            {
                wars.removeColony(town.getID());
                IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, helper.getLevel());
            }
            ArenaSessionTests.leave(pa);
            ArenaSessionTests.leave(pd);
        };
        try
        {
            // Round 1: A attacks B
            final String first = WarAssaults.launch(helper.getLevel(), a, d, null, 1);
            helper.assertTrue(first == null, "premier assaut refusé : " + first);
        }
        catch (final RuntimeException e)
        {
            clean.run();
            throw e;
        }
        helper.runAfterDelay(10, () -> step(helper, clean, () -> {
            blow.accept(pa, pd);
            WarAssaults.debugRunOutClock(d);
        }));
        helper.runAfterDelay(20, () -> step(helper, clean, () -> {
            helper.assertTrue(!WarAssaults.hasAssault(d), "le premier assaut n'est pas fini au chrono");
            final long repelled = Config.INFLUENCE_REPELLED.get();
            final long gainD = Influence.get(server, d.getID()) - before[1];
            if (paid)
            {
                helper.assertTrue(gainD == repelled, "assaut avec combat : le défenseur devait gagner " + repelled + ", il a " + gainD);
                helper.succeed();
                clean.run();
                return;
            }
            helper.assertTrue(gainD == 0, "assaut sans combat : le défenseur a gagné " + gainD + " d'Influence");
            // Round 2: B attacks A back, the other half of the loop
            final String second = WarAssaults.launch(helper.getLevel(), d, a, null, 1);
            helper.assertTrue(second == null, "second assaut refusé : " + second);
        }));
        if (paid)
        {
            return;
        }
        helper.runAfterDelay(30, () -> step(helper, clean, () -> WarAssaults.debugRunOutClock(a)));
        helper.runAfterDelay(40, () -> step(helper, clean, () -> {
            helper.assertTrue(!WarAssaults.hasAssault(a), "le second assaut n'est pas fini au chrono");
            final long gainA = Influence.get(server, a.getID()) - before[0];
            final long gainD = Influence.get(server, d.getID()) - before[1];
            helper.assertTrue(gainA == 0 && gainD == 0, "boucle entre complices : A +" + gainA + ", B +" + gainD + " d'Influence");
            helper.succeed();
            clean.run();
        }));
    }

    private static void step(final GameTestHelper helper, final Runnable clean, final Runnable body)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            clean.run();
            throw e;
        }
    }

    private static ServerPlayer player(final GameTestHelper helper, final String name, final BlockPos rel)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), name + NEXT.incrementAndGet()));
        final BlockPos at = helper.absolutePos(rel);
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }
}
