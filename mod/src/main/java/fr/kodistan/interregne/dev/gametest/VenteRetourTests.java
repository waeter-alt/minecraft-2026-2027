package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.ImperialMarket;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.function.IntFunction;

/**
 * A sale to the Empire once it is delivered: paid once, its place at the Relais free at once, the cart walking home empty
 * (nothing to pillage), across a restart too. The town is a stand-in; the caravan is ticked by hand, out of the server's list.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class VenteRetourTests
{
    private VenteRetourTests()
    {
    }

    private static long[] road(final GameTestHelper helper)
    {
        final long[] path = new long[6];
        for (int i = 0; i < path.length; i++)
        {
            path[i] = helper.absolutePos(new BlockPos(1 + i, 2, 3)).asLong();
        }
        return path;
    }

    private static boolean tick(final GameTestHelper helper, final Contracts contracts, final Contract contract, final IntFunction<IColony> colonies)
    {
        return contracts.tickVente(helper.getLevel().getServer(), helper.getLevel(), contract, 1.0, false, colonies);
    }

    @GameTest(template = "empty")
    public static void uneVenteEstPayeeUneFoisPuisLaCharretteRentreAVide(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final ImperialMarket market = ImperialMarket.get(server);
        final Contracts contracts = Contracts.get(server);
        final int before = market.stock(Crate.PIERRE);
        final int id = 9_781;
        final IColony town = EcoTests.colony(id, EcoTests.permissions());
        EcoTests.drain(treasury, town);
        final IntFunction<IColony> colonies = i -> i == id ? town : null;
        final long[] path = road(helper);
        final Contract contract = contracts.dispatchImperial(server, id, Crate.PIERRE, 8, path);
        try
        {
            EcoTests.expect(helper, 1, contracts.occupied(id), "places taken on the way out");
            for (int i = 0; i < 4; i++)
            {
                EcoTests.check(helper, !tick(helper, contracts, contract, colonies), "still on the way out");
            }
            EcoTests.expect(helper, 0, treasury.balance(town), "nothing is paid before the city");
            final long price = market.sellTotal(Crate.PIERRE, 8);
            EcoTests.check(helper, !tick(helper, contracts, contract, colonies), "the caravan goes home once it has sold");
            EcoTests.expect(helper, price, treasury.balance(town), "paid at the city, at the price of that moment");
            EcoTests.expect(helper, before + 8, market.stock(Crate.PIERRE), "the crates join the Empire's stock");
            EcoTests.check(helper, contract.retourAVide() && contract.carried() == 0 && contract.path[0] == path[path.length - 1], "home by the same road, empty");
            EcoTests.expect(helper, 0, contracts.occupied(id), "places taken once delivered");

            // A restart half way home: neither paid again nor back to its way out
            tick(helper, contracts, contract, colonies);
            final CompoundTag saved = contracts.save(new CompoundTag(), helper.getLevel().registryAccess());
            final Contracts reloaded = Contracts.loadForTests(saved, helper.getLevel().registryAccess());
            final Contract back = reloaded.byId(contract.id);
            EcoTests.check(helper, back != null && back.retourAVide() && back.progress == contract.progress, "the way home must come back from the save");
            EcoTests.expect(helper, 0, reloaded.occupied(id), "places taken after the restart");
            int ticks = 0;
            while (!tick(helper, reloaded, back, colonies))
            {
                EcoTests.check(helper, ++ticks < 10, "the cart never gets home");
            }
            EcoTests.expect(helper, price, treasury.balance(town), "the treasury once the cart is home");
            EcoTests.expect(helper, before + 8, market.stock(Crate.PIERRE), "the Empire's stock once the cart is home");
        }
        finally
        {
            contracts.all().remove(contract);
            market.setStock(Crate.PIERRE, before);
            EcoTests.drain(treasury, town);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void uneCaravaneDeMarchandisesRentreAussiAVide(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final Contracts contracts = Contracts.get(server);
        final int id = 9_782;
        final IColony town = EcoTests.colony(id, EcoTests.permissions());
        EcoTests.drain(treasury, town);
        final Contract contract = contracts.dispatchHotelVentes(id, List.of(new ItemStack(Items.DIAMOND, 3)), road(helper));
        final long price = contract.total();
        try
        {
            contract.progress = contract.path.length - 2;
            EcoTests.check(helper, !tick(helper, contracts, contract, i -> town), "it goes home once it has sold");
            EcoTests.check(helper, contract.retourAVide() && contract.goods.isEmpty(), "empty on the way home");
            for (int i = 0; i < 4; i++)
            {
                EcoTests.check(helper, !tick(helper, contracts, contract, i2 -> town), "still on the way home");
            }
            EcoTests.check(helper, tick(helper, contracts, contract, i -> town), "over once home");
            EcoTests.expect(helper, price, treasury.balance(town), "paid once");
        }
        finally
        {
            contracts.all().remove(contract);
            EcoTests.drain(treasury, town);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rienAPillerSurUneCharretteVide(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final RegionalTreasury treasury = RegionalTreasury.get(level.getServer());
        final Contracts contracts = Contracts.get(level.getServer());
        final int id = 9_783;
        final IColony town = EcoTests.colony(id, EcoTests.permissions());
        EcoTests.drain(treasury, town);
        final Contract contract = contracts.dispatchImperial(level.getServer(), id, Crate.PIERRE, 8, road(helper));
        contract.phase = Contract.RETOUR;
        contract.left = 0;
        contracts.plunder(level, contract, helper.absolutePos(new BlockPos(3, 2, 3)), i -> i == id ? town : null, null);
        final boolean gone = contracts.byId(contract.id) == null;
        contracts.all().remove(contract);
        final long dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(new BlockPos(3, 2, 3))).inflate(3), e -> Crate.of(e.getItem()) == Crate.PIERRE).size();
        EcoTests.check(helper, gone, "the empty caravan ends");
        EcoTests.expect(helper, 0, dropped, "crates dropped by an empty cart");
        EcoTests.expect(helper, 0, treasury.balance(town), "nothing paid for an empty cart");
        helper.succeed();
    }
}
