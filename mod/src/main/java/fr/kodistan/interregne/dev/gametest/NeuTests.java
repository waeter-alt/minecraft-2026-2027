package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.politics.ColonyGone;
import fr.kodistan.interregne.politics.Wars;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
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
}
