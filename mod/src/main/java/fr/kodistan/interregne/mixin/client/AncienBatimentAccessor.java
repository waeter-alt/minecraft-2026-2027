package fr.kodistan.interregne.mixin.client;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.core.client.gui.WindowBuildBuilding;
import com.minecolonies.core.client.gui.WindowHutNameEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The building of an old window ours replaces.
 */
@Mixin(value = {WindowBuildBuilding.class, WindowHutNameEntry.class}, remap = false)
public interface AncienBatimentAccessor
{
    @Accessor("building")
    IBuildingView interregne$building();
}
