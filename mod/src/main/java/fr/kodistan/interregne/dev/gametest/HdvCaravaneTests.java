package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.services.Appraisal;
import fr.kodistan.interregne.cite.services.HdvLedger;
import fr.kodistan.interregne.cite.services.ResaleStock;
import fr.kodistan.interregne.cite.services.ServiceActionPayload;
import fr.kodistan.interregne.cite.services.Services;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Goods sold to the Hôtel des Ventes by road: the caravan carries them at the Empire's fixed price quoted at departure,
 * pays the town's treasury that price on arrival and shelves the goods; a player then buys one, dearer, and the margin
 * goes to the imperial Treasury. A pillaged caravan drops its goods, and the goods survive a save.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class HdvCaravaneTests
{
    private static final AtomicInteger NEXT_COLONY = new AtomicInteger(9_400);
    private static final BlockPos VENDOR = new BlockPos(2, 1, 2);

    private HdvCaravaneTests()
    {
    }

    private static IColony colony(final int id)
    {
        return (IColony) Proxy.newProxyInstance(HdvCaravaneTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> id;
            case "getDimension" -> Level.OVERWORLD;
            case "getName" -> "Ville d'essai " + id;
            case "getCenter" -> BlockPos.ZERO;
            case "hashCode" -> id;
            case "equals" -> proxy == args[0];
            case "toString" -> "ville d'essai " + id;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private static long[] road(final GameTestHelper helper, final int cells)
    {
        final long[] path = new long[cells];
        for (int i = 0; i < cells; i++)
        {
            path[i] = helper.absolutePos(new BlockPos(i / 2, 1, 2)).asLong();
        }
        return path;
    }

    private static long shelf(final MinecraftServer server, final ItemStack item)
    {
        return ResaleStock.get(server).lots().stream().filter(lot -> ItemStack.isSameItemSameComponents(lot.item(), item)).mapToLong(ResaleStock.Lot::count).sum();
    }

    private static ServerPlayer customer(final GameTestHelper helper, final long money)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "client-hdv"));
        final BlockPos at = helper.absolutePos(VENDOR.east(2));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.getInventory().clearContent();
        Wallet.give(new PlayerMainInvWrapper(player.getInventory()), money, stack -> helper.fail("the starting purse overflowed"));
        return player;
    }

    private static ShopkeeperEntity auctioneer(final GameTestHelper helper)
    {
        final ShopkeeperEntity vendor = ShopEntities.VENDEUR.get().create(helper.getLevel());
        if (vendor == null)
        {
            throw new IllegalStateException("no vendor entity type");
        }
        vendor.setVendor("commissaire_priseur");
        final BlockPos pos = helper.absolutePos(VENDOR);
        vendor.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        helper.getLevel().addFreshEntity(vendor);
        return vendor;
    }

    private static IPayloadContext from(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(HdvCaravaneTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    @GameTest(template = "empty")
    public static void aCaravanOfGoodsIsBoughtAtItsQuoteThenResoldDearer(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final IColony colony = colony(NEXT_COLONY.incrementAndGet());
        final Contracts contracts = Contracts.get(server);
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        // Ender pearls: no other test sells them, so the shelf tells what this caravan brought
        final ItemStack pearl = new ItemStack(Items.ENDER_PEARL);
        final List<ItemStack> load = List.of(new ItemStack(Items.ENDER_PEARL, 10), new ItemStack(Items.IRON_INGOT, 20));
        final long quote = Contracts.priceOf(load);
        if (quote != 10 * Appraisal.unit(pearl) + 20 * Appraisal.unit(new ItemStack(Items.IRON_INGOT)))
        {
            helper.fail("the quote must be the Empire's fixed price of each good: " + quote);
            return;
        }
        final long shelfBefore = shelf(server, pearl);
        final long ledgerBefore = HdvLedger.get(server).today().boughtUnits();
        final Contract contract = contracts.dispatchHotelVentes(colony.getID(), load, road(helper, 6));
        if (!contract.imperial() || !contract.hotelVentes() || contract.state != Contract.TRANSIT || contract.total() != quote || contract.quantity != 30)
        {
            contracts.all().remove(contract);
            helper.fail("the caravan must be on the road at once with its quote: total " + contract.total() + ", units " + contract.quantity);
            return;
        }
        final long paid = Contracts.settle(server, colony, contract);
        contracts.all().remove(contract);
        if (paid != quote || treasury.balance(colony) != quote)
        {
            helper.fail("the town's treasury must get the quote " + quote + ": paid " + paid + ", treasury " + treasury.balance(colony));
            return;
        }
        if (shelf(server, pearl) != shelfBefore + 10 || !contract.goods.isEmpty())
        {
            helper.fail("the 10 pearls must be on the shelves: " + (shelf(server, pearl) - shelfBefore));
            return;
        }
        if (HdvLedger.get(server).today().boughtUnits() != ledgerBefore + 30)
        {
            helper.fail("the ledger must count the 30 objects bought");
            return;
        }
        // A player buys one pearl back: dearer than the Empire paid, the margin to the Treasury
        final ShopkeeperEntity vendor = auctioneer(helper);
        final long ask = Appraisal.resale(pearl);
        final ServerPlayer player = customer(helper, ask);
        final int lot = ResaleStock.get(server).lots().stream().filter(l -> ItemStack.isSameItemSameComponents(l.item(), pearl)).findFirst().orElseThrow().id();
        final long treasuryBefore = Empire.get(server).treasury();
        Services.onAction(new ServiceActionPayload(vendor.getId(), ServiceActionPayload.BUY_LOT, lot, ask), from(player));
        if (player.getInventory().countItem(Items.ENDER_PEARL) != 1 || Wallet.value(new PlayerMainInvWrapper(player.getInventory())) != 0)
        {
            helper.fail("the player must have paid " + ask + " for one pearl");
            return;
        }
        if (ask <= Appraisal.unit(pearl) || Empire.get(server).treasury() != treasuryBefore + ask - Appraisal.unit(pearl))
        {
            helper.fail("the imperial Treasury must get the margin " + (ask - Appraisal.unit(pearl)) + ", got " + (Empire.get(server).treasury() - treasuryBefore));
            return;
        }
        if (shelf(server, pearl) != shelfBefore + 9)
        {
            helper.fail("one pearl must have left the shelves");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aCaravanOfGoodsThatArrivesSettlesOnItsOwn(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final Contracts contracts = Contracts.get(server);
        final ItemStack shell = new ItemStack(Items.NAUTILUS_SHELL);
        final long before = shelf(server, shell);
        final Contract contract = contracts.dispatchHotelVentes(NEXT_COLONY.incrementAndGet(), List.of(shell.copyWithCount(3)), road(helper, 6));
        contract.progress = contract.path.length - 2;
        helper.succeedWhen(() -> {
            helper.assertTrue(contracts.byId(contract.id) == null, "the caravan must have arrived and been settled");
            helper.assertTrue(shelf(server, shell) == before + 3, "the 3 shells must be on the shelves after the tick");
        });
    }

    @GameTest(template = "empty")
    public static void aPillagedCaravanOfGoodsDropsThem(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Contracts contracts = Contracts.get(level.getServer());
        for (int x = -2; x < 14; x++)
        {
            for (int z = -2; z < 12; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        final Contract contract = contracts.dispatchHotelVentes(NEXT_COLONY.incrementAndGet(), List.of(new ItemStack(Items.GHAST_TEAR, 70)), road(helper, 20));
        final BlockPos at = helper.absolutePos(new BlockPos(3, 1, 3));
        contracts.plunder(level, contract, at, id -> null, null);
        final int tears = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(4)).stream().filter(item -> item.getItem().is(Items.GHAST_TEAR))
                            .mapToInt(item -> item.getItem().getCount()).sum();
        if (contracts.byId(contract.id) != null || tears != 70)
        {
            contracts.all().remove(contract);
            helper.fail("a pillaged caravan must end and drop its 70 tears, dropped " + tears);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aCaravanOfGoodsSurvivesASave(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final Contracts contracts = Contracts.get(server);
        final ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.setDamageValue(300);
        final Contract contract = contracts.dispatchHotelVentes(NEXT_COLONY.incrementAndGet(), List.of(sword, new ItemStack(Items.DIAMOND, 5)), road(helper, 6));
        final CompoundTag saved = contracts.save(new CompoundTag(), server.registryAccess());
        contracts.all().remove(contract);
        final Contracts loaded = Contracts.loadForTests(saved, server.registryAccess());
        final Contract back = loaded.byId(contract.id);
        if (back == null || !back.hotelVentes() || back.fixedTotal != contract.fixedTotal || back.goods.size() != 2
            || !ItemStack.isSameItemSameComponents(back.goods.getFirst(), sword) || back.goods.get(1).getCount() != 5)
        {
            helper.fail("the caravan's goods and price must come back from a save");
            return;
        }
        if (Crate.byId(back.crate) != null)
        {
            helper.fail("a caravan of goods is not a crate caravan");
            return;
        }
        helper.succeed();
    }
}
