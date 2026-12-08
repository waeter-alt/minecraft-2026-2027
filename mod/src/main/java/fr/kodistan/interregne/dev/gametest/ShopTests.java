package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.shop.ShopActionPayload;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopCatalogs;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;

/**
 * City vendors on a real server ({@code ./gradlew runGameTestServer}): a purchase takes exactly the price (change
 * given back, no coin made or lost), a vendor out of reach or a short purse sells nothing, a limited offer runs out,
 * a buy-back pays, and placing the same vendor marker twice leaves one vendor.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ShopTests
{
    private static final BlockPos VENDOR = new BlockPos(2, 1, 2);
    private static final long LANTERN_PRICE = 37;
    private static final long WHEAT_PRICE = 4;

    private ShopTests()
    {
    }

    /** A vendor with a fresh catalogue of its own (its own stock), so the tests do not share state. */
    private static ShopkeeperEntity vendor(final GameTestHelper helper, final BlockPos at)
    {
        final String id = "essai_" + UUID.randomUUID().toString().substring(0, 8);
        ShopCatalogs.put(new ShopCatalog(id, "Essai", List.of(
          new ShopCatalog.Offer(0, new ItemStack(Items.LANTERN), LANTERN_PRICE, -1, 0),
          new ShopCatalog.Offer(1, new ItemStack(Items.APPLE, 3), 5, 1, 0)),
          List.of(new ShopCatalog.Offer(0, new ItemStack(Items.WHEAT, 16), WHEAT_PRICE, -1, 0))));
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

    private static ServerPlayer customer(final GameTestHelper helper, final long money)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "client-boutique"));
        final BlockPos at = helper.absolutePos(VENDOR.east(2));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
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
        return (IPayloadContext) Proxy.newProxyInstance(ShopTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static void act(final ServerPlayer player, final ShopkeeperEntity vendor, final int action, final int index)
    {
        ShopService.onAction(new ShopActionPayload(vendor.getId(), action, index), from(player));
    }

    private static int count(final ServerPlayer player, final Item item)
    {
        return player.getInventory().countItem(item);
    }

    private static long dropped(final GameTestHelper helper)
    {
        final AABB area = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(8);
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).stream().mapToLong(e -> Wallet.value(e.getItem())).sum();
    }

    private static void expect(final GameTestHelper helper, final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }

    @GameTest(template = "empty")
    public static void buyingPaysExactlyWithChange(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, VENDOR);
        // 1 000 in large coins: the 37 must be paid by breaking one and taking the change
        final ServerPlayer player = customer(helper, 1_000);
        act(player, vendor, ShopActionPayload.BUY, 0);
        helper.runAfterDelay(2, () -> {
            expect(helper, 1, count(player, Items.LANTERN), "lanterns bought");
            expect(helper, 1_000 - LANTERN_PRICE, Wallet.value(purse(player)) + dropped(helper), "coins carried plus dropped after paying");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void outOfReachOrShortPurseSellsNothing(final GameTestHelper helper)
    {
        final ShopkeeperEntity far = vendor(helper, VENDOR);
        final ServerPlayer player = customer(helper, 500);
        player.moveTo(player.getX() + 30, player.getY(), player.getZ());
        act(player, far, ShopActionPayload.BUY, 0);
        expect(helper, 500, Wallet.value(purse(player)), "purse of a player too far away");
        expect(helper, 0, count(player, Items.LANTERN), "lanterns of a player too far away");

        final ShopkeeperEntity near = vendor(helper, VENDOR.south(2));
        final ServerPlayer poor = customer(helper, LANTERN_PRICE - 1);
        act(poor, near, ShopActionPayload.BUY, 0);
        expect(helper, LANTERN_PRICE - 1, Wallet.value(purse(poor)), "purse too short");
        expect(helper, 0, count(poor, Items.LANTERN), "lanterns bought with too little money");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void limitedOfferRunsOut(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, VENDOR);
        final ServerPlayer player = customer(helper, 100);
        act(player, vendor, ShopActionPayload.BUY, 1);
        act(player, vendor, ShopActionPayload.BUY, 1);
        expect(helper, 3, count(player, Items.APPLE), "apples (one batch in stock)");
        expect(helper, 95, Wallet.value(purse(player)), "purse after one batch");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void buybackPaysForTheExactQuantity(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, VENDOR);
        final ServerPlayer player = customer(helper, 0);
        player.getInventory().add(new ItemStack(Items.WHEAT, 20));
        act(player, vendor, ShopActionPayload.SELL, 0);
        act(player, vendor, ShopActionPayload.SELL, 0);
        expect(helper, 4, count(player, Items.WHEAT), "wheat left after one sale of 16 (the second lacks wheat)");
        expect(helper, WHEAT_PRICE, Wallet.value(purse(player)), "purse after selling");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sameVendorMarkerTwiceLeavesOneVendor(final GameTestHelper helper)
    {
        final BlockPos pos = helper.absolutePos(VENDOR);
        final String key = "essai/" + UUID.randomUUID();
        final Marker marker = new Marker(Marker.Kind.PNJ, 0, 0, 0, Direction.EAST, "colporteur", key);
        final CiteSpawns spawns = CiteSpawns.get(helper.getLevel().getServer());
        spawns.apply(helper.getLevel(), marker, pos);
        spawns.apply(helper.getLevel(), marker, pos);
        helper.runAfterDelay(2, () -> {
            final List<ShopkeeperEntity> found = helper.getLevel().getEntitiesOfClass(ShopkeeperEntity.class, new AABB(pos).inflate(4),
              e -> key.equals(e.getPersistentData().getString(CiteSpawns.TAG)));
            expect(helper, 1, found.size(), "vendors for one marker placed twice");
            helper.succeed();
        });
    }
}
