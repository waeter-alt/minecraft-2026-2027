package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ECO-05: a caravan lost after a partial delivery only loses what it still carries. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcoCaravanLossTests
{
    private EcoCaravanLossTests()
    {
    }

    static Contract caravan(final long id, final int seller, final int buyer, final BlockPos at)
    {
        final Contract contract = new Contract(id, seller, buyer, Crate.BOIS.id(), 64, 5);
        contract.state = Contract.WAITING;
        contract.escrow = contract.total();
        contract.path = new long[] {at.asLong(), at.asLong()};
        contract.progress = 1;
        contract.left = 64;
        return contract;
    }

    /** Crates lying around {@code at}, removed as they are counted. */
    static int pickUpCrates(final GameTestHelper helper, final BlockPos at)
    {
        int count = 0;
        for (final ItemEntity item : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3)))
        {
            count += item.getItem().getCount();
            item.discard();
        }
        return count;
    }

    /**
     * ECO-05: a caravan that already filed 40 of its 64 crates is pillaged, or turned back: only the 24 left drop or
     * go back, the buyer gets back the price of those 24 only, and the seller is paid for the 40 delivered.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aPartlyDeliveredCaravanOnlyLosesWhatIsLeft(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final Contracts contracts = Contracts.get(server);
        final IColony seller = EcoTests.colony(9631, EcoTests.permissions());
        final IColony buyer = EcoTests.colony(9632, EcoTests.permissions());
        EcoTests.drain(treasury, seller);
        EcoTests.drain(treasury, buyer);
        final java.util.function.IntFunction<IColony> colonies = i -> i == 9631 ? seller : i == 9632 ? buyer : null;
        final BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));

        final Contract pillaged = caravan(9_631_001, 9631, 9632, at);
        pillaged.left = 24;
        contracts.all().add(pillaged);
        contracts.plunder(helper.getLevel(), pillaged, at, colonies, null);
        EcoTests.expect(helper, 24, pickUpCrates(helper, at), "crates dropped by the pillaged caravan");
        EcoTests.expect(helper, 24 * 5, treasury.balance(buyer), "price given back to the buyer");
        EcoTests.expect(helper, 40 * 5, treasury.balance(seller), "price of the crates delivered, for the seller");
        EcoTests.check(helper, contracts.byId(pillaged.id) == null, "the pillaged contract ends");

        EcoTests.drain(treasury, seller);
        EcoTests.drain(treasury, buyer);
        final Contract turned = caravan(9_631_002, 9631, 9632, at);
        turned.left = 24;
        contracts.all().add(turned);
        contracts.abort(server, helper.getLevel(), turned, colonies);
        contracts.all().remove(turned);
        EcoTests.expect(helper, 24, pickUpCrates(helper, at), "crates sent back by the turned caravan (no warehouse: on the ground)");
        EcoTests.expect(helper, 24 * 5, treasury.balance(buyer), "price given back to the buyer after the turn back");
        EcoTests.expect(helper, 40 * 5, treasury.balance(seller), "price of the crates delivered before the turn back");

        EcoTests.drain(treasury, seller);
        EcoTests.drain(treasury, buyer);
        helper.succeed();
    }

    /**
     * A contract paid partly with coins, then broken or pillaged: the coins go back to the member who paid, the treasury
     * gets only its own part (manager, 2026-12-27).
     */
    @GameTest(template = "empty", batch = "eco_or_porte_rendu", timeoutTicks = 200)
    public static void theCoinsOfABrokenContractGoBackToWhoPaidThem(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final Contracts contracts = Contracts.get(server);
        final IColony seller = EcoTests.colony(9633, EcoTests.permissions());
        final IColony buyer = EcoTests.colony(9634, EcoTests.permissions());
        final java.util.function.IntFunction<IColony> colonies = i -> i == 9633 ? seller : i == 9634 ? buyer : null;
        final BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        final net.minecraft.server.level.ServerPlayer payer = ArenaSessionTests.join(helper, ArenaSessionTests.profile());
        final Runnable clean = () -> {
            EcoTests.drain(treasury, seller);
            EcoTests.drain(treasury, buyer);
            ArenaSessionTests.leave(payer);
        };
        ArenaPickupTests.step(clean, () -> {
            for (int cas = 0; cas < 2; cas++)
            {
                EcoTests.drain(treasury, seller);
                EcoTests.drain(treasury, buyer);
                final long before = SabotageBCaravaneTests.purse(payer);
                final Contract contract = caravan(9_633_001 + cas, 9633, 9634, at);
                contract.prixBourse = 200;
                contract.payeur = payer.getUUID();
                contracts.all().add(contract);
                if (cas == 0)
                {
                    contracts.plunder(helper.getLevel(), contract, at, colonies, null);
                }
                else
                {
                    contracts.abort(server, helper.getLevel(), contract, colonies);
                    contracts.all().remove(contract);
                }
                pickUpCrates(helper, at);
                EcoTests.expect(helper, before + 200, SabotageBCaravaneTests.purse(payer), "the payer's coins, case " + cas);
                EcoTests.expect(helper, 64 * 5 - 200, treasury.balance(buyer), "the treasury part, case " + cas);
            }
            clean.run();
            helper.succeed();
        });
    }
}
