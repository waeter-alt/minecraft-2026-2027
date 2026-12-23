package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.DoubleAchat;
import fr.kodistan.interregne.cite.services.Appraisal;
import fr.kodistan.interregne.cite.services.ResaleStock;
import fr.kodistan.interregne.cite.services.ServiceActionPayload;
import fr.kodistan.interregne.cite.services.ServiceData;
import fr.kodistan.interregne.cite.services.Services;
import fr.kodistan.interregne.cite.shop.RecentSales;
import fr.kodistan.interregne.cite.shop.ShopActionPayload;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.cite.sud.SudShops;
import fr.kodistan.interregne.economy.Couronnes;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;

/**
 * The city's three special vendors on a real server ({@code ./gradlew runGameTestServer}): the auction house pays the
 * table's price and sells the same item back dearer from a shelf that is shared and saved; the forge takes exactly the
 * quoted price and repairs; the stable-master (SudShops, the city's only horse vendor) takes the horse's price and gives a
 * tamed, saddled, named horse with its own numbers. In every case a short purse, a far vendor or a stale quote changes nothing, and no item or coin is created.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ServicesTests
{
    private static final BlockPos VENDOR = new BlockPos(2, 1, 2);

    private ServicesTests()
    {
    }

    private static ShopkeeperEntity vendor(final GameTestHelper helper, final String id)
    {
        final ShopkeeperEntity vendor = ShopEntities.VENDEUR.get().create(helper.getLevel());
        if (vendor == null)
        {
            throw new IllegalStateException("no vendor entity type");
        }
        vendor.setVendor(id);
        final BlockPos pos = helper.absolutePos(VENDOR);
        vendor.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        helper.getLevel().addFreshEntity(vendor);
        return vendor;
    }

    /** A customer with a purse, standing on a patch of open ground so a horse has room to appear. */
    private static ServerPlayer customer(final GameTestHelper helper, final long money)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "client-service"));
        final BlockPos at = helper.absolutePos(VENDOR.east(2));
        for (int dx = -6; dx <= 6; dx++)
        {
            for (int dz = -6; dz <= 6; dz++)
            {
                helper.getLevel().setBlockAndUpdate(at.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy < 4; dy++)
                {
                    helper.getLevel().setBlockAndUpdate(at.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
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
        return (IPayloadContext) Proxy.newProxyInstance(ServicesTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static void act(final ServerPlayer player, final ShopkeeperEntity vendor, final int action, final int index, final long quote)
    {
        Services.onAction(new ServiceActionPayload(vendor.getId(), action, index, quote), from(player));
    }

    private static int count(final ServerPlayer player, final Item item)
    {
        return player.getInventory().countItem(item);
    }

    private static long shelf(final ServerPlayer player, final ItemStack item)
    {
        return ResaleStock.get(player.server).lots().stream().filter(lot -> ItemStack.isSameItemSameComponents(lot.item(), item)).mapToLong(ResaleStock.Lot::count).sum();
    }

    private static int lotOf(final ServerPlayer player, final ItemStack item)
    {
        return ResaleStock.get(player.server).lots().stream().filter(lot -> ItemStack.isSameItemSameComponents(lot.item(), item)).findFirst().orElseThrow().id();
    }

    private static void expect(final GameTestHelper helper, final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }

    // ---- the data ----

    @GameTest(template = "empty")
    public static void serviceDataLoadsWithoutWarnings(final GameTestHelper helper)
    {
        expect(helper, 0, ServiceData.warnings().size(), "warnings while reading cite_services (" + ServiceData.warnings() + ")");
        expect(helper, 20, Appraisal.unit(new ItemStack(Items.DIAMOND)), "price of a diamond");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void resalePriceIsAlwaysAboveWhatTheEmpirePaid(final GameTestHelper helper)
    {
        final List<ItemStack> samples = List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.DIAMOND), new ItemStack(Items.WHEAT), new ItemStack(Items.NETHERITE_INGOT),
          new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.OAK_LOG), new ItemStack(Items.BREAD));
        for (final ItemStack stack : samples)
        {
            if (Appraisal.resale(stack) <= Appraisal.unit(stack))
            {
                helper.fail(stack.getHoverName().getString() + " is resold at " + Appraisal.resale(stack) + ", not above the " + Appraisal.unit(stack) + " paid");
            }
        }
        helper.succeed();
    }

    // ---- the auction house ----

    @GameTest(template = "empty")
    public static void auctionPaysTheTablePriceAndShelvesTheItems(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, "commissaire_priseur");
        final ServerPlayer player = customer(helper, 0);
        player.getInventory().add(new ItemStack(Items.IRON_INGOT, 5));
        final long before = shelf(player, new ItemStack(Items.IRON_INGOT));
        act(player, vendor, ServiceActionPayload.SELL_SLOT, 0, 5 * Appraisal.unit(new ItemStack(Items.IRON_INGOT)));
        expect(helper, 0, count(player, Items.IRON_INGOT), "iron ingots kept after the sale");
        expect(helper, 10, Wallet.value(purse(player)), "purse after selling 5 iron ingots at 2");
        expect(helper, before + 5, shelf(player, new ItemStack(Items.IRON_INGOT)), "iron ingots on the shelf");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void auctionBuyBackCostsMoreThanTheSale(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, "commissaire_priseur");
        final ServerPlayer player = customer(helper, 0);
        final ItemStack gem = new ItemStack(Items.EMERALD);
        player.getInventory().add(new ItemStack(Items.EMERALD, 3));
        act(player, vendor, ServiceActionPayload.SELL_SLOT, 0, 3 * Appraisal.unit(gem));
        final long earned = Wallet.value(purse(player));
        expect(helper, 24, earned, "purse after selling 3 emeralds at 8");

        final long ask = Appraisal.resale(gem);
        final long onShelf = shelf(player, gem);
        final int lot = lotOf(player, gem);
        Wallet.give(purse(player), 100, stack -> helper.fail("overflow"));
        act(player, vendor, ServiceActionPayload.BUY_LOT, lot, ask);
        expect(helper, 1, count(player, Items.EMERALD), "emeralds bought back");
        expect(helper, earned + 100 - ask, Wallet.value(purse(player)), "purse after buying one emerald back");
        expect(helper, onShelf - 1, shelf(player, gem), "emeralds left on the shelf");
        if (ask <= Appraisal.unit(gem))
        {
            helper.fail("the Empire sold an emerald back for no more than it paid");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void auctionRefusesWorthlessAndStaleOffers(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, "commissaire_priseur");
        final ServerPlayer player = customer(helper, 0);
        player.getInventory().add(new ItemStack(Items.DIRT, 30));
        player.getInventory().add(new ItemStack(Couronnes.BOURSE.get(), 3));
        player.getInventory().add(new ItemStack(Items.DIAMOND, 2));
        final long coins = Wallet.value(purse(player));
        // slot 0 dirt: worthless; slot 1 purses: the Empire's own money; slot 2 diamonds with a stale quote
        act(player, vendor, ServiceActionPayload.SELL_SLOT, 0, 0);
        act(player, vendor, ServiceActionPayload.SELL_SLOT, 0, 30);
        act(player, vendor, ServiceActionPayload.SELL_SLOT, 1, 30);
        act(player, vendor, ServiceActionPayload.SELL_SLOT, 2, 1);
        expect(helper, 30, count(player, Items.DIRT), "dirt kept");
        expect(helper, 2, count(player, Items.DIAMOND), "diamonds kept after a stale quote");
        expect(helper, coins, Wallet.value(purse(player)), "purse after refused sales");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void auctionRefusesFullShulkerBoxes(final GameTestHelper helper)
    {
        final ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(net.minecraft.core.component.DataComponents.CONTAINER,
          net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 3))));
        if (Appraisal.refusal(box) == null)
        {
            helper.fail("a shulker box with diamonds inside was accepted: its contents would be lost");
        }
        if (Appraisal.refusal(new ItemStack(Items.SHULKER_BOX)) != null)
        {
            helper.fail("an empty shulker box was refused");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void auctionTooFarOrTooPoorChangesNothing(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, "commissaire_priseur");
        final ServerPlayer far = customer(helper, 0);
        far.getInventory().add(new ItemStack(Items.GOLD_INGOT, 4));
        far.moveTo(far.getX() + 30, far.getY(), far.getZ());
        act(far, vendor, ServiceActionPayload.SELL_SLOT, 0, 16);
        expect(helper, 4, count(far, Items.GOLD_INGOT), "gold kept when the vendor is out of reach");
        expect(helper, 0, Wallet.value(purse(far)), "purse when the vendor is out of reach");

        final ItemStack lantern = new ItemStack(Items.GOLD_INGOT);
        final ServerPlayer seller = customer(helper, 0);
        seller.getInventory().add(new ItemStack(Items.GOLD_INGOT, 1));
        act(seller, vendor, ServiceActionPayload.SELL_SLOT, 0, 4);
        final ServerPlayer poor = customer(helper, Appraisal.resale(lantern) - 1);
        final long money = Wallet.value(purse(poor));
        act(poor, vendor, ServiceActionPayload.BUY_LOT, lotOf(poor, lantern), Appraisal.resale(lantern));
        expect(helper, money, Wallet.value(purse(poor)), "purse too short");
        expect(helper, 0, count(poor, Items.GOLD_INGOT), "gold bought with too little money");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void resaleShelvesSurviveASave(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, "commissaire_priseur");
        final ServerPlayer player = customer(helper, 0);
        final ItemStack enchanted = new ItemStack(Items.BOOK, 4);
        enchanted.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Registre " + UUID.randomUUID()));
        player.getInventory().add(enchanted.copy());
        act(player, vendor, ServiceActionPayload.SELL_SLOT, 0, Appraisal.total(enchanted));
        final ResaleStock stock = ResaleStock.get(player.server);
        final ResaleStock back = ResaleStock.load(stock.save(new CompoundTag(), helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        final long saved = back.lots().stream().filter(lot -> ItemStack.isSameItemSameComponents(lot.item(), enchanted)).mapToLong(ResaleStock.Lot::count).sum();
        expect(helper, 4, saved, "named books on the reloaded shelves (components kept)");
        expect(helper, stock.lots().size(), back.lots().size(), "lots after a save and a load");
        helper.succeed();
    }

    /** A named stack nobody else can have sold: its lot on the shelves holds this test's units only. */
    private static ItemStack unique(final Item item, final int count)
    {
        final ItemStack stack = new ItemStack(item, count);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Essai " + UUID.randomUUID()));
        return stack;
    }

    private static int carried(final ServerPlayer player, final ItemStack like)
    {
        return player.getInventory().items.stream().filter(stack -> ItemStack.isSameItemSameComponents(stack, like)).mapToInt(ItemStack::getCount).sum();
    }

    @GameTest(template = "empty")
    public static void buyBackCostsWhatWasReceived(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, "commissaire_priseur");
        final ServerPlayer player = customer(helper, 0);
        final ItemStack gems = unique(Items.DIAMOND, 4);
        player.getInventory().add(gems.copy());
        final long total = carried(player, gems) + shelf(player, gems);
        act(player, vendor, ServiceActionPayload.SELL_SLOT, 0, Appraisal.total(gems));
        final long received = Wallet.value(purse(player));
        expect(helper, Appraisal.total(gems), received, "purse after selling the diamonds");
        expect(helper, total, carried(player, gems) + shelf(player, gems), "diamonds carried plus shelved after the sale");
        final RecentSales.Sale sale = RecentSales.list(player, vendor.vendor()).getFirst();
        expect(helper, received, sale.price(), "price remembered for the sale");
        act(player, vendor, ServiceActionPayload.BUY_BACK, sale.id(), sale.price());
        expect(helper, 4, carried(player, gems), "diamonds after buying the sale back");
        expect(helper, 0, shelf(player, gems), "diamonds left on the shelf after the buy-back");
        expect(helper, total, carried(player, gems) + shelf(player, gems), "diamonds carried plus shelved after the buy-back");
        expect(helper, 0, Wallet.value(purse(player)), "purse after buying back for what was received");
        act(player, vendor, ServiceActionPayload.BUY_BACK, sale.id(), sale.price());
        expect(helper, 4, carried(player, gems), "diamonds after buying the same sale back twice");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void buyBackFailsWhenTheEmpireResoldIt(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, "commissaire_priseur");
        final ServerPlayer seller = customer(helper, 0);
        final ItemStack gems = unique(Items.EMERALD, 2);
        seller.getInventory().add(gems.copy());
        act(seller, vendor, ServiceActionPayload.SELL_SLOT, 0, Appraisal.total(gems));
        final long received = Wallet.value(purse(seller));
        final RecentSales.Sale sale = RecentSales.list(seller, vendor.vendor()).getFirst();
        final ServerPlayer other = customer(helper, 1_000);
        final int lot = lotOf(other, gems);
        act(other, vendor, ServiceActionPayload.BUY_LOT, lot, Appraisal.resale(gems));
        // A second purchase on purpose, not a double click (see DoubleAchat)
        DoubleAchat.oublier(other);
        act(other, vendor, ServiceActionPayload.BUY_LOT, lot, Appraisal.resale(gems));
        expect(helper, 2, carried(other, gems), "emeralds the other player bought from the shelf");
        act(seller, vendor, ServiceActionPayload.BUY_BACK, sale.id(), sale.price());
        expect(helper, 0, carried(seller, gems), "emeralds given back once the Empire resold them");
        expect(helper, received, Wallet.value(purse(seller)), "purse after a refused buy-back");
        expect(helper, 0, shelf(seller, gems), "emeralds on the shelf");
        if (RecentSales.find(seller, vendor.vendor(), sale.id()) != null)
        {
            helper.fail("a sale the Empire resold is still offered for buy-back");
        }
        helper.succeed();
    }

    /** A forged shop packet aimed at the auctioneer: the vendor route must not hand back a sale still on the shelves. */
    @GameTest(template = "empty")
    public static void hdvBuyBackRefusedThroughTheShopRoute(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, "commissaire_priseur");
        final ServerPlayer player = customer(helper, 1_000);
        final ItemStack gems = unique(Items.DIAMOND, 3);
        player.getInventory().add(gems.copy());
        act(player, vendor, ServiceActionPayload.SELL_SLOT, player.getInventory().findSlotMatchingItem(gems), Appraisal.total(gems));
        final long purse = Wallet.value(purse(player));
        final RecentSales.Sale sale = RecentSales.list(player, vendor.vendor()).getFirst();
        ShopService.onAction(new ShopActionPayload(vendor.getId(), ShopActionPayload.BUY_BACK, sale.id(), 1, sale.price()), from(player));
        expect(helper, 0, carried(player, gems), "diamonds handed back through the shop route");
        expect(helper, 3, shelf(player, gems), "diamonds still on the shelf");
        expect(helper, purse, Wallet.value(purse(player)), "purse after the forged buy-back");
        if (RecentSales.find(player, vendor.vendor(), sale.id()) == null)
        {
            helper.fail("the forged buy-back used up the real one");
        }
        act(player, vendor, ServiceActionPayload.BUY_BACK, sale.id(), sale.price());
        expect(helper, 3, carried(player, gems), "diamonds after the real buy-back");
        expect(helper, 0, shelf(player, gems), "diamonds on the shelf after the real buy-back");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void hdvSellAllSkipsTheHotbar(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, "commissaire_priseur");
        final ServerPlayer player = customer(helper, 0);
        final var items = player.getInventory().items;
        items.set(0, new ItemStack(Items.DIAMOND_SWORD));
        items.set(1, new ItemStack(Items.EMERALD, 3));
        player.getInventory().selected = 0;
        items.set(10, new ItemStack(Items.TORCH, 32));
        items.set(11, new ItemStack(Items.DIAMOND, 3));
        items.set(12, new ItemStack(Items.IRON_INGOT, 5));
        final long total = Services.BY_VENDOR.get("commissaire_priseur").state(player, vendor, "HdV", null, true).sellAllTotal();
        expect(helper, 3 * Appraisal.unit(new ItemStack(Items.DIAMOND)) + 5 * Appraisal.unit(new ItemStack(Items.IRON_INGOT)), total, "« Tout vendre » total shown");
        act(player, vendor, ServiceActionPayload.SELL_ALL, 0, total + 1);
        expect(helper, 3, count(player, Items.DIAMOND), "diamonds kept after a stale total");
        expect(helper, 0, Wallet.value(purse(player)), "purse after a stale total");
        act(player, vendor, ServiceActionPayload.SELL_ALL, 0, total);
        expect(helper, 0, count(player, Items.DIAMOND), "diamonds left in the bag after « Tout vendre »");
        expect(helper, 0, count(player, Items.IRON_INGOT), "iron left in the bag after « Tout vendre »");
        expect(helper, 1, count(player, Items.DIAMOND_SWORD), "the held sword");
        expect(helper, 3, count(player, Items.EMERALD), "emeralds of the hotbar");
        expect(helper, 32, count(player, Items.TORCH), "torches only worth the default price");
        expect(helper, total, Wallet.value(purse(player)), "purse after « Tout vendre »");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void noVendorRegisteredTwice(final GameTestHelper helper)
    {
        // What BoutiquesTests does before each vendor: the same behaviours again are not duplicates
        fr.kodistan.interregne.cite.boutiques.Boutiques.register();
        if (!ShopBehaviour.DUPLICATES.isEmpty())
        {
            helper.fail("vendors registered twice with different behaviours: " + ShopBehaviour.DUPLICATES);
        }
        if (!(ShopBehaviour.of("banquier") instanceof fr.kodistan.interregne.cite.centre.Banquier))
        {
            helper.fail("the banker is not the Imperial Bank's: " + ShopBehaviour.of("banquier").getClass().getName());
        }
        helper.succeed();
    }

    // ---- the forge (SudShops, the smith's shop window) ----

    @GameTest(template = "empty")
    public static void repairingThenSellingNeverMakesMoney(final GameTestHelper helper)
    {
        for (final Item item : new Item[] {Items.ELYTRA, Items.DIAMOND_SWORD, Items.IRON_PICKAXE, Items.NETHERITE_CHESTPLATE, Items.TRIDENT})
        {
            final ItemStack damaged = new ItemStack(item);
            damaged.setDamageValue(damaged.getMaxDamage() - 1);
            final ItemStack whole = new ItemStack(item);
            final long repair = SudShops.repairPrice(damaged);
            final long gain = Appraisal.unit(whole) - Appraisal.unit(damaged);
            if (repair <= gain)
            {
                helper.fail(item + ": the smith asks " + repair + " but the repair adds " + gain + " to what the Empire pays");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void onlyOneSmith(final GameTestHelper helper)
    {
        if (Services.BY_VENDOR.containsKey(SudShops.SMITH))
        {
            helper.fail("the forgeron is still a Services vendor: two windows for one smith");
        }
        final ShopBehaviour behaviour = ShopBehaviour.of(SudShops.SMITH);
        if (behaviour.getClass().getEnclosingClass() != SudShops.class)
        {
            helper.fail("the forgeron behaves as " + behaviour.getClass().getName() + ", not as the smith of SudShops");
        }
        final ShopkeeperEntity vendor = vendor(helper, SudShops.SMITH);
        if (behaviour.interact(customer(helper, 0), vendor))
        {
            helper.fail("a right-click on the forgeron must open his shop window");
        }
        helper.succeed();
    }

    // ---- the stables (SudShops, the stable-master's shop window) ----
}
