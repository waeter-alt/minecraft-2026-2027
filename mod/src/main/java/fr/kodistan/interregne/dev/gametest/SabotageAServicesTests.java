package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.politics.AllyAid;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;


import static fr.kodistan.interregne.dev.gametest.SabotageA.*;

/**
 * Sabotage of the city's paid services (pretest-complet, lot A): the stable-master's horses across a logout and a
 * double click, and the clan aid a town pays for an ally (a gift between towns from the treasury) asked twice and read
 * back after a restart.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SabotageAServicesTests
{
    private static final BlockPos VENDOR = new BlockPos(2, 1, 2);
    private static final BlockPos BESIDE = new BlockPos(4, 1, 2);

    private SabotageAServicesTests()
    {
    }

    /**
     * The clan aid one town pays for an ally from its treasury: asked twice, it is paid once; read back after a restart the
     * reserve is whole and asking again pays nothing; a broken alliance takes the reserve (the rule) but no money.
     */
    @GameTest(template = "empty", batch = "sabotage_a_aide_de_clan", timeoutTicks = 100)
    public static void theClanAidIsPaidOnceAndSurvivesARestart(final GameTestHelper helper)
    {
        final AllyAid aid = AllyAid.get(helper.getLevel().getServer());
        final int helperId = 990_001;
        final int helpedId = 990_002;
        final long full = AllyAid.max() * AllyAid.price();
        final long[] treasury = {full * 3};
        final Runnable cleanup = () -> {
            aid.removeColony(helperId);
            aid.removeColony(helpedId);
        };
        ArenaPickupTests.step(cleanup, () -> {
            final java.util.function.LongPredicate pay = cost -> {
                if (cost < 0 || cost > treasury[0])
                {
                    return false;
                }
                treasury[0] -= cost;
                return true;
            };
            check(aid.refill(helperId, helpedId, true, pay) == null, "première réserve refusée");
            check(aid.refill(helperId, helpedId, true, pay) != null, "réserve payée une seconde fois");
            expect(full * 2, treasury[0], "trésor après deux demandes");
            expect(AllyAid.max(), aid.reserve(helperId, helpedId), "réserve après deux demandes");

            final AllyAid reloaded = reload(helper.getLevel(), aid);
            expect(AllyAid.max(), reloaded.reserve(helperId, helpedId), "réserve relue après un redémarrage");
            expect(0, reloaded.refillCost(helperId, helpedId), "réserve à repayer après un redémarrage");
            check(reloaded.refill(helperId, helpedId, true, pay) != null, "réserve repayée après un redémarrage");
            expect(full * 2, treasury[0], "trésor après le redémarrage");

            check(aid.refill(helperId, helpedId, false, pay) != null, "réserve payée pour une ville qui n'est pas alliée");
            aid.forget(helperId, helpedId);
            expect(0, aid.reserve(helperId, helpedId), "réserve gardée après la rupture");
            check(aid.refill(helperId, helpedId, true, pay) == null, "nouvelle réserve refusée après une rupture");
            expect(full, treasury[0], "trésor après la nouvelle réserve");
            cleanup.run();
            helper.succeed();
        });
    }
}
