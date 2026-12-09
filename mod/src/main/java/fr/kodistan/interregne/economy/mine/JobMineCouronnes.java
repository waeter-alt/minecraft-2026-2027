package fr.kodistan.interregne.economy.mine;

import com.minecolonies.api.client.render.modeltype.ModModelTypes;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.core.colony.jobs.AbstractJob;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

/**
 * The gold miner of a Mine à couronnes. The gold itself is counted by {@link MineProduction} as long as the mine has a
 * worker; the job only makes the citizen go to the mine and work there, looking like MineColonies' miner.
 */
public class JobMineCouronnes extends AbstractJob<EntityAIMineCouronnes, JobMineCouronnes>
{
    public JobMineCouronnes(final ICitizenData entity)
    {
        super(entity);
    }

    @NotNull
    @Override
    public EntityAIMineCouronnes generateAI()
    {
        return new EntityAIMineCouronnes(this);
    }

    @Override
    public ResourceLocation getModel()
    {
        return ModModelTypes.MINER_ID;
    }
}
