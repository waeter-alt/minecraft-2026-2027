package fr.kodistan.interregne.mixin;

import com.minecolonies.core.entity.ai.workers.util.MineNode;
import com.minecolonies.core.entity.ai.workers.util.MinerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Queue;

/**
 * The galleries of a mine level that can be dug next, for the ore the miner looks for ({@code mines/OreSeeker}).
 */
@Mixin(value = MinerLevel.class, remap = false)
public interface MinerLevelAccessor
{
    @Accessor("openNodes")
    Queue<MineNode> interregne$openNodes();
}
