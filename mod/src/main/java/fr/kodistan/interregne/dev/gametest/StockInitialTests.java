package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.services.ResaleStock;
import fr.kodistan.interregne.cite.services.ServiceData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * The auction house's first shelves ({@code cite_services/stock_initial.json}): an empty world gets them once, a world
 * that already has lots keeps exactly those, and a reload never puts them up again, even once they were bought out.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class StockInitialTests
{
    private StockInitialTests()
    {
    }

    private static void expect(final GameTestHelper helper, final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }

    private static ResaleStock reload(final GameTestHelper helper, final ResaleStock stock)
    {
        return ResaleStock.load(stock.save(new CompoundTag(), helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
    }

    @GameTest(template = "empty")
    public static void emptyShelvesReceiveTheInitialStock(final GameTestHelper helper)
    {
        final List<ServiceData.StockLine> lines = ServiceData.initialStock();
        if (lines.isEmpty())
        {
            helper.fail("stock_initial.json gave no lot");
        }
        for (final ServiceData.StockLine line : lines)
        {
            if (ServiceData.buyback().prices().getOrDefault(line.item(), 0L) <= 0)
            {
                helper.fail(line.item() + " is in the initial stock without a price in rachat.json");
            }
        }

        final ResaleStock unread = new ResaleStock();
        if (unread.seed(List.of()) || unread.seeded())
        {
            helper.fail("an empty initial stock marked the shelves as seeded");
        }

        final ResaleStock stock = new ResaleStock();
        if (!stock.seed(lines) || !stock.seeded())
        {
            helper.fail("the initial stock did not seed empty shelves");
        }
        expect(helper, Math.min(lines.size(), ResaleStock.MAX_LOTS), stock.lots().size(), "lots on the first shelves");
        for (final ServiceData.StockLine line : lines)
        {
            final long units = stock.lots().stream().filter(lot -> lot.item().is(line.item())).mapToLong(ResaleStock.Lot::count).sum();
            expect(helper, line.count(), units, "units of " + line.item());
        }
        if (!ResaleStock.get(helper.getLevel().getServer()).seeded())
        {
            helper.fail("the server's own shelves were not seeded");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void shelvesWithLotsKeepThemAndGetNothing(final GameTestHelper helper)
    {
        final ResaleStock stock = new ResaleStock();
        stock.add(new ItemStack(Items.BOOK, 3));
        if (!stock.seed(ServiceData.initialStock()) || !stock.seeded())
        {
            helper.fail("shelves that already had lots were not marked as seeded");
        }
        expect(helper, 1, stock.lots().size(), "lots after seeding shelves that had one");
        final ResaleStock.Lot lot = stock.lots().getFirst();
        if (!lot.item().is(Items.BOOK))
        {
            helper.fail("the player's lot was replaced by " + lot.item());
        }
        expect(helper, 3, lot.count(), "books on the shelf");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aSecondLoadPutsNothingBack(final GameTestHelper helper)
    {
        final ResaleStock stock = new ResaleStock();
        stock.seed(ServiceData.initialStock());
        final int lots = stock.lots().size();
        final ResaleStock.Lot first = stock.lots().getFirst();
        // count() goes down with each take: read it once, or only half the lot is bought
        final int units = first.count();
        for (int i = 0; i < units; i++)
        {
            stock.takeOne(first.id());
        }

        final ResaleStock back = reload(helper, stock);
        if (!back.seeded())
        {
            helper.fail("the seeded mark was lost by a save and a load");
        }
        back.seed(ServiceData.initialStock());
        expect(helper, lots - 1, back.lots().size(), "lots after a reload (the bought-out one must not come back)");
        if (back.find(first.id()) != null)
        {
            helper.fail("the bought-out lot came back");
        }

        final ResaleStock emptied = new ResaleStock();
        emptied.seed(ServiceData.initialStock());
        for (final ResaleStock.Lot lot : List.copyOf(emptied.lots()))
        {
            final int left = lot.count();
            for (int i = 0; i < left; i++)
            {
                emptied.takeOne(lot.id());
            }
        }
        final ResaleStock empty = reload(helper, emptied);
        empty.seed(ServiceData.initialStock());
        expect(helper, 0, empty.lots().size(), "lots on bought-out shelves after a reload");
        helper.succeed();
    }
}
