package fr.kodistan.interregne.ecurie.hutte;

import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;

/**
 * The hut of the Écurie: a stable in miniature, placed like any MineColonies hut, built and upgraded from the shared
 * blueprint pack ({@code ecurie/ecurie1..5}).
 */
public class EcurieHutBlock extends AbstractBlockHut<EcurieHutBlock>
{
    @Override
    public String getHutName()
    {
        return "blockhutecurie";
    }

    @Override
    public BuildingEntry getBuildingEntry()
    {
        return EcurieHutte.ENTRY.get();
    }
}
