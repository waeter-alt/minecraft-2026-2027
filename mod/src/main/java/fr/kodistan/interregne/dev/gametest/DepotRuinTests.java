package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.region.Regions;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;

/**
 * A Dépôt régional in ruins makes nothing, as the mine: its reserve stays where the pillage left it until the building is
 * rebuilt, and the rebuilt Dépôt does not catch up on the time it lay in ruins. The ruin is the real WarRuinsData mark;
 * WarRuinsData has no public clear, so the test lifts its own mark by reflection (within the mod's own module).
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DepotRuinTests
{
    /** Far below the world: no real hut ever sits there, so the mark cannot ruin anything else. */
    private static final BlockPos DEPOT = new BlockPos(9502, -4000, 9502);

    private DepotRuinTests()
    {
    }

    @GameTest(template = "empty")
    public static void aRuinedDepotMakesNothing(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        clearRuin(level);
        final RegionData.Comptoir comptoir = new RegionData.Comptoir();
        comptoir.pos = DEPOT;
        comptoir.level = 5;
        final int interval = Regions.ticksPerCrate(5);
        // A clock of its own: the GameTest server's game time is too young to go two intervals back
        final long now = 1_000_000L;

        comptoir.lastTime = now - 2L * interval;
        expect(helper, 2, Regions.produceUnlessRuined(level, comptoir, now), "a standing Dépôt produces");
        expect(helper, 2, comptoir.stock, "into its reserve");

        WarAssaults.debugMarkRuined(level, DEPOT);
        comptoir.stock = 0;
        comptoir.lastTime = now - 2L * interval;
        expect(helper, 0, Regions.produceUnlessRuined(level, comptoir, now), "a ruined Dépôt makes nothing");
        expect(helper, 0, comptoir.stock, "its pillaged reserve stays empty");
        if (comptoir.lastTime != now)
        {
            helper.fail("the clock moves on in ruins, so a rebuilt Dépôt does not catch up: lastTime " + comptoir.lastTime + " != " + now);
        }

        clearRuin(level);
        comptoir.lastTime = now - 2L * interval;
        expect(helper, 2, Regions.produceUnlessRuined(level, comptoir, now), "rebuilt, it produces again");
        helper.succeed();
    }

    private static void clearRuin(final ServerLevel level)
    {
        try
        {
            final Class<?> ruins = Class.forName("fr.kodistan.interregne.war.WarRuinsData");
            final Method get = ruins.getDeclaredMethod("get", ServerLevel.class);
            get.setAccessible(true);
            final Method clear = ruins.getDeclaredMethod("clearRuined", BlockPos.class);
            clear.setAccessible(true);
            clear.invoke(get.invoke(null, level), DEPOT);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("WarRuinsData.clearRuined not reachable", e);
        }
    }

    private static void expect(final GameTestHelper helper, final int expected, final int actual, final String what)
    {
        if (expected != actual)
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }
}
