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
import net.minecraft.world.level.block.Blocks;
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
import io.netty.channel.embedded.EmbeddedChannel;
import fr.kodistan.interregne.cite.jeux.StandDeTir;
import fr.kodistan.interregne.cite.jeux.TirKit;
import net.minecraft.world.level.LightLayer;
import fr.kodistan.interregne.music.MiniJeuMusique;
import fr.kodistan.interregne.music.MusiqueDurees;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.jetbrains.annotations.Nullable;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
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
 * a game of archery (lot "tir") costs its fee, lends a bow and takes it back, holds the shooter on the pas de tir, scores each
 * arrow of the lent bow by the colour of the target it hits, enters the board and pays a record once, and ends cleanly on a
 * death or a log-out.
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
        // Built 60 blocks up: the casino is far wider than its 5-block template and, at ground level, spilled into the
        // neighbouring tests (FouleTests found walls in its street once more tests shared the batch)
        casino.build(Site.flat(canvas, sample.width(), sample.depth(), origin.getY() + 60, sample.seed(), "essai/" + sample.name()));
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

    /*
     * The lot "tir" (cite-retouches-1). Each test runs whole in one call, its clock given to ArcheryGame.tick and judge, and
     * ends its own game: the tests of the batch never see each other's game. The shooter is a real ServerPlayer on a muted
     * connection (as in PnjEditeurTests): GameTestHelper.makeMockServerPlayerInLevel logs a player in to whom other mods then
     * send payloads its fake connection never negotiated, which stops the test server; a FakePlayer does not teleport, tick
     * or die.
     */

    private static ServerPlayer shooter(final GameTestHelper helper, final long money, final ItemStack inHand)
    {
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "tireur-" + UUID.randomUUID().toString().substring(0, 4)), false);
        final ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(helper.getLevel().getServer(), connection, player, cookie)
        {
            @Override
            public void send(final Packet<?> packet, @Nullable final PacketSendListener listener)
            {
                // Mute: nothing reaches a client that does not exist
            }
        };
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.getInventory().items.set(0, inHand);
        Wallet.give(purse(player), money, stack -> helper.fail("the starting purse overflowed"));
        return player;
    }

    private static ArcheryRange range(final GameTestHelper helper)
    {
        final BlockPos anchor = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlock(anchor, KitBlocks.get(ArcheryRange.BLOCK).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), 3);
        return new ArcheryRange(anchor, Direction.EAST);
    }

    private static ArcheryGame started(final GameTestHelper helper, final ServerPlayer shooter, final ArcheryRange range)
    {
        final ArcheryGame.Start start = ArcheryGame.start(shooter, range);
        final ArcheryGame game = ArcheryGame.of(shooter.getUUID());
        if (!start.ok() || game == null)
        {
            throw new GameTestAssertException("the game did not start: " + start.notice());
        }
        return game;
    }

    /** Ends what the test left on, and takes away what lies around its range. */
    private static void tidy(final GameTestHelper helper, final ServerPlayer shooter)
    {
        final ArcheryGame game = ArcheryGame.of(shooter.getUUID());
        if (game != null)
        {
            game.end(helper.getLevel(), shooter, false);
        }
        final AABB around = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(30);
        for (final ItemEntity item : helper.getLevel().getEntitiesOfClass(ItemEntity.class, around))
        {
            item.discard();
        }
        for (final AbstractArrow arrow : helper.getLevel().getEntitiesOfClass(AbstractArrow.class, around))
        {
            arrow.discard();
        }
    }

    private static int lent(final ServerPlayer player)
    {
        int n = 0;
        for (final List<ItemStack> list : List.of(player.getInventory().items, player.getInventory().offhand, player.getInventory().armor))
        {
            for (final ItemStack stack : list)
            {
                n += TirKit.marked(stack) ? 1 : 0;
            }
        }
        return n + (TirKit.marked(player.containerMenu.getCarried()) ? 1 : 0);
    }

    /** An arrow from the given weapon whose last tick took it from {@code from} to {@code to}. */
    private static AbstractArrow arrow(final GameTestHelper helper, final ServerPlayer shooter, final ItemStack weapon, final Vec3 from, final Vec3 to)
    {
        final Arrow arrow = new Arrow(helper.getLevel(), shooter, TirKit.arrows().copyWithCount(1), weapon);
        arrow.moveTo(to.x, to.y, to.z);
        helper.getLevel().addFreshEntity(arrow);
        step(arrow, from, to);
        return arrow;
    }

    private static void step(final AbstractArrow arrow, final Vec3 from, final Vec3 to)
    {
        arrow.setPos(to.x, to.y, to.z);
        arrow.xo = from.x;
        arrow.yo = from.y;
        arrow.zo = from.z;
    }

    /** An arrow of the lent bow crossing the plane of target {@code i} through its centre at {@code clock}, and no other plane. */
    private static AbstractArrow through(final GameTestHelper helper, final ServerPlayer shooter, final ArcheryGame game, final int i, final long clock, final ItemStack weapon)
    {
        final ArcheryRange range = game.range();
        final int depth = ArcheryRange.TARGETS[i].depth();
        final double across = game.state(i, clock).across();
        return arrow(helper, shooter, weapon, range.point(depth - 0.4, across, ArcheryRange.CENTRE_HEIGHT), range.point(depth + 0.4, across, ArcheryRange.CENTRE_HEIGHT));
    }

    /**
     * Runs {@code body} once the range's lane (out to the last plane, 17 blocks east of the test) ticks its entities: an arrow
     * spawned in a neighbouring chunk not shown yet escapes the judge's lookup, and its hit was lost now and then
     * (2026-12-23: « score before the end: expected 18, got 7 »). In play the shooter stands there and keeps it loaded.
     */
    private static void onTickingLane(final GameTestHelper helper, final Runnable body)
    {
        ArenaPickupTests.whenAreaTicking(helper, helper.getLevel(), helper.absolutePos(new BlockPos(2 + ArcheryRange.LAST_PLANE / 2 + 1, 1, 2)), release -> {
            try
            {
                body.run();
            }
            finally
            {
                release.run();
            }
        });
    }

    /** The first clock at which all these targets stand for {@code ticks} ticks in a row. */
    private static long standing(final ArcheryGame game, final int ticks, final int... targets)
    {
        for (long clock = 0; clock < ArcheryGame.duree() - ticks; clock++)
        {
            boolean all = true;
            for (int k = 0; k < ticks && all; k++)
            {
                for (final int i : targets)
                {
                    all &= game.state(i, clock + k).up();
                }
            }
            if (all)
            {
                return clock;
            }
        }
        throw new GameTestAssertException("no moment where targets " + Arrays.toString(targets) + " all stand");
    }

    private static void check(final boolean ok, final String what)
    {
        if (!ok)
        {
            throw new GameTestAssertException(what);
        }
    }

    /**
     * The fee is paid, the bow is in the selected slot and 64 arrows in another (both lent), the item that was in hand moved
     * out of the way, the shooter stands on the pas de tir; a second game is refused without a Couronne taken.
     */
    @GameTest(template = "empty", batch = "tir")
    public static void tirPayeEtArcDonne(final GameTestHelper helper)
    {
        final ServerPlayer p = shooter(helper, 1_000, new ItemStack(Items.STICK, 3));
        try
        {
            final ArcheryRange range = range(helper);
            final ArcheryGame game = started(helper, p, range);
            expect(helper, 1_000 - ArcheryGame.FEE, everything(helper, p), "purse after the fee");
            final ItemStack held = p.getInventory().items.get(0);
            check(held.is(Items.BOW) && TirKit.marked(held) && held.has(DataComponents.UNBREAKABLE), "no lent bow in the selected slot: " + held);
            int arrows = 0;
            int sticks = 0;
            for (int s = 1; s < p.getInventory().items.size(); s++)
            {
                final ItemStack stack = p.getInventory().items.get(s);
                arrows += stack.is(Items.ARROW) && TirKit.marked(stack) ? stack.getCount() : 0;
                sticks += stack.is(Items.STICK) ? stack.getCount() : 0;
            }
            expect(helper, TirKit.ARROWS, arrows, "lent arrows");
            expect(helper, 3, sticks, "sticks moved out of the selected slot");
            check(game.slots().movedTo() > 0, "the stick's new slot is not remembered");
            check(p.position().distanceTo(game.spot()) < 1e-3, "the shooter is not on the pas de tir: " + p.position() + " / " + game.spot());
            check(Math.abs(game.spot().x - range.base().x) < 1e-6 && Math.abs(game.spot().z - range.base().z) < 1e-6, "the spot is not the middle of the pas de tir");
            check(!ArcheryGame.start(p, range).ok(), "a second game started");
            expect(helper, 1_000 - ArcheryGame.FEE, everything(helper, p), "purse after a refused second game");
            helper.succeed();
        }
        finally
        {
            tidy(helper, p);
        }
    }

    /**
     * CIT-08: during a game, the lent arrows can go where the sweep never looked (the 2 × 2 crafting grid) or into a container
     * the player opens (a backpack): they outlived the game. No container opens during a game, and the end of the game also
     * empties the crafting grid of lent items.
     */
    @GameTest(template = "empty", batch = "tir")
    public static void tirRienNeSortDuStand(final GameTestHelper helper)
    {
        final ServerPlayer p = shooter(helper, 1_000, ItemStack.EMPTY);
        try
        {
            final ArcheryRange range = range(helper);
            final ArcheryGame game = started(helper, p, range);
            ItemStack lentArrows = ItemStack.EMPTY;
            for (final ItemStack stack : p.getInventory().items)
            {
                if (stack.is(Items.ARROW) && TirKit.marked(stack))
                {
                    lentArrows = stack;
                }
            }
            check(!lentArrows.isEmpty(), "no lent arrows");
            p.inventoryMenu.getCraftSlots().setItem(0, lentArrows.split(16));
            p.openMenu(new SimpleMenuProvider((id, inventory, who) -> ChestMenu.threeRows(id, inventory, new SimpleContainer(27)), Component.literal("Sac")));
            check(p.containerMenu == p.inventoryMenu, "a container opened during a game: " + p.containerMenu);
            game.end(helper.getLevel(), p, false);
            for (int s = 0; s < p.inventoryMenu.getCraftSlots().getContainerSize(); s++)
            {
                check(!TirKit.marked(p.inventoryMenu.getCraftSlots().getItem(s)), "a lent item outlived the game in the crafting grid");
            }
            expect(helper, 0, lent(p), "lent items left after the game");
            helper.succeed();
        }
        finally
        {
            tidy(helper, p);
        }
    }

    /** A full inventory, a short purse: refused, nothing taken, nothing lent. */
    @GameTest(template = "empty", batch = "tir")
    public static void tirRefuseSansPlace(final GameTestHelper helper)
    {
        final ServerPlayer full = shooter(helper, 1_000, new ItemStack(Items.STICK));
        final ServerPlayer poor = shooter(helper, ArcheryGame.FEE - 1, ItemStack.EMPTY);
        try
        {
            final ArcheryRange range = range(helper);
            // Every slot taken but one
            boolean left = false;
            for (int s = 0; s < full.getInventory().items.size(); s++)
            {
                if (full.getInventory().items.get(s).isEmpty())
                {
                    if (!left)
                    {
                        left = true;
                        continue;
                    }
                    full.getInventory().items.set(s, new ItemStack(Items.DIRT));
                }
            }
            check(TirKit.freeSlots(full) == 1, "the test inventory has " + TirKit.freeSlots(full) + " free slots");
            final ArcheryGame.Start refused = ArcheryGame.start(full, range);
            check(!refused.ok() && refused.notice().contains("deux cases"), "a game started with one free slot: " + refused.notice());
            expect(helper, 1_000, Wallet.value(purse(full)), "purse of the refused full inventory");
            expect(helper, 0, lent(full), "items lent to a refused player");
            check(full.getInventory().items.get(0).is(Items.STICK), "the item in hand moved");

            check(!ArcheryGame.start(poor, range).ok(), "a short purse started a game");
            expect(helper, ArcheryGame.FEE - 1, Wallet.value(purse(poor)), "short purse after a refusal");
            expect(helper, 0, lent(poor), "items lent to a short purse");
            check(ArcheryGame.of(full.getUUID()) == null && ArcheryGame.of(poor.getUUID()) == null && !ArcheryGame.busy(helper.getLevel(), range), "a refused game is on");
            helper.succeed();
        }
        finally
        {
            tidy(helper, full);
            tidy(helper, poor);
        }
    }

    /**
     * A shooter who owns arrows (in the offhand, and in a slot before the lent ones): the lent bow draws and shoots a lent
     * arrow, the player's own are never touched, during the game or after it.
     */
    @GameTest(template = "empty", batch = "tir")
    public static void tirFlechesDuJoueurEpargnees(final GameTestHelper helper)
    {
        final ServerPlayer p = shooter(helper, 100, new ItemStack(Items.STICK));
        try
        {
            p.setGameMode(GameType.SURVIVAL);
            // In the first free slot after the purse, so before the lent arrows
            final int own = p.getInventory().getFreeSlot();
            p.getInventory().items.set(own, new ItemStack(Items.ARROW, 16));
            p.getInventory().offhand.set(0, new ItemStack(Items.SPECTRAL_ARROW, 4));
            final ArcheryGame game = started(helper, p, range(helper));
            final ItemStack bow = p.getInventory().items.get(game.slots().bow());
            check(TirKit.marked(bow), "no lent bow in hand: " + bow);
            final ItemStack drawn = p.getProjectile(bow);
            check(drawn.is(Items.ARROW) && TirKit.marked(drawn), "the lent bow draws the player's own arrow: " + drawn);
            bow.getItem().releaseUsing(bow, helper.getLevel(), p, 0);
            int lentLeft = 0;
            for (final ItemStack stack : p.getInventory().items)
            {
                lentLeft += stack.is(Items.ARROW) && TirKit.marked(stack) ? stack.getCount() : 0;
            }
            expect(helper, TirKit.ARROWS - 1, lentLeft, "lent arrows after one shot");
            final List<AbstractArrow> shot = helper.getLevel().getEntitiesOfClass(AbstractArrow.class, new AABB(p.blockPosition()).inflate(8), a -> a.getOwner() == p);
            check(shot.size() == 1 && TirKit.fromLentBow(shot.get(0)) && TirKit.marked(shot.get(0).getPickupItemStackOrigin()), "the shot is not one lent arrow: " + shot);

            game.end(helper.getLevel(), p, false);
            final ItemStack mine = p.getInventory().items.get(own);
            check(mine.is(Items.ARROW) && mine.getCount() == 16 && !TirKit.marked(mine), "the player's arrows changed: " + mine);
            check(p.getInventory().offhand.get(0).is(Items.SPECTRAL_ARROW) && p.getInventory().offhand.get(0).getCount() == 4, "the player's spectral arrows changed: " + p.getInventory().offhand.get(0));
            expect(helper, 0, lent(p), "lent items left after the end");
            helper.succeed();
        }
        finally
        {
            tidy(helper, p);
        }
    }

    /** A shooter moved 3 blocks away is put back on the pas de tir by the next tick, and the game goes on. */
    @GameTest(template = "empty", batch = "tir")
    public static void tirDeplacementBloque(final GameTestHelper helper)
    {
        final ServerPlayer p = shooter(helper, 100, ItemStack.EMPTY);
        try
        {
            final ArcheryGame game = started(helper, p, range(helper));
            p.teleportTo(p.getX() + 3, p.getY(), p.getZ() + 1);
            check(Math.hypot(p.getX() - game.spot().x, p.getZ() - game.spot().z) > 2, "the test could not move the shooter");
            game.tick(helper.getLevel(), p, 10);
            check(Math.hypot(p.getX() - game.spot().x, p.getZ() - game.spot().z) <= ArcheryGame.DRIFT, "the shooter was not put back: " + p.position());
            check(ArcheryGame.of(p.getUUID()) == game, "the game ended when the shooter was moved");
            // During the warm-up too
            p.teleportTo(p.getX() - 2, p.getY(), p.getZ());
            game.tick(helper.getLevel(), p, -30);
            check(Math.hypot(p.getX() - game.spot().x, p.getZ() - game.spot().z) <= ArcheryGame.DRIFT, "the shooter was not put back during the warm-up");
            helper.succeed();
        }
        finally
        {
            tidy(helper, p);
        }
    }

    /**
     * Red 5, then blue 7 + 1 for the streak, then gold 10 + 2; an arrow through a target lying down scores nothing.
     */
    @GameTest(template = "empty", batch = "tir")
    public static void tirScoreSelonLaCouleur(final GameTestHelper helper)
    {
        onTickingLane(helper, () -> {
            final ServerPlayer p = shooter(helper, 100, ItemStack.EMPTY);
            try
            {
                final ArcheryGame game = started(helper, p, range(helper));
                final ItemStack bow = TirKit.bow();
                // A red target lying down on its own
                long down = 0;
                while (game.state(1, down).up())
                {
                    down++;
                }
                through(helper, p, game, 1, down, bow);
                game.judge(helper.getLevel(), p, down);
                expect(helper, 0, game.score(), "score of an arrow through a target lying down");
                expect(helper, 0, game.hits(), "hits on a target lying down");

                final long c = standing(game, 3, 0, 2, 4);
                through(helper, p, game, 0, c, bow);
                game.judge(helper.getLevel(), p, c);
                expect(helper, 5, game.score(), "score after a red");
                through(helper, p, game, 2, c + 1, bow);
                game.judge(helper.getLevel(), p, c + 1);
                expect(helper, 5 + 7 + 1, game.score(), "score after a red and a blue");
                through(helper, p, game, 4, c + 2, bow);
                game.judge(helper.getLevel(), p, c + 2);
                expect(helper, 5 + 8 + 12, game.score(), "score after a red, a blue and the gold");
                expect(helper, 3, game.hits(), "hits");
                // The red one hit lies down for 1.5 s
                check(!game.state(0, c + 1).up() && game.state(0, c + 1).tilt() > 0, "the red target did not fall when hit");
                helper.succeed();
            }
            finally
            {
                tidy(helper, p);
            }
        });
    }

    /**
     * A real arrow of the lent bow, aimed at the gold target and followed tick by tick: it crosses the plane of the red
     * targets beside them (nothing happens, it is not taken out), then hits the gold one at 15 blocks: 10 points, no miss
     * counted. An arrow that hits nothing breaks the streak once, however often it is judged.
     */
    @GameTest(template = "empty", batch = "tir")
    public static void tirJugementMultiPlans(final GameTestHelper helper)
    {
        onTickingLane(helper, () -> {
            final ServerPlayer p = shooter(helper, 100, ItemStack.EMPTY);
            try
            {
                final ArcheryGame game = started(helper, p, range(helper));
                final ArcheryRange range = game.range();
                final Vec3 start = range.point(0.5, 0, 1.6);
                // A moment where the gold target stands through the flight, near the axis, and both blue ones are well off the line
                long c = -1;
                for (long t = 0; t < ArcheryGame.duree() - 10 && c < 0; t++)
                {
                    final double a = game.state(4, t + 6).across();
                    boolean ok = Math.abs(a) <= 2.0;
                    for (int k = 0; k <= 8 && ok; k++)
                    {
                        ok = game.state(4, t + k).up();
                        for (final int blue : new int[] {2, 3})
                        {
                            final double line = a * (ArcheryRange.TARGETS[blue].depth() - 0.5) / 14.5;
                            ok &= Math.abs(game.state(blue, t + k).across() - line) > ArcheryRange.TARGETS[blue].radius() + 0.3;
                        }
                    }
                    if (ok)
                    {
                        c = t;
                    }
                }
                check(c >= 0, "no clock to aim at the gold target");
                final Vec3 aim = range.point(15, game.state(4, c + 6).across(), ArcheryRange.CENTRE_HEIGHT);
                // Six steps through the gold target's centre, the last one a little past its plane
                final Vec3 v = aim.subtract(start).scale(14.8 / 14.5 / 6.0);
                final Arrow arrow = new Arrow(helper.getLevel(), p, TirKit.arrows().copyWithCount(1), TirKit.bow());
                arrow.moveTo(start.x, start.y, start.z);
                arrow.shoot(v.x, v.y, v.z, (float) v.length(), 0f);
                helper.getLevel().addFreshEntity(arrow);
                check(arrow.pickup == AbstractArrow.Pickup.DISALLOWED, "an arrow of the lent bow can be picked up");
                Vec3 at = start;
                for (int k = 1; k <= 6; k++)
                {
                    final Vec3 next = at.add(arrow.getDeltaMovement());
                    step(arrow, at, next);
                    at = next;
                    game.judge(helper.getLevel(), p, c + k);
                    if (k < 6)
                    {
                        check(!arrow.isRemoved(), "the arrow was taken out in flight at step " + k + " (" + range.alongOf(at) + " blocks)");
                        expect(helper, 0, game.shots(), "arrows counted before the gold plane (step " + k + ")");
                    }
                }
                expect(helper, 10, game.score(), "score of the gold hit");
                expect(helper, 1, game.hits(), "hits");
                expect(helper, 1, game.shots(), "arrows counted");
                expect(helper, 1, game.streak(), "streak after the gold hit");
                check(arrow.isRemoved(), "the scoring arrow stayed");

                // An arrow over every target: one miss, once
                final Vec3 high = range.point(17, 0, 4.0);
                final Vec3 w = high.subtract(start).scale(1 / 7.0);
                final AbstractArrow wide = arrow(helper, p, TirKit.bow(), start, start);
                Vec3 pos = start;
                for (int k = 1; k <= 7; k++)
                {
                    final Vec3 next = pos.add(w);
                    step(wide, pos, next);
                    pos = next;
                    game.judge(helper.getLevel(), p, c + 10 + k);
                }
                expect(helper, 2, game.shots(), "arrows counted after a miss");
                expect(helper, 0, game.streak(), "streak after a miss");
                game.judge(helper.getLevel(), p, c + 20);
                game.judge(helper.getLevel(), p, c + 21);
                expect(helper, 2, game.shots(), "arrows counted after judging the miss again");
                expect(helper, 10, game.score(), "score after the miss");
                helper.succeed();
            }
            finally
            {
                tidy(helper, p);
            }
        });
    }

    /** An arrow from a bow that is not the range's goes through a standing target: no point, no miss, the streak holds. */
    @GameTest(template = "empty", batch = "tir")
    public static void tirArmeEtrangereIgnoree(final GameTestHelper helper)
    {
        onTickingLane(helper, () -> {
            final ServerPlayer p = shooter(helper, 100, ItemStack.EMPTY);
            try
            {
                final ArcheryGame game = started(helper, p, range(helper));
                final long c = standing(game, 2, 0, 2);
                through(helper, p, game, 2, c, TirKit.bow());
                game.judge(helper.getLevel(), p, c);
                expect(helper, 7, game.score(), "score after a blue");
                final AbstractArrow foreign = through(helper, p, game, 0, c + 1, new ItemStack(Items.BOW));
                game.judge(helper.getLevel(), p, c + 1);
                expect(helper, 7, game.score(), "score after an arrow of another bow");
                expect(helper, 1, game.shots(), "arrows counted");
                expect(helper, 1, game.streak(), "streak after an arrow of another bow");
                check(!foreign.isRemoved(), "the game took an arrow it does not judge");
                check(foreign.pickup != AbstractArrow.Pickup.DISALLOWED, "an arrow of another bow was made impossible to pick up");
                helper.succeed();
            }
            finally
            {
                tidy(helper, p);
            }
        });
    }

    /** A counted end enters the score, flags a record and pays its bonus once, as the board says. */
    @GameTest(template = "empty", batch = "tir")
    public static void tirRecordEnregistre(final GameTestHelper helper)
    {
        onTickingLane(helper, () -> {
            final ServerPlayer p = shooter(helper, 100, ItemStack.EMPTY);
            try
            {
                final ArcheryScores scores = ArcheryScores.get(helper.getLevel().getServer());
                final int record = scores.record();
                final ArcheryGame game = started(helper, p, range(helper));
                final long c = standing(game, 2, 2, 4);
                through(helper, p, game, 4, c, TirKit.bow());
                game.judge(helper.getLevel(), p, c);
                through(helper, p, game, 2, c + 1, TirKit.bow());
                game.judge(helper.getLevel(), p, c + 1);
                final int score = game.score();
                expect(helper, 10 + 8, score, "score before the end");
                final long before = everything(helper, p);
                final ArcheryGame.Report report = game.end(helper.getLevel(), p, true);
                expect(helper, score, report.score(), "reported score");
                expect(helper, 1, report.golds(), "gold hits");
                final boolean beats = score > record;
                expect(helper, beats ? 1 : 0, report.board().record() ? 1 : 0, "record flag");
                final long prime = beats ? ArcheryScores.prime(score, record) : 0;
                expect(helper, prime, report.board().prime(), "bonus");
                expect(helper, before + prime, everything(helper, p), "purse after the end");
                expect(helper, score, scores.bestOf(p.getUUID()), "score on the board");
                expect(helper, Math.max(record, score), scores.record(), "record of the board");
                helper.succeed();
            }
            finally
            {
                tidy(helper, p);
            }
        });
    }

    /**
     * At the end of a game, every lent item is taken back (moved to another slot, in the offhand, under the cursor), the
     * arrows still flying go, the item that made room for the bow is back in its slot and the shooter is free.
     */
    @GameTest(template = "empty", batch = "tir")
    public static void tirArcReprisEnFin(final GameTestHelper helper)
    {
        final ServerPlayer p = shooter(helper, 100, new ItemStack(Items.STICK, 5));
        try
        {
            final ArcheryRange range = range(helper);
            final ArcheryGame game = started(helper, p, range);
            final List<UUID> targets = List.copyOf(game.targets());
            // The bow moved elsewhere, a few arrows in the offhand and under the cursor
            final ItemStack bow = p.getInventory().items.get(0);
            p.getInventory().items.set(0, ItemStack.EMPTY);
            p.getInventory().items.set(20, bow);
            p.getInventory().offhand.set(0, TirKit.arrows().copyWithCount(3));
            p.containerMenu.setCarried(TirKit.arrows().copyWithCount(2));
            final AbstractArrow flying = arrow(helper, p, TirKit.bow(), range.point(2, 0, 1.5), range.point(4, 0, 1.5));
            game.judge(helper.getLevel(), p, 0);
            check(!flying.isRemoved(), "an arrow in flight was taken out");

            game.end(helper.getLevel(), p, false);
            expect(helper, 0, lent(p), "lent items left after the end");
            check(p.getInventory().items.get(0).is(Items.STICK) && p.getInventory().items.get(0).getCount() == 5, "the stick is not back in hand: " + p.getInventory().items.get(0));
            check(flying.isRemoved(), "an arrow of the game stayed in the air");
            check(ArcheryGame.of(p.getUUID()) == null && !ArcheryGame.busy(helper.getLevel(), range), "the shooter is still held");
            for (final UUID id : targets)
            {
                check(helper.getLevel().getEntity(id) == null, "a target stayed");
            }
            helper.succeed();
        }
        finally
        {
            tidy(helper, p);
        }
    }

    /** A shooter who dies: the game ends without a score, the kit is taken back before the loot, the lane is free. */
    @GameTest(template = "empty", batch = "tir")
    public static void tirSortiePropreMort(final GameTestHelper helper)
    {
        final ServerPlayer p = shooter(helper, 100, new ItemStack(Items.STICK, 2));
        try
        {
            final ArcheryRange range = range(helper);
            final ArcheryGame game = started(helper, p, range);
            final Vec3 spot = game.spot();
            p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
            check(p.isDeadOrDying(), "the shooter did not die");
            check(ArcheryGame.of(p.getUUID()) == null && !ArcheryGame.busy(helper.getLevel(), range), "the game outlived its shooter");
            expect(helper, 0, ArcheryScores.get(helper.getLevel().getServer()).bestOf(p.getUUID()), "score of a dead shooter");
            // The kit was taken back before the loot was made (the mod's death rule keeps the rest of the inventory)
            expect(helper, 0, lent(p), "lent items left on the dead shooter");
            final List<ItemEntity> loot = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(spot, spot).inflate(4));
            check(loot.stream().noneMatch(e -> TirKit.marked(e.getItem())), "a lent item is in the loot");
            // The net under it: a lent item that would still be in the loot of a death is taken out
            final List<ItemEntity> drops = new java.util.ArrayList<>(List.of(new ItemEntity(helper.getLevel(), spot.x, spot.y, spot.z, TirKit.bow()),
              new ItemEntity(helper.getLevel(), spot.x, spot.y, spot.z, new ItemStack(Items.STICK))));
            NeoForge.EVENT_BUS.post(new LivingDropsEvent(p, p.damageSources().genericKill(), drops, false));
            check(drops.size() == 1 && drops.get(0).getItem().is(Items.STICK), "the loot net let a lent item through, or took the shooter's own");
            helper.succeed();
        }
        finally
        {
            tidy(helper, p);
        }
    }

    /** A shooter who logs out: no score, the kit taken back before the player is saved, the lane and its targets gone. */
    @GameTest(template = "empty", batch = "tir")
    public static void tirSortiePropreDeconnexion(final GameTestHelper helper)
    {
        final ServerPlayer p = shooter(helper, 100, ItemStack.EMPTY);
        try
        {
            final ArcheryRange range = range(helper);
            final ArcheryGame game = started(helper, p, range);
            final List<UUID> targets = List.copyOf(game.targets());
            helper.getLevel().getServer().getPlayerList().remove(p);
            check(ArcheryGame.of(p.getUUID()) == null && !ArcheryGame.busy(helper.getLevel(), range), "the game outlived the log-out");
            expect(helper, 0, lent(p), "lent items saved with the player");
            expect(helper, 0, ArcheryScores.get(helper.getLevel().getServer()).bestOf(p.getUUID()), "score of a shooter who left");
            for (final UUID id : targets)
            {
                check(helper.getLevel().getEntity(id) == null, "a target stayed after the log-out");
            }
            helper.succeed();
        }
        finally
        {
            tidy(helper, p);
        }
    }

    /**
     * The range's track plays from the start of the game to its end, and the game lasts the track: it starts with the
     * payment (warm-up included) and the game ends at startTick + the track's ticks, the music with it. Then a game cut
     * short stops it too.
     */
    @GameTest(template = "empty", batch = "tir")
    public static void tirMusique(final GameTestHelper helper)
    {
        final ServerPlayer p = shooter(helper, 100, ItemStack.EMPTY);
        try
        {
            final int track = MusiqueDurees.ticks(ArcheryGame.MUSIC_KEY);
            check(track > ArcheryGame.WARMUP, "no length for " + ArcheryGame.MUSIC_KEY + " in " + MusiqueDurees.RESOURCE + ": " + track);
            check(ArcheryGame.WARMUP + ArcheryGame.duree() == track, "game " + ArcheryGame.WARMUP + " + " + ArcheryGame.duree() + " ticks, track " + track);
            check(!MiniJeuMusique.playing(p), "music before the game");
            ArcheryGame game = started(helper, p, range(helper));
            check(MiniJeuMusique.playing(p), "no music during the game");
            // Clock = ticks since startTick - WARMUP: clock duree() - 1 is startTick + track - 1, the last tick of the game
            game.tick(helper.getLevel(), p, ArcheryGame.duree() - 1);
            check(MiniJeuMusique.playing(p) && ArcheryGame.of(p.getUUID()) == game, "the game ended before startTick + " + track);
            game.tick(helper.getLevel(), p, ArcheryGame.duree());
            check(ArcheryGame.of(p.getUUID()) == null, "the game outlived startTick + " + track);
            check(!MiniJeuMusique.playing(p), "the music outlived the game at startTick + " + track);
            game = started(helper, p, range(helper));
            check(MiniJeuMusique.playing(p), "no music during the second game");
            game.end(helper.getLevel(), p, false);
            check(!MiniJeuMusique.playing(p), "the music outlived the game cut short");
            helper.succeed();
        }
        finally
        {
            tidy(helper, p);
        }
    }

    /**
     * The range is lit (cite-retouches-3): the stand drawn in memory on flat ground, copied into the real world 40 blocks over
     * the batch's tests so its walls never cross their lanes, then 40 ticks for the light engine. The thresholds are those of
     * the calculation in StandDeTir.lane: block light 10 or more at the floor + 1 and 11 or more at the floor + 2 at the centre
     * of each target plane, 7 or more on the lane's sand at the floor + 1 (a 2-block grid), 9 or more in front of the counter
     * and on the pas de tir.
     */
    @GameTest(template = "empty", batch = "tir", timeoutTicks = 420)
    public static void tirSalleEclairee(final GameTestHelper helper)
    {
        final BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        final StandDeTir stand = new StandDeTir();
        final CiteStructure.Sample sample = stand.samples().get(0);
        final MemoryCanvas canvas = new MemoryCanvas();
        final int g = origin.getY() + 40;
        stand.build(Site.flat(canvas, sample.width(), sample.depth(), g, sample.seed(), "essai/" + sample.name()));
        ShapeFix.apply(canvas);
        final int ox = origin.getX();
        final int oz = origin.getZ();
        canvas.forEach((x, y, z, state) -> helper.getLevel().setBlock(new BlockPos(ox + x, y, oz + z), state, 2));
        final java.util.concurrent.atomic.AtomicReference<List<String>> dark = new java.util.concurrent.atomic.AtomicReference<>();
        // The light engine runs behind the GameTest server's back-to-back ticks: a fixed 40 ticks fell short now and then
        // (2026-12-23, lanes at 4-6, and again at 180 ticks with the machine loaded), so the light is read again every 10 ticks
        // until it holds, up to 400 ticks, the last reading judging
        final Runnable clear = () -> canvas.forEach((x, y, z, state) -> helper.getLevel().setBlock(new BlockPos(ox + x, y, oz + z), Blocks.AIR.defaultBlockState(), 2));
        for (int t = 40; t <= 400; t += 10)
        {
            final boolean last = t == 400;
            helper.runAfterDelay(t, () -> {
                if (dark.get() != null && dark.get().isEmpty())
                {
                    return;
                }
                dark.set(darkSpots(helper, ox, oz, g));
                if (dark.get().isEmpty())
                {
                    clear.run();
                    helper.succeed();
                }
                else if (last)
                {
                    clear.run();
                    check(false, "too dark: " + String.join("; ", dark.get()));
                }
            });
        }
    }

    /** The places of the stand under their light threshold (see {@link #tirSalleEclairee}). */
    private static List<String> darkSpots(final GameTestHelper helper, final int ox, final int oz, final int g)
    {
        final List<String> dark = new java.util.ArrayList<>();
        for (final int row : StandDeTir.TARGET_ROWS)
        {
            final int x = StandDeTir.ANCHOR_X + row;
            lit(helper, ox + x, g + 1, oz + StandDeTir.ANCHOR_Z, 10, "target plane x " + x + " at the floor + 1", dark);
            lit(helper, ox + x, g + 2, oz + StandDeTir.ANCHOR_Z, 11, "target plane x " + x + " at the floor + 2", dark);
        }
        for (int x = StandDeTir.ANCHOR_X + 1; x <= StandDeTir.LANE_FREE_END; x += 2)
        {
            for (int z = StandDeTir.ANCHOR_Z - StandDeTir.LANE_HALF; z <= StandDeTir.ANCHOR_Z + StandDeTir.LANE_HALF; z += 2)
            {
                lit(helper, ox + x, g + 1, oz + z, 7, "lane " + x + "/" + z, dark);
            }
        }
        // The customer's place in front of the shooting master's counter (x 2…5, z 6), and the pas de tir
        lit(helper, ox + 3, g + 1, oz + 7, 9, "in front of the counter", dark);
        lit(helper, ox + 4, g + 1, oz + 7, 9, "in front of the counter", dark);
        lit(helper, ox + StandDeTir.ANCHOR_X, g + 1, oz + StandDeTir.ANCHOR_Z, 9, "the pas de tir", dark);
        return dark;
    }

    private static void lit(final GameTestHelper helper, final int x, final int y, final int z, final int least, final String where, final List<String> dark)
    {
        final int light = helper.getLevel().getBrightness(LightLayer.BLOCK, new BlockPos(x, y, z));
        if (light < least)
        {
            dark.add(where + " " + light + " < " + least);
        }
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
