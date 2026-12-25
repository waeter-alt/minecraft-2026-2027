package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.AbonnesVille;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Back in the same chunk before MineColonies looked: the player receives his town again ({@link AbonnesVille}).
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class AbonnesVilleTests
{
    private AbonnesVilleTests()
    {
    }

    @GameTest(template = "empty", batch = "abonnesVille")
    public static void backInTownTheTownIsSentAgain(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        IColony town = null;
        try
        {
            town = AdminTests.town(helper, player, "Retour", new BlockPos(2, 2, 2));
            AbonnesVille.verifier(player);
            EcoTests.check(helper, town.getPackageManager().getCloseSubscribers().contains(player), "in his town the player receives it");

            final BlockPos chez = player.blockPosition();
            player.teleportTo(helper.getLevel(), chez.getX() + 3000.5, 200, chez.getZ() + 0.5, 0, 0);
            AbonnesVille.verifier(player);
            town.getPackageManager().updateSubscribers();
            EcoTests.check(helper, !town.getPackageManager().getCloseSubscribers().contains(player), "MineColonies strikes off who has left");
            AbonnesVille.verifier(player);
            EcoTests.check(helper, !town.getPackageManager().getCloseSubscribers().contains(player), "outside, nothing is sent");

            player.teleportTo(helper.getLevel(), chez.getX() + 0.5, chez.getY(), chez.getZ() + 0.5, 0, 0);
            AbonnesVille.verifier(player);
            EcoTests.check(helper, town.getPackageManager().getCloseSubscribers().contains(player), "back at once, he receives it again");
            town.getPackageManager().updateSubscribers();
            EcoTests.check(helper, town.getPackageManager().getCloseSubscribers().contains(player), "and is not struck off");
        }
        finally
        {
            if (town != null)
            {
                IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, helper.getLevel());
            }
            ArenaSessionTests.leave(player);
        }
        helper.succeed();
    }
}
