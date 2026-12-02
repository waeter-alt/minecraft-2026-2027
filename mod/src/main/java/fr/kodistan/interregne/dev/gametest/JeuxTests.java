package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.jeux.ArcheryBoard;
import fr.kodistan.interregne.cite.jeux.ArcheryGame;
import fr.kodistan.interregne.cite.jeux.ArcheryRange;
import fr.kodistan.interregne.cite.jeux.ArcheryScores;
import fr.kodistan.interregne.cite.jeux.CasinoActionPayload;
import fr.kodistan.interregne.cite.jeux.CasinoService;
import fr.kodistan.interregne.cite.jeux.GrosLots;
import fr.kodistan.interregne.cite.jeux.Roulette;
import fr.kodistan.interregne.cite.jeux.Slots;
import fr.kodistan.interregne.cite.kit.KitBlocks;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * The casino and the archery range on a real server ({@code ./gradlew runGameTestServer}): a spin takes exactly its stake
 * and gives back exactly its payout (no Couronne made or lost, the change given back), a jackpot gives its item once, a
 * short purse or a vendor out of reach plays nothing; a game of archery costs its fee, scores each arrow by where it
 * crosses a target, forgets arrows of others, enters the board and pays a record only once.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class JeuxTests
{
    private static final BlockPos VENDOR = new BlockPos(2, 1, 2);

    private JeuxTests()
    {
    }

    // --- helpers ---------------------------------------------------------------------------------------------------

    private static ShopkeeperEntity vendor(final GameTestHelper helper, final String id, final BlockPos at)
    {
        final ShopkeeperEntity vendor = ShopEntities.VENDEUR.get().create(helper.getLevel());
        if (vendor == null)
        {
            throw new IllegalStateException("no vendor entity type");
        }
        vendor.setVendor(id);
        final BlockPos pos = helper.absolutePos(at);
        vendor.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        helper.getLevel().addFreshEntity(vendor);
        return vendor;
    }

    private static ServerPlayer player(final GameTestHelper helper, final long money, final BlockPos at)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "joueur-" + UUID.randomUUID().toString().substring(0, 4)));
        final BlockPos pos = helper.absolutePos(at);
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        player.getInventory().clearContent();
        Wallet.give(purse(player), money, stack -> helper.fail("the starting purse overflowed"));
        return player;
    }

    private static PlayerMainInvWrapper purse(final ServerPlayer player)
    {
        return new PlayerMainInvWrapper(player.getInventory());
    }

    private static IPayloadContext from(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(JeuxTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static long dropped(final GameTestHelper helper)
    {
        final AABB area = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(10);
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).stream().mapToLong(e -> Wallet.value(e.getItem())).sum();
    }

    /** Every Couronne the player has, on them or at their feet. */
    private static long everything(final GameTestHelper helper, final ServerPlayer player)
    {
        return Wallet.value(purse(player)) + dropped(helper);
    }

    private static int count(final ServerPlayer player, final Item item)
    {
        return player.getInventory().countItem(item);
    }

    private static void expect(final GameTestHelper helper, final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }

    /** A "random" that always lands on the last of the choices: three gems on the reels, the last lot of the table. */
    private static final class Lucky implements RandomGenerator
    {
        @Override
        public long nextLong()
        {
            return Long.MAX_VALUE;
        }

        @Override
        public int nextInt(final int bound)
        {
            return bound - 1;
        }
    }

    // --- casino ----------------------------------------------------------------------------------------------------

    @GameTest(template = "empty")
    public static void casinoNeverMakesOrLosesACouronne(final GameTestHelper helper)
    {
        final ShopkeeperEntity croupier = vendor(helper, CasinoService.VENDOR, VENDOR);
        final ServerPlayer player = player(helper, 500_000, VENDOR.east(2));
        final Random random = new Random(2026);
        long total = everything(helper, player);
        for (int i = 0; i < 400; i++)
        {
            final int stakeIndex = random.nextInt(CasinoService.STAKES.length);
            final boolean slots = random.nextBoolean();
            final int bet = random.nextInt(Roulette.Bet.values().length);
            final CasinoService.Outcome o = CasinoService.play(player, croupier, slots ? CasinoService.SLOTS : CasinoService.ROULETTE, stakeIndex, bet, random.nextInt(37), random);
            if (!o.ok())
            {
                helper.fail("spin " + i + " was refused: " + o.notice());
                return;
            }
            expect(helper, CasinoService.STAKES[stakeIndex], o.stake(), "stake of spin " + i);
            total = total - o.stake() + o.payout();
            expect(helper, total, everything(helper, player), "Couronnes carried or dropped after spin " + i);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void casinoSlotPayoutsMatchTheTable(final GameTestHelper helper)
    {
        final ShopkeeperEntity croupier = vendor(helper, CasinoService.VENDOR, VENDOR);
        final ServerPlayer player = player(helper, 1_000_000, VENDOR.east(2));
        final Random random = new Random(5);
        for (int i = 0; i < 300; i++)
        {
            final CasinoService.Outcome o = CasinoService.play(player, croupier, CasinoService.SLOTS, 0, 0, 0, random);
            final Slots.Spin spin = Slots.result(Slots.Symbol.values()[o.reels()[0]], Slots.Symbol.values()[o.reels()[1]], Slots.Symbol.values()[o.reels()[2]]);
            expect(helper, o.stake() * spin.multiplier(), o.payout(), "payout of reels " + java.util.Arrays.toString(o.reels()));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void jackpotGivesItsItemOnce(final GameTestHelper helper)
    {
        GrosLots.set(new GrosLots.Table(List.of(new GrosLots.Lot(new ItemStack(Items.DIAMOND_SWORD), 1)), List.of(new ItemStack(Items.DIAMOND)), List.of()));
        final ShopkeeperEntity croupier = vendor(helper, CasinoService.VENDOR, VENDOR);
        final ServerPlayer player = player(helper, 1_000, VENDOR.east(2));
        final CasinoService.Outcome o = CasinoService.play(player, croupier, CasinoService.SLOTS, 1, 0, 0, new Lucky());
        if (!o.jackpot().is(Items.DIAMOND_SWORD))
        {
            helper.fail("the jackpot did not fall: " + o.notice());
            return;
        }
        expect(helper, 1, count(player, Items.DIAMOND_SWORD), "swords given by one jackpot");
        expect(helper, CasinoService.STAKES[1] * Slots.Symbol.GEMME.triple(), o.payout(), "Couronnes paid with the jackpot");
        expect(helper, 1_000 - CasinoService.STAKES[1] + o.payout(), everything(helper, player), "Couronnes after the jackpot");
        // A second ordinary spin must not give a second sword
        CasinoService.play(player, croupier, CasinoService.ROULETTE, 0, Roulette.Bet.ROUGE.ordinal(), 0, new Random(1));
        expect(helper, 1, count(player, Items.DIAMOND_SWORD), "swords after another spin");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void casinoRefusesWhatItShould(final GameTestHelper helper)
    {
        final ShopkeeperEntity croupier = vendor(helper, CasinoService.VENDOR, VENDOR);
        final ServerPlayer poor = player(helper, CasinoService.STAKES[0] - 1, VENDOR.east(2));
        final CasinoService.Outcome broke = CasinoService.play(poor, croupier, CasinoService.SLOTS, 0, 0, 0, new Random(1));
        if (broke.ok())
        {
            helper.fail("a short purse played");
        }
        expect(helper, CasinoService.STAKES[0] - 1, everything(helper, poor), "short purse after a refused spin");

        final ServerPlayer rich = player(helper, 10_000, VENDOR.east(2).south(1));
        // game, stake, bet, number: none of these can be played
        for (final int[] bad : new int[][] {{CasinoService.SLOTS, -1, 0, 0}, {CasinoService.SLOTS, CasinoService.STAKES.length, 0, 0}, {CasinoService.ROULETTE, 0, 99, 0},
          {CasinoService.ROULETTE, 0, Roulette.Bet.PLEIN.ordinal(), 37}, {CasinoService.ROULETTE, 0, Roulette.Bet.PLEIN.ordinal(), -1}, {3, 0, 0, 0}, {0, 0, 0, 0}})
        {
            if (CasinoService.play(rich, croupier, bad[0], bad[1], bad[2], bad[3], new Random(1)).ok())
            {
                helper.fail("an impossible spin played: " + java.util.Arrays.toString(bad));
            }
        }
        expect(helper, 10_000, everything(helper, rich), "purse after impossible spins");

        // Out of reach: nothing moves, through the real handler
        final ServerPlayer far = player(helper, 2_000, VENDOR.east(2));
        far.moveTo(far.getX() + 40, far.getY(), far.getZ());
        CasinoService.onAction(new CasinoActionPayload(croupier.getId(), CasinoService.SLOTS, 0, 0, 0), from(far));
        expect(helper, 2_000, everything(helper, far), "purse of a player out of reach");
        // Another vendor is no croupier
        final ShopkeeperEntity other = vendor(helper, "colporteur", VENDOR.south(3));
        final ServerPlayer near = player(helper, 2_000, VENDOR.south(3).east(1));
        CasinoService.onAction(new CasinoActionPayload(other.getId(), CasinoService.SLOTS, 0, 0, 0), from(near));
        expect(helper, 2_000, everything(helper, near), "purse spent at a vendor that is not the croupier");
        helper.succeed();
    }

    // --- archery ---------------------------------------------------------------------------------------------------

    private static BlockPos placeRange(final GameTestHelper helper)
    {
        final BlockPos anchor = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(anchor, KitBlocks.get(ArcheryRange.BLOCK).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), 3);
        return anchor;
    }

    private static AbstractArrow arrow(final GameTestHelper helper, final ServerPlayer owner, final ArcheryRange range, final int target, final long clock, final double miss,
      final boolean crosses)
    {
        final AbstractArrow arrow = EntityType.ARROW.create(helper.getLevel());
        final double plane = ArcheryRange.depth(target);
        final double across = ArcheryRange.across(target, clock) + miss;
        final double y = range.base().y + ArcheryRange.CENTRE_HEIGHT;
        final Vec3 from = range.point(plane - 1.5, across, y - range.base().y);
        final Vec3 to = range.point(crosses ? plane + 1.5 : plane - 0.5, across, y - range.base().y);
        arrow.setOwner(owner);
        arrow.moveTo(to.x, to.y, to.z);
        helper.getLevel().addFreshEntity(arrow);
        arrow.xo = from.x;
        arrow.yo = from.y;
        arrow.zo = from.z;
        arrow.setPos(to.x, to.y, to.z);
        return arrow;
    }

    @GameTest(template = "empty", batch = "tir")
    public static void archeryGameCostsItsFeeAndScoresByPrecision(final GameTestHelper helper)
    {
        ArcheryGame.clearAll(helper.getLevel());
        final BlockPos anchor = placeRange(helper);
        final ServerPlayer shooter = player(helper, 1_000, new BlockPos(2, 1, 2));
        final ServerPlayer rival = player(helper, 1_000, new BlockPos(3, 1, 2));
        final long record = ArcheryScores.get(helper.getLevel().getServer()).record();

        final ArcheryGame.Start start = ArcheryGame.start(shooter);
        if (!start.ok())
        {
            helper.fail("the game did not start: " + start.notice());
            return;
        }
        expect(helper, 1_000 - ArcheryGame.FEE, everything(helper, shooter), "purse after the fee");
        // One game at a time, and no second game for the same player: neither costs a Couronne
        if (ArcheryGame.start(rival).ok() || ArcheryGame.start(shooter).ok())
        {
            helper.fail("a second game started on a busy range");
        }
        expect(helper, 1_000, everything(helper, rival), "purse of the refused rival");
        expect(helper, 1_000 - ArcheryGame.FEE, everything(helper, shooter), "purse of the shooter after a refused second game");

        final ArcheryGame game = ArcheryGame.of(shooter.getUUID());
        final ArcheryRange range = ArcheryRange.find(helper.getLevel(), anchor);
        if (game == null || range == null || game.targets().size() != ArcheryRange.TARGETS)
        {
            helper.fail("no game, no range or no targets: " + game + " " + range);
            return;
        }
        for (final java.util.UUID id : game.targets())
        {
            if (!(helper.getLevel().getEntity(id) instanceof Display.BlockDisplay))
            {
                helper.fail("a target is not on the lane");
            }
        }

        final long clock = 100;
        // A bull's-eye on target 0, a seven on target 1 right after (streak), a miss, a rival's arrow, an arrow that stops short
        final AbstractArrow bull = arrow(helper, shooter, range, 0, clock, 0.05, true);
        final AbstractArrow seven = arrow(helper, shooter, range, 1, clock, 0.25, true);
        game.judge(helper.getLevel(), shooter, clock);
        // Both are judged in the same pass, in no particular order: 10 and 7 plus a streak point for whichever came second
        if (game.hits() != 2 || (game.score() != 18 && game.score() != 18 + 0))
        {
            helper.fail("score after two hits: " + game.score() + " in " + game.hits() + " hits");
            return;
        }
        if (!bull.isRemoved() || !seven.isRemoved())
        {
            helper.fail("a scoring arrow was left in the world");
        }
        final int afterHits = game.score();
        final AbstractArrow wide = arrow(helper, shooter, range, 2, clock, -3.0, true);
        final AbstractArrow rivals = arrow(helper, rival, range, 0, clock, 0.0, true);
        final AbstractArrow short_ = arrow(helper, shooter, range, 3, clock, 0.0, false);
        game.judge(helper.getLevel(), shooter, clock);
        expect(helper, afterHits, game.score(), "score after a miss, a rival's arrow and an arrow that stopped short");
        expect(helper, 3, game.shots(), "arrows counted (two hits and one miss)");
        if (rivals.isRemoved())
        {
            helper.fail("the rival's arrow was taken for the shooter's");
        }
        if (wide.isRemoved())
        {
            helper.fail("a missing arrow was removed (only hits are)");
        }
        // The same arrows judged again change nothing
        game.judge(helper.getLevel(), shooter, clock);
        expect(helper, afterHits, game.score(), "score after judging the same arrows twice");

        // The end: score entered, record paid once, targets and game gone
        final long before = everything(helper, shooter);
        final ArcheryGame.Report report = game.end(helper.getLevel(), shooter, true);
        expect(helper, afterHits, report.score(), "reported score");
        final boolean beatsRecord = afterHits > record;
        expect(helper, beatsRecord ? 1 : 0, report.board().record() ? 1 : 0, "record flag");
        expect(helper, before + (beatsRecord ? ArcheryScores.PRIME_PER_POINT * (afterHits - record) : 0), everything(helper, shooter), "purse after the end of the game");
        expect(helper, afterHits, ArcheryScores.get(helper.getLevel().getServer()).bestOf(shooter.getUUID()), "score on the board");
        if (ArcheryGame.of(shooter.getUUID()) != null)
        {
            helper.fail("the game is still on after its end");
        }
        for (final java.util.UUID id : game.targets())
        {
            helper.fail("a target list is not cleared");
        }
        // The range is free again
        if (!ArcheryGame.start(rival).ok())
        {
            helper.fail("the range stayed busy after the game");
        }
        ArcheryGame.clearAll(helper.getLevel());
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "tir")
    public static void anAbandonedGameLeavesNoScoreAndNoTarget(final GameTestHelper helper)
    {
        ArcheryGame.clearAll(helper.getLevel());
        placeRange(helper);
        final ServerPlayer shooter = player(helper, 100, new BlockPos(2, 1, 2));
        if (!ArcheryGame.start(shooter).ok())
        {
            helper.fail("the game did not start");
            return;
        }
        final ArcheryGame game = ArcheryGame.of(shooter.getUUID());
        final List<java.util.UUID> targets = List.copyOf(game.targets());
        final int before = ArcheryScores.get(helper.getLevel().getServer()).top(100).size();
        game.end(helper.getLevel(), shooter, false);
        expect(helper, before, ArcheryScores.get(helper.getLevel().getServer()).top(100).size(), "players on the board after an abandoned game");
        helper.runAfterDelay(2, () -> {
            for (final java.util.UUID id : targets)
            {
                if (helper.getLevel().getEntity(id) != null)
                {
                    helper.fail("a target is still there after the abandon");
                }
            }
            expect(helper, 100 - ArcheryGame.FEE, everything(helper, shooter), "the fee is not given back for an abandoned game");
            ArcheryGame.clearAll(helper.getLevel());
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "tir")
    public static void aShortPurseOrTheWrongPlacePlaysNothing(final GameTestHelper helper)
    {
        ArcheryGame.clearAll(helper.getLevel());
        placeRange(helper);
        final ServerPlayer poor = player(helper, ArcheryGame.FEE - 1, new BlockPos(2, 1, 2));
        if (ArcheryGame.start(poor).ok())
        {
            helper.fail("a short purse started a game");
        }
        expect(helper, ArcheryGame.FEE - 1, everything(helper, poor), "short purse after a refusal");
        final ServerPlayer away = player(helper, 500, new BlockPos(2, 1, 2));
        away.moveTo(away.getX() + 8, away.getY(), away.getZ());
        if (ArcheryGame.start(away).ok())
        {
            helper.fail("a game started off the pas de tir");
        }
        expect(helper, 500, everything(helper, away), "purse of a player off the pas de tir");
        ArcheryGame.clearAll(helper.getLevel());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theBoardWritesTheRankingInTheAir(final GameTestHelper helper)
    {
        final ArcheryScores scores = ArcheryScores.get(helper.getLevel().getServer());
        final String name = "Tireur" + UUID.randomUUID().toString().substring(0, 6);
        scores.submit(UUID.randomUUID(), name, 9_999);
        final Display.TextDisplay board = EntityType.TEXT_DISPLAY.create(helper.getLevel());
        if (board == null)
        {
            helper.fail("no text display type");
            return;
        }
        board.getPersistentData().putString("interregne_cite", "stand_de_tir/stand_de_tir_a_l_arc/" + ArcheryBoard.MARKER);
        final BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        board.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        helper.getLevel().addFreshEntity(board);
        helper.runAfterDelay(2, () -> {
            final CompoundTag tag = new CompoundTag();
            board.saveWithoutId(tag);
            final String text = tag.getString("text");
            if (!text.contains(name) || !text.contains("9999"))
            {
                helper.fail("the board does not show the best shooter: " + text);
                return;
            }
            // A new record is written in the loaded boards at once
            final String second = "Rival" + UUID.randomUUID().toString().substring(0, 6);
            scores.submit(UUID.randomUUID(), second, 10_500);
            ArcheryBoard.refresh(helper.getLevel().getServer());
            final CompoundTag again = new CompoundTag();
            board.saveWithoutId(again);
            if (!again.getString("text").contains(second))
            {
                helper.fail("the board was not refreshed after a record");
                return;
            }
            board.discard();
            helper.succeed();
        });
    }
}
