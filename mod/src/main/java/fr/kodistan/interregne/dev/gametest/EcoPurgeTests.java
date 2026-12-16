package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.ColonyGone;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.Tithe;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.production.Farms;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.tutorial.TutorialData;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.war.WarRuinsData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;

/** ECO-02 / GUE-04: nothing we keep under a colony id outlives the colony, nor reaches a town founded later under it. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcoPurgeTests
{
    private EcoPurgeTests()
    {
    }

    /** Our data about colony {@code id}, as a deleted colony would leave it: treasury, region, routes, wall, tithe... */
    private static void leaveTraces(final GameTestHelper helper, final IColony gone, final IColony other)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final int id = gone.getID();
        final String key = RegionalTreasury.keyOf(gone);
        RegionalTreasury.get(server).credit(gone, 5_000);
        RegionalTreasury.get(server).setLevel(gone, 4);
        RegionData.get(server).setRegion(gone, Crate.BOIS);
        RegionData.get(server).comptoir(gone).stock = 200;
        ImperialRoutes.get(server).complete(id, new BlockPos(1000, 64, 1000), new long[] {1L, 2L});
        ColonyColors.get(server).assign(gone);
        WallRegistry.get(server).put(gone, new WallRegistry.Wall(List.of(), List.of(), true, 3, Map.of(), new long[0], 1_000));
        WarRuinsData.mark(server, key);
        Empire.get(server).deliveredBy(Tithe.colonyKey(gone)).put(Crate.BOIS.id(), 12);
        Alliances.get(server).firstSigning(id, other.getID());
        Wars.get(server).startLock(id, other.getID(), 0, 1_000_000_000L);
        Wars.get(server).startLock(other.getID(), id, 0, 1_000_000_000L);
        TutorialData.get(server).colony(key, "0,0,0");
        Farms.setCrop(server, farm(gone), Farms.Crop.RIZ);
        EcoTests.road(helper, id, other.getID());
    }

    private static com.minecolonies.api.colony.buildings.IBuilding farm(final IColony colony)
    {
        return (com.minecolonies.api.colony.buildings.IBuilding) Proxy.newProxyInstance(EcoTests.class.getClassLoader(),
          new Class<?>[] {com.minecolonies.api.colony.buildings.IBuilding.class}, (proxy, method, args) -> switch (method.getName())
          {
              case "getColony" -> colony;
              case "getPosition" -> new BlockPos(7, 64, 7);
              case "hashCode" -> 7;
              case "equals" -> proxy == args[0];
              default -> throw new UnsupportedOperationException(method.getName());
          });
    }

    /** What must be left of colony {@code gone} once purged: nothing, and the other colony's data untouched. */
    private static void expectNoTraces(final GameTestHelper helper, final IColony gone, final IColony other, final boolean founding)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final int id = gone.getID();
        final String key = RegionalTreasury.keyOf(gone);
        EcoTests.expect(helper, 0, RegionalTreasury.get(server).balance(gone), "treasury balance");
        EcoTests.expect(helper, 1, RegionalTreasury.get(server).level(gone), "regional bank level");
        EcoTests.check(helper, !RegionData.get(server).hasRegion(gone), "region kept");
        EcoTests.check(helper, RegionData.get(server).existingComptoir(gone) == null, "Comptoir reserve kept");
        EcoTests.check(helper, !ImperialRoutes.get(server).isOpen(id, new BlockPos(1000, 64, 1000)), "imperial road kept");
        if (!founding)
        {
            // At a founding, the color and the tutorial entry are the new town's own (set up by the same event)
            EcoTests.check(helper, ColonyColors.ofColony(id, false) == null, "colour kept");
            EcoTests.check(helper, TutorialData.get(server).colonyIfPresent(key) == null, "tutorial entry kept");
        }
        EcoTests.check(helper, WallRegistry.get(server).of(gone) == null, "wall kept (its refund would go to the new town)");
        EcoTests.check(helper, !WarRuinsData.marked(server, key), "'wall breached' flag kept");
        EcoTests.check(helper, Empire.get(server).deliveredBy(Tithe.colonyKey(gone)).isEmpty(), "tithe deliveries kept");
        EcoTests.check(helper, Alliances.get(server).firstSigning(id, other.getID()), "first-signing mark kept");
        EcoTests.check(helper, Wars.get(server).lockHolder(other.getID(), 0) < 0 && Wars.get(server).lockHolder(id, 0) < 0, "assault locks kept");
        EcoTests.check(helper, Farms.cropOf(server, farm(gone)) == Farms.Crop.BLE, "farm crop kept");
        final RouteRegistry routes = RouteRegistry.get(server);
        EcoTests.check(helper, routes.hooks(id).isEmpty(), "road ends still hooked to the gone id");
        EcoTests.check(helper, routes.roadBetween(id, other.getID()) < 0, "a road still joins the gone id");
    }

    /** ECO-02 / GUE-04: deleting a colony forgets everything we keep under its id. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aDeletedColonyLeavesNothingUnderItsId(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final IColony gone = EcoTests.colony(9611, EcoTests.permissions());
        final IColony other = EcoTests.colony(9612, EcoTests.permissions());
        leaveTraces(helper, gone, other);
        RegionalTreasury.get(server).credit(other, 300);

        ColonyGone.purge(server, 9611, "Disparue", i -> null);

        expectNoTraces(helper, gone, other, false);
        EcoTests.expect(helper, 300, RegionalTreasury.get(server).balance(other), "the other colony's treasury");
        EcoTests.drain(RegionalTreasury.get(server), other);
        helper.succeed();
    }

    /**
     * ECO-02: a town founded under an id our data still names (deleted while the server was off, or a crash before the
     * purge ran) starts clean; a purge still pending for that id does not run after the founding and wipe the new town.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aTownFoundedUnderAReusedIdStartsClean(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final IColony reused = EcoTests.colony(9621, EcoTests.permissions());
        final IColony other = EcoTests.colony(9622, EcoTests.permissions());
        leaveTraces(helper, reused, other);

        ColonyGone.onFounded(server, reused);
        expectNoTraces(helper, reused, other, true);

        // Founding credit right after, as CreateColonyMessage does; a pending purge of the same id must not take it back
        ColonyGone.pending(9621, "Ancienne");
        ColonyGone.onFounded(server, reused);
        RegionalTreasury.get(server).credit(reused, 500);
        helper.runAfterDelay(3, () -> {
            EcoTests.expect(helper, 500, RegionalTreasury.get(server).balance(reused), "the new town's founding money");
            EcoTests.drain(RegionalTreasury.get(server), reused);
            helper.succeed();
        });
    }
}
