package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * A player breaking one log of a tree: the game, not our mod, decides what happens next. Breaking one block must
 * take one block and drop it; felling the rest of the tree is the job of the axe mods (Tree Harvester), which drop
 * every log.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class TreeBreakTests
{
    private static final BlockPos FOOT = new BlockPos(2, 1, 2);
    private static final int TRUNK = 3;

    private TreeBreakTests()
    {
    }

    private static ServerPlayer survivalPlayer(final GameTestHelper helper)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "tree-test"));
        final BlockPos at = helper.absolutePos(FOOT.east(2));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void trunk(final GameTestHelper helper)
    {
        for (int y = 0; y < TRUNK; y++)
        {
            helper.setBlock(FOOT.above(y), Blocks.OAK_LOG);
        }
    }

    /** A crown of natural (non persistent) leaves around the top of the trunk. */
    private static void crown(final GameTestHelper helper)
    {
        final BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, false);
        for (int x = -1; x <= 1; x++)
        {
            for (int z = -1; z <= 1; z++)
            {
                for (int y = TRUNK - 1; y <= TRUNK; y++)
                {
                    if (x != 0 || z != 0 || y == TRUNK)
                    {
                        helper.setBlock(FOOT.offset(x, y, z), leaves);
                    }
                }
            }
        }
    }

    private static long droppedLogs(final GameTestHelper helper)
    {
        final AABB area = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(8);
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).stream()
                 .filter(e -> e.getItem().is(Blocks.OAK_LOG.asItem())).mapToLong(e -> e.getItem().getCount()).sum();
    }

    @GameTest(template = "empty")
    public static void breakingOneLogOfNaturalTreeTakesOnlyThatLog(final GameTestHelper helper)
    {
        trunk(helper);
        crown(helper);
        final ServerPlayer player = survivalPlayer(helper);

        player.gameMode.destroyBlock(helper.absolutePos(FOOT));

        helper.assertBlock(FOOT, b -> b == Blocks.AIR, () -> "the broken log is gone");
        for (int y = 1; y < TRUNK; y++)
        {
            helper.assertBlockPresent(Blocks.OAK_LOG, FOOT.above(y));
        }
        helper.assertBlockPresent(Blocks.OAK_LEAVES, FOOT.offset(1, TRUNK, 0));
        if (droppedLogs(helper) != 1)
        {
            helper.fail("the one broken log should drop once, got " + droppedLogs(helper));
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void breakingOneLogOfLeaflessPostTakesOnlyThatLog(final GameTestHelper helper)
    {
        trunk(helper);
        final ServerPlayer player = survivalPlayer(helper);

        player.gameMode.destroyBlock(helper.absolutePos(FOOT.above()));

        helper.assertBlockPresent(Blocks.OAK_LOG, FOOT);
        helper.assertBlockPresent(Blocks.OAK_LOG, FOOT.above(2));
        if (droppedLogs(helper) != 1)
        {
            helper.fail("the one broken log should drop once, got " + droppedLogs(helper));
        }
        helper.succeed();
    }
}
