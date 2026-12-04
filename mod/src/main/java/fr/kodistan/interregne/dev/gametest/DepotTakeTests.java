package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.DepotRegional;
import fr.kodistan.interregne.region.RegionData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * « Prendre » stays as it was before La récolte (fiche, critère 2): the reserve goes into the inventory, the pillaged
 * spoils stay for cashing. The server path checks no assault, so the same call holds during one.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DepotTakeTests
{
    private DepotTakeTests()
    {
    }

    @GameTest(template = "empty")
    public static void takeEmptiesOnlyTheReserve(final GameTestHelper helper)
    {
        final RegionData.Comptoir comptoir = new RegionData.Comptoir();
        comptoir.stock = 30;
        comptoir.spoils[Crate.BLE.ordinal()] = 5;
        final ItemStackHandler purse = new ItemStackHandler(36);

        final int given = DepotRegional.take(comptoir, Crate.BOIS, purse);
        expect(helper, 30, given, "the whole reserve is taken");
        expect(helper, 0, comptoir.stock, "the reserve is empty");
        expect(helper, 5, comptoir.spoilTotal(), "the spoils stay for cashing");
        expect(helper, 30, count(purse), "all in the inventory");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void takeStopsWhenTheInventoryIsFull(final GameTestHelper helper)
    {
        final RegionData.Comptoir comptoir = new RegionData.Comptoir();
        comptoir.stock = 30;
        final ItemStackHandler purse = new ItemStackHandler(1);

        final int given = DepotRegional.take(comptoir, Crate.BOIS, purse);
        expect(helper, comptoir.stock + given, 30, "nothing lost");
        expect(helper, given, count(purse), "what is given is in the inventory");
        if (given <= 0 || comptoir.stock <= 0)
        {
            helper.fail("a one-slot inventory should take part of the reserve, took " + given);
        }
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
