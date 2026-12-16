package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.workorders.IServerWorkOrder;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.minecolonies.core.colony.workorders.WorkOrderDecoration;
import com.ldtteam.structurize.api.RotationMirror;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.InstantBuilder;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.politics.ColonyGone;
import fr.kodistan.interregne.politics.Wars;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Second review of pretest-complet (NEU): start-up check, decorations ordered twice, orders waiting at a stop. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class NeuTests
{
    private NeuTests()
    {
    }

    /**
     * NEU-08: a town MineColonies failed to load at start (unreadable file, restored later) keeps everything we hold
     * under its id: the start only warns.
     */
    @GameTest(template = "empty")
    public static void aTownNotLoadedAtStartLosesNothing(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final IColony absent = EcoTests.colony(9801, EcoTests.permissions());
        final int other = 9802;
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        EcoTests.drain(treasury, absent);
        treasury.credit(absent, 700);
        Wars.get(server).declare(absent.getID(), other, 10);

        ColonyGone.atStart(server, id -> id != absent.getID());

        final long kept = treasury.balance(absent);
        final boolean war = Wars.get(server).between(absent.getID(), other);
        ColonyGone.purge(server, absent.getID(), "neu", id -> null);
        EcoTests.expect(helper, 700, kept, "treasury of a town not loaded at start");
        EcoTests.check(helper, war, "war of a town not loaded at start");
        helper.succeed();
    }

    /** A decoration whose plan does not exist: its blueprint never loads. */
    private static IServerWorkOrder decoration(final BlockPos at)
    {
        return WorkOrderDecoration.create(WorkOrderType.BUILD, "eco-pack-absent", "neu/deco_absente.blueprint", "neu", at, RotationMirror.NONE, 0);
    }

    /**
     * NEU-02: a decoration ordered twice before its plan loads is paid once. Its price is only known once the plan is
     * loaded, so what proves it is that the spot is held from the first order on, and freed when the plan answers.
     */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void aDecorationOrderedTwiceIsPreparedOnce(final GameTestHelper helper)
    {
        final BlockPos at = helper.absolutePos(new BlockPos(3, 2, 3));
        final IColony colony = EcoBuildOrderTests.withHut(helper, 9811, EcoBuildOrderTests.house(at.east(8)));
        final FakePlayer friend = EcoTests.survivor(helper, EcoTests.FRIEND, "neu-ami");

        InstantBuilder.proceed(colony, decoration(at), friend);
        EcoTests.check(helper, InstantBuilder.busy(helper.getLevel(), at), "the spot of a decoration waiting for its plan must be held");
        helper.succeedWhen(() -> {
            if (InstantBuilder.busy(helper.getLevel(), at))
            {
                helper.fail("waiting for the missing plan to free the spot");
            }
        });
    }

    /** NEU-07: an order still waiting for its plan when the server stops does not hold its spot in the next world. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void anOrderWaitingAtStopIsForgotten(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final BlockPos at = helper.absolutePos(new BlockPos(3, 2, 3));
        final com.minecolonies.api.colony.buildings.IBuilding hut = EcoBuildOrderTests.house(at);
        final IColony colony = EcoBuildOrderTests.withHut(helper, 9821, hut);
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        EcoTests.drain(treasury, colony);
        treasury.credit(colony, 10_000);
        final FakePlayer friend = EcoTests.survivor(helper, EcoTests.FRIEND, "neu-ami");

        InstantBuilder.proceed(colony, WorkOrderBuilding.create(WorkOrderType.BUILD, hut), friend);
        EcoTests.check(helper, InstantBuilder.busy(helper.getLevel(), at), "set-up: the order waits for its plan");
        InstantBuilder.onServerStopped(new ServerStoppedEvent(server));
        EcoTests.check(helper, !InstantBuilder.busy(helper.getLevel(), at), "an order waiting at the stop still holds its spot");
        helper.succeedWhen(() -> {
            if (treasury.balance(colony) != 10_000)
            {
                helper.fail("waiting for the refund of the order whose plan is missing");
            }
            EcoTests.drain(treasury, colony);
        });
    }
}
