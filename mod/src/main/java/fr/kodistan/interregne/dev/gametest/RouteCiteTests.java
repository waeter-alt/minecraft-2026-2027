package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteGarde;
import fr.kodistan.interregne.colony.RouteSite;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.routes.RouteCite;
import fr.kodistan.interregne.routes.RouteStep;
import fr.kodistan.interregne.routes.RouteWork;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * No road changes a block of the imperial city's lands (FIN-02): a route site skips every block in them, and a road
 * whose end lies in them stops at their edge. Own batch: the city's zone is shared by the whole server.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class RouteCiteTests
{
    private static final String OW = "minecraft:overworld";

    private RouteCiteTests()
    {
    }

    @GameTest(template = "empty", batch = "routeCite", timeoutTicks = 200)
    public static void aRouteSiteLeavesTheCityLandsWhole(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Empire empire = Empire.get(level.getServer());
        final CityZone avant = empire.cityZone();
        final BlockPos dedans = helper.absolutePos(new BlockPos(1, 1, 1));
        // The city's zone stands 100 blocks west: the first block lies in its lands (marge 120), the second 30 further east does not
        final BlockPos dehors = dedans.offset(30, 0, 0);
        empire.setCityZone(CityZone.square(OW, dedans.getX() - 100, dedans.getZ(), 2));
        level.setBlock(dedans, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(dehors, Blocks.AIR.defaultBlockState(), 3);
        if (!CiteGarde.protege(level, dedans) || CiteGarde.protege(level, dehors))
        {
            empire.setCityZone(avant);
            helper.fail("set-up: the first block must lie in the lands, the second out of them (marge " + CiteGarde.marge() + ")");
            return;
        }

        // A road bound for the city: its end in the lands is moved out of them
        final BlockPos moved = RouteCite.horsDesTerres(level, dedans);
        if (moved.equals(dedans) || CiteGarde.protege(level, moved) || RouteCite.interdit(empire.cityZone(), CiteGarde.marge(), moved.getX(), moved.getZ()))
        {
            empire.setCityZone(avant);
            helper.fail("an end in the lands must stop out of them and their shoulders, got " + moved.toShortString());
            return;
        }
        if (!RouteCite.horsDesTerres(level, dehors).equals(dehors))
        {
            empire.setCityZone(avant);
            helper.fail("an end out of the lands must stay where it is");
            return;
        }

        final List<BlockPos> cells = List.of(dedans, dehors);
        RouteSite.launch(level, new RouteWork()
        {
            @Override
            public int cells()
            {
                return cells.size();
            }

            @Override
            public BlockPos cell(final int i)
            {
                return cells.get(i);
            }

            @Override
            public List<RouteStep> slice(final int i)
            {
                return List.of(new RouteStep(cells.get(i), Blocks.COBBLESTONE.defaultBlockState()));
            }
        }, 1, Component.literal("Route d'essai"), () -> {
        });
        helper.runAfterDelay(60, () -> {
            final boolean dedansIntact = level.getBlockState(dedans).isAir();
            final boolean dehorsPose = level.getBlockState(dehors).is(Blocks.COBBLESTONE);
            level.setBlock(dehors, Blocks.AIR.defaultBlockState(), 3);
            empire.setCityZone(avant);
            if (!dedansIntact)
            {
                helper.fail("a route site must not change a block of the city's lands");
                return;
            }
            if (!dehorsPose)
            {
                helper.fail("the same site must build out of the lands (witness)");
                return;
            }
            helper.succeed();
        });
    }

    /**
     * An end moved to the bridge stands on its ground even when nobody is near: read on an unloaded chunk, the height is
     * the bottom of the world, and no imperial road ever found a way there.
     */
    @GameTest(template = "empty", batch = "routeCite", timeoutTicks = 200)
    public static void anEndMovedToAnUnloadedBridgeStandsOnItsGround(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final Empire empire = Empire.get(level.getServer());
        final CityZone avant = empire.cityZone();
        final BlockPos loin = helper.absolutePos(new BlockPos(1, 1, 1)).offset(6000, 0, 6000);
        empire.setCityZone(CityZone.square(OW, loin.getX(), loin.getZ(), 2));
        final int[] pont = RouteCite.bridgeEnd(empire.cityZone(), CiteGarde.marge());
        final boolean charge = level.hasChunk(pont[0] >> 4, pont[1] >> 4);
        final BlockPos moved = RouteCite.horsDesTerres(level, loin);
        empire.setCityZone(avant);
        if (charge)
        {
            helper.fail("set-up: the bridge's end must lie in a chunk not loaded yet");
            return;
        }
        level.getChunk(pont[0] >> 4, pont[1] >> 4);
        final int sol = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pont[0], pont[1]) - 1;
        if (moved.getY() != sol)
        {
            helper.fail("the end must stand on the ground, at " + sol + ", got " + moved.toShortString());
            return;
        }
        helper.succeed();
    }
}
