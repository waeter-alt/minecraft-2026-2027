package fr.kodistan.interregne.mines;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.entity.ai.workers.util.MineNode;
import com.minecolonies.core.entity.ai.workers.util.MinerLevel;
import fr.kodistan.interregne.mixin.MinerLevelAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * The miner digs first where the ore chosen in the hut window is: among the galleries that can be opened next on the
 * level, the one with the most of it around. When none shows any, MineColonies picks as usual.
 */
public final class OreSeeker
{
    /** Half-width of the block of stone looked at around a gallery's centre. */
    private static final int REACH = 4;
    private static final int HEIGHT = 5;

    private OreSeeker()
    {
    }

    @Nullable
    public static MineNode pick(@Nullable final IBuilding building, final MinerLevel level, @Nullable final MineNode last)
    {
        final MinesData.HutSettings settings = building == null ? null : MinesData.peek(building);
        if (settings == null || settings.ore == OreTarget.ALL || settings.ore.blocks == null)
        {
            return level.getRandomNode(last);
        }
        final Level world = building.getColony().getWorld();
        MineNode best = null;
        int bestScore = 0;
        for (final MineNode node : ((MinerLevelAccessor) level).interregne$openNodes())
        {
            if (node.getStatus() == MineNode.NodeStatus.COMPLETED)
            {
                continue;
            }
            final int score = score(world, node.getX(), level.getDepth(), node.getZ(), settings.ore);
            if (score > bestScore)
            {
                best = node;
                bestScore = score;
            }
        }
        return best != null ? best : level.getRandomNode(last);
    }

    private static int score(final Level world, final int cx, final int y, final int cz, final OreTarget ore)
    {
        int found = 0;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = cx - REACH; x <= cx + REACH; x++)
        {
            for (int z = cz - REACH; z <= cz + REACH; z++)
            {
                pos.set(x, y, z);
                if (!world.isLoaded(pos))
                {
                    continue;
                }
                for (int dy = -1; dy < HEIGHT; dy++)
                {
                    pos.setY(y + dy);
                    if (world.getBlockState(pos).is(ore.blocks))
                    {
                        found++;
                    }
                }
            }
        }
        return found;
    }
}
