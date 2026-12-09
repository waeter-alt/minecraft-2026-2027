package fr.kodistan.interregne.dev.gametest;

import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.mine.BuildingMineCouronnes;
import fr.kodistan.interregne.economy.mine.MineCollect;
import fr.kodistan.interregne.economy.mine.MineCouronnes;
import fr.kodistan.interregne.economy.mine.MinePillage;
import fr.kodistan.interregne.economy.mine.MineTuning;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.List;

/**
 * The Mine à couronnes on the server: its building entry makes our building with one gold miner's place, and collecting
 * pours into the colony treasury only what it has room for, never without a bank. The arithmetic itself (production,
 * malus, cap, heaps) is MineStockTest's (JUnit). The GameTest server has no colony: the mine sits in a stand-in colony
 * that answers every call with an empty value; a miner at work and the heaps in the bin are left to a playtest.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class MineTests
{
    private static final int COLONIE = 9401;

    private MineTests()
    {
    }

    /** Any interface, every call answered with nothing (a nested interface answered by another stand-in). */
    private static <T> T stub(final Class<T> type)
    {
        return stub(type, COLONIE);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(final Class<T> type, final int id)
    {
        return (T) Proxy.newProxyInstance(MineTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            final Class<?> returned = method.getReturnType();
            return switch (method.getName())
            {
                case "getID" -> id;
                case "getDimension" -> Level.OVERWORLD;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString", "getName" -> "colonie-test-mine";
                default -> returned == boolean.class ? false
                  : returned == int.class ? 0 : returned == long.class ? 0L : returned == double.class ? 0.0 : returned == float.class ? 0f
                  : returned == List.class ? List.of()
                  : returned == IToken.class ? StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN)
                  : args != null && args.length > 1 && args[args.length - 1] instanceof TypeToken<?> token && token.getRawType().isInterface()
                    ? stub(token.getRawType(), id)
                  : returned.isInterface() && returned.getName().startsWith("com.minecolonies") ? stub(returned, id) : null;
            };
        });
    }

    private static BuildingMineCouronnes mine(final IColony colony, final int level)
    {
        final IBuilding building = MineCouronnes.ENTRY.get().produceBuilding(new BlockPos(100, 64, 100), colony);
        building.setBuildingLevel(level);
        building.setRotationMirror(com.ldtteam.structurize.api.RotationMirror.NONE);
        return (BuildingMineCouronnes) building;
    }

    private static void check(final GameTestHelper helper, final boolean ok, final String what)
    {
        if (!ok)
        {
            helper.fail(what);
        }
    }

    private static void expect(final GameTestHelper helper, final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }

    /** The building entry makes the mine, five levels, one place for our gold miner (whose AI drops its job anywhere else). */
    @GameTest(template = "empty")
    public static void entryMakesTheMine(final GameTestHelper helper)
    {
        final IBuilding building = MineCouronnes.ENTRY.get().produceBuilding(new BlockPos(100, 64, 100), stub(IColony.class));
        check(helper, building instanceof BuildingMineCouronnes, "the entry must make a BuildingMineCouronnes, got " + building.getClass().getName());
        check(helper, building.getMaxBuildingLevel() == 5, "five levels");
        check(helper, BuildingMineCouronnes.SCHEMATIC.equals(building.getSchematicName()), "blueprints mine1..mine5");
        final List<WorkerBuildingModule> modules = building.getModulesByType(WorkerBuildingModule.class);
        check(helper, modules.size() == 1, "one worker module, got " + modules.size());
        check(helper, modules.get(0).getJobEntry() == MineCouronnes.JOB.get(), "the worker module hires the gold miner");
        check(helper, modules.get(0).getModuleMax() == 1, "one gold miner, got " + modules.get(0).getModuleMax());
        check(helper, MineCouronnes.JOB.getId().getNamespace().equals(InterregneMod.MODID), "the job is ours");
        helper.succeed();
    }

    /**
     * Collecting pours what the treasury has room for and leaves the rest in the mine; a full treasury, an empty mine and a
     * colony without a bank take nothing.
     */
    @GameTest(template = "empty")
    public static void collectFillsOnlyTheTreasurysRoom(final GameTestHelper helper)
    {
        final IColony colony = stub(IColony.class);
        final RegionalTreasury treasury = RegionalTreasury.get(helper.getLevel().getServer());
        treasury.spend(colony, treasury.balance(colony));
        final long capacity = treasury.capacity(colony);
        final BuildingMineCouronnes mine = mine(colony, 3);

        mine.setStockMilli(0);
        expect(helper, 0, MineCollect.pour(treasury, colony, mine, true).paid(), "an empty mine pours nothing");

        mine.setStockMilli(1000 * MineTuning.MILLI + 500);
        expect(helper, 0, MineCollect.pour(treasury, colony, mine, false).paid(), "no bank, nothing poured");
        expect(helper, 1000, mine.stock(), "no bank, the gold stays in the mine");
        expect(helper, 0, treasury.balance(colony), "no bank, the treasury gets nothing");

        treasury.credit(colony, capacity - 300);
        final MineCollect.Result partly = MineCollect.pour(treasury, colony, mine, true);
        expect(helper, 300, partly.paid(), "only the treasury's room");
        check(helper, partly.problem() != null, "the player is told the rest stays");
        expect(helper, capacity, treasury.balance(colony), "the treasury is full");
        expect(helper, 700 * MineTuning.MILLI + 500, mine.stockMilli(), "the rest, fraction included, stays in the mine");

        expect(helper, 0, MineCollect.pour(treasury, colony, mine, true).paid(), "a full treasury takes nothing");
        expect(helper, 700, mine.stock(), "still in the mine");

        treasury.spend(colony, treasury.balance(colony));
        final MineCollect.Result all = MineCollect.pour(treasury, colony, mine, true);
        expect(helper, 700, all.paid(), "room for all");
        check(helper, all.problem() == null, "nothing to complain about");
        expect(helper, 700, treasury.balance(colony), "the treasury holds it");
        expect(helper, 0, mine.stock(), "the mine is empty but for a fraction");
        treasury.spend(colony, treasury.balance(colony));
        helper.succeed();
    }

    /**
     * A game of Les filons only adds: the bonus is created on top of the mine's gold, and when the treasury is short the
     * mine keeps what does not fit, bonus or not.
     */
    @GameTest(template = "empty")
    public static void theFilonsBonusComesOnTop(final GameTestHelper helper)
    {
        final IColony colony = stub(IColony.class);
        final RegionalTreasury treasury = RegionalTreasury.get(helper.getLevel().getServer());
        treasury.spend(colony, treasury.balance(colony));
        final long capacity = treasury.capacity(colony);
        final BuildingMineCouronnes mine = mine(colony, 3);

        mine.setStockMilli(1000 * MineTuning.MILLI);
        final MineCollect.Result bonus = MineCollect.pour(treasury, colony, mine, true, 20);
        expect(helper, 1200, bonus.paid(), "the mine's 1000 and 20 % on top");
        expect(helper, 200, bonus.bonus(), "the bonus part");
        expect(helper, 0, mine.stock(), "the mine gave only its own gold");
        expect(helper, 1200, treasury.balance(colony), "all in the treasury");

        treasury.spend(colony, treasury.balance(colony));
        treasury.credit(colony, capacity - 600);
        mine.setStockMilli(1000 * MineTuning.MILLI);
        final MineCollect.Result tight = MineCollect.pour(treasury, colony, mine, true, 20);
        expect(helper, 600, tight.paid(), "base and bonus fill the room exactly");
        expect(helper, 500, mine.stock(), "the mine keeps what did not fit: the game took nothing");
        treasury.spend(colony, treasury.balance(colony));
        helper.succeed();
    }

    /**
     * An assault that brings the mine down hands its uncollected gold to the attacker's treasury (on top of the building's flat
     * loot, which WarAssaults pays apart) and leaves the mine with only a fraction of a Couronne.
     */
    @GameTest(template = "empty")
    public static void anAssaultPillagesTheMinesGold(final GameTestHelper helper)
    {
        final IColony defender = stub(IColony.class, COLONIE);
        final IColony attacker = stub(IColony.class, COLONIE + 1);
        final RegionalTreasury treasury = RegionalTreasury.get(helper.getLevel().getServer());
        treasury.spend(attacker, treasury.balance(attacker));
        treasury.spend(defender, treasury.balance(defender));
        final BuildingMineCouronnes mine = mine(defender, 2);

        mine.setStockMilli(1500 * MineTuning.MILLI + 250);
        final long taken = MinePillage.pillage(treasury, attacker, mine);
        expect(helper, 1500L * MineTuning.PILLAGE_PERCENT / 100, taken, "the share of the uncollected gold");
        expect(helper, taken, treasury.balance(attacker), "paid to the attacker");
        expect(helper, 0, treasury.balance(defender), "the defender's treasury is not what pays it");
        expect(helper, 1500 * MineTuning.MILLI + 250 - taken * MineTuning.MILLI, mine.stockMilli(), "the mine keeps only what is not taken");
        if (MineTuning.PILLAGE_PERCENT == 100)
        {
            expect(helper, 0, MinePillage.pillage(treasury, attacker, mine), "nothing left to pillage");
        }

        treasury.spend(attacker, treasury.balance(attacker));
        helper.succeed();
    }
}
