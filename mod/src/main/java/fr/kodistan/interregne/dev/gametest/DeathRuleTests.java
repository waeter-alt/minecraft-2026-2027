package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.function.Function;

import static fr.kodistan.interregne.dev.gametest.SabotageA.*;

/**
 * The death rule on real deaths (a lethal blow, the vanilla drops, the respawn): every Couronne carried falls where the
 * player dies whatever the cause, the rest stays, and the sum of purse and ground never changes.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DeathRuleTests
{
    private static final BlockPos SPOT   = new BlockPos(2, 1, 2);
    private static final long     PURSE  = 1_234;
    /** The first 3 s after joining, a player takes no hit. */
    private static final int      JOINED = 70;

    private DeathRuleTests()
    {
    }

    @GameTest(template = "empty", batch = "mort_monstre", timeoutTicks = 200)
    public static void aMonsterMakesTheGoldFall(final GameTestHelper helper)
    {
        deaths(helper, true, victim -> victim.damageSources().mobAttack(zombie(helper)));
    }

    @GameTest(template = "empty", batch = "mort_chute", timeoutTicks = 200)
    public static void aFallMakesTheGoldFall(final GameTestHelper helper)
    {
        deaths(helper, true, victim -> victim.damageSources().fall());
    }

    @GameTest(template = "empty", batch = "mort_joueur", timeoutTicks = 200)
    public static void aPlayerMakesTheGoldFall(final GameTestHelper helper)
    {
        final ServerPlayer killer = ArenaSessionTests.player(helper);
        deaths(helper, true, victim -> victim.damageSources().playerAttack(killer), () -> ArenaSessionTests.leave(killer));
    }

    /** Dropped there the gold would be destroyed: it stays on the dead player, as before the rule covered every death. */
    @GameTest(template = "empty", batch = "mort_vide", timeoutTicks = 200)
    public static void theVoidDestroysNoGold(final GameTestHelper helper)
    {
        deaths(helper, false, victim -> victim.damageSources().fellOutOfWorld());
    }

    @GameTest(template = "empty", batch = "mort_lave", timeoutTicks = 200)
    public static void lavaDestroysNoGold(final GameTestHelper helper)
    {
        deaths(helper, false, victim -> victim.damageSources().lava());
    }

    @GameTest(template = "empty", batch = "mort_arene", timeoutTicks = 200)
    public static void anArenaCostsNoGold(final GameTestHelper helper)
    {
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        fund(player, PURSE);
        final Runnable cleanup = () -> {
            ArenaSessionTests.leave(player);
            clearGround(helper);
        };
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(cleanup, () -> {
            ArenaSessionTests.enter(helper, player);
            expect(0, purse(player), "bourse emportée dans l'arène");
            player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
            check(!player.isDeadOrDying(), "vraie mort dans l'arène");
            check(ArenaSessions.exit(player, true), "sortie refusée");
            expect(PURSE, purse(player), "bourse au retour de l'arène");
            expect(0, coinsOnGround(helper), "or au sol au retour de l'arène");
            cleanup.run();
            helper.succeed();
        }));
    }

    private static Zombie zombie(final GameTestHelper helper)
    {
        return helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 1, 3));
    }

    private static void deaths(final GameTestHelper helper, final boolean falls, final Function<ServerPlayer, DamageSource> cause)
    {
        deaths(helper, falls, cause, () -> { });
    }

    /**
     * One player dies of this cause without keepInventory, another with it, each in one tick: the game rule and the PvP
     * switch are the whole server's.
     */
    private static void deaths(final GameTestHelper helper, final boolean falls, final Function<ServerPlayer, DamageSource> cause, final Runnable after)
    {
        for (int x = 0; x < 5; x++)
        {
            for (int z = 0; z < 5; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        final ServerPlayer[] players = {ArenaSessionTests.player(helper), ArenaSessionTests.player(helper)};
        final Runnable cleanup = () -> {
            ArenaSessionTests.leave(players[0]);
            ArenaSessionTests.leave(players[1]);
            after.run();
            helper.killAllEntitiesOfClass(Zombie.class);
            clearGround(helper);
        };
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(cleanup, () -> {
            final MinecraftServer server = helper.getLevel().getServer();
            final GameRules.BooleanValue keep = helper.getLevel().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
            final boolean keepBefore = keep.get();
            final boolean pvpBefore = server.isPvpAllowed();
            server.setPvpAllowed(true);
            try
            {
                for (int i = 0; i < players.length; i++)
                {
                    keep.set(i == 1, server);
                    players[i] = die(helper, players[i], falls, cause, i == 1 ? "avec keepInventory" : "sans keepInventory");
                }
            }
            finally
            {
                keep.set(keepBefore, server);
                server.setPvpAllowed(pvpBefore);
            }
            cleanup.run();
            helper.succeed();
        }));
    }

    private static ServerPlayer die(final GameTestHelper helper, final ServerPlayer player, final boolean falls,
      final Function<ServerPlayer, DamageSource> cause, final String when)
    {
        clearGround(helper);
        place(helper, player, SPOT);
        fund(player, PURSE);
        player.getInventory().add(new ItemStack(Items.DIAMOND, 5));
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));

        player.hurt(cause.apply(player), 10_000);
        check(player.isDeadOrDying(), "la mort n'a pas eu lieu, " + when);
        expect(falls ? PURSE : 0, coinsOnGround(helper), "or au sol, " + when);
        expect(0, onGround(helper, Items.DIAMOND) + onGround(helper, Items.IRON_HELMET), "objets au sol, " + when);

        final ServerPlayer back = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        back.connection.player = back;
        expect(falls ? 0 : PURSE, purse(back), "bourse après la réapparition, " + when);
        expect(falls ? PURSE : 0, coinsOnGround(helper), "or au sol après la réapparition, " + when);
        expect(5, carried(back, Items.DIAMOND), "diamants gardés, " + when);
        expect(1, carried(back, Items.IRON_HELMET), "casque gardé, " + when);
        return back;
    }
}
