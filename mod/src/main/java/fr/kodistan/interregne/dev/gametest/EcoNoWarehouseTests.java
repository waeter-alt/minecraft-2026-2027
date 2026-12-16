package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.economy.RegionalTreasury;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ECO-07: a caravan never waits forever at a buyer with no warehouse. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcoNoWarehouseTests
{
    private EcoNoWarehouseTests()
    {
    }

    /**
     * ECO-07: a caravan waiting at a buyer who no longer has a warehouse does not wait forever: after a few checks the
     * contract is cancelled, the crates go back, the price goes back to the buyer.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aCaravanWithNoWarehouseToDeliverToTurnsBack(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final Contracts contracts = Contracts.get(server);
        final IColony seller = EcoTests.colony(9641, EcoTests.permissions());
        final IColony buyer = EcoTests.colony(9642, EcoTests.permissions());
        EcoTests.drain(treasury, seller);
        EcoTests.drain(treasury, buyer);
        final java.util.function.IntFunction<IColony> colonies = i -> i == 9641 ? seller : i == 9642 ? buyer : null;
        final BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        final Contract contract = EcoCaravanLossTests.caravan(9_641_001, 9641, 9642, at);
        contracts.all().add(contract);

        boolean done = false;
        for (int check = 0; check < 5 && !done; check++)
        {
            done = contracts.deliver(server, helper.getLevel(), contract, colonies);
        }
        contracts.all().remove(contract);
        EcoTests.check(helper, done, "the contract must end instead of waiting forever");
        EcoTests.expect(helper, 64 * 5, treasury.balance(buyer), "the buyer gets its price back");
        EcoTests.expect(helper, 0, treasury.balance(seller), "the seller is not paid for crates never delivered");
        EcoTests.expect(helper, 64, EcoCaravanLossTests.pickUpCrates(helper, at), "the crates go back to the seller (no warehouse there either: on the ground)");
        EcoTests.drain(treasury, buyer);
        helper.succeed();
    }
}
