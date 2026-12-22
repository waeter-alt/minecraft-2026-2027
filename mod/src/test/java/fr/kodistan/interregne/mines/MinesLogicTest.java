package fr.kodistan.interregne.mines;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinesLogicTest
{
    @BeforeAll
    static void boot()
    {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void theWantedOreIsFourTimesAsCommonAndDiamondsLiveDeep()
    {
        assertEquals(4.0 * OreTarget.IRON.weightAt(16, OreTarget.ALL), OreTarget.IRON.weightAt(16, OreTarget.IRON), 1e-9);
        assertTrue(OreTarget.DIAMOND.weightAt(-58, OreTarget.ALL) > 3 * OreTarget.DIAMOND.weightAt(60, OreTarget.ALL));
        assertEquals(0, OreTarget.ALL.weightAt(0, OreTarget.ALL));
    }

    @Test
    void aSimulatedMineFindsMostlyTheOreItLooksFor()
    {
        final RandomSource random = RandomSource.create(42);
        int iron = 0;
        for (int i = 0; i < 4000; i++)
        {
            iron += MinerSimulation.pick(16, OreTarget.IRON, random) == OreTarget.IRON ? 1 : 0;
        }
        assertTrue(iron > 2000, "iron " + iron);
    }

    @Test
    void aSimulatedMineDigsAQuarterOrePerLevelAndStoneOnlyWhenKept()
    {
        final RandomSource random = RandomSource.create(7);
        int ores = 0;
        for (int i = 0; i < 1000; i++)
        {
            for (final ItemStack stack : MinerSimulation.dig(4, 10, OreTarget.ALL, false, random))
            {
                assertFalse(MineWaste.STONE.contains(stack.getItem()), "stone kept without the box");
                ores++;
            }
        }
        // Four levels: one ore block per cycle on average
        assertTrue(ores > 900 && ores < 1100, "ores " + ores);
        final List<ItemStack> kept = MinerSimulation.dig(2, -20, OreTarget.ALL, true, random);
        assertTrue(kept.stream().anyMatch(s -> s.is(Items.COBBLED_DEEPSLATE) && s.getCount() == 2 * MinerSimulation.STONE_PER_LEVEL));
    }

    @Test
    void eachHutThrowsAwayOnlyWhatItsBoxesSay()
    {
        final MinesData.HutSettings settings = new MinesData.HutSettings();
        assertTrue(MineWaste.discards(MineWaste.MINER, settings, Items.COBBLESTONE));
        assertFalse(MineWaste.discards(MineWaste.MINER, settings, Items.RAW_IRON));
        assertTrue(MineWaste.discards(MineWaste.NETHER, settings, Items.NETHERRACK));
        assertFalse(MineWaste.discards(MineWaste.SIMPLE_QUARRY, settings, Items.COBBLESTONE), "a quarry keeps everything by default");
        settings.keepWaste = true;
        settings.discarded.add(MineWaste.key(Items.DIRT));
        assertFalse(MineWaste.discards(MineWaste.MINER, settings, Items.COBBLESTONE));
        assertFalse(MineWaste.discards(MineWaste.NETHER, settings, Items.BASALT));
        assertTrue(MineWaste.discards(MineWaste.MEDIUM_QUARRY, settings, Items.DIRT));
        assertFalse(MineWaste.discards(MineWaste.MEDIUM_QUARRY, settings, Items.GRAVEL));
    }

    @Test
    void armourCutsTheRiskButNeverAllOfIt()
    {
        assertEquals(NetherDestination.BASTION.risk, NetherDestination.BASTION.riskWith(0), 1e-9);
        assertEquals(NetherDestination.BASTION.risk * 0.3, NetherDestination.BASTION.riskWith(40), 1e-9);
        assertTrue(NetherDestination.FORET_CARMIN.riskWith(15) < NetherDestination.FORET_CARMIN.risk);
    }

    @Test
    void theLogMergesStacksWithoutEverPassingAFullOne()
    {
        final List<ItemStack> loot = new ArrayList<>();
        loot.add(new ItemStack(Items.NETHERRACK, 40));
        loot.add(new ItemStack(Items.QUARTZ, 5));
        loot.add(new ItemStack(Items.NETHERRACK, 40));
        final List<ItemStack> merged = NetherExpeditions.merge(loot);
        assertEquals(3, merged.size());
        assertTrue(merged.stream().allMatch(s -> s.getCount() <= s.getMaxStackSize()));
        assertEquals(80, merged.stream().filter(s -> s.is(Items.NETHERRACK)).mapToInt(ItemStack::getCount).sum());
    }

    @Test
    void everyDestinationBringsItsRockAndSomethingWorthIt()
    {
        final RandomSource random = RandomSource.create(3);
        for (final NetherDestination destination : NetherDestination.values())
        {
            final List<ItemStack> roll = destination.roll(random);
            assertTrue(roll.stream().anyMatch(s -> MineWaste.NETHER_ROCK.contains(s.getItem())), destination.label);
            assertFalse(destination.highlights().isEmpty());
        }
    }
}
