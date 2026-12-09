package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.ShapeFix;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.jeux.CasinoImperial;
import fr.kodistan.interregne.cite.jeux.ChangeurBehaviour;
import fr.kodistan.interregne.cite.jeux.Jetons;
import fr.kodistan.interregne.cite.services.Appraisal;
import fr.kodistan.interregne.cite.jeux.Tables;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopCatalogs;
import fr.kodistan.interregne.cite.shop.ShopService;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import fr.kodistan.interregne.cite.jeux.ArcheryBoard;
import fr.kodistan.interregne.cite.jeux.ArcheryGame;
import fr.kodistan.interregne.cite.jeux.ArcheryRange;
import fr.kodistan.interregne.cite.jeux.ArcheryScores;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * The casino and the archery range on a real server ({@code ./gradlew runGameTestServer}): Kirri's Casino's games stand whole
 * where the building asked for them, the changer exchanges tokens for Couronnes at par (no Couronne made or lost) and refuses a
 * short purse, the Empire refuses tokens and backpacks;
 * a game of archery costs its fee, scores each arrow by where it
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

    // --- casino ----------------------------------------------------------------------------------------------------

    /**
     * The casino drawn in memory, copied into the real world, its markers brought to life: every game of Kirri's Casino stands
     * where it was asked, turned the right way, with all the parts its block builds on its own (the upper half of a machine, the
     * seats and back of a table, the three rows of the wheel).
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void casinoGamesStandWithAllTheirParts(final GameTestHelper helper)
    {
        final BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        final CasinoImperial casino = new CasinoImperial();
        final CiteStructure.Sample sample = casino.samples().get(0);
        final MemoryCanvas canvas = new MemoryCanvas();
        casino.build(Site.flat(canvas, sample.width(), sample.depth(), origin.getY(), sample.seed(), "essai/" + sample.name()));
        ShapeFix.apply(canvas);
        final int ox = origin.getX();
        final int oz = origin.getZ() + 8;
        canvas.forEach((x, y, z, state) -> helper.getLevel().setBlock(new BlockPos(ox + x, y, oz + z), state, 2));
        final CiteSpawns spawns = CiteSpawns.get(helper.getLevel().getServer());
        int games = 0;
        for (final Marker m : canvas.markers())
        {
            final BlockPos at = new BlockPos(ox + m.x(), m.y(), oz + m.z());
            final Object made = spawns.apply(helper.getLevel(), m, at);
            if (m.kind() != Marker.Kind.COMPTOIR || !m.id().startsWith("kirriscasino:"))
            {
                continue;
            }
            if (made == null)
            {
                helper.fail(m.id() + " is not registered: is Kirri's Casino installed (./gradlew syncEnv)?");
                return;
            }
            final Tables game = Arrays.stream(Tables.values()).filter(t -> t.id().equals(m.id())).findFirst().orElseThrow();
            final Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(m.id()));
            for (final int[] cell : game.footprint(m.facing()))
            {
                final BlockState state = helper.getLevel().getBlockState(at.offset(cell[0], cell[1], cell[2]));
                if (!state.is(block))
                {
                    helper.fail(m.id() + " at " + at + ": no " + block.getDescriptionId() + " at offset " + Arrays.toString(cell) + ", found " + state);
                    return;
                }
            }
            if (helper.getLevel().getBlockState(at).getValue(BlockStateProperties.HORIZONTAL_FACING) != m.facing())
            {
                helper.fail(m.id() + " at " + at + " does not face " + m.facing());
                return;
            }
            games++;
        }
        if (games < 20)
        {
            helper.fail("expected the casino's twenty games or more, got " + games);
            return;
        }
        helper.succeed();
    }

    private static ShopCatalog.Offer pile(final ShopCatalog catalog, final int quantity)
    {
        return catalog.offers().stream().filter(o -> o.item().getCount() == quantity).findFirst().orElseThrow();
    }

    /**
     * The changer sells tokens for Couronnes at par and buys them back one by one: 10 Couronnes become 10 tokens, which become
     * 10 Couronnes again. Couronnes are counted by worth (Wallet.value), never as coins: the change may come back in one bigger
     * coin. Tokens are not money: the Wallet never counts them.
     */
    @GameTest(template = "empty")
    public static void dixCouronnesDixJetonsDixCouronnes(final GameTestHelper helper)
    {
        final ShopkeeperEntity croupier = vendor(helper, ChangeurBehaviour.VENDOR, VENDOR);
        final ShopCatalog catalog = ShopCatalogs.get(ChangeurBehaviour.VENDOR);
        if (catalog == null)
        {
            helper.fail("the changer has no catalogue");
            return;
        }
        final ServerPlayer player = player(helper, 10, new BlockPos(2, 1, 3));
        expect(helper, 10, Wallet.value(purse(player)), "Couronnes before");

        final ShopService.Result bought = ShopService.buy(player, croupier, pile(catalog, 10).index());
        if (!bought.ok())
        {
            helper.fail("buying 10 tokens: " + bought.notice());
            return;
        }
        expect(helper, 0, Wallet.value(purse(player)), "Couronnes once the 10 tokens are bought");
        expect(helper, 10, count(player, Jetons.JETON.get()), "tokens bought");
        expect(helper, 0, Wallet.value(new ItemStack(Jetons.JETON.get(), 10)), "worth of 10 tokens to the Wallet");

        final ShopCatalog.Offer back = catalog.buyback().stream()
          .filter(o -> o.item().is(Jetons.JETON.get()) && o.item().getCount() == 1).findFirst().orElse(null);
        if (back == null || back.price() != 1)
        {
            helper.fail("the changer has no buyback line « jeton x1 -> 1 »");
            return;
        }
        for (int i = 0; i < 10; i++)
        {
            final ShopService.Result sold = ShopService.sell(player, croupier, back.index());
            if (!sold.ok())
            {
                helper.fail("selling token " + (i + 1) + ": " + sold.notice());
                return;
            }
        }
        expect(helper, 10, Wallet.value(purse(player)), "Couronnes once the 10 tokens are sold back");
        expect(helper, 0, count(player, Jetons.JETON.get()), "tokens left");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theChangerRefusesWhatThePurseCannotPay(final GameTestHelper helper)
    {
        final ShopkeeperEntity croupier = vendor(helper, ChangeurBehaviour.VENDOR, VENDOR);
        final ShopCatalog catalog = ShopCatalogs.get(ChangeurBehaviour.VENDOR);
        final ServerPlayer poor = player(helper, 3, new BlockPos(2, 1, 3));
        if (ShopService.buy(poor, croupier, pile(catalog, 5).index()).ok())
        {
            helper.fail("a purse of 3 bought 5 tokens");
            return;
        }
        expect(helper, 3, everything(helper, poor), "short purse after a refusal");
        expect(helper, 0, count(poor, Jetons.JETON.get()), "tokens given to a short purse");
        helper.succeed();
    }

    /**
     * Tokens only go back to the changer: the Empire's buyback (Hôtel des Ventes) refuses them.
     */
    @GameTest(template = "empty")
    public static void theEmpireRefusesTokens(final GameTestHelper helper)
    {
        final ItemStack tokens = new ItemStack(Jetons.JETON.get(), 16);
        if (Appraisal.refusal(tokens) == null)
        {
            helper.fail("the Empire buys casino tokens");
            return;
        }
        expect(helper, 0, Appraisal.unit(tokens), "what the Empire pays for a token");
        helper.succeed();
    }

    /**
     * A Sophisticated Backpacks bag hides its contents from the appraisal: every item of the mod is refused. Without the mod on
     * the test server, the test has nothing to check and passes.
     */
    @GameTest(template = "empty")
    public static void theEmpireRefusesBackpacks(final GameTestHelper helper)
    {
        final List<Item> bags = BuiltInRegistries.ITEM.stream()
          .filter(item -> "sophisticatedbackpacks".equals(BuiltInRegistries.ITEM.getKey(item).getNamespace())).toList();
        for (final Item bag : bags)
        {
            final ItemStack stack = new ItemStack(bag);
            if (Appraisal.refusal(stack) == null || Appraisal.unit(stack) != 0)
            {
                helper.fail("the Empire buys " + BuiltInRegistries.ITEM.getKey(bag));
                return;
            }
        }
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
