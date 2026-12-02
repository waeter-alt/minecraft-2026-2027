package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.centre.Banquier;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.economy.Couronnes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The centre's vendors on a real server ({@code ./gradlew runGameTestServer}): the banker is registered at start and serves
 * from the nearest wicket, and from none that is too far.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class CentreTests
{
    private CentreTests()
    {
    }

    @GameTest(template = "empty")
    public static void bankerServesFromTheNearestWicket(final GameTestHelper helper)
    {
        final BlockPos near = new BlockPos(4, 1, 2);
        final BlockPos far = new BlockPos(14, 1, 2);
        helper.setBlock(near, Couronnes.GUICHET.get());
        helper.setBlock(far, Couronnes.GUICHET.get());
        final BlockPos banker = helper.absolutePos(new BlockPos(2, 1, 2));
        final BlockPos found = Banquier.counterNear(helper.getLevel(), banker);
        if (!helper.absolutePos(near).equals(found))
        {
            helper.fail("the banker should pick the near wicket, found " + found);
            return;
        }
        helper.setBlock(near, Blocks.AIR);
        if (Banquier.counterNear(helper.getLevel(), banker) != null)
        {
            helper.fail("a wicket 12 blocks away is out of reach");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bankerIsRegistered(final GameTestHelper helper)
    {
        if (ShopBehaviour.of(Banquier.VENDOR) == ShopBehaviour.NONE)
        {
            helper.fail("no behaviour registered for the banker");
            return;
        }
        helper.succeed();
    }
}
