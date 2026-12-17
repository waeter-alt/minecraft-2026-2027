package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ECO-06: the Relais only answers the members of its town. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcoRelaisRankTests
{
    private EcoRelaisRankTests()
    {
    }

    /** ECO-06: a player registered as Hostile in a colony cannot act on its contracts; a friend still can. */
    @GameTest(template = "empty")
    public static void aHostileRankCannotUseTheRelais(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final Contracts contracts = Contracts.get(server);
        final IColony home = EcoTests.colony(9651, EcoTests.permissions());
        final Contract offer = new Contract(9_651_001, 9651, 9652, Crate.BOIS.id(), 10, 5);
        contracts.all().add(offer);
        final Contract toAccept = new Contract(9_651_002, 9652, 9651, Crate.BOIS.id(), 10, 5);
        contracts.all().add(toAccept);

        final FakePlayer hostile = EcoTests.survivor(helper, EcoTests.HOSTILE, "eco-hostile");
        final String accepted = contracts.accept(hostile, server, home, toAccept.id);
        EcoTests.check(helper, "Vous ne faites pas partie de cette colonie.".equals(accepted), "a hostile-ranked player must be refused at once, got: " + accepted);
        contracts.cancel(hostile, home, offer.id);
        EcoTests.check(helper, contracts.byId(offer.id) != null, "a hostile-ranked player must not withdraw the colony's offer");

        final String friend = contracts.cancel(EcoTests.survivor(helper, EcoTests.FRIEND, "eco-ami"), home, offer.id);
        EcoTests.check(helper, friend == null && contracts.byId(offer.id) == null, "a friend still withdraws the offer: " + friend);
        contracts.all().remove(toAccept);
        helper.succeed();
    }
}
