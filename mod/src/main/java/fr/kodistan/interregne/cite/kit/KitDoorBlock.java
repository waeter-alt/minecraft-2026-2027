package fr.kodistan.interregne.cite.kit;

import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.BlockSetType;

/**
 * A kit door (kind {@code door}): a vanilla wooden door with the kit's model, so {@code Brush.door}, the walkers and the
 * door checks treat it like any door. Its item is a {@link net.minecraft.world.item.DoubleHighBlockItem}.
 */
public class KitDoorBlock extends DoorBlock
{
    public KitDoorBlock(final Properties properties)
    {
        super(BlockSetType.SPRUCE, properties);
    }
}
