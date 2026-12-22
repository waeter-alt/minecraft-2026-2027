package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.kit.KitBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The casino bulb's block entity: no data and no tick, it only gives the client renderer a place to draw the globe.
 */
public class AmpouleBlockEntity extends BlockEntity
{
    public AmpouleBlockEntity(final BlockPos pos, final BlockState state)
    {
        super(KitBlockEntities.AMPOULE.get(), pos, state);
    }
}
