package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaPickupParts;
import fr.kodistan.interregne.arena.block.PedestalBeam;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Where the beam of a pedestal ends ({@link PedestalBeam}, arenes-retours-3): under the first block above it, so that a
 * buried pedestal is not seen from the floor above. The drawing itself is the client's (PedestalRenderer), proven by
 * RouteShot captures.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaBeamTests
{
    private static final String BATCH = "arene_faisceau";
    private static final BlockPos PEDESTAL = new BlockPos(1, 1, 1);
    /** The golden beam, the longest one. */
    private static final int MAX = 66;

    private ArenaBeamTests()
    {
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void aPedestalsBeamEndsUnderTheFirstBlock(final GameTestHelper helper)
    {
        helper.setBlock(PEDESTAL, ArenaPickupParts.PEDESTAL.get());
        try
        {
            expect(helper, MAX, "ciel ouvert");
            expect(helper, 14, "ciel ouvert, faisceau court", 14);

            helper.setBlock(PEDESTAL.above(5), Blocks.STONE);
            expect(helper, 5, "bloc à +5");

            // Seen through by the eye, or crossed by a player: the beam goes on
            for (final Block seenThrough : new Block[] {Blocks.BARRIER, Blocks.LIGHT, Blocks.WATER, Blocks.LAVA})
            {
                helper.setBlock(PEDESTAL.above(3), seenThrough);
                expect(helper, 5, "à travers " + seenThrough);
            }
            helper.setBlock(PEDESTAL.above(3), Blocks.GLASS);
            expect(helper, 3, "une vitre arrête le faisceau");

            helper.setBlock(PEDESTAL.above(), Blocks.STONE);
            expect(helper, 1, "bloc collé");
        }
        finally
        {
            for (int up = 0; up <= 5; up++)
            {
                helper.setBlock(PEDESTAL.above(up), Blocks.AIR);
            }
        }
        helper.succeed();
    }

    private static void expect(final GameTestHelper helper, final int height, final String what)
    {
        expect(helper, height, what, MAX);
    }

    private static void expect(final GameTestHelper helper, final int height, final String what, final int max)
    {
        final int found = PedestalBeam.height(helper.getLevel(), helper.absolutePos(PEDESTAL), max);
        helper.assertTrue(found == height, what + " : hauteur " + found + " au lieu de " + height);
    }
}
