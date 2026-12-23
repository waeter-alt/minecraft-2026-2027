package fr.kodistan.interregne.cite.kit;

import net.minecraft.world.level.block.FenceBlock;

/**
 * A kit fence (kind {@code fence}, the railing). In game, {@code FenceBlock.isSameFence} links fences through the tags
 * {@code minecraft:fences} and {@code minecraft:wooden_fences}: the kit's fences are listed there
 * (data/minecraft/tags/block), or they would unlink at the first neighbour update.
 */
public class KitFenceBlock extends FenceBlock
{
    public KitFenceBlock(final Properties properties)
    {
        super(properties);
    }
}
