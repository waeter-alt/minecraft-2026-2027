package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.palais.ImperialHoard;
import fr.kodistan.interregne.economy.RegionalBanks;
import fr.kodistan.interregne.economy.VaultHoardBlock;
import fr.kodistan.interregne.network.OpenBoardPayload;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.IntendantBoardBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * The palace's living parts: the treasury's mound that follows the Empire's treasury (the same column read at 0, 1 000,
 * 10 000 and 100 000 Couronnes, left alone where something foreign stands, turned with the palace), and the Intendants'
 * dashboard's picture.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class PalaisTests
{
    /** The anchor of the mound, and its crown column (6 east, 6 south of it, as in the palace's frame: x 11, z 34). */
    private static final BlockPos ANCHOR = new BlockPos(1, 1, 1);

    /**
     * The mound is 14 × 14: in the 5 × 5 "empty" template it spilled into the neighbouring tests, which then left blocks where
     * these tests look. "empty_large" (24 × 6 × 16) holds it whole, turned or not; turned to the west it grows toward -x, so
     * its anchor stands at x 15.
     */
    private static final String ROOM = "empty_large";
    // Own batch: in the shared one, a neighbour that builds a city building (CentreTests) can drop stones on the
    // crown column when the grid shifts (seen with 159 tests: polished andesite 3 blocks up)
    private static final BlockPos TURNED_ANCHOR = new BlockPos(15, 1, 1);

    private PalaisTests()
    {
    }

    private static int height(final GameTestHelper helper, final BlockPos column)
    {
        int top = -1;
        for (int dy = 0; dy < 4; dy++)
        {
            if (!helper.getBlockState(column.above(dy)).isAir())
            {
                top = dy;
            }
        }
        return top;
    }

    @GameTest(template = ROOM, batch = "palais")
    public static void theMoundGrowsWithTheTreasury(final GameTestHelper helper)
    {
        final BlockPos anchor = helper.absolutePos(ANCHOR);
        final BlockPos crown = ANCHOR.offset(6, 0, 6);
        // The tests of a batch run side by side and a neighbour can leave blocks in this room (a 4-high stack once stood on
        // the crown column before the first layout): the footprint starts empty, so only the mound's own work is measured
        BlockPos.betweenClosed(ANCHOR, ANCHOR.offset(13, 3, 13)).forEach(pos -> helper.setBlock(pos, Blocks.AIR.defaultBlockState()));
        helper.setBlock(ANCHOR, RegionalBanks.HOARD.get().defaultBlockState());
        // A foreign block in the mound's footprint stays where it is
        helper.setBlock(ANCHOR.offset(3, 0, 3), Blocks.STONE.defaultBlockState());
        final long[] balances = {0, 1, 1_000, 10_000, 100_000};
        final int[] heights = {-1, 0, 1, 2, 3};
        for (int i = 0; i < balances.length; i++)
        {
            ImperialHoard.layOut(helper.getLevel(), anchor, Direction.SOUTH, balances[i]);
            if (height(helper, crown) != heights[i])
            {
                helper.fail("with " + balances[i] + " Couronnes the crown column should stand " + heights[i] + " high, it stands " + height(helper, crown)
                  + " (top: " + helper.getBlockState(crown.above(Math.max(0, height(helper, crown)))) + ")");
                return;
            }
        }
        if (!helper.getBlockState(ANCHOR.offset(3, 0, 3)).is(Blocks.STONE))
        {
            helper.fail("the mound replaced a block that is not its own");
            return;
        }
        // The crown of a full treasury holds an overflowing chest
        if (!(helper.getBlockState(crown.above(3)).getBlock() instanceof VaultHoardBlock)
              || helper.getBlockState(crown.above(3)).getValue(VaultHoardBlock.KIND) != VaultHoardBlock.Kind.CHEST)
        {
            helper.fail("the crown should hold a chest");
            return;
        }
        // Back to a poor Empire: the mound shrinks again
        ImperialHoard.layOut(helper.getLevel(), anchor, Direction.SOUTH, 5);
        if (height(helper, crown) != 0)
        {
            helper.fail("the mound did not shrink back to its apron");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = ROOM, batch = "palais")
    public static void theMoundTurnsWithThePalace(final GameTestHelper helper)
    {
        final BlockPos anchor = helper.absolutePos(TURNED_ANCHOR);
        helper.setBlock(TURNED_ANCHOR, RegionalBanks.HOARD.get().defaultBlockState());
        ImperialHoard.layOut(helper.getLevel(), anchor, Direction.WEST, 100_000);
        // Turned to the west, the palace's south is the west: the crown is 6 blocks west and 6 south of the anchor, not east
        final BlockPos turned = TURNED_ANCHOR.offset(-6, 0, 6);
        final BlockPos unturned = TURNED_ANCHOR.offset(6, 0, 6);
        if (height(helper, turned) != 3)
        {
            helper.fail("the crown should stand at the turned place, found height " + height(helper, turned));
            return;
        }
        // Only the mound's own blocks count here: the tests of a batch run side by side, and a neighbour's stray block is not
        // a mound left at the unturned place
        for (int dy = 0; dy < 4; dy++)
        {
            final BlockState there = helper.getBlockState(unturned.above(dy));
            if (there.is(Blocks.GOLD_BLOCK) || there.getBlock() instanceof VaultHoardBlock)
            {
                helper.fail("the mound also stands at the unturned place: " + there + " at dy " + dy);
                return;
            }
        }
        helper.succeed();
    }

    /**
     * CIT-01: the mound is refilled after every restart or change of tier, so whatever breaking it gives is made from nothing.
     * Broken in survival with the right pickaxe, a gold block and a giant gem of the mound drop nothing.
     */
    @GameTest(template = ROOM, batch = "palais")
    public static void theBrokenMoundGivesNothing(final GameTestHelper helper)
    {
        final BlockPos anchor = helper.absolutePos(ANCHOR);
        BlockPos.betweenClosed(ANCHOR, ANCHOR.offset(13, 3, 13)).forEach(pos -> helper.setBlock(pos, Blocks.AIR.defaultBlockState()));
        helper.setBlock(ANCHOR, RegionalBanks.HOARD.get().defaultBlockState());
        final ImperialHoard hoard = ImperialHoard.get(helper.getLevel().getServer());
        hoard.register(helper.getLevel(), anchor, Direction.SOUTH);
        ImperialHoard.layOut(helper.getLevel(), anchor, Direction.SOUTH, 100_000);
        final ServerPlayer miner = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "mineur"));
        miner.setGameMode(GameType.SURVIVAL);
        miner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        // The crown column (gold up to dy 2) and a corner of the top tier (a giant gem at dy 3)
        final BlockPos gold = ANCHOR.offset(6, 0, 6);
        final BlockPos gem = ANCHOR.offset(5, 3, 5);
        final BlockState gemState = helper.getBlockState(gem);
        miner.gameMode.destroyBlock(helper.absolutePos(gold));
        miner.gameMode.destroyBlock(helper.absolutePos(gem));
        hoard.forget(helper.getLevel(), anchor);
        if (!helper.getBlockState(gold).isAir() || !helper.getBlockState(gem).isAir())
        {
            helper.fail("the two blocks should be broken: " + helper.getBlockState(gold) + ", " + helper.getBlockState(gem));
            return;
        }
        final AABB area = new AABB(anchor).inflate(16);
        final long dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).stream().mapToLong(e -> e.getItem().getCount()).sum();
        if (dropped != 0)
        {
            helper.fail("breaking the mound gave " + dropped + " item(s) (gem was " + gemState + ")");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theDashboardKnowsTheEmpireTreasury(final GameTestHelper helper)
    {
        final Empire empire = Empire.get(helper.getLevel().getServer());
        final long before = empire.treasury();
        empire.addTreasury(12_345);
        final ServerPlayer reader = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "lecteur"));
        final ServerPlayer intendant = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "intendant"));
        empire.intendants().add(intendant.getUUID());
        final OpenBoardPayload asReader = IntendantBoardBlock.picture(helper.getLevel().getServer(), reader, BlockPos.ZERO);
        final OpenBoardPayload asIntendant = IntendantBoardBlock.picture(helper.getLevel().getServer(), intendant, BlockPos.ZERO);
        empire.intendants().remove(intendant.getUUID());
        empire.addTreasury(-12_345);
        if (empire.treasury() != before)
        {
            helper.fail("the test left the treasury changed");
            return;
        }
        if (asReader.empireTreasury() != before + 12_345 || asReader.intendant() || !asReader.carriers().isEmpty())
        {
            helper.fail("a plain reader should see the treasury but not the purses: " + asReader);
            return;
        }
        if (!asIntendant.intendant())
        {
            helper.fail("an Intendant should be allowed to watch the purses");
            return;
        }
        helper.succeed();
    }
}
