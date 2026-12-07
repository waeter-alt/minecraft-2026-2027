package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.services.Appraisal;
import fr.kodistan.interregne.cite.services.Forge;
import fr.kodistan.interregne.cite.services.ResaleStock;
import fr.kodistan.interregne.cite.services.ServiceActionPayload;
import fr.kodistan.interregne.cite.services.ServiceData;
import fr.kodistan.interregne.cite.services.Services;
import fr.kodistan.interregne.cite.shop.ShopActionPayload;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopCatalogs;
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
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
        expect(helper, 5, SudShops.HORSES.size(), "horses in the stables");
        expect(helper, 20, Appraisal.unit(new ItemStack(Items.DIAMOND)), "price of a diamond");
        helper.succeed();
    }

    /** The prices of the horse lines in the shipped catalogue (read from the jar: a GameTest may have put its own in ShopCatalogs). */
    private static List<Long> shippedHorsePrices()
    {
        try (InputStream in = ServicesTests.class.getResourceAsStream("/data/interregne/cite_shops/" + SudShops.STABLE + ".json"))
        {
            if (in == null)
            {
                throw new IllegalStateException("no shipped catalogue for " + SudShops.STABLE);
            }
            final List<Long> prices = new ArrayList<>();
            for (final JsonElement offer : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("offres"))
            {
                if (prices.size() < SudShops.HORSES.size())
                {
                    prices.add(offer.getAsJsonObject().get("prix").getAsLong());
                }
            }
            return prices;
        }
        catch (final java.io.IOException e)
        {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = "empty")
    public static void paradeHorseBeatsTheOthersOnEveryNumber(final GameTestHelper helper)
    {
        final List<SudShops.HorseSpec> horses = SudShops.HORSES;
        final List<Long> prices = shippedHorsePrices();
        final SudShops.HorseSpec parade = horses.stream().filter(SudShops::parade).findFirst().orElseThrow();
        final long paradePrice = prices.get(horses.indexOf(parade));
        for (int i = 0; i < horses.size(); i++)
        {
            final SudShops.HorseSpec other = horses.get(i);
            if (other != parade && (other.speed() >= parade.speed() || other.jump() >= parade.jump() || other.health() >= parade.health() || prices.get(i) >= paradePrice))
            {
                helper.fail(other.name() + " is not strictly weaker and cheaper than the parade horse");
            }
        }
        long previous = 0;
        for (final long price : prices)
        {
            if (price <= previous)
            {
                helper.fail("horses must be listed from the cheapest to the dearest");
            }
            previous = price;
        }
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

    // ---- the forge ----

    private static ItemStack worn(final Item item, final int damage)
    {
        final ItemStack stack = new ItemStack(item);
        stack.setDamageValue(damage);
        return stack;
    }

    @GameTest(template = "empty")
    public static void forgeRepairsForTheQuotedPriceAndNothingElse(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, "forgeron");
        final ServerPlayer player = customer(helper, 500);
        final int slot = 20;
        player.getInventory().items.set(slot, worn(Items.IRON_SWORD, 100));
        // 100 points at 0.05, common: 5 Couronnes
        act(player, vendor, ServiceActionPayload.REPAIR, slot, 5);
        expect(helper, 0, player.getInventory().getItem(slot).getDamageValue(), "damage after the repair");
        expect(helper, 495, Wallet.value(purse(player)), "purse after the repair");
        expect(helper, 1, count(player, Items.IRON_SWORD), "swords carried (no copy made)");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void forgeRarityRaisesThePrice(final GameTestHelper helper)
    {
        final long common = Forge.price(worn(Items.DIAMOND_SWORD, 400));
        final long rare = Forge.price(worn(Items.ELYTRA, 400));
        if (rare <= common)
        {
            helper.fail("an elytra (uncommon) at 400 damage costs " + rare + ", not more than a diamond sword's " + common);
        }
        expect(helper, 20, common, "400 damage on a common item");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void repairingThenSellingNeverMakesMoney(final GameTestHelper helper)
    {
        for (final Item item : new Item[] {Items.ELYTRA, Items.DIAMOND_SWORD, Items.IRON_PICKAXE, Items.NETHERITE_CHESTPLATE})
        {
            final ItemStack damaged = worn(item, item.getDefaultInstance().getMaxDamage() - 1);
            final long repair = Forge.price(damaged);
            final long gain = Appraisal.unit(worn(item, 0)) - Appraisal.unit(damaged);
            if (repair <= gain)
            {
                helper.fail(item + ": repair costs " + repair + " but adds " + gain + " to what the Empire pays");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void forgeShortPurseOrStaleQuoteRepairsNothing(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, "forgeron");
        final ServerPlayer player = customer(helper, 4);
        player.getInventory().items.set(20, worn(Items.IRON_SWORD, 100));
        act(player, vendor, ServiceActionPayload.REPAIR, 20, 5);
        expect(helper, 100, player.getInventory().getItem(20).getDamageValue(), "damage with a purse of 4 for a price of 5");
        expect(helper, 4, Wallet.value(purse(player)), "purse too short");
        Wallet.give(purse(player), 50, stack -> helper.fail("overflow"));
        act(player, vendor, ServiceActionPayload.REPAIR, 20, 1);
        expect(helper, 100, player.getInventory().getItem(20).getDamageValue(), "damage after a stale quote");
        expect(helper, 54, Wallet.value(purse(player)), "purse after a stale quote");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void forgeRepairsEverythingWornForTheSumOfTheQuotes(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, "forgeron");
        final ServerPlayer player = customer(helper, 200);
        player.getInventory().items.set(20, worn(Items.IRON_SWORD, 100));
        player.getInventory().items.set(21, worn(Items.IRON_PICKAXE, 40));
        player.getInventory().armor.set(2, worn(Items.IRON_CHESTPLATE, 80));
        // 5 + 2 + 4 = 11 Couronnes
        act(player, vendor, ServiceActionPayload.REPAIR, ServiceActionPayload.ALL, 11);
        for (final ItemStack stack : List.of(player.getInventory().getItem(20), player.getInventory().getItem(21), player.getInventory().armor.get(2)))
        {
            expect(helper, 0, stack.getDamageValue(), "damage of " + stack.getHoverName().getString());
        }
        expect(helper, 189, Wallet.value(purse(player)), "purse after repairing everything");
        helper.succeed();
    }

    // ---- the stables (SudShops, the stable-master's shop window) ----

    /** What the stables' lines cost in these tests: the shipped catalogue's prices, put back for the stable-master. */
    private static final long[] HORSE_PRICES = {480, 900, 1_500, 2_400, 4_000};

    /**
     * Puts the five horse lines back in the stable-master's catalogue and buys line {@code index}, in the same tick: another
     * GameTest (SudShopTests) puts its own catalogue under the same vendor id.
     */
    private static void buyHorse(final ServerPlayer player, final ShopkeeperEntity vendor, final int index)
    {
        final List<ShopCatalog.Offer> offers = new ArrayList<>();
        for (int i = 0; i < HORSE_PRICES.length; i++)
        {
            offers.add(new ShopCatalog.Offer(i, new ItemStack(Items.SADDLE), HORSE_PRICES[i], -1, 0));
        }
        ShopCatalogs.put(new ShopCatalog(SudShops.STABLE, "Palefrenier", offers, List.of()));
        ShopService.onAction(new ShopActionPayload(vendor.getId(), ShopActionPayload.BUY, index), from(player));
    }

    private static List<Horse> horsesAround(final GameTestHelper helper, final ServerPlayer player)
    {
        return helper.getLevel().getEntitiesOfClass(Horse.class, new AABB(player.blockPosition()).inflate(8));
    }

    @GameTest(template = "empty")
    public static void onlyOneHorseVendor(final GameTestHelper helper)
    {
        if (Services.BY_VENDOR.containsKey(SudShops.STABLE))
        {
            helper.fail("the palefrenier is still a Services vendor: two windows for one horse vendor");
        }
        final ShopBehaviour behaviour = ShopBehaviour.of(SudShops.STABLE);
        if (behaviour.getClass().getEnclosingClass() != SudShops.class)
        {
            helper.fail("the palefrenier behaves as " + behaviour.getClass().getName() + ", not as the stables of SudShops");
        }
        final ShopkeeperEntity vendor = vendor(helper, SudShops.STABLE);
        if (behaviour.interact(customer(helper, 0), vendor))
        {
            helper.fail("a right-click on the palefrenier must open his shop window");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stablesGiveATamedSaddledNamedHorseForItsPrice(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, SudShops.STABLE);
        final ServerPlayer player = customer(helper, 1_000);
        final SudShops.HorseSpec alezan = SudShops.HORSES.get(1);
        buyHorse(player, vendor, 1);
        helper.runAfterDelay(2, () -> {
            expect(helper, 1_000 - HORSE_PRICES[1], Wallet.value(purse(player)), "purse after buying the " + alezan.name());
            final List<Horse> horses = horsesAround(helper, player);
            expect(helper, 1, horses.size(), "horses that appeared");
            final Horse horse = horses.getFirst();
            if (!horse.isTamed() || !player.getUUID().equals(horse.getOwnerUUID()))
            {
                helper.fail("the horse is not tamed and owned by the buyer");
            }
            if (!horse.isSaddled())
            {
                helper.fail("the horse has no saddle");
            }
            if (!fr.kodistan.interregne.cite.services.Robes.COATS.get(1).equals(fr.kodistan.interregne.cite.services.Robes.coat(horse)))
            {
                helper.fail("the horse does not wear the stables' coat: " + fr.kodistan.interregne.cite.services.Robes.coat(horse));
            }
            if (horse.getCustomName() == null || !horse.getCustomName().getString().equals(alezan.name() + " de client-service"))
            {
                helper.fail("the horse is not named after the buyer: " + horse.getCustomName());
            }
            if (Math.abs(horse.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) - alezan.speed()) > 1e-9 || Math.abs(horse.getAttributeBaseValue(Attributes.JUMP_STRENGTH) - alezan.jump()) > 1e-9
                  || Math.abs(horse.getMaxHealth() - alezan.health()) > 1e-6 || horse.getHealth() != horse.getMaxHealth())
            {
                helper.fail("the horse does not have the stables' numbers");
            }
            if (!helper.getLevel().getBlockState(horse.blockPosition().below()).isSolid() || !helper.getLevel().noCollision(horse))
            {
                helper.fail("the horse did not appear on a free spot over solid ground");
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void paradeHorseWearsItsLookAndItsGold(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, SudShops.STABLE);
        final ServerPlayer player = customer(helper, 10_000);
        final int last = SudShops.HORSES.size() - 1;
        final SudShops.HorseSpec parade = SudShops.HORSES.get(last);
        buyHorse(player, vendor, last);
        helper.runAfterDelay(2, () -> {
            final Horse horse = horsesAround(helper, player).getFirst();
            // The stables' own coat is drawn over the vanilla one; the vanilla markings would show through it, so they go
            if (horse.getVariant() != parade.coat() || horse.getMarkings() != net.minecraft.world.entity.animal.horse.Markings.NONE
                  || !fr.kodistan.interregne.cite.services.Robes.COATS.get(last).equals(fr.kodistan.interregne.cite.services.Robes.coat(horse)))
            {
                helper.fail("the parade horse has coat " + horse.getVariant() + "/" + horse.getMarkings() + ", robe " + fr.kodistan.interregne.cite.services.Robes.coat(horse));
            }
            if (!horse.getBodyArmorItem().is(Items.GOLDEN_HORSE_ARMOR))
            {
                helper.fail("the parade horse wears no golden armor");
            }
            expect(helper, 10_000 - HORSE_PRICES[last], Wallet.value(purse(player)), "purse after the parade horse");
            helper.succeed();
        });
    }

    /**
     * A short purse, a buyer out of reach and a line that no longer exists (the shop window sends no quote: a stale window
     * shows up as an index the catalogue no longer has) cost nothing and give no horse.
     */
    @GameTest(template = "empty")
    public static void stablesSellNothingToAPoorOrDistantOrStaleBuyer(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = vendor(helper, SudShops.STABLE);
        final long price = HORSE_PRICES[0];
        final ServerPlayer poor = customer(helper, price - 1);
        buyHorse(poor, vendor, 0);
        final ServerPlayer stale = customer(helper, 5_000);
        buyHorse(stale, vendor, 99);
        final ServerPlayer far = customer(helper, 5_000);
        far.moveTo(far.getX() + 30, far.getY(), far.getZ());
        buyHorse(far, vendor, 0);
        final String refusal = ShopBehaviour.of(SudShops.STABLE).refuse(far, vendor, ShopCatalogs.get(SudShops.STABLE).offer(0));
        if (refusal == null)
        {
            helper.fail("the stable-master does not refuse a buyer out of reach");
        }
        helper.runAfterDelay(2, () -> {
            expect(helper, price - 1, Wallet.value(purse(poor)), "purse too short");
            expect(helper, 5_000, Wallet.value(purse(stale)), "purse after a stale line");
            expect(helper, 5_000, Wallet.value(purse(far)), "purse of a buyer out of reach");
            expect(helper, 0, horsesAround(helper, poor).size(), "horses given for nothing");
            helper.succeed();
        });
    }
}
