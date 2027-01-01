package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaFaim;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaPedestalDraw;
import fr.kodistan.interregne.arena.ArenaPedestalEffects;
import fr.kodistan.interregne.arena.ArenaSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * No hunger in an arena ({@link ArenaFaim}): the food bar stands still, life comes back by itself out of a fight, there
 * is nothing to eat, and the hunger from before comes back at each way out. Each check of the healing runs within one
 * server tick, with the ticks to come given by hand: the arena's own timer has no say in it.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaFaimTests
{
    /** A player's spawn invulnerability after joining, then a little margin. */
    private static final int JOINED = 65;
    private static final int FOOD = 7;
    private static final float SATURATION = 3.25F;
    private static final float EXHAUSTION = 1.5F;

    private ArenaFaimTests()
    {
    }

    private static void hurt(final ServerPlayer victim, final Runnable blow)
    {
        // The cooldown of a mock player never counts down
        victim.invulnerableTime = 0;
        blow.run();
    }

    /** Life won by {@code player} when the arena's timer passes at this server tick. */
    private static float healed(final ServerPlayer player, final int tick)
    {
        final float before = player.getHealth();
        ArenaFaim.tick(List.of(player), tick);
        return player.getHealth() - before;
    }

    /** The blow of just now holds the healing for 8 s to the tick, then half a heart comes back each second. */
    private static void assertCalmStartsNow(final GameTestHelper helper, final ServerPlayer player, final String after)
    {
        player.setHealth(5);
        final int now = player.server.getTickCount();
        for (int tick = 0; tick < ArenaFaim.CALM_TICKS; tick++)
        {
            helper.assertTrue(healed(player, now + tick) == 0, after + " : soigné au bout de " + tick + " ticks");
        }
        for (int tick = ArenaFaim.CALM_TICKS; tick < ArenaFaim.CALM_TICKS + 60; tick++)
        {
            final float expected = (tick - ArenaFaim.CALM_TICKS) % 20 == 0 ? 1 : 0;
            final float healed = healed(player, now + tick);
            helper.assertTrue(healed == expected, after + " : " + healed + " PV au tick " + tick + " au lieu de " + expected);
        }
        helper.assertTrue(player.getHealth() == 8, after + " : " + player.getHealth() + " PV après 3 soins au lieu de 8");
    }

    @GameTest(template = "empty", batch = "arene_faim_figee")
    public static void hungerStandsStillInAnArena(final GameTestHelper helper)
    {
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final FoodData food = player.getFoodData();
        // Outside, the same exhaustion costs a point: the test would see a loss
        food.setFoodLevel(20);
        food.setSaturation(0);
        food.setExhaustion(5);
        food.tick(player);
        helper.assertTrue(food.getFoodLevel() == 19, "témoin : la faim ne descend pas hors de l'arène (" + food.getFoodLevel() + ")");

        ArenaSessionTests.enter(helper, player);
        ArenaPickupTests.step(() -> ArenaPickupTests.done(player), () -> {
            helper.assertTrue(food.getFoodLevel() == 20, "faim à l'entrée : " + food.getFoodLevel());
            final float saturation = food.getSaturationLevel();
            player.setHealth(5);
            for (int tick = 0; tick < 200; tick++)
            {
                food.addExhaustion(4);
                food.tick(player);
            }
            helper.assertTrue(food.getFoodLevel() == 20 && food.getSaturationLevel() == saturation,
              "la faim a bougé : " + food.getFoodLevel() + " / " + food.getSaturationLevel());
            helper.assertTrue(player.getHealth() == 5, "la faim soigne encore : " + player.getHealth() + " PV");
        });
        ArenaPickupTests.done(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "arene_faim_soin", timeoutTicks = 200)
    public static void lifeComesBackEightSecondsAfterTheLastBlow(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer attacker = ArenaSessionTests.player(helper);
        final ServerPlayer victim = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> {
            ArenaCamps.setResolver(null);
            ArenaPickupTests.done(attacker, victim);
        };
        ArenaSessionTests.enter(helper, attacker);
        ArenaSessionTests.enter(helper, victim);
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(cleanup, () -> {
            final float before = victim.getHealth();
            hurt(victim, () -> victim.hurt(victim.damageSources().playerAttack(attacker), 2));
            helper.assertTrue(victim.getHealth() < before, "le coup n'a pas porté");
            assertCalmStartsNow(helper, victim, "coup pris");
            assertCalmStartsNow(helper, attacker, "coup donné");

            final Arrow arrow = new Arrow(attacker.serverLevel(), attacker, new ItemStack(Items.ARROW), null);
            hurt(victim, () -> victim.hurt(victim.damageSources().arrow(arrow, attacker), 2));
            assertCalmStartsNow(helper, attacker, "flèche qui touche");

            hurt(attacker, () -> attacker.hurt(attacker.damageSources().lava(), 1));
            assertCalmStartsNow(helper, attacker, "brûlure de lave");

            // Full life: nothing to give back, and never above
            victim.setHealth(victim.getMaxHealth());
            helper.assertTrue(healed(victim, victim.server.getTickCount() + ArenaFaim.CALM_TICKS) == 0, "soigné à pleine vie");

            // A dead player waits behind the respawn screen, already full: nothing moves them
            hurt(victim, () -> victim.hurt(victim.damageSources().playerAttack(attacker), 1000));
            victim.setHealth(5);
            float dead = 0;
            for (int tick = 0; tick < 40; tick++)
            {
                dead += healed(victim, victim.server.getTickCount() + ArenaFaim.CALM_TICKS + tick);
            }
            helper.assertTrue(dead == 0, "un mort est soigné : " + dead + " PV");
            cleanup.run();
            helper.succeed();
        }));
    }

    @GameTest(template = "empty", batch = "arene_faim_nourriture")
    public static void thereIsNothingToEatInAnArena(final GameTestHelper helper)
    {
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final BlockPos home = helper.absolutePos(new BlockPos(2, 3, 2));
        helper.assertTrue(berriesPicked(player, helper.getLevel(), home), "témoin : les baies ne se cueillent pas hors de l'arène");

        ArenaSessionTests.enter(helper, player);
        final ServerLevel level = player.serverLevel();
        final BlockPos vine = player.blockPosition().above(4);
        ArenaPickupTests.step(() -> ArenaPickupTests.done(player), () -> {
            helper.assertFalse(berriesPicked(player, level, vine), "les baies se cueillent dans l'arène");

            helper.assertFalse(taken(player, level, new ItemStack(Items.BREAD)), "le pain se ramasse dans l'arène");
            helper.assertTrue(taken(player, level, new ItemStack(Items.STICK)), "témoin : un bâton ne se ramasse pas");

            // The red heart heals and leaves the hunger alone
            player.getFoodData().setFoodLevel(8);
            player.getFoodData().setSaturation(0);
            player.setHealth(4);
            ArenaPedestalEffects.apply(player, ArenaPedestalDraw.HEART);
            helper.assertTrue(player.getHealth() == 10, "cœur rouge : " + player.getHealth() + " PV au lieu de 10");
            ArenaPedestalEffects.apply(player, ArenaPedestalDraw.GOLDEN_HEART);
            helper.assertTrue(player.getFoodData().getFoodLevel() == 8 && player.getFoodData().getSaturationLevel() == 0,
              "un cœur nourrit : " + player.getFoodData().getFoodLevel() + " / " + player.getFoodData().getSaturationLevel());

            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
            player.startUsingItem(InteractionHand.MAIN_HAND);
            helper.assertFalse(player.isUsingItem(), "le pain se mange dans l'arène");
        });
        ArenaPickupTests.done(player);
        helper.succeed();
    }

    /** Puts a vine with berries there, right-clicks it, and gives the place back. */
    private static boolean berriesPicked(final ServerPlayer player, final ServerLevel level, final BlockPos pos)
    {
        final BlockState above = level.getBlockState(pos.above());
        final BlockState there = level.getBlockState(pos);
        level.setBlock(pos.above(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(pos, Blocks.CAVE_VINES.defaultBlockState().setValue(CaveVines.BERRIES, true), Block.UPDATE_CLIENTS);
        player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
          new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
        final boolean picked = !CaveVines.hasGlowBerries(level.getBlockState(pos));
        level.setBlock(pos, there, Block.UPDATE_CLIENTS);
        level.setBlock(pos.above(), above, Block.UPDATE_CLIENTS);
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), item -> item.getItem().is(Items.GLOW_BERRIES))
          .forEach(Entity::discard);
        return picked;
    }

    private static boolean taken(final ServerPlayer player, final ServerLevel level, final ItemStack stack)
    {
        final Item item = stack.getItem();
        final int before = ArenaSessionTests.count(player, item);
        final ItemEntity entity = new ItemEntity(level, player.getX(), player.getY(), player.getZ(), stack);
        entity.setNoPickUpDelay();
        entity.playerTouch(player);
        entity.discard();
        return ArenaSessionTests.count(player, item) > before;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The hunger from before, at each way out

    private static ServerPlayer hungry(final GameTestHelper helper, final GameProfile profile)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, profile);
        final BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.getFoodData().setFoodLevel(FOOD);
        player.getFoodData().setSaturation(SATURATION);
        player.getFoodData().setExhaustion(EXHAUSTION);
        ArenaSessionTests.enter(helper, player);
        helper.assertTrue(player.getFoodData().getFoodLevel() == 20, "faim à l'entrée : " + player.getFoodData().getFoodLevel());
        player.getFoodData().addExhaustion(12);
        return player;
    }

    private static void assertHungerBack(final GameTestHelper helper, final ServerPlayer player, final String way)
    {
        final FoodData food = player.getFoodData();
        helper.assertFalse(ArenaSessions.inGame(player), way + " : encore en partie");
        helper.assertTrue(food.getFoodLevel() == FOOD && food.getSaturationLevel() == SATURATION && food.getExhaustionLevel() == EXHAUSTION,
          way + " : faim " + food.getFoodLevel() + ", saturation " + food.getSaturationLevel() + ", épuisement " + food.getExhaustionLevel());
    }

    /** One batch of its own: closing the arena sends everybody home. */
    @GameTest(template = "empty", batch = "arene_faim_rendue", timeoutTicks = 200)
    public static void theHungerFromBeforeComesBackAtEachWayOut(final GameTestHelper helper)
    {
        final ArenaDefinition arena = ArenaSessionTests.openPlain(helper);
        helper.assertTrue(ArenaImporter.level(helper.getLevel().getServer(), arena) != null, "pas de dimension d'arène");

        final ServerPlayer leaver = hungry(helper, ArenaSessionTests.profile());
        ArenaSessions.exit(leaver, true);
        assertHungerBack(helper, leaver, "sortie");
        ArenaSessionTests.leave(leaver);

        final GameProfile profile = ArenaSessionTests.profile();
        ArenaSessionTests.leave(hungry(helper, profile));
        final ServerPlayer back = ArenaSessionTests.join(helper, profile);
        assertHungerBack(helper, back, "déconnexion");
        ArenaSessionTests.leave(back);

        final ServerPlayer fallen = hungry(helper, ArenaSessionTests.profile());
        fallen.hurt(fallen.damageSources().fellOutOfWorld(), 1000);
        ArenaSessions.exit(fallen, true);
        assertHungerBack(helper, fallen, "mort d'arène");
        ArenaSessionTests.leave(fallen);

        final ServerPlayer closed = hungry(helper, ArenaSessionTests.profile());
        ArenaSessions.closeArena(closed.server, arena.id());
        assertHungerBack(helper, closed, "fermeture");
        ArenaSessionTests.leave(closed);

        // A death another mod forced through: the respawn does the exit, one tick later
        final ServerPlayer dead = hungry(helper, ArenaSessionTests.profile());
        ArenaSessions.letDie(dead.getUUID());
        dead.hurt(dead.damageSources().fellOutOfWorld(), 1000);
        helper.assertTrue(dead.isDeadOrDying(), "la mort n'a pas eu lieu");
        final ServerPlayer respawned = dead.server.getPlayerList().respawn(dead, false, Entity.RemovalReason.KILLED);
        respawned.connection.player = respawned;
        helper.runAfterDelay(2, () -> {
            assertHungerBack(helper, respawned, "vraie mort");
            ArenaSessionTests.leave(respawned);
            helper.succeed();
        });
    }
}
