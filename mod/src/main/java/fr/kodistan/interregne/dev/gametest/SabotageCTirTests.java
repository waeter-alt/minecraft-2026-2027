package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.jeux.ArcheryGame;
import fr.kodistan.interregne.cite.jeux.ArcheryRange;
import fr.kodistan.interregne.cite.jeux.TirKit;
import fr.kodistan.interregne.cite.kit.KitBlocks;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;

import java.util.List;
import java.util.UUID;

/**
 * Sabotage, lot C (pretest-complet): the archery range at the worst moment. The lent arrows shot from the player's own
 * bow (SAB-C02: they were not judged, so not taken back, and could be picked up for good), a change of dimension during a
 * game, two shooters on the same lane in the same tick and a tick apart, a log-out then a log-in under the same UUID.
 * Each time the Couronnes are counted (the fee is taken once per game started, never for a refused one), no lent item is
 * left, the player's own items are whole, and a new game can start.
 * <p>
 * Real players in the player list (ArenaSessionTests.join): the range's own tick sees them, and they log out, change
 * dimension and log in as a client would.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SabotageCTirTests
{
    private SabotageCTirTests()
    {
    }

    private static ArcheryRange range(final GameTestHelper helper)
    {
        final BlockPos anchor = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(anchor, KitBlocks.get(ArcheryRange.BLOCK).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), 3);
        return new ArcheryRange(anchor, Direction.EAST);
    }

    private static ServerPlayer shooter(final GameTestHelper helper, final GameProfile profile, final long money, final ItemStack inHand)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, profile);
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 3));
        player.teleportTo(helper.getLevel(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.getInventory().items.set(0, inHand);
        Wallet.give(purse(player), money, stack -> {
            throw new IllegalStateException("la bourse de départ a débordé");
        });
        return player;
    }

    private static PlayerMainInvWrapper purse(final ServerPlayer player)
    {
        return new PlayerMainInvWrapper(player.getInventory());
    }

    /** The player's Couronnes, carried or at their feet (change dropped when the inventory is full). */
    private static long couronnes(final GameTestHelper helper, final ServerPlayer player)
    {
        final AABB around = player.getBoundingBox().inflate(6);
        return Wallet.value(purse(player)) + helper.getLevel().getEntitiesOfClass(ItemEntity.class, around).stream().mapToLong(e -> Wallet.value(e.getItem())).sum();
    }

    private static int lent(final ServerPlayer player)
    {
        int n = 0;
        for (final List<ItemStack> list : List.of(player.getInventory().items, player.getInventory().offhand, player.getInventory().armor))
        {
            for (final ItemStack stack : list)
            {
                n += TirKit.marked(stack) ? stack.getCount() : 0;
            }
        }
        return n + (TirKit.marked(player.containerMenu.getCarried()) ? 1 : 0);
    }

    private static int lentArrows(final ServerPlayer player)
    {
        int n = 0;
        for (final ItemStack stack : player.getInventory().items)
        {
            n += stack.is(Items.ARROW) && TirKit.marked(stack) ? stack.getCount() : 0;
        }
        return n;
    }

    private static ArcheryGame started(final ServerPlayer player, final ArcheryRange range)
    {
        final ArcheryGame.Start start = ArcheryGame.start(player, range);
        final ArcheryGame game = ArcheryGame.of(player.getUUID());
        if (!start.ok() || game == null)
        {
            throw new IllegalStateException("la partie n'a pas commencé : " + start.notice());
        }
        return game;
    }

    private static void expect(final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            throw new IllegalStateException(what + " : attendu " + expected + ", obtenu " + actual);
        }
    }

    private static void check(final boolean ok, final String what)
    {
        if (!ok)
        {
            throw new IllegalStateException(what);
        }
    }

    /** Ends what is left on, takes away what lies around the range, logs the players out. */
    private static void tidy(final GameTestHelper helper, final ServerPlayer... players)
    {
        for (final ServerPlayer player : players)
        {
            if (player == null)
            {
                continue;
            }
            final ArcheryGame game = ArcheryGame.of(player.getUUID());
            if (game != null)
            {
                game.end(helper.getLevel(), player, false);
            }
            if (player.server.getPlayerList().getPlayer(player.getUUID()) == player)
            {
                ArenaSessionTests.leave(player);
            }
        }
        final AABB around = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(40);
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, around).forEach(ItemEntity::discard);
        helper.getLevel().getEntitiesOfClass(AbstractArrow.class, around).forEach(AbstractArrow::discard);
    }

    /**
     * SAB-C02. During a game the player switches to their own bow: vanilla draws the first arrows it finds, the lent
     * ones. Their arrow is not the range's, so the game never judges nor takes it back, and it can be picked up: lent
     * arrows kept for good (64 for the 25 Couronnes of a game, the armourer sells them 90). The own bow must shoot the
     * player's own arrows, and the lent ones stay with the lent bow.
     */
    @GameTest(template = "empty", batch = "sabotage_c_tir_arc_perso", timeoutTicks = 100)
    public static void theOwnBowNeverShootsTheLentArrows(final GameTestHelper helper)
    {
        final ServerPlayer p = shooter(helper, ArenaSessionTests.profile(), 100, new ItemStack(Items.BOW));
        try
        {
            final int own = 30;
            p.getInventory().items.set(own, new ItemStack(Items.ARROW, 16));
            final ArcheryGame game = started(p, range(helper));
            ItemStack ownBow = ItemStack.EMPTY;
            for (final ItemStack stack : p.getInventory().items)
            {
                if (stack.is(Items.BOW) && !TirKit.marked(stack))
                {
                    ownBow = stack;
                }
            }
            check(!ownBow.isEmpty(), "l'arc du joueur a disparu au début de la partie");
            check(lentArrows(p) == TirKit.ARROWS, "flèches prêtées au départ : " + lentArrows(p));

            ownBow.getItem().releaseUsing(ownBow, helper.getLevel(), p, 0);
            final List<AbstractArrow> shot = helper.getLevel().getEntitiesOfClass(AbstractArrow.class, p.getBoundingBox().inflate(10), a -> a.getOwner() == p);
            check(shot.size() == 1, "l'arc du joueur n'a pas tiré une flèche : " + shot);
            final AbstractArrow arrow = shot.get(0);
            check(!(TirKit.marked(arrow.getPickupItemStackOrigin()) && arrow.pickup == AbstractArrow.Pickup.ALLOWED),
              "une flèche prêtée tirée par l'arc du joueur peut être ramassée : " + arrow.getPickupItemStackOrigin());
            expect(TirKit.ARROWS, lentArrows(p), "flèches prêtées après un tir de l'arc du joueur");
            expect(15, p.getInventory().items.get(own).getCount(), "flèches du joueur après un tir de son arc");

            game.end(helper.getLevel(), p, false);
            expect(0, lent(p), "objets prêtés restés après la partie");
            expect(100 - ArcheryGame.FEE, couronnes(helper, p), "couronnes après une partie");
            helper.succeed();
        }
        finally
        {
            tidy(helper, p);
        }
    }

    /**
     * A change of dimension during the game: no score, the kit taken back, the item in hand back in its slot, the lane
     * free, the fee kept (the game was played); back in the city, a new game starts and costs its fee once.
     */
    @GameTest(template = "empty", batch = "sabotage_c_tir_dimension", timeoutTicks = 100)
    public static void aDimensionChangeEndsTheGameCleanly(final GameTestHelper helper)
    {
        final ServerPlayer p = shooter(helper, ArenaSessionTests.profile(), 100, new ItemStack(Items.STICK, 3));
        try
        {
            final ArcheryRange range = range(helper);
            final ArcheryGame game = started(p, range);
            final List<UUID> targets = List.copyOf(game.targets());
            final ServerLevel nether = p.server.getLevel(Level.NETHER);
            check(nether != null, "pas de Nether sur le serveur de test");
            p.teleportTo(nether, 0.5, 70, 0.5, 0, 0);
            check(p.level() == nether, "le joueur n'a pas changé de dimension");
            check(ArcheryGame.of(p.getUUID()) == null && !ArcheryGame.busy(helper.getLevel(), range), "la partie a survécu au changement de dimension");
            expect(0, lent(p), "objets prêtés emportés dans le Nether");
            check(p.getInventory().items.get(0).is(Items.STICK) && p.getInventory().items.get(0).getCount() == 3, "bâtons pas rendus dans leur case : "
              + p.getInventory().items.get(0));
            expect(100 - ArcheryGame.FEE, Wallet.value(purse(p)), "couronnes après le changement de dimension");
            for (final UUID id : targets)
            {
                check(helper.getLevel().getEntity(id) == null, "une cible est restée debout");
            }

            final BlockPos back = helper.absolutePos(new BlockPos(2, 2, 3));
            p.teleportTo(helper.getLevel(), back.getX() + 0.5, back.getY(), back.getZ() + 0.5, 0, 0);
            final ArcheryGame again = started(p, range);
            expect(100 - 2 * ArcheryGame.FEE, couronnes(helper, p), "couronnes après une seconde partie");
            again.end(helper.getLevel(), p, false);
            expect(0, lent(p), "objets prêtés après la seconde partie");
            helper.succeed();
        }
        finally
        {
            tidy(helper, p);
        }
    }

    /**
     * Two shooters on one lane: in the same tick the second (and a second start of the first) is refused without a
     * Couronne taken nor an item lent; a tick later still refused; once the first gives up, the second plays and pays.
     */
    @GameTest(template = "empty", batch = "sabotage_c_tir_deux_tireurs", timeoutTicks = 100)
    public static void twoShootersOnOneLaneArePaidAndRefusedRight(final GameTestHelper helper)
    {
        final ServerPlayer a = shooter(helper, ArenaSessionTests.profile(), 100, ItemStack.EMPTY);
        final ServerPlayer b = shooter(helper, ArenaSessionTests.profile(), 100, new ItemStack(Items.STICK));
        final ArcheryRange range = range(helper);
        try
        {
            started(a, range);
            check(!ArcheryGame.start(a, range).ok(), "une seconde partie du même tireur a commencé");
            check(!ArcheryGame.start(b, range).ok(), "un second tireur est entré sur une piste occupée");
            expect(100 - ArcheryGame.FEE, couronnes(helper, a), "couronnes du premier tireur");
            expect(100, couronnes(helper, b), "couronnes du second tireur refusé");
            expect(0, lent(b), "objets prêtés au tireur refusé");
            check(b.getInventory().items.get(0).is(Items.STICK), "la main du tireur refusé a bougé");
        }
        catch (final RuntimeException e)
        {
            tidy(helper, a, b);
            throw e;
        }
        helper.runAfterDelay(1, () -> {
            try
            {
                check(!ArcheryGame.start(b, range).ok(), "un second tireur est entré un tick plus tard sur une piste occupée");
                expect(100, couronnes(helper, b), "couronnes du second tireur refusé un tick plus tard");
                ArcheryGame.quit(a);
                expect(0, lent(a), "objets prêtés restés au premier tireur");
                final ArcheryGame game = started(b, range);
                expect(100 - ArcheryGame.FEE, couronnes(helper, b), "couronnes du second tireur après sa partie");
                game.end(helper.getLevel(), b, false);
                expect(0, lent(b), "objets prêtés restés au second tireur");
                check(b.getInventory().items.get(0).is(Items.STICK), "bâton du second tireur pas rendu");
                expect(100 - ArcheryGame.FEE, couronnes(helper, a), "couronnes du premier tireur à la fin");
                helper.succeed();
            }
            finally
            {
                tidy(helper, a, b);
            }
        });
    }

    /**
     * A log-out during a game, then a log-in under the same UUID: no lent item in the player's file, the item in hand
     * back, the fee taken once, the lane free; the player can play again.
     */
    @GameTest(template = "empty", batch = "sabotage_c_tir_reconnexion", timeoutTicks = 100)
    public static void aLogoutThenALoginLeavesNothingLentAndCanPlayAgain(final GameTestHelper helper)
    {
        final GameProfile profile = ArenaSessionTests.profile();
        final ServerPlayer p = shooter(helper, profile, 100, new ItemStack(Items.STICK, 2));
        final ArcheryRange range = range(helper);
        ServerPlayer back = null;
        try
        {
            started(p, range);
            ArenaSessionTests.leave(p);
            check(ArcheryGame.of(profile.getId()) == null && !ArcheryGame.busy(helper.getLevel(), range), "la partie a survécu à la déconnexion");
            back = ArenaSessionTests.join(helper, profile);
            expect(0, lent(back), "objets prêtés retrouvés à la reconnexion");
            expect(2, back.getInventory().countItem(Items.STICK), "bâtons à la reconnexion");
            expect(100 - ArcheryGame.FEE, couronnes(helper, back), "couronnes à la reconnexion");
            final BlockPos at = helper.absolutePos(new BlockPos(2, 2, 3));
            back.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            final ArcheryGame game = started(back, range);
            expect(100 - 2 * ArcheryGame.FEE, couronnes(helper, back), "couronnes après une nouvelle partie");
            game.end(helper.getLevel(), back, false);
            expect(0, lent(back), "objets prêtés après la nouvelle partie");
            helper.succeed();
        }
        finally
        {
            tidy(helper, p, back);
        }
    }
}
