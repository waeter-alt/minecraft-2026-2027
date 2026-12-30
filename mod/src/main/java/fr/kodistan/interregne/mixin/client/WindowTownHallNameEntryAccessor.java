package fr.kodistan.interregne.mixin.client;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.core.client.gui.townhall.WindowTownHallNameEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The town to rename.
 */
@Mixin(value = WindowTownHallNameEntry.class, remap = false)
public interface WindowTownHallNameEntryAccessor
{
    @Accessor("colony")
    IColonyView interregne$colony();
}
