package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaBat;
import fr.kodistan.interregne.arena.ArenaBounds;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaKO;
import fr.kodistan.interregne.arena.ArenaKillCredit;
import fr.kodistan.interregne.arena.ArenaMannequins;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.BatKnockback;
import fr.kodistan.interregne.arena.entity.ArenaMannequin;
import fr.kodistan.interregne.arena.item.ArenaBatItem;
import fr.kodistan.interregne.client.arena.parts.BatGauge;
import fr.kodistan.interregne.network.ArenaEventPayload;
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

import java.util.List;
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

    /** A bat put in the inventory by another feature (airdrop, chest) becomes a carried one. */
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

    // ---------------------------------------------------------------------------------------------------------------
    // Left click, charge, and out of the arena (demande de Duncan du 2026-12-12)

    /** Blocks put for a test, and put back as they were at its end: the arena is shared with the other batches. */
    private static final class Scaffold
    {
        private final ServerLevel level;
        private final Map<BlockPos, net.minecraft.world.level.block.state.BlockState> before = new java.util.LinkedHashMap<>();
        private final List<Long> forced = new java.util.ArrayList<>();

        Scaffold(final ServerLevel level)
        {
            this.level = level;
        }

        void set(final BlockPos pos, final net.minecraft.world.level.block.state.BlockState state)
        {
            before.putIfAbsent(pos.immutable(), level.getBlockState(pos));
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }

        /** A stone floor under {@code from} and south of it, {@code length} long and 5 wide, with 3 blocks of air on it. */
        void runway(final BlockPos from, final int length)
        {
            for (int dz = -2; dz <= length; dz++)
            {
                for (int dx = -2; dx <= 2; dx++)
                {
                    set(from.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                    for (int dy = 0; dy < 3; dy++)
                    {
                        set(from.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }

        /**
         * The chunks around {@code at} kept ticking their entities: a mock player does not always keep its own area
         * entity-ticking, and a dummy in a chunk that is not stays frozen mid-throw.
         */
        void keepTicking(final BlockPos at)
        {
            for (int dx = -2; dx <= 2; dx++)
            {
                for (int dz = -2; dz <= 2; dz++)
                {
                    final long chunk = net.minecraft.world.level.ChunkPos.asLong((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz);
                    if (level.setChunkForced(net.minecraft.world.level.ChunkPos.getX(chunk), net.minecraft.world.level.ChunkPos.getZ(chunk), true))
                    {
                        forced.add(chunk);
                    }
                }
            }
        }

        /** Air from {@code from}'s height up to {@code top}, over 5 wide and 20 long south of it: the way of a throw. */
        void sky(final BlockPos from, final int top)
        {
            for (int y = from.getY(); y <= top; y++)
            {
                for (int dz = -2; dz <= 20; dz++)
                {
                    for (int dx = -2; dx <= 2; dx++)
                    {
                        final BlockPos pos = new BlockPos(from.getX() + dx, y, from.getZ() + dz);
                        if (!level.getBlockState(pos).isAir())
                        {
                            set(pos, Blocks.AIR.defaultBlockState());
                        }
                    }
                }
            }
        }

        /**
         * Runs {@code then} once every chunk kept by {@link #keepTicking} ticks its entities, within 30 s of real time:
         * the GameTest server catches up a stall by running its ticks back to back, so a wait counted in ticks proves nothing.
         */
        void whenTicking(final GameTestHelper helper, final long deadline, final Runnable then, final Runnable cleanup, final ServerPlayer... players)
        {
            boolean all = true;
            for (final long chunk : forced)
            {
                all &= level.isPositionEntityTicking(new net.minecraft.world.level.ChunkPos(chunk).getMiddleBlockPosition(100));
            }
            if (all)
            {
                then.run();
                return;
            }
            if (System.nanoTime() > deadline)
            {
                cleanup.run();
                done(players);
                throw new net.minecraft.gametest.framework.GameTestAssertException("les chunks de la scène ne tiquent pas après 30 s");
            }
            helper.runAfterDelay(1, () -> whenTicking(helper, deadline, then, cleanup, players));
        }

        void restore()
        {
            before.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS));
            before.clear();
            forced.forEach(chunk -> level.setChunkForced(net.minecraft.world.level.ChunkPos.getX(chunk), net.minecraft.world.level.ChunkPos.getZ(chunk), false));
            forced.clear();
        }
    }

    /** The batter looks south and {@code pitch} (negative: up), the bat in hand. */
    private static void aim(final ServerPlayer batter, final float pitch)
    {
        batter.setYRot(0);
        batter.setXRot(pitch);
        batter.yRotO = 0;
        batter.xRotO = pitch;
        batter.setYHeadRot(0);
    }

    @GameTest(template = "empty", batch = BATCH + "_clic", timeoutTicks = 200)
    public static void aLeftClickPushesThePlayerBackAndKeepsTheBat(final GameTestHelper helper)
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
            final float health = victim.getHealth();
            batter.attack(victim);
            final Vec3 push = ArenaBat.tapped(victim.getUUID());
            helper.assertTrue(push != null, "le clic gauche ne repousse pas : " + state(batter, victim) + ", vie " + health + " -> " + victim.getHealth());
            helper.assertTrue(Math.abs(push.z - BatKnockback.TAP_SPEED) < 1e-6 && Math.abs(push.x) < 1e-6 && push.y >= BatKnockback.TAP_LIFT - 1e-6,
              "pas repoussé droit devant le frappeur : " + push);
            helper.assertTrue(victim.hurtMarked, "la poussée n'irait pas jusqu'au client de la victime");
            helper.assertTrue(ArenaBat.carries(batter), "le clic gauche a cassé la batte");
            helper.assertTrue(ArenaBat.launched(victim.getUUID()) == null, "un clic gauche éjecte comme un coup chargé");
            done(batter, victim);
            helper.succeed();
        }, batter, victim));
    }

    @GameTest(template = "empty", batch = BATCH + "_clic_mannequin", timeoutTicks = 300)
    public static void aLeftClickPushesTheDummyAboutThreeBlocks(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer batter = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        final ArenaMannequin[] dummy = new ArenaMannequin[1];
        final Vec3[] start = new Vec3[1];
        final Runnable cleanup = () -> {
            if (dummy[0] != null)
            {
                dummy[0].discard();
            }
            scaffold.restore();
        };
        final BlockPos[] at0 = new BlockPos[1];
        // The chunks forced ahead: a forced chunk ticks its entities only a few ticks later. Forced in the same tick as the
        // dummy appeared, the push measured 3.10 or 4.77 blocks from one run to the next (2026-12-12)
        helper.runAfterDelay(JOINED - 10, () -> {
            at0[0] = batter.blockPosition();
            scaffold.keepTicking(at0[0]);
        });
        helper.runAfterDelay(JOINED, () -> step(() -> {
            final BlockPos at = at0[0];
            helper.assertTrue(level.isPositionEntityTicking(at), "scène pas prête");
            scaffold.runway(at, 12);
            standAt(batter, level, at);
            aim(batter, 0);
            dummy[0] = ArenaMannequins.spawn(level, new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 2.5), 180);
            helper.assertTrue(dummy[0] != null, "mannequin refusé");
            ArenaBat.give(batter);
        }, cleanup, batter));
        helper.runAfterDelay(JOINED + 10, () -> step(() -> {
            start[0] = dummy[0].position();
            batter.attack(dummy[0]);
            helper.assertTrue(ArenaBat.tapped(dummy[0].getUUID()) != null, "le clic gauche ne touche pas le mannequin");
            // The push is the speed the click gives (3 blocks on flat ground); the distance below only checks it shows
            final Vec3 given = dummy[0].getDeltaMovement();
            helper.assertTrue(Math.abs(given.horizontalDistance() - BatKnockback.TAP_SPEED) < 1e-6 && given.z > 0,
              "le clic gauche ne donne pas sa vitesse : " + given);
        }, cleanup, batter));
        helper.runAfterDelay(JOINED + 60, () -> step(() -> {
            final Vec3 end = dummy[0].position();
            final double moved = end.subtract(start[0]).horizontalDistance();
            helper.assertTrue(dummy[0].isAlive(), "le mannequin est mort d'un clic gauche");
            helper.assertTrue(end.z > start[0].z && Math.abs(end.x - start[0].x) < 0.5, "pas repoussé droit devant : " + start[0] + " -> " + end);
            // No ceiling: the shared arena's other tests (a trap fired just before) can add to it, 4.77 seen once
            helper.assertTrue(moved >= 2.5, String.format(java.util.Locale.ROOT, "repoussé de %.2f blocs seulement", moved));
            helper.assertTrue(ArenaBat.carries(batter), "le clic gauche a cassé la batte");
            InterregneMod.LOGGER.info("GameTest batte : clic gauche, mannequin repoussé de {} blocs", String.format(java.util.Locale.ROOT, "%.2f", moved));
            cleanup.run();
            done(batter);
            helper.succeed();
        }, cleanup, batter));
    }

    @GameTest(template = "empty", batch = BATCH + "_charge", timeoutTicks = 200)
    public static void aTwitchDoesNothingAndAFullChargeIsAHomeRun(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer batter = fighter(helper, null);
        final ServerPlayer victim = fighter(helper, null);
        helper.runAfterDelay(JOINED, () -> step(() -> {
            // What the gauge shows over the charge: white, yellow from half, red (and shaking) once full after a second
            helper.assertTrue(BatGauge.color(BatKnockback.charge(4)) == BatGauge.WHITE, "jauge pas blanche au début de la charge");
            helper.assertTrue(BatGauge.color(BatKnockback.charge(14)) == BatGauge.YELLOW, "jauge pas jaune à mi-charge");
            helper.assertTrue(BatGauge.color(BatKnockback.charge(20)) == BatGauge.RED && BatGauge.shakes(BatKnockback.charge(20)),
              "jauge pas rouge et tremblante à pleine charge");
            helper.assertTrue(BatGauge.filled(BatKnockback.charge(4)) < BatGauge.filled(BatKnockback.charge(14)), "la jauge ne monte pas");

            faceOff(batter, victim, level);
            ArenaBat.give(batter);
            final ItemStack bat = batter.getMainHandItem();
            final ArenaBatItem item = (ArenaBatItem) bat.getItem();
            final int use = item.getUseDuration(bat, batter);
            final float health = victim.getHealth();
            // Released after one tick: a twitch of the hand
            item.releaseUsing(bat, level, batter, use - 1);
            helper.assertTrue(ArenaBat.carries(batter) && victim.getHealth() == health, "un clic sec a frappé");
            // Released after a second: full charge
            item.releaseUsing(batter.getMainHandItem(), level, batter, use - 20);
            helper.assertFalse(ArenaBat.carries(batter), "le coup chargé à fond n'a pas porté : " + state(batter, victim));
            helper.runAfterDelay(BatKnockbackTicks.AFTER, () -> step(() -> {
                final Vec3 speed = ArenaBat.launched(victim.getUUID());
                helper.assertTrue(speed != null && Math.abs(speed.length() - BatKnockback.MAX_SPEED) < 1e-6 && speed.z > 0,
                  "un coup chargé à fond n'éjecte pas à pleine puissance : " + speed);
                done(batter, victim);
                helper.succeed();
            }, batter, victim));
        }, batter, victim));
    }

    @GameTest(template = "empty", batch = BATCH + "_ejection", timeoutTicks = 300)
    public static void aFullChargeAimedUpThrowsThePlayerOutOfTheArenaWhichKills(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer batter = fighter(helper, null);
        final ServerPlayer victim = fighter(helper, null);
        final int[] knockOuts = new int[1];
        helper.runAfterDelay(JOINED, () -> step(() -> {
            faceOff(batter, victim, level);
            aim(batter, -45);
            ArenaBat.give(batter);
            helper.assertTrue(ArenaBat.swing(batter, 1), "le coup de batte ne porte pas : " + state(batter, victim));
            helper.runAfterDelay(BatKnockbackTicks.AFTER, () -> step(() -> {
                final Vec3 speed = ArenaBat.launched(victim.getUUID());
                helper.assertTrue(speed != null && speed.y > 4 && Math.abs(speed.y - speed.z) < 1e-6,
                  "visé à 45° vers le haut, pas éjecté à 45° : " + speed);
                // A mock player's client never flies: the server puts it where the throw goes, over the arena's top
                knockOuts[0] = ArenaKO.playedForTest();
                victim.teleportTo(victim.getX(), arena.box().maxY() + 1 + ArenaBounds.MARGIN + 3, victim.getZ() + 8);
                helper.runAfterDelay(2, () -> step(() -> {
                    final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(victim.getUUID());
                    helper.assertTrue(kill != null && ArenaDeath.isDead(victim), "pas mort hors de l'arène, au-dessus");
                    helper.assertTrue(Objects.equals(kill.killer(), batter.getUUID()), "éjection créditée à " + kill.killer() + " au lieu du frappeur");
                    helper.assertTrue(ArenaKO.playedForTest() == knockOuts[0] + 1, "pas d'explosion de mort à la sortie de l'arène");
                    done(batter, victim);
                    helper.succeed();
                }, batter, victim));
            }, batter, victim));
        }, batter, victim));
    }

    @GameTest(template = "empty", batch = BATCH + "_ejection_mannequin", timeoutTicks = 300)
    public static void aFullChargeAimedUpThrowsTheDummyOutOfTheArenaAndKillsIt(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        fr.kodistan.interregne.arena.ArenaScoring.reset();
        fr.kodistan.interregne.arena.ArenaScoring.newOpening();
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer batter = fighter(helper, null);
        final Scaffold scaffold = new Scaffold(level);
        final List<ArenaEventPayload> events = new java.util.concurrent.CopyOnWriteArrayList<>();
        fr.kodistan.interregne.arena.ArenaScoring.eventSinkForTest((l, event) -> events.add(event));
        final ArenaMannequin[] dummy = new ArenaMannequin[1];
        final int[] knockOuts = new int[1];
        final int[] kills = new int[1];
        final Runnable cleanup = () -> {
            fr.kodistan.interregne.arena.ArenaScoring.eventSinkForTest(null);
            if (dummy[0] != null && !dummy[0].isRemoved())
            {
                dummy[0].discard();
            }
            scaffold.restore();
        };
        // The scene's chunks forced ahead and awaited, then the dummy waited for until the level finds it: swung at a fixed
        // 5 ticks after a spawn in a chunk forced the same tick, the bat now and then found no dummy (2026-12-22)
        final BlockPos[] at = new BlockPos[1];
        helper.runAfterDelay(JOINED - 10, () -> {
            at[0] = new BlockPos(batter.getBlockX(), arena.box().maxY() - 6, batter.getBlockZ());
            scaffold.keepTicking(at[0]);
        });
        helper.runAfterDelay(JOINED, () -> scaffold.whenTicking(helper, System.nanoTime() + 30_000_000_000L, () -> step(() -> {
            // High in the box, under nothing: the throw must meet no roof on its way out by the top
            scaffold.runway(at[0], 3);
            scaffold.sky(at[0], arena.box().maxY() + 4);
            standAt(batter, level, at[0]);
            aim(batter, -45);
            dummy[0] = ArenaMannequins.spawn(level, new Vec3(at[0].getX() + 0.5, at[0].getY(), at[0].getZ() + 2.5), 180);
            helper.assertTrue(dummy[0] != null && dummy[0].arena() != null, "mannequin refusé ou hors de l'arène");
            ArenaBat.give(batter);
            helper.runAfterDelay(5, () -> whenSeen(helper, level, dummy[0], System.nanoTime() + 30_000_000_000L,
              () -> swingUpAndWatch(helper, arena, batter, dummy, events, knockOuts, kills, cleanup), cleanup, batter));
        }, cleanup, batter), cleanup, batter));
    }

    /** Runs {@code then} once the level's lookups find {@code entity}, the way the bat looks for what it hits. */
    private static void whenSeen(final GameTestHelper helper, final ServerLevel level, final net.minecraft.world.entity.Entity entity, final long deadline,
      final Runnable then, final Runnable cleanup, final ServerPlayer... players)
    {
        if (level.getEntities((net.minecraft.world.entity.Entity) null, entity.getBoundingBox().inflate(1), e -> e == entity).contains(entity))
        {
            then.run();
            return;
        }
        if (System.nanoTime() > deadline)
        {
            cleanup.run();
            done(players);
            throw new net.minecraft.gametest.framework.GameTestAssertException("le niveau ne voit pas " + entity + " après 30 s");
        }
        helper.runAfterDelay(1, () -> whenSeen(helper, level, entity, deadline, then, cleanup, players));
    }

    private static void swingUpAndWatch(final GameTestHelper helper, final ArenaDefinition arena, final ServerPlayer batter, final ArenaMannequin[] dummy,
      final List<ArenaEventPayload> events, final int[] knockOuts, final int[] kills, final Runnable cleanup)
    {
        step(() -> {
            knockOuts[0] = ArenaKO.playedForTest();
            kills[0] = fr.kodistan.interregne.arena.ArenaScoring.stats(batter).kills();
            helper.assertTrue(ArenaBat.swing(batter, 1), "le coup de batte ne touche pas le mannequin");
        }, cleanup, batter);
        helper.runAfterDelay(BatKnockbackTicks.AFTER + 40, () -> step(() -> {
            final Vec3 speed = ArenaBat.launched(dummy[0].getUUID());
            helper.assertTrue(speed != null && speed.y > 4, "mannequin pas éjecté vers le haut : " + speed);
            helper.assertTrue(dummy[0].isRemoved(), "le mannequin éjecté n'est pas mort, il est en " + dummy[0].position() + " (haut de l'arène : "
              + arena.box().maxY() + ")");
            helper.assertTrue(ArenaKO.playedForTest() == knockOuts[0] + 1, "pas d'explosion de mort à la sortie de l'arène");
            final ArenaEventPayload kill = events.stream().filter(e -> e.kind() == ArenaEventPayload.Kind.KILL).findFirst().orElse(null);
            helper.assertTrue(kill != null && kill.hasKiller() && kill.killer().equals(batter.getUUID()), "kill pas crédité au frappeur : " + events);
            helper.assertTrue(ArenaMannequin.NAME.equals(kill.victimName()), "nom de la victime dans le fil : " + kill.victimName());
            helper.assertTrue(fr.kodistan.interregne.arena.ArenaScoring.stats(batter).kills() == kills[0] + 1, "le score du frappeur n'a pas bougé");
            cleanup.run();
            done(batter);
            helper.succeed();
        }, cleanup, batter));
    }

    @GameTest(template = "empty", batch = BATCH + "_limites", timeoutTicks = 200)
    public static void leavingTheBoxBySidesOrTopKillsButNotStayingInIt(final GameTestHelper helper)
    {
        final ArenaDefinition arena = openPlain(helper);
        final ServerPlayer player = fighter(helper, null);
        helper.runAfterDelay(JOINED, () -> step(() -> {
            // On the edge, in the margin, and at the very top of the box: alive
            player.teleportTo(arena.box().maxX() + 1 + ArenaBounds.MARGIN - 0.5, player.getY(), player.getZ());
        }, player));
        helper.runAfterDelay(JOINED + 3, () -> step(() -> {
            helper.assertFalse(ArenaDeath.isDead(player), "mort dans la marge du bord de l'arène");
            player.teleportTo(0.5, arena.box().maxY(), 0.5);
        }, player));
        helper.runAfterDelay(JOINED + 6, () -> step(() -> {
            helper.assertFalse(ArenaDeath.isDead(player), "mort en haut de la boîte, encore dedans");
            player.teleportTo(arena.box().minX() - ArenaBounds.MARGIN - 2, arena.box().maxY() - 5, 0.5);
        }, player));
        helper.runAfterDelay(JOINED + 9, () -> step(() -> {
            helper.assertTrue(ArenaDeath.isDead(player), "pas mort sorti par le côté de l'arène");
            done(player);
            helper.succeed();
        }, player));
    }

    /** A step with its own cleanup before the players are taken out on a failure. */
    private static void step(final Runnable body, final Runnable cleanup, final ServerPlayer... players)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            cleanup.run();
            done(players);
            throw e;
        }
    }

    /** Ticks after a blow by which the throw is done: the freeze frame and a margin. */
    private static final class BatKnockbackTicks
    {
        static final int AFTER = fr.kodistan.interregne.arena.BatKnockback.FREEZE_TICKS + 3;
    }
}
