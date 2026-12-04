package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.DepotRegional;
import fr.kodistan.interregne.region.DepotTuning;
import fr.kodistan.interregne.region.RegionData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * « Prendre » during an assault: nothing leaves the reserve nor the spoils, so the fall of the Dépôt still has something
 * to hand to the attacker. Without an assault it still empties into the inventory, as before.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DepotTakeTests
{
    private DepotTakeTests()
    {
    }

    @GameTest(template = "empty")
    public static void takeIsHeldDuringAnAssault(final GameTestHelper helper)
    {
        if (DepotTuning.CASH_DURING_ASSAULT)
        {
            helper.succeed();
            return;
        }
        final RegionData.Comptoir comptoir = new RegionData.Comptoir();
        comptoir.stock = 30;
        comptoir.spoils[Crate.BLE.ordinal()] = 5;
        final ItemStackHandler purse = new ItemStackHandler(36);

        final int refused = DepotRegional.take(comptoir, Crate.BOIS, purse, true);
        expect(helper, DepotRegional.TAKE_REFUSED, refused, "refused during an assault");
        expect(helper, 30, comptoir.stock, "the reserve stays for the pillage");
        expect(helper, 5, comptoir.spoilTotal(), "the spoils stay too");
        expect(helper, 0, count(purse), "nothing in the inventory");

        final int given = DepotRegional.take(comptoir, Crate.BOIS, purse, false);
        expect(helper, 35, given, "without an assault, everything is taken");
        expect(helper, 0, comptoir.stock, "the reserve is empty");
        expect(helper, 0, comptoir.spoilTotal(), "the spoils too");
        expect(helper, 35, count(purse), "all in the inventory");
        helper.succeed();
    }

    private static int count(final ItemStackHandler purse)
    {
        int total = 0;
        for (int i = 0; i < purse.getSlots(); i++)
        {
            total += purse.getStackInSlot(i).getCount();
        }
        return total;
    }

    private static void expect(final GameTestHelper helper, final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }
}
