package fr.kodistan.interregne.economy.mine;

import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;

/**
 * The hut of the Mine à couronnes: placed like any MineColonies hut, built and upgraded from the shared blueprint pack.
 */
public class MineHutBlock extends AbstractBlockHut<MineHutBlock>
{
    @Override
    public String getHutName()
    {
        return "blockhutminecouronnes";
    }

    @Override
    public BuildingEntry getBuildingEntry()
    {
        return MineCouronnes.ENTRY.get();
    }
}
