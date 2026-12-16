package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The player who sent a build request is never billed for a later one. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcoRequesterTests
{
    private EcoRequesterTests()
    {
    }

    /**
     * A build request that throws half way leaves no requester behind: the next order without a player is not
     * charged to the one who clicked before.
     */
    @GameTest(template = "empty", batch = "ecoDemandeur")
    public static void aRequesterNeverOutlivesItsTick(final GameTestHelper helper)
    {
        fr.kodistan.interregne.colony.BuildContext.begin(EcoTests.survivor(helper, EcoTests.FRIEND, "eco-ami"));
        // onExecute threw: its RETURN injection, which calls end(), never ran
        helper.runAfterDelay(2, () -> {
            EcoTests.check(helper, fr.kodistan.interregne.colony.BuildContext.requester() == null, "the requester outlived the request");
            fr.kodistan.interregne.colony.BuildContext.end();
            helper.succeed();
        });
    }
}
