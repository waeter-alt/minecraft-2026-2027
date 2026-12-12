package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaBat;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaKillCredit;
import fr.kodistan.interregne.arena.ArenaSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.colony;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.openPlain;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * The baseball bat (mod/docs/mode-pvp.md, 5.5; docs/oneshot/mode-pvp-conception.md, 8): it stays in its slot whatever
 * the player does, the arena's guards stop its blow (and then nothing happens), a fall after a throw is the batter's
 * kill, a victim gone during the freeze frame is not thrown, and the exit loses nothing. Real mock players, as in
 * ArenaCombatTests. Their spawn invulnerability only runs out as they tick, and a mock player in the arena does not
 * always tick: the victim's is ended by hand, or a blow could fail on a timing no real player meets.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaBatTests
{
    /**
     * The tests with a blow each run in a batch of their own: side by side in the same arena, one batter's cone could
     * hold another test's player (still at their entry spawn), and the blow then lands on them or fails.
     */
    private static final String BATCH = "arene_batte";
    private static final Map<UUID, IColony> COLONIES = new ConcurrentHashMap<>();
    /** A player's spawn invulnerability after joining, then a little margin. */
    private static final int JOINED = 65;

    private ArenaBatTests()
    {
    }

    private static ServerPlayer fighter(final GameTestHelper helper, final Integer colony)
    {
        final ServerPlayer player = player(helper);
        if (colony != null)
        {
            final Rank officer = new Rank(IPermissions.OFFICER_RANK_ID, "Officier", false, true);
            officer.setColonyManager(true);
            COLONIES.put(player.getUUID(), colony(colony, officer));
        }
        ArenaCamps.setResolver(p -> COLONIES.get(p.getUUID()));
        enter(helper, player);
        return player;
    }

    private static void standAt(final ServerPlayer player, final ServerLevel level, final BlockPos pos)
    {
        if (level.getBlockState(pos.below()).isAir())
        {
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
    }

    /**
     * The batter 2 blocks north of the victim, looking south at them, where the victim already stands: the chunks around
     * a fixed spot of the arena may not be loaded when both players entered at a far spawn, and the blow then finds no one.
     */
    private static void faceOff(final ServerPlayer batter, final ServerPlayer victim, final ServerLevel level)
    {
        final BlockPos at = victim.blockPosition();
        standAt(victim, level, at);
        standAt(batter, level, at.north(2));
        victim.invulnerableTime = 0;
        setSpawnInvulnerability(victim, 0);
    }

    /** ServerPlayer.spawnInvulnerableTime, private, counted down only when the player ticks; -1 when out of reach. */
    private static int spawnInvulnerability(final ServerPlayer player)
    {
        try
        {
            final java.lang.reflect.Field field = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            field.setAccessible(true);
            return field.getInt(player);
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            return -1;
        }
    }

    private static void setSpawnInvulnerability(final ServerPlayer player, final int ticks)
    {
        try
        {
            final java.lang.reflect.Field field = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            field.setAccessible(true);
            field.setInt(player, ticks);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("ServerPlayer.spawnInvulnerableTime introuvable", e);
        }
    }

    /** Why a blow may not land, for a failure message that says it instead of a bare « ne porte pas ». */
    private static String state(final ServerPlayer batter, final ServerPlayer victim)
    {
        return "batte " + ArenaBat.carries(batter) + ", en main " + ArenaBat.isBat(batter.getMainHandItem())
          + " ; victime : invulnérable d'arrivée " + spawnInvulnerability(victim) + " ticks, recharge " + victim.invulnerableTime
          + ", change de dimension " + victim.isChangingDimension() + ", morte " + ArenaDeath.isDead(victim)
          + ", protégée " + ArenaDeath.isProtected(victim) + ", même niveau " + (victim.level() == batter.level())
          + ", distance " + String.format(java.util.Locale.ROOT, "%.2f", victim.position().distanceTo(batter.position()));
    }

    private static void done(final ServerPlayer... players)
    {
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            COLONIES.remove(player.getUUID());
            leave(player);
        }
    }

    /** Runs a step; a failure there still takes the players out, so they do not stay in the arena for the next batches. */
    private static void step(final Runnable body, final ServerPlayer... players)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            done(players);
            throw e;
        }
    }

    private static int bats(final ServerPlayer player)
    {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
        {
            if (ArenaBat.isBat(player.getInventory().getItem(i)))
            {
                count++;
            }
        }
        return count + (ArenaBat.isBat(player.containerMenu.getCarried()) ? 1 : 0);
    }

    private static boolean batOnTheGround(final ServerPlayer player)
    {
        return !player.serverLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(16), item -> ArenaBat.isBat(item.getItem())).isEmpty();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Where the bat is

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void theBatSetsTheHandAsideStaysInItsSlotAndGivesItBack(final GameTestHelper helper)
    {
        openPlain(helper);
        final ServerPlayer player = fighter(helper, null);
        final int slot = player.getInventory().selected;
        final ItemStack held = player.getInventory().getItem(slot).copy();
        final int[] end = new int[1];
        step(() -> {
            helper.assertFalse(held.isEmpty(), "rien en main avant la batte : le test ne prouverait rien");

            helper.assertTrue(ArenaBat.give(player), "batte refusée");
            helper.assertTrue(ArenaBat.isBat(player.getInventory().getItem(slot)), "la batte n'est pas dans la main");
            helper.assertTrue(ItemStack.matches(ArenaBat.setAside(player), held), "objet mis de côté : " + ArenaBat.setAside(player) + " au lieu de " + held);
            helper.assertTrue(player.hasEffect(MobEffects.GLOWING), "le porteur ne brille pas");
            end[0] = ArenaBat.endTick(player);
            helper.assertTrue(end[0] - player.server.getTickCount() == Config.ARENA_BAT_SECONDS.get() * 20, "durée : " + (end[0] - player.server.getTickCount()));

            // Thrown: the toss is cancelled and a new bat is made in its slot, timer kept
            player.drop(true);
            helper.assertTrue(ArenaBat.isBat(player.getInventory().getItem(slot)), "batte jetée pas revenue dans sa case");
            helper.assertTrue(bats(player) == 1, bats(player) + " battes après le lancer");
            helper.assertTrue(ArenaBat.endTick(player) == end[0], "minuteur changé par le lancer");
        }, player);

        // Moved to the bag: swapped back at the next tick
        final int bag = 20;
        final ItemStack other = new ItemStack(Items.ARROW, 5);
        player.getInventory().setItem(bag, player.getInventory().getItem(slot));
        player.getInventory().setItem(slot, other);
        // Picked to the cursor: back in the slot too
        helper.runAfterDelay(2, () -> step(() -> {
            helper.assertTrue(ArenaBat.isBat(player.getInventory().getItem(slot)), "batte rangée dans le sac, pas revenue");
            helper.assertTrue(player.getInventory().getItem(bag).is(Items.ARROW), "l'objet échangé n'a pas repris la place de la batte");
            player.containerMenu.setCarried(player.getInventory().getItem(slot));
            player.getInventory().setItem(slot, ItemStack.EMPTY);
            helper.runAfterDelay(2, () -> step(() -> {
                helper.assertTrue(ArenaBat.isBat(player.getInventory().getItem(slot)) && player.containerMenu.getCarried().isEmpty(),
                  "batte prise au curseur, pas revenue");
                helper.assertTrue(bats(player) == 1, bats(player) + " battes");
                helper.assertFalse(batOnTheGround(player), "une batte traîne par terre");
                helper.assertTrue(ArenaBat.endTick(player) == end[0], "minuteur changé");

                // Its time runs out: the item set aside comes back
                ArenaBat.expireIn(player, 1);
                helper.runAfterDelay(3, () -> step(() -> {
                    helper.assertFalse(ArenaBat.carries(player), "batte toujours là après son temps");
                    helper.assertTrue(bats(player) == 0, "batte restée dans l'inventaire");
                    helper.assertTrue(ItemStack.matches(player.getInventory().getItem(slot), held), "objet pas rendu : " + player.getInventory().getItem(slot));
                    helper.assertFalse(player.hasEffect(MobEffects.GLOWING), "brille encore");
                    done(player);
                    helper.succeed();
                }, player));
            }, player));
        }, player));
    }

    /** A bat put in the inventory by another feature (golden pedestal, airdrop) becomes a carried one. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void aBatReceivedAnyOtherWayIsTakenInHand(final GameTestHelper helper)
    {
        openPlain(helper);
        final ServerPlayer player = fighter(helper, null);
        final int slot = player.getInventory().selected;
        final ItemStack held = player.getInventory().getItem(slot).copy();
        player.getInventory().setItem(30, ArenaBat.newBat());
        helper.runAfterDelay(2, () -> step(() -> {
            helper.assertTrue(ArenaBat.carries(player), "batte reçue pas prise en main");
            helper.assertTrue(ArenaBat.isBat(player.getInventory().getItem(slot)) && bats(player) == 1, "pas une seule batte, dans la main");
            helper.assertTrue(ItemStack.matches(ArenaBat.setAside(player), held), "objet mis de côté : " + ArenaBat.setAside(player));
            done(player);
            helper.succeed();
        }, player));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The blow

    @GameTest(template = "empty", batch = BATCH + "_allie", timeoutTicks = 200)
    public static void aBatBlowOnAnAllyDoesNothing(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer batter = fighter(helper, 41);
        final ServerPlayer ally = fighter(helper, 41);
        helper.runAfterDelay(JOINED, () -> step(() -> {
            faceOff(batter, ally, level);
            final float health = ally.getHealth();
            ArenaBat.give(batter);
            helper.assertFalse(ArenaBat.swing(batter, 1), "la batte a frappé un allié");
            helper.runAfterDelay(BatKnockbackTicks.AFTER, () -> step(() -> {
                helper.assertTrue(ArenaBat.carries(batter), "batte cassée sur un allié");
                helper.assertTrue(ArenaBat.launched(ally.getUUID()) == null, "allié éjecté");
                helper.assertTrue(ally.getHealth() == health, "allié blessé");
                done(batter, ally);
                helper.succeed();
            }, batter, ally));
        }, batter, ally));
    }

    @GameTest(template = "empty", batch = BATCH + "_protege", timeoutTicks = 600)
    public static void aBatBlowOnAProtectedPlayerDoesNothing(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer batter = fighter(helper, null);
        final ServerPlayer victim = fighter(helper, null);
        helper.runAfterDelay(JOINED, () -> step(() -> {
            victim.hurt(victim.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(ArenaDeath.isDead(victim), "pas mort");
            helper.runAfterDelay(Config.ARENA_RESPAWN_SECONDS.get() * 20 + 2, () -> step(() -> {
                helper.assertTrue(ArenaDeath.isProtected(victim), "pas protégé à la réapparition");
                final BlockPos at = victim.blockPosition();
                standAt(batter, level, at.north(2));
                victim.invulnerableTime = 0;
                // Else the blow could fail on this and not on the protection the test is about
                setSpawnInvulnerability(victim, 0);
                final float health = victim.getHealth();
                ArenaBat.give(batter);
                helper.assertFalse(ArenaBat.swing(batter, 1), "la batte a frappé un joueur protégé");
                helper.runAfterDelay(BatKnockbackTicks.AFTER, () -> step(() -> {
                    helper.assertTrue(ArenaBat.carries(batter), "batte cassée sur un joueur protégé");
                    helper.assertTrue(ArenaBat.launched(victim.getUUID()) == null, "joueur protégé éjecté");
                    helper.assertTrue(victim.getHealth() == health, "joueur protégé blessé");
                    done(batter, victim);
                    helper.succeed();
                }, batter, victim));
            }, batter, victim));
        }, batter, victim));
    }

    @GameTest(template = "empty", batch = BATCH + "_chute", timeoutTicks = 300)
    public static void aFallUnderTheArenaAfterABatThrowIsTheBattersKill(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer batter = fighter(helper, null);
        final ServerPlayer victim = fighter(helper, null);
        helper.runAfterDelay(JOINED, () -> step(() -> {
            faceOff(batter, victim, level);
            final int slot = batter.getInventory().selected;
            ArenaBat.give(batter);
            final ItemStack setAside = ArenaBat.setAside(batter);
            helper.assertTrue(ArenaBat.swing(batter, 1), "le coup de batte ne porte pas : " + state(batter, victim));
            helper.assertFalse(ArenaBat.carries(batter), "batte pas cassée après un coup");
            helper.assertTrue(bats(batter) == 0, "batte restée après un coup");
            helper.assertTrue(ItemStack.matches(batter.getInventory().getItem(slot), setAside), "objet mis de côté pas rendu après le coup");
            helper.assertTrue(ArenaBat.launched(victim.getUUID()) == null, "éjecté avant la fin de l'arrêt sur image");
            helper.runAfterDelay(BatKnockbackTicks.AFTER, () -> step(() -> {
                final Vec3 speed = ArenaBat.launched(victim.getUUID());
                helper.assertTrue(speed != null && speed.horizontalDistance() > 1 && speed.z > 0, "pas éjecté vers l'avant : " + speed);
                victim.teleportTo(victim.getX(), arena.deathBelow() - 5, victim.getZ());
                helper.runAfterDelay(2, () -> step(() -> {
                    final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(victim.getUUID());
                    helper.assertTrue(kill != null && ArenaDeath.isDead(victim), "pas mort sous la hauteur de mort de l'arène");
                    helper.assertTrue(Objects.equals(kill.killer(), batter.getUUID()), "kill crédité à " + kill.killer() + " au lieu du frappeur");
                    done(batter, victim);
                    helper.succeed();
                }, batter, victim));
            }, batter, victim));
        }, batter, victim));
    }

    @GameTest(template = "empty", batch = BATCH + "_sortie_victime", timeoutTicks = 300)
    public static void aVictimGoneDuringTheFreezeIsNotThrown(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer batter = fighter(helper, null);
        final ServerPlayer victim = fighter(helper, null);
        helper.runAfterDelay(JOINED, () -> step(() -> {
            faceOff(batter, victim, level);
            ArenaBat.give(batter);
            helper.assertTrue(ArenaBat.swing(batter, 1), "le coup de batte ne porte pas : " + state(batter, victim));
            helper.assertTrue(ArenaSessions.exit(victim, true), "sortie de la victime refusée");
            final Vec3 before = victim.getDeltaMovement();
            final net.minecraft.resources.ResourceKey<Level> outside = victim.level().dimension();
            helper.runAfterDelay(BatKnockbackTicks.AFTER, () -> step(() -> {
                helper.assertTrue(ArenaBat.launched(victim.getUUID()) == null, "victime sortie éjectée quand même");
                helper.assertTrue(victim.level().dimension().equals(outside), "victime plus là où la sortie l'a mise");
                helper.assertTrue(victim.getDeltaMovement().distanceTo(before) < 0.5, "vitesse appliquée dehors : " + victim.getDeltaMovement());
                done(batter, victim);
                helper.succeed();
            }, batter, victim));
        }, batter, victim));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The exit

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void anExitWithTheBatLosesNothing(final GameTestHelper helper)
    {
        openPlain(helper);
        final ServerPlayer player = player(helper);
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        player.getInventory().setItem(4, new ItemStack(Items.GOLD_INGOT, 37));
        player.getInventory().setItem(20, new ItemStack(Items.OAK_LOG, 64));
        player.getInventory().selected = 0;
        final ListTag before = player.getInventory().save(new ListTag());
        ArenaCamps.setResolver(p -> COLONIES.get(p.getUUID()));
        enter(helper, player);
        step(() -> {
            helper.assertTrue(ArenaBat.give(player), "batte refusée");
            helper.assertFalse(ArenaBat.setAside(player).isEmpty(), "rien mis de côté : le test ne prouverait rien");

            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            final ListTag after = player.getInventory().save(new ListTag());
            helper.assertTrue(before.equals(after), "inventaire de survie différent :\n" + before + "\n" + after);
            helper.assertTrue(bats(player) == 0, "batte sortie de l'arène");
            helper.assertFalse(ArenaBat.carries(player), "batte encore portée dehors");
            helper.assertFalse(player.hasEffect(MobEffects.GLOWING), "brille encore dehors");
        }, player);
        helper.runAfterDelay(3, () -> step(() -> {
            helper.assertTrue(bats(player) == 0, "batte revenue dehors");
            helper.assertFalse(batOnTheGround(player), "batte par terre à la sortie");
            helper.assertTrue(before.equals(player.getInventory().save(new ListTag())), "inventaire changé après la sortie");
            leave(player);
            helper.succeed();
        }, player));
    }

    /** Ticks after a blow by which the throw is done: the freeze frame and a margin. */
    private static final class BatKnockbackTicks
    {
        static final int AFTER = fr.kodistan.interregne.arena.BatKnockback.FREEZE_TICKS + 3;
    }
}
