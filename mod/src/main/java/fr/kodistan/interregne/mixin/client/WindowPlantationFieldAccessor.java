package fr.kodistan.interregne.mixin.client;

import com.minecolonies.api.tileentities.AbstractTileEntityPlantationField;
import com.minecolonies.core.client.gui.WindowPlantationField;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The plantation field of an old window ours replaces.
 */
@Mixin(value = WindowPlantationField.class, remap = false)
public interface WindowPlantationFieldAccessor
{
    @Accessor("tileEntityPlantationField")
    AbstractTileEntityPlantationField interregne$field();
}
