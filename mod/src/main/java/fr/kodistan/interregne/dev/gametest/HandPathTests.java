package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.routes.HandPath;
import fr.kodistan.interregne.routes.PathWork;
import fr.kodistan.interregne.routes.RouteStep;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * A path traced by hand, laid on real ground: run with {@code ./gradlew runGameTestServer}. The colony, the payment and the
 * network are not in play here (they need a colony: see the scenarios); what is checked is the line and what the works set.
 * The ground is read by hand because the test structure sits under a roof of barriers that the real reading would take for it.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class HandPathTests
{
    private HandPathTests()
    {
    }

    /** A strip of grass five long and three wide, with a flower on the line. */
    private static void meadow(final GameTestHelper helper)
    {
        for (int x = 0; x < 5; x++)
        {
            for (int z = 1; z <= 3; z++)
            {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.GRASS_BLOCK);
                helper.setBlock(new BlockPos(x, 2, z), Blocks.AIR);
            }
        }
        helper.setBlock(new BlockPos(2, 2, 2), Blocks.DANDELION);
    }

    /** The meadow's ground, and nothing known outside it. */
    private static HandPath.Ground meadowGround(final GameTestHelper helper)
    {
        final BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        final int y = origin.getY() + 1;
        return (x, z) -> x >= origin.getX() && x < origin.getX() + 5 && z >= origin.getZ() + 1 && z <= origin.getZ() + 3
                           ? new Terrain.Probe(y, false, false, true) : Terrain.Probe.UNKNOWN;
    }

    private static void lay(final ServerLevel level, final PathWork work)
    {
        for (int i = 0; i < work.cells(); i++)
        {
            for (final RouteStep step : work.slice(i))
            {
                level.setBlock(step.pos(), step.state(), 3);
            }
        }
    }

    private static List<int[]> acrossTheMeadow(final GameTestHelper helper)
    {
        final BlockPos from = helper.absolutePos(new BlockPos(0, 1, 2));
        final BlockPos to = helper.absolutePos(new BlockPos(4, 1, 2));
        return List.of(new int[] {from.getX(), from.getZ()}, new int[] {to.getX(), to.getZ()});
    }

    @GameTest(template = "empty")
    public static void pathTreadsGrassAndClearsFlowers(final GameTestHelper helper)
    {
        meadow(helper);
        final ServerLevel level = helper.getLevel();
        final HandPath.Ground ground = meadowGround(helper);
        final HandPath.Plan plan = HandPath.analyse(acrossTheMeadow(helper), ground, (x, z) -> true);
        if (!plan.valid())
        {
            helper.fail("the meadow should be a valid path: " + HandPath.refusal(plan));
            return;
        }
        lay(level, new PathWork(level, plan.cells(), (x, z) -> true, ground));
        for (int x = 0; x < 5; x++)
        {
            for (int z = 1; z <= 3; z++)
            {
                final BlockPos at = helper.absolutePos(new BlockPos(x, 1, z));
                if (!level.getBlockState(at).is(Blocks.DIRT_PATH))
                {
                    helper.fail("column " + x + "," + z + " is not a path: " + level.getBlockState(at));
                    return;
                }
            }
        }
        if (!level.getBlockState(helper.absolutePos(new BlockPos(2, 2, 2))).isAir())
        {
            helper.fail("the flower on the line was not cleared");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pathStaysInsideTheClaim(final GameTestHelper helper)
    {
        meadow(helper);
        final ServerLevel level = helper.getLevel();
        final HandPath.Ground ground = meadowGround(helper);
        // The colony ends at the middle row: the side columns of z = 3 are not its land
        final int middle = helper.absolutePos(new BlockPos(0, 1, 2)).getZ();
        final HandPath.Claim claim = (x, z) -> z <= middle;
        final HandPath.Plan plan = HandPath.analyse(acrossTheMeadow(helper), ground, claim);
        if (!plan.valid())
        {
            helper.fail("the line itself is inside the claim: " + HandPath.refusal(plan));
            return;
        }
        lay(level, new PathWork(level, plan.cells(), claim, ground));
        if (!level.getBlockState(helper.absolutePos(new BlockPos(2, 1, 3))).is(Blocks.GRASS_BLOCK))
        {
            helper.fail("a column outside the colony was laid");
            return;
        }
        if (!level.getBlockState(helper.absolutePos(new BlockPos(2, 1, 2))).is(Blocks.DIRT_PATH))
        {
            helper.fail("the line was not laid");
            return;
        }
        helper.succeed();
    }
}
