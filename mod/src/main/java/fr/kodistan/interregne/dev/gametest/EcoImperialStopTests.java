package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.economy.RegionalTreasury;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** An imperial road paid and still studied when the server stops is refunded. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcoImperialStopTests
{
    private EcoImperialStopTests()
    {
    }

    /** The server stops while an imperial road is studied: its price goes back to the treasury. */
    @GameTest(template = "empty", batch = "ecoArret")
    public static void anImperialRoadStudiedAtStopIsRefunded(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final IColony home = EcoTests.colony(9671, EcoTests.permissions());
        EcoTests.drain(treasury, home);
        final long cost = fr.kodistan.interregne.Config.IMPERIAL_ROAD_COST.get();
        treasury.credit(home, cost + 100);
        final BlockPos market = new BlockPos(5000, 64, 5000);
        EcoTests.check(helper, ImperialRoutes.get(server).pay(server, null, home, market) == null, "set-up: the road is paid");
        EcoTests.expect(helper, 100, treasury.balance(home), "set-up: paid from the treasury");

        ImperialRoutes.refundUnbuilt(server);

        EcoTests.expect(helper, cost + 100, treasury.balance(home), "the treasury after the stop");
        EcoTests.check(helper, !ImperialRoutes.isBuilding(9671, market), "no road left under way");
        EcoTests.drain(treasury, home);
        helper.succeed();
    }
}
