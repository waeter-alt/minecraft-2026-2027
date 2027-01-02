package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateSink;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.region.ImperialMarket;
import fr.kodistan.interregne.tutorial.Tutorial;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.function.IntFunction;

/**
 * Buying crates from the Empire by the imperial road: paid at once from the regional treasury, taken from the Empire's
 * stock at once, an empty caravan out to the gate and a loaded one back to the town's warehouse. Pillaged on the way out
 * the town gets its price back and nothing drops; on the way back the crates drop and nothing comes back. The colonies are
 * stand-ins and the warehouse a {@link RackSink}: the GameTest server has no MineColonies colony.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ImperialAchatTests
{
    private ImperialAchatTests()
    {
    }

    private static long[] road(final GameTestHelper helper, final int cells)
    {
        final long[] path = new long[cells];
        for (int i = 0; i < cells; i++)
        {
            path[i] = helper.absolutePos(new BlockPos(1 + i, 2, 3)).asLong();
        }
        return path;
    }

    private static int inRacks(final RackSink sink, final Crate crate)
    {
        int count = 0;
        for (final ItemStackHandler rack : sink.racks)
        {
            count += CrateStores.count(rack, crate);
        }
        return count;
    }

    /** A town with this much in its treasury, and nothing else. */
    private static IColony town(final RegionalTreasury treasury, final int id, final long balance)
    {
        final IColony colony = EcoTests.colony(id, EcoTests.permissions());
        EcoTests.drain(treasury, colony);
        treasury.credit(colony, balance);
        return colony;
    }

    /**
     * The order: the price (counter price times the markup) leaves the treasury, the crates leave the Empire's stock, the
     * caravan leaves empty. Too poor, or the Empire short: refused, nothing taken.
     */
    @GameTest(template = "empty")
    public static void anOrderIsPaidAndTakesTheEmpiresStock(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final ImperialMarket market = ImperialMarket.get(server);
        final Contracts contracts = Contracts.get(server);
        final Crate crate = Crate.BRIQUE;
        final int before = market.stock(crate);
        market.setStock(crate, 40);
        final long prix = Contracts.prixAchatImperial(server, crate, 3);
        final long counter = market.buyTotal(crate, 3);
        final IColony town = town(treasury, 9701, prix + 7);
        try
        {
            EcoTests.check(helper, prix == Contract.prixAchat(counter, Contracts.imperialBuyMarkup()) && prix > counter,
              "the road must cost more than the counter: " + prix + " against " + counter);

            final IColony poor = town(treasury, 9702, prix - 1);
            EcoTests.check(helper, contracts.commanderImperial(server, null, poor, crate, 3, road(helper, 6)) != null, "a treasury one short must be refused");
            EcoTests.expect(helper, prix - 1, treasury.balance(poor), "a refusal takes nothing");
            EcoTests.expect(helper, 40, market.stock(crate), "a refusal leaves the Empire's stock");
            EcoTests.check(helper, contracts.commanderImperial(server, null, town, crate, 41, road(helper, 6)) != null, "more than the Empire has must be refused");

            final int count = contracts.all().size();
            final String refusal = contracts.commanderImperial(server, null, town, crate, 3, road(helper, 6));
            EcoTests.check(helper, refusal == null, "the order must pass: " + refusal);
            EcoTests.check(helper, contracts.all().size() == count + 1, "one caravan must be on the road");
            final Contract contract = contracts.all().get(contracts.all().size() - 1);
            contracts.all().remove(contract);
            EcoTests.expect(helper, 7, treasury.balance(town), "the price leaves the treasury at the order");
            EcoTests.expect(helper, 37, market.stock(crate), "the crates leave the Empire's stock at the order");
            EcoTests.check(helper, contract.achatImperial() && contract.buyer == 9701 && contract.phase == Contract.ALLER && contract.state == Contract.TRANSIT,
              "a purchase on its way out");
            EcoTests.expect(helper, prix, contract.prix, "the price paid is kept on the contract");
            EcoTests.expect(helper, 0, contract.escrow, "nothing is held in escrow");
            EcoTests.expect(helper, 0, contract.carried(), "the caravan leaves empty");
        }
        finally
        {
            market.setStock(crate, before);
        }
        helper.succeed();
    }

    /**
     * The whole trip: out along the road, turned round at the gate, back along the same road, and the crates filed in the
     * town's warehouse; the price stays paid.
     */
    @GameTest(template = "empty")
    public static void theCaravanGoesOutComesBackAndFilesTheCrates(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final ImperialMarket market = ImperialMarket.get(server);
        final Contracts contracts = Contracts.get(server);
        final Crate crate = Crate.BRIQUE;
        final int before = market.stock(crate);
        market.setStock(crate, 40);
        final IColony town = town(treasury, 9711, 0);
        final IntFunction<IColony> colonies = id -> id == 9711 ? town : null;
        final RackSink warehouse = RackSink.ready(4, 4);
        final long[] path = road(helper, 6);
        final Contract contract = contracts.orderImperial(server, 9711, crate, 5, path, 600);
        contracts.all().remove(contract);
        try
        {
            boolean done = false;
            int ticks = 0;
            while (contract.phase == Contract.ALLER && ticks++ < 20)
            {
                done = contracts.tickAchat(server, level, contract, 1.0, false, false, colonies, sink -> warehouse);
            }
            EcoTests.check(helper, !done && contract.phase == Contract.RETOUR, "at the gate the caravan turns round");
            EcoTests.check(helper, contract.path[0] == path[path.length - 1] && contract.path[contract.path.length - 1] == path[0], "the way back is the same road reversed");
            EcoTests.expect(helper, 5, contract.carried(), "loaded at the gate");
            EcoTests.expect(helper, 0, inRacks(warehouse, crate), "nothing filed before the way back");
            ticks = 0;
            while (!done && ticks++ < 20)
            {
                done = contracts.tickAchat(server, level, contract, 1.0, false, false, colonies, sink -> warehouse);
            }
            EcoTests.check(helper, done, "back at the town the caravan files its crates and ends");
            EcoTests.expect(helper, 5, inRacks(warehouse, crate), "the 5 crates in the warehouse");
            EcoTests.expect(helper, 0, treasury.balance(town), "nothing given back for a delivered purchase");
            EcoTests.expect(helper, 35, market.stock(crate), "the Empire's stock stays lowered");
        }
        finally
        {
            market.setStock(crate, before);
        }
        helper.succeed();
    }

    /**
     * From the order to the warehouse on the game's own clock: ordered as the Relais does (the counter price times the
     * markup taken from the treasury), one step of road per game tick out to the gate and back, and the crates filed in
     * the town's warehouse. The contract is taken off the server's list so only this test moves it (the server would look
     * for the town among MineColonies' colonies, which do not have it).
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void anOrderEndsWithTheCratesInTheTownsWarehouse(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final ImperialMarket market = ImperialMarket.get(server);
        final Contracts contracts = Contracts.get(server);
        final Crate crate = Crate.BRIQUE;
        final int before = market.stock(crate);
        market.setStock(crate, 40);
        final long prix = Contracts.prixAchatImperial(server, crate, 4);
        final IColony town = town(treasury, 9761, prix);
        final IntFunction<IColony> colonies = id -> id == 9761 ? town : null;
        final RackSink warehouse = RackSink.ready(4, 4);
        final long[] path = road(helper, 24);
        final int count = contracts.all().size();
        final String refusal = contracts.commanderImperial(server, null, town, crate, 4, path);
        if (refusal != null || contracts.all().size() != count + 1)
        {
            market.setStock(crate, before);
            helper.fail("the order must pass: " + refusal);
            return;
        }
        final Contract contract = contracts.all().get(contracts.all().size() - 1);
        contracts.all().remove(contract);
        final boolean[] over = {false};
        final int[] turnedAt = {-1};
        final int[] ticks = {0};
        helper.onEachTick(() ->
        {
            if (over[0])
            {
                return;
            }
            ticks[0]++;
            over[0] = contracts.tickAchat(server, level, contract, 1.0, false, true, colonies, sink -> warehouse);
            if (turnedAt[0] < 0 && contract.phase == Contract.RETOUR)
            {
                turnedAt[0] = ticks[0];
            }
        });
        helper.succeedWhen(() ->
        {
            EcoTests.check(helper, over[0], "the caravan is still on the road after " + ticks[0] + " ticks");
            EcoTests.check(helper, turnedAt[0] > 0 && turnedAt[0] < ticks[0], "the caravan must turn round at the gate before coming back");
            EcoTests.expect(helper, 4, inRacks(warehouse, crate), "the 4 crates in the town's warehouse");
            EcoTests.expect(helper, 0, treasury.balance(town), "the price stays paid");
            EcoTests.expect(helper, 36, market.stock(crate), "the Empire's stock stays lowered");
            InterregneMod.LOGGER.info("[GameTest achat] 4 × {} rangées à l'entrepôt de la ville d'essai #9761 après {} tics (demi-tour au tic {}), {} payés",
              crate.id(), ticks[0], turnedAt[0], prix);
            market.setStock(crate, before);
        });
    }

    /**
     * A full warehouse: the caravan waits at the door and files the rest when room is made, as a trade caravan does.
     */
    @GameTest(template = "empty")
    public static void aFullWarehouseMakesTheCaravanWait(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final Contracts contracts = Contracts.get(server);
        final ImperialMarket market = ImperialMarket.get(server);
        final int before = market.stock(Crate.BRIQUE);
        final IColony town = town(RegionalTreasury.get(server), 9716, 0);
        final RackSink full = RackSink.ready(1).put(0, 0, Crate.BOIS.stack(16));
        final Contract contract = contracts.orderImperial(server, 9716, Crate.BRIQUE, 2, road(helper, 3), 200);
        contracts.all().remove(contract);
        contract.phase = Contract.RETOUR;
        contract.progress = 1.5;
        try
        {
            final boolean done = contracts.tickAchat(server, level, contract, 1.0, false, false, id -> town, sink -> full);
            EcoTests.check(helper, !done && contract.state == Contract.WAITING, "a full warehouse: the caravan waits at the door");
            final RackSink room = RackSink.ready(2);
            EcoTests.check(helper, !contracts.tickAchat(server, level, contract, 1.0, false, false, id -> town, sink -> room), "no retry before its time");
            EcoTests.check(helper, contracts.tickAchat(server, level, contract, 1.0, false, true, id -> town, sink -> room), "room made: delivered at the next try");
            EcoTests.expect(helper, 2, inRacks(room, Crate.BRIQUE), "the crates filed once room was made");
        }
        finally
        {
            market.setStock(Crate.BRIQUE, before);
        }
        helper.succeed();
    }

    /**
     * Pillaged on the way out: the caravan was empty, nothing drops, the price goes back to the treasury and the crates to
     * the Empire.
     */
    @GameTest(template = "empty")
    public static void pillagedOnTheWayOutIsRefundedAndDropsNothing(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final ImperialMarket market = ImperialMarket.get(server);
        final Contracts contracts = Contracts.get(server);
        final Crate crate = Crate.BRIQUE;
        final int before = market.stock(crate);
        market.setStock(crate, 40);
        final IColony town = town(treasury, 9721, 0);
        final BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        final Contract contract = contracts.orderImperial(server, 9721, crate, 4, road(helper, 6), 360);
        contract.progress = 2.5;
        try
        {
            contracts.plunder(level, contract, at, id -> id == 9721 ? town : null, null);
            EcoTests.expect(helper, 0, EcoCaravanLossTests.pickUpCrates(helper, at), "nothing drops from an empty caravan");
            EcoTests.expect(helper, 360, treasury.balance(town), "the price goes back to the treasury");
            EcoTests.expect(helper, 40, market.stock(crate), "the crates go back to the Empire's stock");
            EcoTests.check(helper, contracts.byId(contract.id) == null, "the purchase ends");
        }
        finally
        {
            contracts.all().remove(contract);
            market.setStock(crate, before);
        }
        helper.succeed();
    }

    /**
     * Pillaged on the way back: the crates drop where it fell, nothing is given back, the Empire keeps its sale.
     */
    @GameTest(template = "empty")
    public static void pillagedOnTheWayBackDropsTheCratesWithoutRefund(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final ImperialMarket market = ImperialMarket.get(server);
        final Contracts contracts = Contracts.get(server);
        final Crate crate = Crate.BRIQUE;
        final int before = market.stock(crate);
        market.setStock(crate, 40);
        final IColony town = town(treasury, 9731, 0);
        final BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        final Contract contract = contracts.orderImperial(server, 9731, crate, 4, road(helper, 6), 360);
        contract.phase = Contract.RETOUR;
        contract.progress = 2.5;
        try
        {
            contracts.plunder(level, contract, at, id -> id == 9731 ? town : null, null);
            EcoTests.expect(helper, 4, EcoCaravanLossTests.pickUpCrates(helper, at), "the 4 crates drop where the caravan fell");
            EcoTests.expect(helper, 0, treasury.balance(town), "nothing given back once loaded");
            EcoTests.expect(helper, 36, market.stock(crate), "the Empire keeps its sale");
            EcoTests.check(helper, contracts.byId(contract.id) == null, "the purchase ends");
        }
        finally
        {
            contracts.all().remove(contract);
            market.setStock(crate, before);
        }
        helper.succeed();
    }

    /**
     * Turned back at the door (the warehouse is gone): nothing drops nor vanishes, the price goes back to the town and the
     * crates to the Empire.
     */
    @GameTest(template = "empty")
    public static void noWarehouseAnymoreGivesThePriceAndCratesBack(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final ImperialMarket market = ImperialMarket.get(server);
        final Contracts contracts = Contracts.get(server);
        final Crate crate = Crate.BRIQUE;
        final int before = market.stock(crate);
        market.setStock(crate, 40);
        final IColony town = town(treasury, 9741, 0);
        final RackSink none = new RackSink(CrateSink.Reach.NONE);
        final Contract contract = contracts.orderImperial(server, 9741, crate, 3, road(helper, 3), 300);
        contracts.all().remove(contract);
        contract.phase = Contract.RETOUR;
        contract.progress = 1.5;
        try
        {
            boolean done = contracts.tickAchat(server, level, contract, 1.0, false, false, id -> town, sink -> none);
            for (int i = 0; i < 5 && !done; i++)
            {
                done = contracts.tickAchat(server, level, contract, 1.0, false, true, id -> town, sink -> none);
            }
            EcoTests.check(helper, done, "a caravan with no warehouse to deliver to must end");
            EcoTests.expect(helper, 300, treasury.balance(town), "the price goes back to the treasury");
            EcoTests.expect(helper, 40, market.stock(crate), "the crates go back to the Empire");
        }
        finally
        {
            market.setStock(crate, before);
        }
        helper.succeed();
    }

    /**
     * A save in the middle of the way back: the phase, the price, the reversed road and the progress come back.
     */
    @GameTest(template = "empty")
    public static void aPurchaseOnTheRoadSurvivesASave(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final ImperialMarket market = ImperialMarket.get(server);
        final Contracts contracts = Contracts.get(server);
        final int before = market.stock(Crate.BRIQUE);
        final IColony town = town(RegionalTreasury.get(server), 9751, 0);
        final long[] path = road(helper, 6);
        final Contract contract = contracts.orderImperial(server, 9751, Crate.BRIQUE, 3, path, 270);
        try
        {
            for (int i = 0; i < 7; i++)
            {
                contracts.tickAchat(server, level, contract, 1.0, false, false, id -> town, sink -> RackSink.ready(2));
            }
            EcoTests.check(helper, contract.phase == Contract.RETOUR && contract.state == Contract.TRANSIT, "on the way back when saved");
            final CompoundTag saved = contracts.save(new CompoundTag(), level.registryAccess());
            final Contract back = Contracts.loadForTests(saved, level.registryAccess()).byId(contract.id);
            EcoTests.check(helper, back != null && back.achatImperial(), "the purchase must come back from the save");
            EcoTests.expect(helper, Contract.RETOUR, back.phase, "phase");
            EcoTests.expect(helper, 270, back.prix, "price paid");
            EcoTests.expect(helper, 3, back.carried(), "crates carried");
            EcoTests.check(helper, back.progress == contract.progress && back.path[0] == path[path.length - 1], "progress and reversed road");
        }
        finally
        {
            contracts.all().remove(contract);
            market.setStock(Crate.BRIQUE, before);
        }
        helper.succeed();
    }

    /**
     * The real thing, short of the road's survey: a MineColonies town with a real warehouse and rack, the order paid from
     * its regional treasury, and the server's own caravan tick (not a hand-driven one) taking the caravan out to the gate
     * and back until MineColonies' rack holds the crates. The log line « achat livré » is the in-game proof.
     */
    @GameTest(template = "empty", batch = "imperialAchatReel", timeoutTicks = 600)
    public static void aRealTownGetsItsCratesInItsWarehouse(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final ImperialMarket market = ImperialMarket.get(server);
        final Contracts contracts = Contracts.get(server);
        final Crate crate = Crate.BRIQUE;
        final int before = market.stock(crate);
        final ServerPlayer owner = ArenaSessionTests.player(helper);
        IColony town = null;
        Contract contract = null;
        try
        {
            town = AdminTests.town(helper, owner, "Achat livré", new BlockPos(2, 2, 2));
            final IBuilding warehouse = hut(helper, town, ModBlocks.blockHutWareHouse.defaultBlockState(), new BlockPos(8, 2, 2));
            final BlockPos rackPos = helper.absolutePos(new BlockPos(8, 2, 5));
            level.setBlock(rackPos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(rackPos, ModBlocks.blockRack.defaultBlockState(), Block.UPDATE_ALL);
            if (!(level.getBlockEntity(rackPos) instanceof AbstractTileEntityRack rack))
            {
                throw new GameTestAssertException("pas d'étagère MineColonies posée");
            }
            rack.updateItemStorage();
            warehouse.addContainerPosition(rackPos);
            EcoTests.check(helper, CrateStores.warehouse(town) == warehouse, "the town's warehouse must be the one just built");
            EcoTests.check(helper, CrateStores.rackRoom(town, crate) >= 5, "the rack must have room: " + CrateStores.rackRoom(town, crate));

            // The server's own restock, due at any moment, would move the stock during the trip: put off by ten minutes
            market.slideGameTime(12_000);
            market.setStock(crate, 40);
            final long prix = Contracts.prixAchatImperial(server, crate, 5);
            // The warehouse just built pays its own tutorial step now, not when the order moves the tutorial on
            Tutorial.advance(server, town, null);
            EcoTests.drain(treasury, town);
            treasury.credit(town, prix);
            final String refusal = contracts.commanderImperial(server, null, town, crate, 5, road(helper, 6));
            EcoTests.check(helper, refusal == null, "the order must pass: " + refusal);
            contract = contracts.all().get(contracts.all().size() - 1);
            EcoTests.check(helper, contract.achatImperial() && contract.buyer == town.getID(), "the caravan on the road is this town's purchase");
            EcoTests.expect(helper, 0, treasury.balance(town), "the price leaves the treasury at the order");
        }
        catch (final RuntimeException e)
        {
            cleanReal(helper, owner, town, contract, before);
            throw e;
        }
        final IColony buyer = town;
        final Contract order = contract;
        final long paid = order.prix;
        // Out and back over 5 cells each way at the configured pace, plus a margin
        helper.runAfterDelay(400, () -> {
            try
            {
                final int filed = CrateStores.count(CrateStores.warehouseRacks(buyer), crate);
                EcoTests.check(helper, contracts.byId(order.id) == null, "the caravan must be home and done (phase " + order.phase + ", progress " + order.progress
                                                                       + ", filed " + filed + ")");
                EcoTests.expect(helper, 5, filed, "the 5 crates in MineColonies' warehouse rack");
                // The town's own income may trickle in over 400 ticks: only the price coming back would be a refund
                EcoTests.check(helper, treasury.balance(buyer) < paid, "nothing given back for a delivered purchase: " + treasury.balance(buyer) + " of " + paid);
                // The market moves one crate toward its base every few minutes, possibly during these 400 ticks
                EcoTests.check(helper, Math.abs(market.stock(crate) - 35) <= 1, "the Empire's stock stays lowered: " + market.stock(crate));
                helper.succeed();
            }
            finally
            {
                cleanReal(helper, owner, buyer, order, before);
            }
        });
    }

    private static IBuilding hut(final GameTestHelper helper, final IColony colony, final BlockState state, final BlockPos rel)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(rel);
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos, state, Block.UPDATE_ALL);
        state.getBlock().setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
        IBuilding building = colony.getBuildingManager().getBuilding(pos);
        if (building == null && level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding entity)
        {
            building = colony.getBuildingManager().addNewBuilding(entity, level);
        }
        if (building == null)
        {
            throw new GameTestAssertException("entrepôt non enregistré");
        }
        building.setBuildingLevel(1);
        return building;
    }

    private static void cleanReal(final GameTestHelper helper, final ServerPlayer owner, final IColony town, final Contract contract, final int stock)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final Contracts contracts = Contracts.get(server);
        if (contract != null)
        {
            contracts.all().remove(contract);
        }
        ImperialMarket.get(server).setStock(Crate.BRIQUE, stock);
        if (town != null)
        {
            EcoTests.drain(RegionalTreasury.get(server), town);
            IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, helper.getLevel());
        }
        ArenaSessionTests.leave(owner);
    }
}
