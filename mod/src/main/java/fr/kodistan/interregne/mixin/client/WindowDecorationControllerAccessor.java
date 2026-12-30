package fr.kodistan.interregne.mixin.client;

import com.minecolonies.core.client.gui.WindowDecorationController;
import com.minecolonies.core.tileentities.TileEntityDecorationController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The decoration of an old window ours replaces.
 */
@Mixin(value = WindowDecorationController.class, remap = false)
public interface WindowDecorationControllerAccessor
{
    @Accessor("controller")
    TileEntityDecorationController interregne$controller();
}
