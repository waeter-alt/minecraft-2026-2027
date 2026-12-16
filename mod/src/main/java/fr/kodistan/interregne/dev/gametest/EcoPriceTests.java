package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A contract price whose total overflows is refused. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcoPriceTests
{
    private EcoPriceTests()
    {
    }

    /** A unit price so high that the contract's total overflows is refused, before anything else is looked at. */
    @GameTest(template = "empty")
    public static void anAbsurdUnitPriceIsRefused(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final IColony seller = EcoTests.colony(9691, EcoTests.permissions());
        final IColony buyer = EcoTests.colony(9692, EcoTests.permissions());
        final FakePlayer friend = EcoTests.survivor(helper, EcoTests.FRIEND, "eco-ami");
        final String absurd = Contracts.get(server).offer(friend, server, seller, buyer, Crate.BOIS, 10, Long.MAX_VALUE / 5, 0);
        EcoTests.check(helper, "Quantité ou prix invalide.".equals(absurd), "a price whose total overflows must be refused, got: " + absurd);
        final String fair = Contracts.get(server).offer(friend, server, seller, buyer, Crate.BOIS, 10, 50, 0);
        EcoTests.check(helper, fair != null && !fair.equals(absurd), "a fair price goes on to the usual checks (here: no Relais), got: " + fair);
        helper.succeed();
    }
}
